import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import * as fabric from './fabric.js';
import * as modrinth from './modrinth.js';
import { download, hashFile } from './net.js';
import { at, ensure, inside, minecraft, profileDir, readJson, writeJson } from './paths.js';
import * as state from './state.js';
import { Zip } from './zip.js';

const FOLDER = { mod: 'mods', resourcepack: 'resourcepacks', shader: 'shaderpacks' };

/** What makes the game run better, in the order it is shown. Hollow installs these from Modrinth when they exist for the version. */
export const BOOST = [
	{ slug: 'fabric-api', why: 'What Fabric mods are built on', core: true },
	{ slug: 'sodium', why: 'Draws the world several times faster' },
	{ slug: 'lithium', why: 'Lighter game rules' },
	{ slug: 'ferrite-core', why: 'Needs less memory' },
	{ slug: 'immediatelyfast', why: 'Faster menus, text and HUD' },
	{ slug: 'entityculling', why: 'Skips what you cannot see' },
	{ slug: 'moreculling', why: 'Skips hidden sides of blocks' },
	{ slug: 'badoptimizations', why: 'Removes small, needless work' },
	{ slug: 'better-block-entities', why: 'Chests and signs cost next to nothing' },
	{ slug: 'dynamic-fps', why: 'Rests while you are in another window' },
	{ slug: 'krypton', why: 'Lighter network code' },
	{ slug: 'modmenu', why: 'Settings of your other mods' },
];

/** What Hollow calls it, and the mods with the same job: the ids inside of their files and on Modrinth. */
const COVERED = {
	'Hunger details': 'appleskin',
	'Better chat': 'chat_heads chat-heads chatanimation morechathistory',
	'Full brightness': 'gammautils gamma-utils fullbright boostedbrightness boosted-brightness fullbrightnesstoggle full-brightness-toggle',
	'Clear view': 'bactromod lowfire low-fire',
	'Hit colour': 'no-hurt-cam nohurtcam',
	'Zoom': 'zoomify ok_zoomer ok-zoomer logical_zoom logical-zoom justzoom just-zoom',
	'Free look': 'freelook perspectivemod perspective-mod-redux',
	'Free mouse': 'freecursor free-cursor',
	'No telemetry': 'no-telemetry',
	'Keystrokes': 'clean-keystrokes',
	'Inventory': 'inventory-hud inventory-hud-plus-by-soulspeed',
	'Armour': 'armor_hud armor-hud ukus-armor-hud',
	'Shulker preview': 'shulkerboxtooltip',
	'Ping in numbers': 'betterpingdisplay better-ping-display-fabric',
	'Totem pops': 'totemcounter',
	'Crosshair': 'dynamiccrosshair custom-crosshair-mod',
	'Block outline': 'blocky-outline custom-block-highlight',
	'Smooth crystals': 'marlowcrystal marlow-crystal-optimizer clientsidecrystals_bundle clientsidecrystals',
	'Smooth anchors': 'herosanchoroptimizer anchor anchoroptimizer client_side_anchors anchor-optimizer',
	'Smooth elytra': 'heroselytraoptimizer lytra',
	'Elytra panel': 'elytrapitch',
	'Hit effects': 'betterhitreg betterhitreg-plus better-hitreg-plus',
	'Hitboxes': 'combat-hitboxes',
	'Steady crystals': 'nobouncemod nobounce',
	'TNT timer': 'tnttime mr_tnt_timer tnt-timer',
	'Cart timer': 'tntcarttimer kurtai_nzs-cart-timer',
	'Cooldown rings': 'cooldownhud cooldown-hud',
	'Toggle sprint': 'joinautosprint join-autosprint-mod autosprint toggle-toggle-sprint toggle-sprint-display',
	'Reconnect button': 'autoreconnect autoreconnectrf',
	'Coordinates': 'coordinatesdisplay coordinates-display',
	'Potion effects': 'status-effect-bars',
	'Menu blur': 'blurperfected blur-perfected blur blur-plus',
	'Motion blur': 'naturalmotionblur natural-motion-blur motionblur motionblurplus motionblur-plus polyblur afkzmotionblur afkz-motion-blur',
	'Riding': 'bettermounthud better-mount-hud',
	'New items': 'item-highlighter highlighter',
	'Key search': 'controlling',
	'Inventory shards': 'inventory_particles inventory-particles',
	'Name tags': 'noplayertag',
	'Streamer mode': 'nameskinchanger player-changer',
};
export const INSIDE = Object.fromEntries(Object.entries(COVERED).flatMap(([name, ids]) => ids.split(' ').map(id => [id, name])));

const index = p => path.join(profileDir(p.id), '.hollow', 'content.json');
const known = p => readJson(index(p), {});
const remember = (p, k) => writeJson(index(p), k);

const memo = new Map();

/** Name, version and picture from inside of a mod file. */
export function peek(file) {
	const s = fs.statSync(file), key = `${file}:${s.size}:${s.mtimeMs}`;
	if (memo.has(key)) return memo.get(key);
	let info = null;
	try {
		info = Zip.with(file, z => {
			const m = z.json('fabric.mod.json');
			if (m) {
				const icon = typeof m.icon === 'string' ? m.icon : m.icon && Object.entries(m.icon).sort((a, b) => b[0] - a[0])[0]?.[1];
				let pic = null;
				try { const b = icon && z.entries.get(icon)?.size < 400_000 && z.read(icon); if (b) pic = `data:image/png;base64,${b.toString('base64')}`; } catch { /* no picture then */ }
				return { id: m.id, name: m.name || m.id, version: String(m.version || ''), about: typeof m.description === 'string' ? m.description.slice(0, 300) : '', icon: pic, needs: m.depends || {} };
			}
			if (z.entries.has('META-INF/neoforge.mods.toml') || z.entries.has('META-INF/mods.toml')) return { other: 'Forge' };
			const pack = z.json('pack.mcmeta');
			if (pack) { let pic = null; const b = z.entries.get('pack.png')?.size < 400_000 && z.read('pack.png'); if (b) pic = `data:image/png;base64,${b.toString('base64')}`; return { name: null, icon: pic, about: '' }; }
			return null;
		});
	} catch { /* not a zip */ }
	memo.set(key, info);
	return info;
}

const OFF = '.disabled', plain = f => f.endsWith(OFF) ? f.slice(0, -OFF.length) : f, BASE = new Set(['minecraft', 'java', 'fabricloader', 'fabric-loader', 'mixinextras']);
const usable = (type, f) => type === 'mod' ? /\.jar(\.disabled)?$/i.test(f) : type === 'resourcepack' ? !f.startsWith('.') : !f.startsWith('.') && !/\.txt$/i.test(f);

/** Everything that is installed in a profile. */
export function list(p, type = 'mod') {
	const dir = path.join(profileDir(p.id), FOLDER[type]), k = known(p), out = [];
	let names = [];
	try { names = fs.readdirSync(dir); } catch { return out; }
	for (const f of names) {
		if (!usable(type, f)) continue;
		const file = path.join(dir, f), on = !f.endsWith(OFF), name = plain(f);
		let s;
		try { s = fs.statSync(file); } catch { continue; }
		const known = k[`${FOLDER[type]}/${name}`], info = s.isFile() ? peek(file) : null;
		out.push({ file: f, type, on, size: s.isFile() ? s.size : 0, id: info?.id, name: known?.title || info?.name || name.replace(/\.(jar|zip)$/i, ''), version: known?.version || info?.version || '', about: known?.about || info?.about || '', icon: known?.icon || info?.icon || null, project: known?.project || null, slug: known?.slug || null, own: info?.id === 'hollowclient', boost: Boolean(known?.boost), core: Boolean(known?.core), why: known?.why || '', needed: Boolean(known?.needed), waits: known?.waits || null, needsIds: Object.keys(info?.needs || {}).filter(n => !BASE.has(n)), other: info?.other || null });
	}
	return out.sort((a, b) => Number(b.own) - Number(a.own) || a.name.localeCompare(b.name));
}

/** Works out mods and everything they need, level by level. Resolves with a list of { version, type, needed }. */
async function resolve(p, wanted, { type = 'mod' } = {}) {
	const have = new Set(list(p).map(m => m.project).filter(Boolean)), chosen = new Map(), missing = [];
	const pick = async (id, versionId, kind) => {
		let v = versionId ? await modrinth.version(versionId).catch(() => null) : null;
		if (v && kind === 'mod' && !(v.game_versions.includes(p.game) && v.loaders.includes('fabric'))) v = null;
		return v || (id ? modrinth.best(await modrinth.versions(id, { type: kind, game: p.game }).catch(e => { if (e.status === 404) return []; throw e; })) : null);
	};
	let level = wanted.map(w => ({ id: w.id, version: w.version, kind: type, needed: false }));
	while (level.length) {
		const next = new Map();
		for (const [w, v] of await Promise.all(level.map(async w => [w, await pick(w.id, w.version, w.kind)]))) {
			if (!v) { missing.push(w.id || w.version); continue; }
			if (chosen.has(v.project_id) || (w.needed && have.has(v.project_id))) continue;
			chosen.set(v.project_id, { version: v, type: w.kind, needed: w.needed });
			// the newest file of what is needed, not the one that was current when the mod came out
			for (const d of v.dependencies || []) if (d.dependency_type === 'required' && (d.project_id || d.version_id)) next.set(d.project_id || d.version_id, { id: d.project_id, version: d.project_id ? null : d.version_id, kind: 'mod', needed: true });
		}
		level = [...next.values()].filter(w => !chosen.has(w.id) && !have.has(w.id));
	}
	return { list: [...chosen.values()], missing };
}

/** Installs projects with everything they need. Resolves with { added: [names], missing: [ids] }. */
export async function add(p, wanted, { type = 'mod', tell = () => {}, marks = {} } = {}) {
	if (type === 'mod' && p.loader !== 'fabric') throw new Error('This profile runs without mods. Switch on Fabric in its settings first.');
	tell({ text: 'Looking for the right files' });
	if (type === 'shader' && p.loader === 'fabric' && !list(p).some(m => m.id === 'iris')) await add(p, [{ id: 'iris' }], { tell });
	const { list: found, missing } = await resolve(p, wanted, { type });
	const infos = new Map((await modrinth.projects(found.map(f => f.version.project_id))).map(i => [i.id, i]));
	const k = known(p), files = [], entries = [];
	for (const f of found) {
		const file = modrinth.file(f.version), info = infos.get(f.version.project_id), name = path.basename(file.filename);
		if (!modrinth.trusted(file.url)) throw new Error('Refused a download from an unknown place');
		files.push({ url: file.url, path: inside(path.join(profileDir(p.id), FOLDER[f.type]), name), sha512: file.hashes.sha512, sha1: file.hashes.sha1, size: file.size });
		const mark = marks[info?.slug] || {};
		entries.push([`${FOLDER[f.type]}/${name}`, { project: f.version.project_id, slug: info?.slug, title: info?.title, about: info?.description, icon: info?.icon_url || null, version: f.version.version_number, versionId: f.version.id, sha1: file.hashes.sha1, at: Date.now(), ...(f.needed ? { needed: true } : {}), ...mark }]);
	}
	await download(files, { onProgress: q => tell({ text: 'Downloading', ...q }) });
	for (const [name, e] of entries) {
		// an older file of the same project makes room
		for (const [old, o] of Object.entries(k)) {
			if (o.project !== e.project || old === name) continue;
			for (const f of [old, old + OFF]) fs.rmSync(path.join(profileDir(p.id), f), { force: true });
			if (o.boost) Object.assign(e, { boost: true, why: o.why });
			if (o.core) e.core = true;
			if (o.needed) e.needed = true;
			else delete e.needed;
			delete k[old];
		}
		fs.rmSync(path.join(profileDir(p.id), name + OFF), { force: true });
		k[name] = e;
	}
	remember(p, k);
	const lost = missing.length ? await modrinth.projects(missing).catch(() => []) : [];
	// some projects also name what their Forge version needs
	const named = missing.map(id => lost.find(i => i.id === id || i.slug === id) || { title: id });
	return { added: entries.map(e => e[1].title || e[0]), missing: named.filter(i => type !== 'mod' || !i.loaders || i.loaders.includes('fabric')).map(i => i.title) };
}

/** Hollow's own file for a version, if there is one. */
export function own(game) {
	const dir = process.env.HOLLOW_MODS || path.join(process.resourcesPath || '', 'mods');
	try {
		const f = fs.readdirSync(dir).find(n => n.startsWith(`hollow-client-mc${game}-`) && n.endsWith('.jar'));
		return f ? path.join(dir, f) : null;
	} catch {
		return null;
	}
}

export function ownGames() {
	const dir = process.env.HOLLOW_MODS || path.join(process.resourcesPath || '', 'mods');
	try { return fs.readdirSync(dir).map(n => /^hollow-client-mc(.+?)-\d+\.\d+\.\d+\.jar$/.exec(n)?.[1]).filter(Boolean); } catch { return []; }
}

/** Puts the current Hollow into the profile, or takes it out. */
export function placeOwn(p) {
	const dir = ensure(path.join(profileDir(p.id), 'mods')), from = p.hollow && p.loader === 'fabric' ? own(p.game) : null, name = from && path.basename(from);
	for (const f of fs.readdirSync(dir)) if (/^hollow-client-mc.*\.jar(\.disabled)?$/.test(f) && f !== name) fs.rmSync(path.join(dir, f), { force: true });
	if (!from) return false;
	const to = path.join(dir, name), a = fs.statSync(from);
	let b = null;
	try { b = fs.statSync(to); } catch { /* new */ }
	if (!b || b.size !== a.size || b.mtimeMs < a.mtimeMs) fs.copyFileSync(from, to);
	return true;
}

/**
 * After the version of a profile has changed: every mod gets its file for the new version. A mod without one is
 * switched off, so that the game starts, and comes back by itself as soon as there is one.
 * Resolves with { fresh: how many got a new file, waiting: [names] }.
 */
export async function renew(p, { tell = () => {} } = {}) {
	if (p.loader !== 'fabric') return { fresh: 0, waiting: [] };
	const dir = path.join(profileDir(p.id), 'mods'), byHash = new Map();
	const all = list(p).filter(m => !m.own && !m.other && m.size);
	if (!all.length) return { fresh: 0, waiting: [] };
	tell({ text: `Looking for your mods for ${p.game}` });
	for (const m of all) byHash.set(await sha1(path.join(dir, m.file)), m);
	const hashes = [...byHash.keys()], [now, next] = await Promise.all([modrinth.recognise(hashes), modrinth.updates(hashes, { game: p.game, loader: ['fabric'] })]);
	await label(p);
	const get = [], keep = [], wait = [];
	for (const [h, m] of byHash) {
		if (now[h]?.game_versions.includes(p.game)) keep.push(m);
		else if (next[h]) get.push({ file: m.file, on: m.on, type: 'mod', name: m.name, project: next[h].project_id, versionId: next[h].id });
		else if (fits(peek(path.join(dir, m.file))?.needs?.minecraft, p.game) === true && !now[h]) keep.push(m);
		else wait.push(m);
	}
	if (get.length) await update(p, get, { tell });
	for (const m of keep) if (m.waits) toggle(p, 'mod', m.file, true);
	const waiting = [];
	for (const m of wait) {
		const was = known(p)[`mods/${plain(m.file)}`]?.waits;
		if (m.on) toggle(p, 'mod', m.file, false);
		if (!m.on && !was) continue;
		const k = known(p), n = `mods/${plain(m.file)}`;
		k[n] = { ...k[n], title: k[n]?.title || m.name, waits: p.game };
		remember(p, k);
		waiting.push(m.name);
	}
	return { fresh: get.length, waiting };
}

/** The set of speed mods for a fresh profile. */
export async function boost(p, { tell = () => {} } = {}) {
	if (p.loader !== 'fabric') return { added: [], missing: [] };
	const marks = Object.fromEntries(BOOST.map(b => [b.slug, { boost: true, why: b.why, core: b.core }]));
	const r = await add(p, BOOST.map(b => ({ id: b.slug })), { tell, marks });
	state.change(p.id, { boosted: p.game });
	return r;
}

export function toggle(p, type, file, on) {
	const dir = path.join(profileDir(p.id), FOLDER[type]), from = inside(dir, file), name = plain(file), to = inside(dir, on ? name : name + OFF), k = known(p), e = k[`${FOLDER[type]}/${name}`];
	if (from !== to) fs.renameSync(from, to);
	if (e?.waits) { delete e.waits; remember(p, k); }
}

export function remove(p, type, file) {
	const k = known(p);
	fs.rmSync(inside(path.join(profileDir(p.id), FOLDER[type]), file), { recursive: true, force: true });
	delete k[`${FOLDER[type]}/${plain(file)}`];
	remember(p, k);
}

/** Copies files the player has dropped onto the window. */
export function bring(p, files) {
	const out = [];
	for (const f of files) {
		if (!/\.(jar|zip)$/i.test(f) || !fs.statSync(f).isFile()) continue;
		const type = /\.jar$/i.test(f) ? 'mod' : Zip.with(f, z => [...z.entries.keys()].some(n => n.startsWith('shaders/'))) ? 'shader' : 'resourcepack';
		fs.copyFileSync(f, path.join(ensure(path.join(profileDir(p.id), FOLDER[type])), path.basename(f)));
		out.push({ name: path.basename(f), type });
	}
	return out;
}

const hashes = new Map();
async function sha1(file) {
	const s = fs.statSync(file), key = `${file}:${s.size}:${s.mtimeMs}`;
	if (!hashes.has(key)) hashes.set(key, await hashFile(file));
	return hashes.get(key);
}

/** Newer versions of what is installed: [{ file, type, name, from, to, versionId }]. */
export async function updates(p) {
	const out = [];
	for (const [type, loader] of [['mod', ['fabric']], ['resourcepack', ['minecraft']], ['shader', ['iris', 'optifine']]]) {
		if (type === 'mod' && p.loader !== 'fabric') continue;
		// packs that are shared with the normal Minecraft stay as they are
		if (type !== 'mod' && (p.share ?? state.load().settings.share)) continue;
		const mine = list(p, type).filter(m => !m.own && m.size), byHash = new Map();
		for (const m of mine) byHash.set(await sha1(path.join(profileDir(p.id), FOLDER[type], m.file)), m);
		const newer = await modrinth.updates([...byHash.keys()], { game: p.game, loader });
		for (const [h, v] of Object.entries(newer)) {
			const m = byHash.get(h);
			if (m && modrinth.file(v).hashes.sha1 !== h) out.push({ file: m.file, on: m.on, type, name: m.name, icon: m.icon, from: m.version, to: v.version_number, project: v.project_id, versionId: v.id });
		}
	}
	return out;
}

export async function update(p, items, { tell = () => {} } = {}) {
	for (const type of ['mod', 'resourcepack', 'shader']) {
		const part = items.filter(i => i.type === type);
		if (!part.length) continue;
		const k = known(p);
		// files that were copied in by hand get to know where they come from
		const waited = new Set();
		for (const i of part) { const n = `${FOLDER[type]}/${plain(i.file)}`; if (k[n]?.waits) waited.add(i.project); k[n] = { ...k[n], project: i.project, title: k[n]?.title || i.name }; }
		remember(p, k);
		await add(p, part.map(i => ({ id: i.project, version: i.versionId })), { type, tell });
		const now = list(p, type);
		for (const i of part) if (!i.on && !waited.has(i.project)) { const m = now.find(x => x.project === i.project); if (m?.on) toggle(p, type, m.file, false); }
	}
}

/**
 * Looks at the mods of another folder and says what becomes of each one in a Hollow profile:
 * inside (Hollow does it), get (Modrinth has it for this version), copy (fits as it is), none.
 */
export async function survey(p, dir = path.join(minecraft, 'mods'), { tell = () => {} } = {}) {
	let names = [];
	try { names = fs.readdirSync(dir).filter(f => /\.jar$/i.test(f)); } catch { return []; }
	const mods = [];
	for (const f of names) {
		tell({ text: 'Reading your mods', done: mods.length, total: names.length });
		const file = path.join(dir, f), info = peek(file);
		if (info?.id === 'hollowclient') continue;
		mods.push({ file, hash: await sha1(file), id: info?.id, name: info?.name || f, version: info?.version || '', icon: info?.icon || null, other: info?.other, needs: info?.needs });
	}
	const found = await modrinth.recognise(mods.map(m => m.hash)), infos = new Map((await modrinth.projects(Object.values(found).map(v => v.project_id))).map(i => [i.id, i]));
	const have = new Set(list(p).map(m => m.id)), haveProject = new Set(Object.values(known(p)).map(k => k.project));
	let n = 0;
	await Promise.all(Array.from({ length: 8 }, async (_, lane) => {
		for (let i = lane; i < mods.length; i += 8) {
			const m = mods[i], v = found[m.hash], info = v && infos.get(v.project_id);
			if (info) Object.assign(m, { name: info.title, icon: info.icon_url || m.icon, about: info.description, project: info.id, slug: info.slug });
			m.inside = p.hollow && own(p.game) ? INSIDE[m.id] || INSIDE[m.slug] || null : null;
			if (m.other) m.fate = 'none';
			else if (m.inside) m.fate = 'inside';
			else if (have.has(m.id) || haveProject.has(m.project)) m.fate = 'have';
			else if (m.project && (v.game_versions.includes(p.game) || (await modrinth.versions(m.project, { game: p.game }).catch(() => [])).length)) m.fate = 'get';
			else m.fate = !m.project && fits(m.needs?.minecraft, p.game) !== false ? 'copy' : 'none';
			tell({ text: 'Asking Modrinth', done: ++n, total: mods.length });
		}
	}));
	return mods.map(({ needs, hash, ...m }) => m);
}

/** Does a version rule like ">=1.21.9 <26" allow this version? Null when that cannot be said, for example for snapshots. */
export function fits(rule, game) {
	if (!rule || rule === '*' || !/^\d+\.\d+/.test(game)) return null;
	const num = v => v.replace(/-.*$/, '').split('.').map(x => parseInt(x, 10) || 0);
	const cmp = (a, b) => { const x = num(a), y = num(b); for (let i = 0; i < 3; i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) - (y[i] || 0); return 0; };
	return [rule].flat().some(r => r.trim().split(/\s+/).every(part => {
		const m = /^(>=|<=|>|<|=|~|\^)?(\d[\w.+-]*?)(\.x)?$/.exec(part);
		if (!m) return true;
		const c = cmp(game, m[2]), n = num(m[2]), g = num(game);
		switch (m[1]) {
			case '>=': return c >= 0;
			case '<=': return c <= 0;
			case '>': return c > 0;
			case '<': return c < 0;
			case '~': return c >= 0 && g[0] === n[0] && (g[1] || 0) === (n[1] || 0);
			case '^': return c >= 0 && g[0] === n[0];
			default: return m[3] ? g[0] === n[0] && (g[1] || 0) === (n[1] || 0) : c === 0;
		}
	}));
}

/** Takes over what the survey has found. */
export async function take(p, mods, { tell = () => {} } = {}) {
	const get = mods.filter(m => m.fate === 'get'), copy = mods.filter(m => m.fate === 'copy');
	const r = get.length ? await add(p, get.map(m => ({ id: m.project })), { tell }) : { added: [], missing: [] };
	for (const m of copy) fs.copyFileSync(m.file, path.join(ensure(path.join(profileDir(p.id), 'mods')), path.basename(m.file)));
	return { added: r.added.length + copy.length, missing: r.missing };
}

/** Installs a mod pack from Modrinth as a new profile. */
export async function pack(projectId, { tell = () => {}, version } = {}) {
	tell({ text: 'Fetching the pack' });
	const info = await modrinth.project(projectId), all = await modrinth.versions(projectId, { type: 'modpack' });
	const v = version ? all.find(x => x.id === version) : modrinth.best(all), file = v && modrinth.file(v);
	if (!v) throw new Error('This pack has no version for Fabric');
	const tmp = path.join(fs.mkdtempSync(path.join(os.tmpdir(), 'hollow-')), 'pack.mrpack');
	try {
		await download([{ url: file.url, path: tmp, sha512: file.hashes.sha512, size: file.size }], { onProgress: q => tell({ text: 'Fetching the pack', ...q }) });
		const z = new Zip(tmp);
		try {
			const idx = z.json('modrinth.index.json');
			if (!idx || idx.game !== 'minecraft') throw new Error('This is not a Minecraft pack');
			const game = idx.dependencies.minecraft, loader = idx.dependencies['fabric-loader'];
			if (!loader && Object.keys(idx.dependencies).length > 1) throw new Error('This pack is made for another mod loader than Fabric');
			if (loader && !(await fabric.games()).has(game)) throw new Error(`Fabric does not know Minecraft ${game}`);
			const p = state.create({ name: info.title, game, loader: loader ? 'fabric' : 'none', hollow: Boolean(own(game)), icon: 'sparkles' });
			const dir = ensure(profileDir(p.id));
			state.change(p.id, { boosted: game, share: false });
			const files = idx.files.filter(f => f.env?.client !== 'unsupported').map(f => {
				const url = f.downloads.find(modrinth.trusted);
				if (!url) throw new Error('The pack points to a place Modrinth does not allow');
				return { url, path: inside(dir, f.path), sha512: f.hashes.sha512, sha1: f.hashes.sha1, size: f.fileSize };
			});
			await download(files, { onProgress: q => tell({ text: 'Downloading the pack', ...q }) });
			for (const from of ['overrides/', 'client-overrides/']) z.unpack(dir, n => n.startsWith(from) ? n.slice(from.length) : null);
			await label(p);
			return p;
		} finally {
			z.close();
		}
	} finally {
		fs.rmSync(path.dirname(tmp), { recursive: true, force: true });
	}
}

/** Asks Modrinth where unknown files come from, for their names and pictures. */
export async function label(p) {
	const k = known(p), unknown = new Map();
	for (const m of list(p)) if (!m.own && !m.project) unknown.set(await sha1(path.join(profileDir(p.id), 'mods', m.file)), m);
	if (!unknown.size) return;
	const found = await modrinth.recognise([...unknown.keys()]), infos = new Map((await modrinth.projects(Object.values(found).map(v => v.project_id))).map(i => [i.id, i]));
	for (const [h, v] of Object.entries(found)) {
		const i = infos.get(v.project_id), n = `mods/${plain(unknown.get(h).file)}`;
		k[n] = { project: v.project_id, slug: i?.slug, title: i?.title, about: i?.description, icon: i?.icon_url || null, version: v.version_number, versionId: v.id, sha1: h, at: Date.now() };
	}
	remember(p, k);
}

export const folder = (p, type) => ensure(type ? path.join(profileDir(p.id), FOLDER[type]) : profileDir(p.id));
export const temp = () => at('cache');
