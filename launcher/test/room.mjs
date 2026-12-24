// What all tests share: a temporary folder instead of the player's own, a small web server, and a way to write zip files.
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { after } from 'node:test';
import zlib from 'node:zlib';

export const home = fs.mkdtempSync(path.join(os.tmpdir(), 'hollow-test-'));
process.env.HOLLOW_HOME = path.join(home, 'hollow');
process.env.HOLLOW_MINECRAFT = path.join(home, 'minecraft');
fs.mkdirSync(process.env.HOLLOW_MINECRAFT);
after(() => fs.rmSync(home, { recursive: true, force: true }));

/** A small web server for one test. */
export async function serve(t, answer) {
	const s = http.createServer(async (q, r) => { let b = ''; for await (const c of q) b += c; answer(q, r, b); });
	await new Promise(ok => s.listen(0, '127.0.0.1', ok));
	t.after(() => { s.closeAllConnections(); s.close(); });
	return `http://127.0.0.1:${s.address().port}`;
}

/** Writes a zip file: { name: text }. */
export function zip(file, entries) {
	const parts = [], dir = [];
	let at = 0;
	for (const [name, text] of Object.entries(entries)) {
		const n = Buffer.from(name), raw = Buffer.from(text), data = zlib.deflateRawSync(raw), head = Buffer.alloc(30), c = Buffer.alloc(46);
		head.writeUInt32LE(0x04034b50, 0); head.writeUInt16LE(20, 4); head.writeUInt16LE(8, 8); head.writeUInt32LE(zlib.crc32(raw), 14); head.writeUInt32LE(data.length, 18); head.writeUInt32LE(raw.length, 22); head.writeUInt16LE(n.length, 26);
		c.writeUInt32LE(0x02014b50, 0); c.writeUInt16LE(20, 4); c.writeUInt16LE(20, 6); c.writeUInt16LE(8, 10); c.writeUInt32LE(zlib.crc32(raw), 16); c.writeUInt32LE(data.length, 20); c.writeUInt32LE(raw.length, 24); c.writeUInt16LE(n.length, 28); c.writeUInt32LE(at, 42);
		parts.push(head, n, data); dir.push(c, n); at += 30 + n.length + data.length;
	}
	const d = Buffer.concat(dir), end = Buffer.alloc(22), count = Object.keys(entries).length;
	end.writeUInt32LE(0x06054b50, 0); end.writeUInt16LE(count, 8); end.writeUInt16LE(count, 10); end.writeUInt32LE(d.length, 12); end.writeUInt32LE(at, 16);
	fs.mkdirSync(path.dirname(file), { recursive: true });
	fs.writeFileSync(file, Buffer.concat([...parts, d, end]));
	return file;
}
