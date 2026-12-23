import fs from 'node:fs';
import path from 'node:path';
import { parse } from './nbt.js';
import { profileDir, readJson } from './paths.js';

const memo = new Map();

/** The worlds of a profile, the last one played first. */
export function worlds(p) {
	const dir = path.join(profileDir(p.id), 'saves'), out = [];
	let names = [];
	try { names = fs.readdirSync(dir); } catch { return out; }
	for (const id of names) {
		const file = path.join(dir, id, 'level.dat');
		try {
			const s = fs.statSync(file), key = `${file}:${s.mtimeMs}`;
			if (!memo.has(key)) {
				const d = parse(fs.readFileSync(file)).Data.v, icon = path.join(dir, id, 'icon.png');
				memo.set(key, { id, name: d.LevelName?.v || id, played: Number(d.LastPlayed?.v || s.mtimeMs), mode: d.hardcore?.v ? 'Hardcore' : ['Survival', 'Creative', 'Adventure', 'Spectator'][d.GameType?.v] || 'Survival', version: d.Version?.v.Name?.v || '', icon: fs.existsSync(icon) ? `data:image/png;base64,${fs.readFileSync(icon).toString('base64')}` : null });
			}
			out.push(memo.get(key));
		} catch { /* not a world, or one that is being written */ }
	}
	return out.sort((a, b) => b.played - a.played);
}

/** What was played last: the game leaves a note about it. { type: world|server|realm, id, name, at } */
export function last(p) {
	const dir = path.join(profileDir(p.id), 'quickPlay', 'java');
	try {
		const f = fs.readdirSync(dir).filter(n => n.endsWith('.json')).sort((a, b) => parseInt(b, 10) - parseInt(a, 10));
		for (const old of f.slice(12)) fs.rmSync(path.join(dir, old), { force: true });
		for (const n of f) {
			const j = readJson(path.join(dir, n)), e = Array.isArray(j) ? j[0] : j;
			if (e?.id) return { type: { singleplayer: 'world', multiplayer: 'server', realms: 'realm' }[e.type] || e.type, id: e.id, name: e.name || e.id, at: Date.parse(e.lastPlayedTime) || parseInt(n, 10) };
		}
	} catch { /* never played */ }
	return null;
}

/** Screenshots, newest first. */
export function shots(p, limit = 60) {
	const dir = path.join(profileDir(p.id), 'screenshots');
	try {
		return fs.readdirSync(dir).filter(f => /\.png$/i.test(f)).map(f => ({ file: path.join(dir, f), name: f, at: fs.statSync(path.join(dir, f)).mtimeMs })).sort((a, b) => b.at - a.at).slice(0, limit);
	} catch {
		return [];
	}
}
