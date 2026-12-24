import fs from 'node:fs';
import zlib from 'node:zlib';
import { write } from './paths.js';

/** Minecraft's own data format, as far as the server list and world files need it. Every value keeps its type. */
export function parse(buf) {
	if (buf[0] === 0x1f && buf[1] === 0x8b) buf = zlib.gunzipSync(buf);
	let p = 0;
	const str = () => { const n = buf.readUInt16BE(p); p += 2 + n; return buf.toString('utf8', p - n, p); };
	const val = t => {
		switch (t) {
			case 1: return buf.readInt8(p++);
			case 2: p += 2; return buf.readInt16BE(p - 2);
			case 3: p += 4; return buf.readInt32BE(p - 4);
			case 4: p += 8; return buf.readBigInt64BE(p - 8);
			case 5: p += 4; return buf.readFloatBE(p - 4);
			case 6: p += 8; return buf.readDoubleBE(p - 8);
			case 7: { const n = buf.readInt32BE(p); p += 4 + n; return Buffer.from(buf.subarray(p - n, p)); }
			case 8: return str();
			case 9: { const of = buf[p++], n = buf.readInt32BE(p); p += 4; const v = []; for (let i = 0; i < n; i++) v.push(val(of)); return { of, v }; }
			case 10: { const o = {}; for (let k; (k = buf[p++]) !== 0;) { const name = str(); o[name] = { t: k, v: val(k) }; } return o; }
			case 11: { const n = buf.readInt32BE(p); p += 4; const v = []; for (let i = 0; i < n; i++, p += 4) v.push(buf.readInt32BE(p)); return v; }
			case 12: { const n = buf.readInt32BE(p); p += 4; const v = []; for (let i = 0; i < n; i++, p += 8) v.push(buf.readBigInt64BE(p)); return v; }
			default: throw new Error(`Unknown NBT type ${t}`);
		}
	};
	const t = buf[p++];
	str();
	return val(t);
}

export function build(root) {
	const out = [];
	const num = (n, f, v) => { const b = Buffer.alloc(n); b[f](v); out.push(b); };
	const str = s => { const b = Buffer.from(s, 'utf8'); num(2, 'writeUInt16BE', b.length); out.push(b); };
	const val = (t, v) => {
		switch (t) {
			case 1: num(1, 'writeInt8', v); break;
			case 2: num(2, 'writeInt16BE', v); break;
			case 3: num(4, 'writeInt32BE', v); break;
			case 4: num(8, 'writeBigInt64BE', v); break;
			case 5: num(4, 'writeFloatBE', v); break;
			case 6: num(8, 'writeDoubleBE', v); break;
			case 7: num(4, 'writeInt32BE', v.length); out.push(v); break;
			case 8: str(v); break;
			case 9: out.push(Buffer.from([v.of])); num(4, 'writeInt32BE', v.v.length); for (const x of v.v) val(v.of, x); break;
			case 10: for (const [k, x] of Object.entries(v)) { out.push(Buffer.from([x.t])); str(k); val(x.t, x.v); } out.push(Buffer.from([0])); break;
			case 11: num(4, 'writeInt32BE', v.length); for (const x of v) num(4, 'writeInt32BE', x); break;
			case 12: num(4, 'writeInt32BE', v.length); for (const x of v) num(8, 'writeBigInt64BE', x); break;
			default: throw new Error(`Unknown NBT type ${t}`);
		}
	};
	out.push(Buffer.from([10]));
	str('');
	val(10, root);
	return Buffer.concat(out);
}

/** The multiplayer list of a game folder: [{ name, ip }]. */
export function servers(file) {
	try {
		const list = parse(fs.readFileSync(file)).servers?.v.v || [];
		return list.filter(s => s.ip && !s.hidden?.v).map(s => ({ name: s.name?.v || '', ip: s.ip.v }));
	} catch {
		return [];
	}
}

/**
 * Puts a server at the top of the list, unless it is already in it. was: addresses it had before; an entry with its name and one
 * of those changes. add: without it, only such entries are put right.
 */
export function addServer(file, name, ip, was = [], add = true) {
	let root = { servers: { t: 9, v: { of: 10, v: [] } } };
	if (fs.existsSync(file)) root = parse(fs.readFileSync(file));
	root.servers ||= { t: 9, v: { of: 10, v: [] } };
	const list = root.servers.v, same = a => a.trim().toLowerCase().replace(/:25565$/, '');
	const is = (s, a) => Boolean(a) && same(s.ip?.v || '') === same(a), here = list.v.find(s => is(s, ip));
	const old = list.v.filter(s => s !== here && s.name?.v === name && [was].flat().some(a => is(s, a)));
	if (!old.length && (here || !add)) return false;
	list.of = 10;
	if (!here && old.length) old.shift().ip.v = ip;
	else if (!here) list.v.unshift({ name: { t: 8, v: name }, ip: { t: 8, v: ip } });
	list.v = list.v.filter(s => !old.includes(s));
	write(file, build(root));
	return true;
}
