import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import https from 'node:https';
import path from 'node:path';
import zlib from 'node:zlib';
import { at, ensure, readJson, write } from './paths.js';

export const VERSION = '1.0.2', AGENT = `HollowClient/${VERSION} (Minecraft launcher)`;

const proxyEnv = process.env;
const agents = {
	'https:': new https.Agent({ keepAlive: true, maxSockets: 40, maxFreeSockets: 40, scheduling: 'lifo', proxyEnv }),
	'http:': new http.Agent({ keepAlive: true, maxSockets: 16, proxyEnv }),
};

export class HttpError extends Error {
	constructor(status, url, body = '') {
		super(`${new URL(url).host} answered with ${status}`);
		this.status = status;
		this.body = body;
	}
}

/** Mojang has moved these; old version files still name the former address. Everything from them is checked by hash. */
const MOVED = { 'launchermeta.mojang.com': 'piston-meta.mojang.com', 'launcher.mojang.com': 'piston-data.mojang.com' };

/** One request that follows redirects. Resolves with the response stream. */
export function open(url, { method = 'GET', headers = {}, body, signal, hops = 6, timeout = 25_000 } = {}) {
	return new Promise((resolve, reject) => {
		const u = new URL(url);
		u.hostname = MOVED[u.hostname] || u.hostname;
		if (!agents[u.protocol]) return reject(new Error(`Refused address ${url}`));
		const req = (u.protocol === 'https:' ? https : http).request(u, { method, agent: agents[u.protocol], signal, headers: { 'user-agent': AGENT, ...headers } }, res => {
			if (res.statusCode >= 300 && res.statusCode < 400 && res.headers.location) {
				res.resume();
				if (!hops) return reject(new Error(`Too many redirects at ${u.host}`));
				const next = new URL(res.headers.location, u);
				// never step down from https, never carry a key to another host
				if (u.protocol === 'https:' && next.protocol !== 'https:') return reject(new Error(`Refused an unsafe redirect at ${u.host}`));
				const h = { ...headers };
				if (next.host !== u.host) delete h.authorization;
				return resolve(open(next.href, { method, headers: h, body, signal, hops: hops - 1, timeout }));
			}
			resolve(res);
		});
		req.setTimeout(timeout, () => req.destroy(new Error(`${u.host} did not answer in time`)));
		req.on('error', reject);
		if (body) req.write(body);
		req.end();
	});
}

async function read(res) {
	const enc = res.headers['content-encoding'];
	const s = enc === 'gzip' ? res.pipe(zlib.createGunzip()) : enc === 'br' ? res.pipe(zlib.createBrotliDecompress()) : res;
	if (s !== res) res.on('error', e => s.destroy(e));
	const parts = [];
	for await (const c of s) parts.push(c);
	return Buffer.concat(parts);
}

const pause = ms => new Promise(r => setTimeout(r, ms));

/** Small requests: text, JSON and icons. Tries again when the network hiccups. */
export async function get(url, { tries = 3, json, form, headers = {}, method, signal, as = 'json' } = {}) {
	const h = { accept: as === 'json' ? 'application/json' : '*/*', 'accept-encoding': 'gzip, br', ...headers };
	let body;
	if (json !== undefined) { body = JSON.stringify(json); h['content-type'] = 'application/json'; }
	if (form) { body = new URLSearchParams(form).toString(); h['content-type'] = 'application/x-www-form-urlencoded'; }
	if (body) h['content-length'] = Buffer.byteLength(body);
	for (let i = 1; ; i++) {
		try {
			const res = await open(url, { method: method || (body ? 'POST' : 'GET'), headers: h, body, signal });
			const buf = await read(res);
			if (res.statusCode >= 400) throw new HttpError(res.statusCode, url, buf.toString('utf8').slice(0, 4000));
			return as === 'json' ? (buf.length ? JSON.parse(buf.toString('utf8')) : null) : as === 'text' ? buf.toString('utf8') : buf;
		} catch (e) {
			const again = !(e instanceof HttpError) || e.status === 429 || e.status >= 500;
			if (signal?.aborted || i >= tries || !again) throw e;
			await pause(e.status === 429 ? 2500 * i : 350 * i * i);
		}
	}
}

const memory = new Map(), pending = new Map();

/**
 * JSON that is kept on disk. A young copy is used as it is; an older one is given straight away while a fresh
 * one is fetched for next time, so the launcher never waits for the internet when it already knows an answer.
 */
export async function cached(url, { fresh = 600, stale = 30 * 86400, key = url, force = false, load = () => get(url) } = {}) {
	const file = at('cache', crypto.createHash('sha1').update(key).digest('hex') + '.json');
	const hit = memory.get(key) || readJson(file);
	const age = hit ? (Date.now() - hit.at) / 1000 : Infinity;
	if (hit) memory.set(key, hit);
	if (hit && age < fresh && !force) return hit.data;
	if (!pending.has(key)) {
		pending.set(key, load().then(data => {
			const entry = { at: Date.now(), data };
			memory.set(key, entry);
			try { write(file, JSON.stringify(entry)); } catch { /* a full disk only costs the cache */ }
			return data;
		}).finally(() => pending.delete(key)));
	}
	const job = pending.get(key);
	if (hit && age < stale && !force) { job.catch(() => {}); return hit.data; }
	return job.catch(e => { if (hit) return hit.data; throw e; });
}

export function hashFile(file, algo = 'sha1') {
	return new Promise((resolve, reject) => {
		const h = crypto.createHash(algo);
		fs.createReadStream(file, { highWaterMark: 1 << 18 }).on('error', reject).on('data', c => h.update(c)).on('end', () => resolve(h.digest('hex')));
	});
}

const sizeOf = async f => { try { const s = await fs.promises.stat(f); return s.isFile() ? s.size : -1; } catch { return -1; } };

/** Is the file there and right? Size alone is enough for files this launcher has written itself. */
export async function good(f, deep = false) {
	const n = await sizeOf(f.path);
	if (n < 0 || (f.size != null && n !== f.size) || (f.size == null && n === 0)) return false;
	if (!deep || !(f.sha1 || f.sha512)) return true;
	return (await hashFile(f.path, f.sha512 ? 'sha512' : 'sha1')) === (f.sha512 || f.sha1);
}

async function fetchTo(f, report, signal) {
	const tmp = `${f.path}.${crypto.randomBytes(4).toString('hex')}.part`;
	const algo = f.sha512 ? 'sha512' : f.sha1 ? 'sha1' : null;
	await fs.promises.mkdir(path.dirname(f.path), { recursive: true });
	const res = await open(f.url, { signal, headers: { accept: '*/*' } });
	if (res.statusCode !== 200) { res.resume(); throw new HttpError(res.statusCode, f.url); }
	const h = algo && crypto.createHash(algo), out = fs.createWriteStream(tmp, { mode: f.exec ? 0o755 : 0o644 });
	let n = 0;
	try {
		await new Promise((resolve, reject) => {
			res.on('data', c => { n += c.length; h?.update(c); report(c.length); });
			res.on('error', reject).on('aborted', () => reject(new Error('The connection was cut'))).pipe(out).on('error', reject).on('finish', resolve);
		});
		if (f.size != null && n !== f.size) throw new Error(`${path.basename(f.path)} arrived with ${n} instead of ${f.size} bytes`);
		if (h && h.digest('hex') !== (f.sha512 || f.sha1).toLowerCase()) throw new Error(`${path.basename(f.path)} arrived damaged`);
		await fs.promises.rename(tmp, f.path);
	} catch (e) {
		report(-n);
		out.destroy();
		await fs.promises.rm(tmp, { force: true });
		throw e;
	}
}

/** Uses a copy that is already on this computer. */
async function reuse(f) {
	for (const from of f.from || []) {
		if (path.resolve(from) === path.resolve(f.path) || !(await good({ ...f, path: from }, true))) continue;
		await fs.promises.mkdir(path.dirname(f.path), { recursive: true });
		await fs.promises.rm(f.path, { force: true });
		await fs.promises.link(from, f.path).catch(() => fs.promises.copyFile(from, f.path, fs.constants.COPYFILE_FICLONE));
		return true;
	}
	return false;
}

/**
 * Brings a list of files to this computer: { url, path, size?, sha1?, sha512?, exec?, from?: [other places to look] }.
 * Many at once, every one checked, broken ones tried again.
 */
export async function download(files, { onProgress, signal, deep = false, lanes = 32 } = {}) {
	const todo = [], seen = new Set();
	const list = files.filter(f => !seen.has(f.path) && seen.add(f.path));
	let i = 0;
	await Promise.all(Array.from({ length: 24 }, async () => {
		while (i < list.length) {
			const f = list[i++];
			if (!(await good(f, deep))) todo.push(f);
		}
	}));
	if (!todo.length) return 0;
	// the large ones first: they take longest, the small ones fill the gaps
	todo.sort((a, b) => (b.size || 1e6) - (a.size || 1e6));
	const total = todo.reduce((n, f) => n + (f.size || 0), 0);
	let done = 0, count = 0, last = 0;
	const tell = force => {
		const now = Date.now();
		if (onProgress && (force || now - last > 60)) { last = now; onProgress({ done, total, count, files: todo.length }); }
	};
	const report = n => { done += n; tell(false); };
	tell(true);
	let next = 0, failed = null;
	await Promise.all(Array.from({ length: Math.min(lanes, todo.length) }, async () => {
		while (next < todo.length && !failed) {
			const f = todo[next++];
			try {
				if (await reuse(f)) { report(f.size || 0); count++; continue; }
				for (let t = 1; ; t++) {
					try {
						await fetchTo(f, report, signal);
						break;
					} catch (e) {
						if (signal?.aborted || t >= 5 || (e instanceof HttpError && e.status < 500 && e.status !== 429)) throw e;
						await pause(300 * t * t);
					}
				}
				count++;
			} catch (e) {
				failed ||= e;
			}
		}
	}));
	if (failed) throw failed;
	tell(true);
	return todo.length;
}
