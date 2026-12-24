/**
 * Makes the downloads: node build/pack.mjs [win] [mac] [--open]
 *
 * Wants the zip files of Electron in ELECTRON (a folder), and for the Mac `rcodesign` in RCODESIGN or on the PATH.
 * PortableMC is downloaded, unless it lies in HELPER already.
 * --open leaves the doors for tests open; never hand that out.
 */
import { execFile, execFileSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';
import { createPackage } from '@electron/asar';
import * as ResEdit from 'resedit';
import { bring } from './helper.mjs';

const ELECTRON = '45.8.2', NAME = 'Hollow Client', ID = 'dev.hollow.client';
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..'), at = (...p) => path.join(root, ...p), out = at('out'), args = process.argv.slice(2), open = args.includes('--open');
const wants = what => !args.some(a => !a.startsWith('--')) || args.includes(what);
const own = JSON.parse(fs.readFileSync(at('package.json'), 'utf8')), VERSION = own.version, zips = process.env.ELECTRON || at('electron');
const run = (cmd, a, o = {}) => execFileSync(cmd, a, { stdio: ['ignore', 'pipe', 'inherit'], maxBuffer: 1 << 28, ...o }).toString();
const mb = f => `${(fs.statSync(f).size / 1e6).toFixed(1)} MB`;

const stage = fs.mkdtempSync(path.join(os.tmpdir(), 'hollow-pack-'));
process.on('exit', () => fs.rmSync(stage, { recursive: true, force: true }));
fs.mkdirSync(out, { recursive: true });

/** The program itself, and what lies next to it. */
async function resources(dir, system) {
	const app = path.join(stage, 'app');
	if (!fs.existsSync(app)) {
		fs.mkdirSync(app);
		fs.cpSync(at('dist'), path.join(app, 'dist'), { recursive: true });
		fs.writeFileSync(path.join(app, 'package.json'), JSON.stringify({ name: own.name, productName: NAME, version: VERSION, description: own.description, license: own.license, main: own.main }));
	}
	await createPackage(app, path.join(dir, 'app.asar'));
	fs.rmSync(path.join(dir, 'default_app.asar'), { force: true });
	fs.mkdirSync(path.join(dir, 'mods'), { recursive: true });
	for (const f of fs.readdirSync(at('assets', 'mods')).filter(f => f.endsWith('.jar'))) fs.copyFileSync(at('assets', 'mods', f), path.join(dir, 'mods', f));
	for (const f of ['hollow-boot.jar', 'icon.png', 'icon-128.png']) fs.copyFileSync(at('assets', f), path.join(dir, f));
	await bring(system, path.join(dir, 'helper'));
}

function electron(system) {
	const zip = path.join(zips, `electron-v${ELECTRON}-${system}.zip`), dir = path.join(stage, system);
	const want = fs.readFileSync(path.join(zips, 'SHASUMS256.txt'), 'utf8').split('\n').find(l => l.endsWith(path.basename(zip)))?.slice(0, 64), got = crypto.createHash('sha256').update(fs.readFileSync(zip)).digest('hex');
	if (want !== got) throw new Error(`${zip} is not what Electron has published`);
	fs.mkdirSync(dir);
	run('unzip', ['-q', zip, '-d', dir]);
	return dir;
}

/**
 * Switches inside of Electron's own program: no running as plain Node, no foreign options, no debugger, no other code than
 * ours. A finished launcher that has keys to accounts must not be a tool for somebody else.
 */
function fuses(file) {
	const b = fs.readFileSync(file), mark = Buffer.from('dL7pKGdnNz796PbbjQWNKmHXBZaB9tsX');
	let n = 0;
	for (let i = b.indexOf(mark); i >= 0; i = b.indexOf(mark, i + 1)) {
		const p = i + mark.length;
		if (b[p] !== 1 || b[p + 1] < 6) throw new Error('These fuses are new to this script');
		const set = (k, on) => { if (b[p + 2 + k] !== 0x72) b[p + 2 + k] = on ? 0x31 : 0x30; };
		set(5, true);                                  // only the packed program
		if (!open) { set(0, false); set(2, false); set(3, false); }
		n++;
	}
	if (!n) throw new Error(`No fuses in ${file}`);
	fs.writeFileSync(file, b);
}

async function windows() {
	const dir = electron('win32-x64'), exe = path.join(dir, `${NAME}.exe`);
	// only for WebGPU, for drawing without a graphics card, and for languages this window does not speak
	for (const f of ['dxcompiler.dll', 'dxil.dll', 'vk_swiftshader.dll', 'vk_swiftshader_icd.json', 'vulkan-1.dll', 'version']) fs.rmSync(path.join(dir, f), { force: true });
	for (const f of fs.readdirSync(path.join(dir, 'locales'))) if (f !== 'en-US.pak') fs.rmSync(path.join(dir, 'locales', f));
	fs.renameSync(path.join(dir, 'LICENSE'), path.join(dir, 'LICENSE.electron.txt'));
	fs.copyFileSync(at('assets', 'licences.txt'), path.join(dir, 'LICENCES.txt'));
	fs.renameSync(path.join(dir, 'electron.exe'), exe);
	const pe = ResEdit.NtExecutable.from(fs.readFileSync(exe)), res = ResEdit.NtExecutableResource.from(pe), en = { lang: 1033, codepage: 1200 };
	for (const g of ResEdit.Resource.IconGroupEntry.fromEntries(res.entries).slice(0, 1)) ResEdit.Resource.IconGroupEntry.replaceIconsForResource(res.entries, g.id, g.lang, ResEdit.Data.IconFile.from(fs.readFileSync(at('assets', 'icons', 'icon.ico'))).icons.map(i => i.data));
	const [info] = ResEdit.Resource.VersionInfo.fromEntries(res.entries), [major, minor, patch] = VERSION.split('.').map(Number);
	info.setFileVersion(major, minor, patch, 0, en.lang);
	info.setProductVersion(major, minor, patch, 0, en.lang);
	info.setStringValues(en, { CompanyName: NAME, FileDescription: NAME, ProductName: NAME, InternalName: NAME, OriginalFilename: `${NAME}.exe`, LegalCopyright: 'MIT License', FileVersion: VERSION, ProductVersion: VERSION });
	info.outputToResourceEntries(res.entries);
	res.outputResource(pe);
	fs.writeFileSync(exe, Buffer.from(pe.generate()));
	fuses(exe);
	await resources(path.join(dir, 'resources'), 'win32-x64');
	if (open) { fs.rmSync(path.join(out, 'windows-open'), { recursive: true, force: true }); fs.cpSync(dir, path.join(out, 'windows-open'), { recursive: true }); return; }

	const size = Math.round(Number(run('du', ['-sk', dir]).split('\t')[0])), setup = path.join(out, `Hollow-Client-${VERSION}-Setup.exe`);
	run('makensis', ['-V2', '-WX', `-DVERSION=${VERSION}`, `-DSTAGE=${dir}`, `-DOUT=${setup}`, `-DSIZE=${size}`, 'hollow.nsi'], { cwd: at('build', 'setup') });
	console.log(path.basename(setup), mb(setup));

	const named = path.join(stage, 'portable', NAME), zip = path.join(out, `Hollow-Client-${VERSION}-Windows-portable.zip`);
	fs.mkdirSync(path.dirname(named));
	fs.renameSync(dir, named);
	fs.rmSync(zip, { force: true });
	run('zip', ['-qr9', zip, NAME], { cwd: path.dirname(named) });
	console.log(path.basename(zip), mb(zip));
}

/** Changes a property list: { key: text or null }. */
function plist(file, values) {
	let s = fs.readFileSync(file, 'utf8');
	const safe = t => t.replace(/&/g, '&amp;').replace(/</g, '&lt;');
	for (const [k, v] of Object.entries(values)) {
		const re = new RegExp(`\\s*<key>${k}</key>\\s*(?:<string>[^<]*</string>|<true/>|<false/>|<dict>(?:(?!</?dict>)[\\s\\S])*(?:<dict>(?:(?!</?dict>)[\\s\\S])*</dict>(?:(?!</?dict>)[\\s\\S])*)*</dict>)`), entry = v == null ? '' : `\n\t<key>${k}</key>\n\t<string>${safe(v)}</string>`;
		if (re.test(s)) s = s.replace(re, () => entry);
		else if (entry) s = s.replace(/\n?<\/dict>\s*<\/plist>\s*$/, () => `${entry}\n</dict>\n</plist>\n`);
	}
	fs.writeFileSync(file, s);
}

async function mac(chip) {
	const dir = electron(`darwin-${chip}`), app = path.join(dir, `${NAME}.app`), inside = path.join(app, 'Contents'), frames = path.join(inside, 'Frameworks');
	fs.renameSync(path.join(dir, 'Electron.app'), app);
	fs.renameSync(path.join(inside, 'MacOS', 'Electron'), path.join(inside, 'MacOS', NAME));
	plist(path.join(inside, 'Info.plist'), {
		CFBundleName: NAME, CFBundleDisplayName: NAME, CFBundleExecutable: NAME, CFBundleIdentifier: ID, CFBundleIconFile: 'icon.icns', CFBundleShortVersionString: VERSION, CFBundleVersion: VERSION,
		LSApplicationCategoryType: 'public.app-category.games', NSHumanReadableCopyright: 'MIT License',
		// the game is a child of this program, and voice chat mods want to be heard
		NSMicrophoneUsageDescription: 'Mods for voice chat use the microphone while you play.',
		NSCameraUsageDescription: null, NSBluetoothAlwaysUsageDescription: null, NSBluetoothPeripheralUsageDescription: null, NSAudioCaptureUsageDescription: null, ElectronAsarIntegrity: null,
	});
	for (const f of fs.readdirSync(frames).filter(f => /^Electron Helper.*\.app$/.test(f))) {
		const was = f.slice(0, -4), now = was.replace('Electron', NAME), h = path.join(frames, `${now}.app`);
		fs.renameSync(path.join(frames, f), h);
		fs.renameSync(path.join(h, 'Contents', 'MacOS', was), path.join(h, 'Contents', 'MacOS', now));
		plist(path.join(h, 'Contents', 'Info.plist'), { CFBundleName: now, CFBundleDisplayName: now, CFBundleExecutable: now, CFBundleIdentifier: `${ID}.helper${(/\((.+)\)/.exec(was)?.[1] || '').toLowerCase().replace(/^(?=.)/, '.')}`, CFBundleShortVersionString: VERSION, CFBundleVersion: VERSION });
	}
	for (const res of [path.join(inside, 'Resources'), path.join(frames, 'Electron Framework.framework', 'Versions', 'A', 'Resources')]) for (const f of fs.readdirSync(res)) if (/\.lproj$/.test(f) && f !== 'en.lproj') fs.rmSync(path.join(res, f), { recursive: true });
	fuses(path.join(frames, 'Electron Framework.framework', 'Versions', 'A', 'Electron Framework'));
	fs.rmSync(path.join(inside, 'Resources', 'electron.icns'), { force: true });
	fs.copyFileSync(at('assets', 'icons', 'icon.icns'), path.join(inside, 'Resources', 'icon.icns'));
	await resources(path.join(inside, 'Resources'), `darwin-${chip}`);
	fs.copyFileSync(path.join(dir, 'LICENSE'), path.join(inside, 'Resources', 'LICENSE.electron.txt'));
	fs.copyFileSync(path.join(dir, 'LICENSES.chromium.html'), path.join(inside, 'Resources', 'LICENSES.chromium.html'));
	// signed without a name: Apple's chips start nothing that is not signed at all
	run(process.env.RCODESIGN || 'rcodesign', ['sign', app], { stdio: ['ignore', 'pipe', 'pipe'] });
	if (args.includes('--keep')) fs.cpSync(app, path.join(out, `mac-${chip}`, `${NAME}.app`), { recursive: true, verbatimSymlinks: true });
	// as a zip it would be over the 100 MB that GitHub takes; level 6 without extras is what every Mac can unpack by itself
	const file = path.join(out, `Hollow-Client-${VERSION}-Mac-${chip === 'arm64' ? 'Apple-silicon' : 'Intel'}.tar.xz`);
	fs.rmSync(file, { force: true });
	await promisify(execFile)('tar', ['-cJf', file, '--format=ustar', '--owner=0', '--group=0', '--numeric-owner', `${NAME}.app`], { cwd: dir, env: { ...process.env, XZ_OPT: '-6 -T1' } });
	console.log(path.basename(file), mb(file));
}

if (wants('win')) await windows();
if (wants('mac')) await Promise.all([mac('arm64'), mac('x64')]);
