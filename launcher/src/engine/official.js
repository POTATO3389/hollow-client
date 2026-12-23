import { execFile, spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import * as fabric from './fabric.js';
import { boot, link, own, tune } from './launch.js';
import { MAC, WIN, at, profileDir, readJson, store, write, writeJson } from './paths.js';
import * as state from './state.js';
import * as versions from './versions.js';

const APP = 'Microsoft.4297127D64EC6_8wekyb3d8bbwe';
const exists = f => Boolean(f) && fs.existsSync(f);

/** Finds the official Minecraft Launcher: { kind, path } or null. */
export function find() {
	if (WIN) {
		const local = process.env.LOCALAPPDATA, drive = process.env.SystemDrive || 'C:';
		if (exists(local && path.join(local, 'Packages', APP))) return { kind: 'store' };
		for (const f of [process.env['ProgramFiles(x86)'] && path.join(process.env['ProgramFiles(x86)'], 'Minecraft Launcher', 'MinecraftLauncher.exe'), process.env.ProgramFiles && path.join(process.env.ProgramFiles, 'Minecraft Launcher', 'MinecraftLauncher.exe'), `${drive}\\XboxGames\\Minecraft Launcher\\Content\\Minecraft.exe`]) if (exists(f)) return { kind: 'exe', path: f };
		return null;
	}
	if (MAC) {
		for (const f of ['/Applications/Minecraft.app', path.join(process.env.HOME || '', 'Applications', 'Minecraft.app')]) if (exists(f)) return { kind: 'app', path: f };
		return null;
	}
	for (const d of (process.env.PATH || '').split(':')) if (exists(path.join(d, 'minecraft-launcher'))) return { kind: 'exe', path: path.join(d, 'minecraft-launcher') };
	return null;
}

const run = (cmd, args) => new Promise(done => execFile(cmd, args, { windowsHide: true, timeout: 5000 }, (e, out) => done(e ? '' : String(out))));

/** An open launcher would overwrite our entry when it closes. */
export async function isOpen() {
	if (WIN) return /MinecraftLauncher\.exe|"Minecraft\.exe"/i.test(await run('tasklist', ['/fo', 'csv', '/nh']));
	if (MAC) return /\/Minecraft\.app\/Contents\/MacOS\//.test(await run('ps', ['-axo', 'comm']));
	return /minecraft-launc/.test(await run('ps', ['-axo', 'comm']));
}

const version = p => `hollow-${p.id}`, STARTER = { name: 'dev.hollow:boot:0.1.0' };

/** Does the official launcher know this profile? */
export const knows = p => exists(store('versions', version(p), `${version(p)}.json`));

/**
 * Teaches the official launcher to start a profile: a version description with Hollow's starter, and an entry in its list.
 * The starter comes to Hollow with the player's name and key. When Hollow is closed it starts the game by itself, in the
 * profile's own folder, so mods, worlds and settings are the same as here.
 */
export async function teach(p, { icon, open = false } = {}) {
	const s = state.load().settings, base = await versions.describe(p.game), id = version(p), major = base.javaVersion?.majorVersion || 8;
	const starter = boot(), room = path.join(profileDir(p.id), '.hollow'), about = { id, inheritsFrom: p.game, type: 'release', time: base.releaseTime, releaseTime: base.releaseTime };
	let description = null;
	if (p.loader === 'fabric') {
		// the same form as Fabric's own installer writes; our starter already lies in the libraries folder
		const d = await fabric.describe(p.game, p.loaderVersion);
		description = {
			...about, mainClass: starter ? 'dev.hollow.boot.Boot' : d.mainClass,
			arguments: { game: [], jvm: [...(d.arguments?.jvm || []), ...own(), ...(starter ? [`-Dhollow.join=${path.join(room, 'join')}`, `-Dhollow.desk=${path.join(room, 'desk')}`] : [])] },
			libraries: [...d.libraries, ...(starter ? [STARTER] : [])],
		};
	} else if (starter) {
		// the form every addition to a plain version has, old ones included
		description = { ...about, mainClass: 'dev.hollow.boot.Door', ...(base.minecraftArguments ? { minecraftArguments: base.minecraftArguments } : { arguments: { game: [], jvm: [] } }), libraries: [STARTER] };
		write(path.join(room, 'main'), `${base.mainClass}\n`);
	}
	const entry = {
		created: new Date(p.created).toISOString(), lastUsed: new Date().toISOString(), name: `Hollow: ${p.name}`, type: 'custom', lastVersionId: description ? id : p.game, gameDir: profileDir(p.id),
		javaArgs: tune(major, { memory: p.memory || s.memory, args: `${s.args} ${p.args}` }).map(a => (/\s/.test(a) ? `"${a}"` : a)).join(' '),
		...(icon ? { icon } : { icon: 'Crafting_Table' }),
		...(s.width && s.height ? { resolution: { width: s.width, height: s.height } } : {}),
	};
	const fresh = !description || state.fingerprint(readJson(store('versions', id, `${id}.json`))) === state.fingerprint(description);
	const files = ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'].map(f => store(f)), there = files.filter(exists);
	link(p);
	if (open) {
		// what it needs for a start is there already: nothing to write. Otherwise it has to be closed first.
		const same = f => { const e = readJson(f)?.profiles?.[id]; return e?.lastVersionId === entry.lastVersionId && path.resolve(e.gameDir || '') === path.resolve(entry.gameDir); };
		if (fresh && there.some(same)) return id;
		throw Object.assign(new Error('Close the Minecraft Launcher once, so that Hollow can add this profile to it.'), { code: 'OPEN' });
	}
	if (description) writeJson(store('versions', id, `${id}.json`), description);
	for (const f of there.length ? there : [files[0]]) {
		const j = readJson(f);
		// never touch a list that cannot be read: it is the player's
		if (!j && exists(f)) throw new Error('The profile list of the Minecraft Launcher cannot be read');
		const list = j || { profiles: {}, settings: {}, version: 3 };
		list.profiles = { ...list.profiles, [id]: { ...list.profiles?.[id], ...entry } };
		if (exists(f) && !exists(at('backup', path.basename(f)))) { fs.mkdirSync(at('backup'), { recursive: true }); fs.copyFileSync(f, at('backup', path.basename(f))); }
		writeJson(f, list);
	}
	return id;
}

/** Takes a profile out of the official launcher again. */
export function untill(p) {
	for (const f of ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'].map(x => store(x))) {
		const j = readJson(f);
		if (!j?.profiles?.[`hollow-${p.id}`]) continue;
		delete j.profiles[`hollow-${p.id}`];
		writeJson(f, j);
	}
	fs.rmSync(store('versions', version(p)), { recursive: true, force: true });
}

/** Opens the official launcher. */
export function open() {
	const l = find();
	if (!l) return false;
	const go = (cmd, args) => spawn(cmd, args, { detached: true, stdio: 'ignore' }).on('error', () => {}).unref();
	if (l.kind === 'store') go('explorer.exe', [`shell:AppsFolder\\${APP}!Minecraft`]);
	else if (l.kind === 'app') go('open', ['-a', l.path]);
	else go(l.path, []);
	return true;
}

/** Name and key of the player, out of the arguments that the official launcher gives to every game. */
export function guestIn(args) {
	const v = k => (args.includes(k) ? args[args.indexOf(k) + 1] || '' : '');
	// up to 1.6 both parts are in one word, and before that without a name in front
	const old = /^token:(.+):([0-9a-f]{32})$/i.exec(v('--session') || args[1] || '');
	const name = v('--username') || (old && args[0]), token = v('--accessToken') || old?.[1], uuid = (v('--uuid') || old?.[2] || '').replaceAll('-', '').toLowerCase();
	return name && token && /^[0-9a-f]{32}$/.test(uuid) ? { name: name.slice(0, 40), uuid, xuid: v('--xuid'), token, demo: args.includes('--demo') } : null;
}

/** Who is signed in there. Only the name and the id, for the picture in the corner. */
export function player() {
	for (const f of ['launcher_accounts.json', 'launcher_accounts_microsoft_store.json']) {
		const j = readJson(store(f)), a = j?.accounts?.[j.activeAccountLocalId]?.minecraftProfile;
		if (a?.name) return { name: String(a.name), uuid: String(a.id || '') };
	}
	return null;
}
