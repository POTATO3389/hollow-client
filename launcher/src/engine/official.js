import { execFile, spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import * as fabric from './fabric.js';
import { boot, link, own, tune } from './launch.js';
import { MAC, WIN, at, profileDir, readJson, store, writeJson } from './paths.js';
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

export const desk = p => path.join(profileDir(p.id), '.hollow', 'desk');
const version = p => `hollow-${p.id}`;
const sorted = o => Object.entries(o).sort(([a], [b]) => (a < b ? -1 : 1));

/**
 * Teaches the official launcher to start a profile: a version description with Fabric and Hollow's starter, and an entry in
 * its list. The entry points to the profile's own folder, so mods, worlds and settings are the same as here.
 */
export async function teach(p, { icon, open = false } = {}) {
	const s = state.load().settings, base = await versions.describe(p.game), id = version(p), major = base.javaVersion?.majorVersion || 8;
	let last = p.game, description = null;
	if (p.loader === 'fabric') {
		const d = await fabric.describe(p.game, p.loaderVersion), starter = boot();
		// the same form as Fabric's own installer writes; our starter already lies in the libraries folder
		const libraries = [...d.libraries, ...(starter ? [{ name: 'dev.hollow:boot:0.1.0' }] : [])];
		description = {
			id, inheritsFrom: p.game, type: 'release', time: base.releaseTime, releaseTime: base.releaseTime,
			mainClass: starter ? 'dev.hollow.boot.Boot' : d.mainClass,
			arguments: { game: [], jvm: [...(d.arguments?.jvm || []), ...own(), ...(starter ? [`-Dhollow.join=${path.join(profileDir(p.id), '.hollow', 'join')}`] : []), ...(starter && s.warm ? [`-Dhollow.desk=${desk(p)}`] : [])] },
			libraries,
		};
		last = id;
	}
	const entry = {
		created: new Date(p.created).toISOString(), lastUsed: new Date().toISOString(), name: `Hollow: ${p.name}`, type: 'custom', lastVersionId: last, gameDir: profileDir(p.id),
		javaArgs: tune(major, { memory: p.memory || s.memory, args: `${s.args} ${p.args}` }).map(a => (/\s/.test(a) ? `"${a}"` : a)).join(' '),
		...(icon ? { icon } : { icon: 'Crafting_Table' }),
		...(s.width && s.height ? { resolution: { width: s.width, height: s.height } } : {}),
	};
	const same = f => { const { lastUsed: a, ...x } = readJson(f)?.profiles?.[`hollow-${p.id}`] || {}, { lastUsed: b, ...y } = entry; return state.fingerprint(sorted(x)) === state.fingerprint(sorted(y)); };
	const fresh = !description || state.fingerprint(readJson(store('versions', id, `${id}.json`))) === state.fingerprint(description);
	const files = ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json'].map(f => store(f)), there = files.filter(exists);
	link(p);
	if (open) {
		// it knows this profile already: nothing to write. Otherwise it has to be closed first.
		if (fresh && there.length && there.some(same)) return id;
		throw Object.assign(new Error('Close the Minecraft Launcher once, so that Hollow can add this profile to it.'), { code: 'OPEN' });
	}
	if (description) writeJson(store('versions', id, `${id}.json`), description);
	for (const f of there.length ? there : [files[0]]) {
		const j = readJson(f);
		// never touch a list that cannot be read: it is the player's
		if (!j && exists(f)) throw new Error('The profile list of the Minecraft Launcher cannot be read');
		const list = j || { profiles: {}, settings: {}, version: 3 };
		list.profiles = { ...list.profiles, [`hollow-${p.id}`]: { ...list.profiles?.[`hollow-${p.id}`], ...entry } };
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

/** Who is signed in there. Only the name and the id, for the picture in the corner. */
export function player() {
	for (const f of ['launcher_accounts.json', 'launcher_accounts_microsoft_store.json']) {
		const j = readJson(store(f)), a = j?.accounts?.[j.activeAccountLocalId]?.minecraftProfile;
		if (a?.name) return { name: String(a.name), uuid: String(a.id || '') };
	}
	return null;
}
