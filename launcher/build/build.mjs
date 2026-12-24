// Puts the launcher together: node build/build.mjs [--release] [--watch]
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import esbuild from 'esbuild';
import { bring } from './helper.mjs';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..'), at = (...p) => path.join(root, ...p), release = process.argv.includes('--release'), t = performance.now();
const game = at('..', 'client', 'src', 'main', 'resources', 'assets', 'hollowclient');

fs.rmSync(at('dist'), { recursive: true, force: true });
fs.mkdirSync(at('dist', 'fonts'), { recursive: true });
fs.cpSync(at('assets', 'art'), at('dist', 'art'), { recursive: true });
// the launcher shows the same place, with the same letters, as the game
for (const f of ['back.jpg', 'soft.jpg', 'depth.jpg', 'front.png']) fs.copyFileSync(path.join(game, 'art', f), at('dist', 'art', f));
for (const f of ['display', 'heavy', 'body', 'strong', 'icons']) fs.copyFileSync(path.join(game, 'fonts', `${f}.ttf`), at('dist', 'fonts', `${f}.ttf`));
fs.copyFileSync(path.join(game, 'fonts', 'icons.txt'), at('src', 'ui', 'icons.txt'));
fs.copyFileSync(at('src', 'ui', 'index.html'), at('dist', 'index.html'));
fs.copyFileSync(at('assets', 'licences.txt'), at('dist', 'licences.txt'));

const common = { bundle: true, minify: release, legalComments: 'none', logLevel: 'warning', absWorkingDir: root };
// a finished launcher has no way to be pointed at a stand-in for Microsoft, or for the project
const define = release ? { 'process.env.HOLLOW_TEST_AUTH': '""', 'process.env.HOLLOW_TEST_NEWS': '""' } : {};
await Promise.all([
	esbuild.build({ ...common, entryPoints: ['src/main/index.js'], outfile: 'dist/main.cjs', platform: 'node', format: 'cjs', target: 'node24', external: ['electron'], define }),
	esbuild.build({ ...common, entryPoints: ['src/main/preload.js'], outfile: 'dist/preload.cjs', platform: 'node', format: 'cjs', target: 'node24', external: ['electron'] }),
	esbuild.build({ ...common, entryPoints: ['src/ui/app.js'], outfile: 'dist/app.js', platform: 'browser', format: 'iife', target: 'chrome150', loader: { '.txt': 'text' } }),
	esbuild.build({ ...common, entryPoints: ['src/ui/style.css'], outfile: 'dist/style.css', target: 'chrome150', external: ['fonts/*', 'art/*'] }),
]);

// Hollow for the game, one file for each version it is made for
fs.mkdirSync(at('assets', 'mods'), { recursive: true });
for (const f of fs.readdirSync(at('assets', 'mods'))) fs.rmSync(at('assets', 'mods', f));
const version = /^version=(.+)$/m.exec(fs.readFileSync(at('..', 'client', 'gradle.properties'), 'utf8'))[1].trim();
let n = 0;
for (const d of fs.readdirSync(at('..', 'client')).filter(d => /^mc\d/.test(d))) {
	const libs = at('..', 'client', d, 'build', 'libs');
	if (fs.existsSync(libs)) for (const f of fs.readdirSync(libs).filter(f => f.startsWith('hollow-client-mc') && f.endsWith(`-${version}.jar`))) { fs.copyFileSync(path.join(libs, f), at('assets', 'mods', f)); n++; }
}
// for trying it out on this computer; a download gets the one for its system from pack.mjs
const signs = await bring(`${process.platform}-${process.arch}`, at('assets', 'helper')).catch(e => { console.log(`PortableMC could not be downloaded: ${e.message}`); return false; });
console.log(`built in ${Math.round(performance.now() - t)} ms, with ${n} game files${signs ? '' : ', without a way to sign in'}`);
