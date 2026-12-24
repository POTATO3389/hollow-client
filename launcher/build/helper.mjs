// Gets PortableMC, the small launcher inside of Hollow that does the signing in, exactly as its author has published it.
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { FILES, HOME, VERSION, fileFor } from '../src/engine/helper.js';
import { Zip } from '../src/engine/zip.js';

const kept = process.env.HELPER || path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', 'helper');

/** The published file for a system. It is downloaded once, and its hash has to be the one that is written down in Hollow. */
async function published(system) {
	const name = fileFor(system), file = path.join(kept, name), good = b => crypto.createHash('sha256').update(b).digest('hex') === FILES[system][1];
	if (fs.existsSync(file) && good(fs.readFileSync(file))) return file;
	const r = await fetch(`${HOME}/releases/download/v${VERSION}/${name}`), b = Buffer.from(await r.arrayBuffer());
	if (!r.ok || !good(b)) throw new Error(`${name} is not what its author has published (${r.status})`);
	fs.mkdirSync(kept, { recursive: true });
	fs.writeFileSync(file, b);
	return file;
}

/** Fills a folder with what Hollow needs of it on that system. */
export async function bring(system, dir) {
	if (!FILES[system]) return false;
	const file = await published(system);
	fs.rmSync(dir, { recursive: true, force: true });
	fs.mkdirSync(dir, { recursive: true });
	if (!system.startsWith('win32')) fs.copyFileSync(file, path.join(dir, path.basename(file)));
	else Zip.with(file, z => { for (const [from, to] of [['portablemc.exe', 'portablemc.exe'], ['LICENSE', 'LICENSE.txt'], ['README', 'README.txt']]) fs.writeFileSync(path.join(dir, to), z.read(from)); });
	return true;
}
