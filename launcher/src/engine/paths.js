import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

export const WIN = process.platform === 'win32';
export const MAC = process.platform === 'darwin';

const home = os.homedir();
const data = WIN ? process.env.APPDATA || path.join(home, 'AppData', 'Roaming') : MAC ? path.join(home, 'Library', 'Application Support') : process.env.XDG_DATA_HOME || path.join(home, '.local', 'share');

/** The folder of the normal Minecraft. Versions, libraries and assets are shared with it, so nothing is downloaded twice. */
export const minecraft = process.env.HOLLOW_MINECRAFT || (WIN ? path.join(data, '.minecraft') : MAC ? path.join(data, 'minecraft') : path.join(home, '.minecraft'));

/** Hollow's own folder. */
export const root = process.env.HOLLOW_HOME || path.join(data, WIN || MAC ? 'Hollow' : 'hollow');

export const at = (...p) => path.join(root, ...p);
export const store = (...p) => path.join(minecraft, ...p);

export const profileDir = id => at('profiles', id);
/** HUD layouts, waypoints and settings of the in-game client: the same in every profile. */
export const shared = () => at('shared');

export function ensure(dir) {
	fs.mkdirSync(dir, { recursive: true });
	return dir;
}

/** Writes a file in one step, so that a crash never leaves half a file behind. */
export function write(file, text, mode = 0o666) {
	ensure(path.dirname(file));
	const tmp = `${file}.${process.pid}.tmp`;
	fs.writeFileSync(tmp, text, { mode });
	for (let i = 0; ; i++) {
		try {
			fs.renameSync(tmp, file);
			return;
		} catch (e) {
			// virus scanners on Windows like to hold a new file for a moment
			if (i > 8 || !WIN) throw e;
			Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, 15 * (i + 1));
		}
	}
}

export function readJson(file, or = null) {
	try {
		return JSON.parse(fs.readFileSync(file, 'utf8'));
	} catch {
		return or;
	}
}

export const writeJson = (file, value) => write(file, JSON.stringify(value, null, '\t'));

/** Keeps a path that comes from a download inside its folder. */
export function inside(dir, rel) {
	const p = path.resolve(dir, rel), base = path.resolve(dir);
	if (p !== base && !p.startsWith(base + path.sep)) throw new Error(`Refused a path outside of its folder: ${rel}`);
	return p;
}
