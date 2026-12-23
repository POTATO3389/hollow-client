import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import crypto from 'node:crypto';
import { cached, get } from './net.js';
import { inside, readJson, store, write } from './paths.js';

const MANIFEST = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';
const LIBRARIES = 'https://libraries.minecraft.net/';

/** The computer a launch is prepared for. Tests pass others. */
export const here = () => ({
	os: process.platform === 'win32' ? 'windows' : process.platform === 'darwin' ? 'osx' : 'linux',
	arch: process.arch === 'arm64' ? 'arm64' : process.arch === 'ia32' ? 'x86' : 'x86_64',
	version: os.release(),
});

/** Every version Mojang has ever released: { latest: { release, snapshot }, versions: [...] }. */
export const manifest = force => cached(MANIFEST, { fresh: 900, stale: 365 * 86400, force });

export async function entry(id) {
	const find = m => m.versions.find(v => v.id === id);
	return find(await manifest()) || find(await manifest(true)) || null;
}

/** Mojang's description of one version. Checked against the hash in the manifest. */
export async function describe(id) {
	const file = store('versions', id, `${id}.json`);
	const e = await entry(id).catch(() => null);
	let raw = null;
	try { raw = fs.readFileSync(file); } catch { /* not there yet */ }
	if (raw && (!e || crypto.createHash('sha1').update(raw).digest('hex') === e.sha1)) return JSON.parse(raw);
	if (!e) throw new Error(raw ? `The files of ${id} are damaged and there is no internet to repair them` : `Minecraft ${id} was not found`);
	const text = await get(e.url, { as: 'buffer' });
	if (crypto.createHash('sha1').update(text).digest('hex') !== e.sha1) throw new Error(`The description of ${id} arrived damaged`);
	write(file, text);
	return JSON.parse(text);
}

const parts = v => String(v).split(/[.-]/).map(n => parseInt(n, 10) || 0);
function older(a, b) {
	const x = parts(a), y = parts(b);
	for (let i = 0; i < Math.max(x.length, y.length); i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) < (y[i] || 0);
	return false;
}

/** Mojang's rules: the last one that fits decides. */
export function allowed(rules, pc = here(), features = {}) {
	if (!rules?.length) return true;
	let ok = false;
	for (const r of rules) {
		const o = r.os;
		if (o) {
			if (o.name && o.name !== pc.os && o.name !== `${pc.os}-${pc.arch}`) continue;
			if (o.arch && o.arch !== pc.arch) continue;
			if (o.version && !new RegExp(o.version).test(pc.version)) continue;
			if (o.versionRange?.min && older(pc.version, o.versionRange.min)) continue;
			if (o.versionRange?.max && !older(pc.version, o.versionRange.max)) continue;
		}
		if (r.features && !Object.entries(r.features).every(([k, v]) => Boolean(features[k]) === v)) continue;
		ok = r.action === 'allow';
	}
	return ok;
}

/** group:artifact:version[:classifier][@ext] as a path inside of the libraries folder. */
export function maven(name) {
	const [coords, ext = 'jar'] = name.split('@');
	const [group, artifact, version, classifier] = coords.split(':');
	return `${group.replaceAll('.', '/')}/${artifact}/${version}/${artifact}-${version}${classifier ? `-${classifier}` : ''}.${ext}`;
}

/** A child description (a mod loader) laid over the version it builds on. */
export function merge(base, child) {
	if (!child) return base;
	const args = {};
	for (const k of new Set([...Object.keys(base.arguments || {}), ...Object.keys(child.arguments || {})])) args[k] = [...(base.arguments?.[k] || []), ...(child.arguments?.[k] || [])];
	return { ...base, ...child, id: base.id, type: base.type, releaseTime: base.releaseTime, arguments: base.arguments || child.arguments ? args : undefined, libraries: [...(child.libraries || []), ...(base.libraries || [])] };
}

const fits = (name, pc) => {
	const c = name.split('@')[0].split(':')[3];
	if (!c?.includes('natives') && !/(aarch_64|x86_64|arm64)$/.test(c || '')) return true;
	const arm = /(arm64|aarch_64)$/.test(c), x86 = /x86$/.test(c);
	return arm ? pc.arch === 'arm64' : x86 ? pc.arch === 'x86' : pc.arch !== 'arm64' || !/natives-(macos|windows)$|x86_64$/.test(c);
};

/** The libraries this computer needs: { classpath: [file], natives: [file], files: [download] }. */
export function libraries(v, pc = here()) {
	const classpath = [], natives = [], files = [], seen = new Set();
	const add = (rel, d, list, extra) => {
		const file = inside(store('libraries'), rel);
		files.push({ path: file, url: d.url, sha1: d.sha1, size: d.size });
		list.push(extra ? { file, ...extra } : file);
	};
	for (const l of v.libraries) {
		if (!allowed(l.rules, pc) || !fits(l.name, pc)) continue;
		const [g, a, , c] = l.name.split('@')[0].split(':'), key = `${g}:${a}:${c || ''}${l.natives ? ':natives' : ''}`;
		if (seen.has(key)) continue; // the mod loader's own copy comes first and wins
		seen.add(key);
		const art = l.downloads?.artifact;
		if (art?.url) add(art.path || maven(l.name), art, classpath);
		else if (!l.downloads && !l.natives) { const rel = maven(l.name); add(rel, { url: (l.url || LIBRARIES) + rel, sha1: l.sha1, size: l.size }, classpath); }
		const kind = l.natives?.[pc.os]?.replace('${arch}', pc.arch === 'x86' ? '32' : '64');
		if (kind) {
			const d = l.downloads?.classifiers?.[kind], rel = d?.path || maven(`${l.name}:${kind}`);
			if (d || !l.downloads) add(rel, d || { url: (l.url || LIBRARIES) + rel }, natives, { skip: l.extract?.exclude || [] });
		}
	}
	return { classpath, natives, files };
}

/** Macs with Apple chips run versions without native ARM files through the Intel Java. */
export function chip(v, pc = here()) {
	if (pc.os !== 'osx' || pc.arch !== 'arm64') return pc;
	return v.libraries.some(l => /natives-macos-arm64$/.test(l.name)) ? pc : { ...pc, arch: 'x86_64' };
}

export const jar = v => ({ path: store('versions', v.id, `${v.id}.jar`), url: v.downloads.client.url, sha1: v.downloads.client.sha1, size: v.downloads.client.size });

/** Flat list of launch arguments with the ${placeholders} still in it. */
export function list(args, pc = here(), features = {}) {
	const out = [];
	for (const a of args || []) {
		if (typeof a === 'string') out.push(a);
		else if (allowed(a.rules, pc, features)) out.push(...[a.value].flat());
	}
	return out;
}

/** The sounds, languages and icons of a version: { files, id, virtual, resources }. */
export async function assets(v) {
	const a = v.assetIndex, file = store('assets', 'indexes', `${a.id}.json`);
	let raw = null;
	try { raw = fs.readFileSync(file); } catch { /* not there yet */ }
	if (!raw || (a.sha1 && crypto.createHash('sha1').update(raw).digest('hex') !== a.sha1)) {
		raw = await get(a.url, { as: 'buffer' });
		write(file, raw);
	}
	const index = JSON.parse(raw), files = [], names = [];
	for (const [name, o] of Object.entries(index.objects)) {
		if (!/^[0-9a-f]{40}$/.test(o.hash)) throw new Error('The asset list is damaged');
		const rel = `${o.hash.slice(0, 2)}/${o.hash}`, p = store('assets', 'objects', rel);
		files.push({ path: p, url: `https://resources.download.minecraft.net/${rel}`, sha1: o.hash, size: o.size });
		names.push([name, p]);
	}
	return { id: a.id, files, names, virtual: Boolean(index.virtual), resources: Boolean(index.map_to_resources) };
}

/** Very old versions want their sounds under readable names. */
export async function layOut(a, gameDir) {
	if (!a.virtual && !a.resources) return null;
	const dir = a.resources ? path.join(gameDir, 'resources') : store('assets', 'virtual', a.id);
	for (const [name, from] of a.names) {
		const to = inside(dir, name);
		if (fs.existsSync(to)) continue;
		await fs.promises.mkdir(path.dirname(to), { recursive: true });
		await fs.promises.copyFile(from, to, fs.constants.COPYFILE_FICLONE);
	}
	return dir;
}

export const installed = id => fs.existsSync(store('versions', id, `${id}.jar`)) && Boolean(readJson(store('versions', id, `${id}.json`)));
