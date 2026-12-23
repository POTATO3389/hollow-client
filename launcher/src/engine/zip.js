import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { inside } from './paths.js';

/** Reads zip and jar files. Only what a launcher needs: list the entries, read one, unpack. */
export class Zip {
	constructor(file) {
		this.fd = fs.openSync(file, 'r');
		try {
			const size = fs.fstatSync(this.fd).size, tail = Buffer.alloc(Math.min(size, 65557));
			fs.readSync(this.fd, tail, 0, tail.length, size - tail.length);
			let e = tail.length - 22;
			while (e >= 0 && tail.readUInt32LE(e) !== 0x06054b50) e--;
			if (e < 0) throw new Error(`${path.basename(file)} is not a zip file`);
			const count = tail.readUInt16LE(e + 10), length = tail.readUInt32LE(e + 12), start = tail.readUInt32LE(e + 16);
			if (start === 0xffffffff || start + length > size) throw new Error(`${path.basename(file)} is damaged or too large`);
			const dir = Buffer.alloc(length);
			fs.readSync(this.fd, dir, 0, length, start);
			this.entries = new Map();
			for (let p = 0, i = 0; i < count && p + 46 <= length && dir.readUInt32LE(p) === 0x02014b50; i++) {
				const n = dir.readUInt16LE(p + 28), x = dir.readUInt16LE(p + 30), c = dir.readUInt16LE(p + 32);
				const name = dir.toString('utf8', p + 46, p + 46 + n);
				this.entries.set(name, { name, method: dir.readUInt16LE(p + 10), packed: dir.readUInt32LE(p + 20), size: dir.readUInt32LE(p + 24), offset: dir.readUInt32LE(p + 42) });
				p += 46 + n + x + c;
			}
		} catch (e) {
			this.close();
			throw e;
		}
	}

	read(name) {
		const e = this.entries.get(name);
		if (!e) return null;
		const head = Buffer.alloc(30);
		fs.readSync(this.fd, head, 0, 30, e.offset);
		const data = Buffer.alloc(e.packed);
		fs.readSync(this.fd, data, 0, e.packed, e.offset + 30 + head.readUInt16LE(26) + head.readUInt16LE(28));
		if (e.method === 0) return data;
		if (e.method !== 8) throw new Error(`${name} uses a compression this launcher does not know`);
		return zlib.inflateRawSync(data, { maxOutputLength: Math.max(e.size, 1) });
	}

	text(name) { return this.read(name)?.toString('utf8') ?? null; }

	json(name) {
		const t = this.text(name);
		if (t == null) return null;
		try {
			return JSON.parse(t);
		} catch {
			// some mods ship line breaks inside of strings
			try { return JSON.parse(t.replace(/"(?:[^"\\]|\\.)*"/gs, s => s.replace(/\r?\n/g, '\\n').replace(/\t/g, '\\t'))); } catch { return null; }
		}
	}

	/** Unpacks what the filter lets through; the filter may also rename. */
	unpack(dir, filter = n => n) {
		for (const name of this.entries.keys()) {
			if (name.endsWith('/')) continue;
			const to = filter(name);
			if (!to) continue;
			const out = inside(dir, to);
			fs.mkdirSync(path.dirname(out), { recursive: true });
			fs.writeFileSync(out, this.read(name));
		}
	}

	close() {
		if (this.fd != null) fs.closeSync(this.fd);
		this.fd = null;
	}

	static with(file, fn) {
		const z = new Zip(file);
		try { return fn(z); } finally { z.close(); }
	}
}
