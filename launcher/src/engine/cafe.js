import dns from 'node:dns/promises';
import net from 'node:net';
import path from 'node:path';
import { addServer } from './nbt.js';
import { profileDir } from './paths.js';
import * as state from './state.js';

/** host:port of an address the player has typed. */
export function address(text) {
	const t = String(text || '').trim().replace(/^\w+:\/\//, '').replace(/\/.*$/, '');
	const m = /^(\[[0-9a-f:]+\]|[a-z0-9_.-]+)(?::(\d{1,5}))?$/i.exec(t);
	if (!m || Number(m[2]) > 65535) return null;
	return { host: m[1].replace(/^\[|\]$/g, ''), port: m[2] ? Number(m[2]) : null, text: t };
}

const varint = n => { const b = []; do { let x = n & 127; n >>>= 7; if (n) x |= 128; b.push(x); } while (n); return Buffer.from(b); };
const packet = (...parts) => { const b = Buffer.concat(parts); return Buffer.concat([varint(b.length), b]); };
const string = s => { const b = Buffer.from(s, 'utf8'); return Buffer.concat([varint(b.length), b]); };

/** Asks a server who is on it, the way the game's own list does. */
export async function ping(text, timeout = 4000) {
	const a = address(text);
	if (!a) throw new Error('This is not a server address');
	let { host, port } = a;
	if (!port && !net.isIP(host)) {
		const srv = await Promise.race([dns.resolveSrv(`_minecraft._tcp.${host}`).catch(() => []), new Promise(r => setTimeout(r, 1500, []))]);
		if (srv.length) ({ name: host, port } = srv.sort((x, y) => x.priority - y.priority)[0]);
	}
	port ||= 25565;
	return new Promise((resolve, reject) => {
		const s = net.connect({ host, port }), begun = performance.now();
		let buf = Buffer.alloc(0), info = null, sent = 0, opened = 0;
		const end = (e, v) => { clearTimeout(timer); s.destroy(); e ? reject(e) : resolve(v); };
		const timer = setTimeout(() => end(info ? null : new Error('No answer'), info), timeout);
		const read = () => {
			while (true) {
				let len = 0, n = 0, p = 0;
				do { if (p >= buf.length || p > 4) return; const x = buf[p++]; len |= (x & 127) << (7 * n++); if (!(x & 128)) break; } while (true);
				if (len > 4 << 20) return end(new Error('Strange answer'));
				if (buf.length < p + len) return;
				const body = buf.subarray(p, p + len);
				buf = buf.subarray(p + len);
				if (body[0] === 0) {
					let q = 1, l = 0, k = 0;
					do { const x = body[q++]; l |= (x & 127) << (7 * k++); if (!(x & 128)) break; } while (k < 5);
					const j = JSON.parse(body.toString('utf8', q, q + l));
					info = { online: j.players?.online ?? 0, max: j.players?.max ?? 0, names: (j.players?.sample || []).filter(x => x.name && !/^0{8}-0{4}-/.test(x.id)).map(x => ({ name: x.name.replace(/§./g, ''), id: x.id })), motd: motd(j.description), icon: /^data:image\/png;base64,[A-Za-z0-9+/=\s]+$/.test(j.favicon || '') ? j.favicon : null, version: j.version?.name || '', ms: Math.round(performance.now() - opened) };
					sent = performance.now();
					s.write(packet(varint(1), Buffer.from('0000000000c0ffee', 'hex')));
				} else if (body[0] === 1 && info) end(null, { ...info, ms: Math.round(performance.now() - sent) });
			}
		};
		s.setNoDelay(true);
		s.on('connect', () => {
			opened = performance.now();
			const p = Buffer.alloc(2);
			p.writeUInt16BE(port);
			s.write(Buffer.concat([packet(varint(0), varint(767), string(a.host), p, varint(1)), packet(varint(0))]));
		});
		s.on('data', c => { buf = Buffer.concat([buf, c]); try { read(); } catch (e) { end(e); } });
		s.on('error', e => end(new Error(e.code === 'ENOTFOUND' ? 'This address does not exist' : e.code === 'ECONNREFUSED' ? 'The server is offline' : 'No answer')));
		s.on('close', () => end(info ? null : new Error('No answer'), info));
		void begun;
	});
}

const HEX = { black: '#5a4a86', dark_blue: '#5555ff', dark_green: '#3fbf6a', dark_aqua: '#2fb5b5', dark_red: '#e05555', dark_purple: '#b06bff', gold: '#ffb347', gray: '#b9acd9', dark_gray: '#7c6ba6', blue: '#7d8bff', green: '#7dff9b', aqua: '#7df3ff', red: '#ff7d7d', light_purple: '#e79bff', yellow: '#ffe37d', white: '#ffffff' };
const CODE = { 0: 'black', 1: 'dark_blue', 2: 'dark_green', 3: 'dark_aqua', 4: 'dark_red', 5: 'dark_purple', 6: 'gold', 7: 'gray', 8: 'dark_gray', 9: 'blue', a: 'green', b: 'aqua', c: 'red', d: 'light_purple', e: 'yellow', f: 'white' };

/** The server's greeting as pieces of { text, color, bold }. */
export function motd(d) {
	const out = [];
	const add = (text, color, bold) => {
		let c = color, b = bold, rest = text;
		for (let m; (m = /§x((?:§[0-9a-f]){6})|§([0-9a-fk-or])/i.exec(rest));) {
			if (m.index) out.push({ text: rest.slice(0, m.index), color: c, bold: b });
			if (m[1]) c = `#${m[1].replaceAll('§', '')}`;
			else if (CODE[m[2].toLowerCase()]) { c = HEX[CODE[m[2].toLowerCase()]]; b = false; } else if (/l/i.test(m[2])) b = true; else if (/r/i.test(m[2])) { c = color; b = bold; }
			rest = rest.slice(m.index + m[0].length);
		}
		if (rest) out.push({ text: rest, color: c, bold: b });
	};
	const walk = (x, color, bold) => {
		if (x == null) return;
		if (typeof x === 'string') return add(x, color, bold);
		if (Array.isArray(x)) return x.forEach(y => walk(y, color, bold));
		const c = /^#[0-9a-f]{6}$/i.test(x.color || '') ? x.color : HEX[x.color] || color, b = x.bold ?? bold;
		if (x.text || x.translate) add(String(x.text ?? x.translate), c, b);
		(x.extra || []).forEach(y => walk(y, c, b));
	};
	walk(d, null, false);
	return out.slice(0, 60);
}

/** The one Minecraft version a server names, as in "Paper 26.3". Null for a range or for words. */
export function game(version) {
	const all = String(version || '').match(/\d+(?:\.\d+)+/g) || [];
	return all.length === 1 && !/\d\.x|[-+]\s*\d/i.test(version) ? all[0] : null;
}

/** Puts the cafe into the server list of a profile. Only once: whoever takes it out again has decided so. If it moves, its entry does, too. */
export function list(p) {
	const { name, address: ip } = state.cafe(), fresh = p.listed !== ip;
	try { addServer(path.join(profileDir(p.id), 'servers.dat'), name, ip, [p.listed, ...state.WRONG], fresh); } catch { return; /* a broken list stays as it is */ }
	if (fresh) state.change(p.id, { listed: ip });
}
