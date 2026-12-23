import fs from 'node:fs';
import path from 'node:path';
import { cached, get } from './net.js';
import { WIN, at, inside, minecraft, readJson, write } from './paths.js';
import { here } from './versions.js';

const ALL = 'https://piston-meta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json';

const platform = pc => pc.os === 'windows' ? { x86_64: 'windows-x64', x86: 'windows-x86', arm64: 'windows-arm64' }[pc.arch] : pc.os === 'osx' ? (pc.arch === 'arm64' ? 'mac-os-arm64' : 'mac-os') : pc.arch === 'x86' ? 'linux-i386' : 'linux';

const exe = (dir, pc) => pc.os === 'windows' ? path.join(dir, 'bin', 'javaw.exe') : pc.os === 'osx' ? path.join(dir, 'jre.bundle', 'Contents', 'Home', 'bin', 'java') : path.join(dir, 'bin', 'java');

/** Where the official launcher keeps its Java. */
function elsewhere(component, plat) {
	const roots = [path.join(minecraft, 'runtime')];
	if (WIN) {
		const local = process.env.LOCALAPPDATA;
		if (local) roots.push(path.join(local, 'Packages', 'Microsoft.4297127D64EC6_8wekyb3d8bbwe', 'LocalCache', 'Local', 'runtime'));
		for (const p of [process.env['ProgramFiles(x86)'], process.env.ProgramFiles]) if (p) roots.push(path.join(p, 'Minecraft Launcher', 'runtime'));
	}
	return roots.map(r => path.join(r, component, plat, component));
}

/**
 * The Java a version asks for, from Mojang. Resolves with { path, files, major, done() }: the program, what has to
 * be downloaded first, and what to call once it is there.
 */
export async function runtime(v, pc = here()) {
	const want = v.javaVersion || { component: 'jre-legacy', majorVersion: 8 };
	const all = await cached(ALL, { fresh: 86400, stale: 365 * 86400 });
	let plat = platform(pc), hit = all[plat]?.[want.component]?.[0];
	if (!hit && pc.os === 'osx') hit = all[plat = 'mac-os']?.[want.component]?.[0];
	if (!hit && pc.os === 'windows') hit = all[plat = 'windows-x64']?.[want.component]?.[0];
	if (!hit) throw new Error(`Mojang has no Java ${want.majorVersion} for this computer`);
	const dir = at('java', `${want.component}-${plat}`), mark = path.join(dir, '.hollow'), version = hit.version.name;
	const base = { path: exe(dir, pc), major: want.majorVersion, component: want.component, version, plat };
	if (readJson(mark)?.version === version && fs.existsSync(base.path)) return { ...base, files: [], done() {} };
	const list = await get(hit.manifest.url), files = [], links = [], folders = [];
	for (const [rel, f] of Object.entries(list.files)) {
		const p = inside(dir, rel);
		if (f.type === 'directory') folders.push(p);
		else if (f.type === 'link') links.push([p, f.target]);
		else files.push({ path: p, url: f.downloads.raw.url, sha1: f.downloads.raw.sha1, size: f.downloads.raw.size, exec: f.executable, from: elsewhere(want.component, plat).map(d => path.join(d, rel)) });
	}
	return {
		...base, files,
		done() {
			for (const d of folders) fs.mkdirSync(d, { recursive: true });
			for (const [p, target] of links) {
				inside(dir, path.relative(dir, path.resolve(path.dirname(p), target)));
				fs.mkdirSync(path.dirname(p), { recursive: true });
				fs.rmSync(p, { force: true });
				fs.symlinkSync(target, p);
			}
			// hard links keep the rights of the other launcher's copy, so ask for them again
			if (!WIN) for (const f of files) if (f.exec) fs.chmodSync(f.path, 0o755);
			write(mark, JSON.stringify({ version }));
		},
	};
}
