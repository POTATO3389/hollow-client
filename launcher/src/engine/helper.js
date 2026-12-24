import { spawn } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { download } from './net.js';
import { WIN, at, ensure, readJson, write } from './paths.js';

/**
 * PortableMC, a small open-source launcher without a window, with a way of talking that is made for other programs. It may sign
 * people in; Hollow has to wait until Mojang has approved it. So Hollow brings PortableMC along, exactly as its author has
 * published it, and has it do this one part: asking Microsoft who is playing, and getting a new key when the old one runs out.
 */
export const VERSION = '5.0.6', HOME = 'https://github.com/theorzr/portablemc';

/** What its author has published for each system: the end of the name, and the SHA-256 of the file and of the program in it. */
export const FILES = {
	'win32-x64': ['windows-x86_64-msvc.zip', 'e693a0d05bbf87411ae5c0967e04c2f461ec2005cbbdf6536e4195ff3fafac89', '9a325707f8498e8870b0491b14d078607e9d53f68b7487ef2240a04af5af020e'],
	'darwin-arm64': ['macos-aarch64.tar.gz', 'be8c181a0292bce7e61f3de25af1cc17c2a5b75d71b0b7c96af6342ca234037a', '966b3f3e935d1e7b71bf9cd62c23cfc94232bf51874e9b8fec900b5b03345b9c'],
	'darwin-x64': ['macos-x86_64.tar.gz', '725fc01f85795882b1231ed0445d866250b4e5bb87f91410fda74562a334f183', '816e70ce3b8dd26c46157455a3c0f164c1c3bf89f5a9517eaac63361209e8184'],
	'linux-x64': ['linux-x86_64-gnu.tar.gz', '9b55d0d75b4e5a30d697109869a301009c5927883d34746ce212605e8a61ecad', '9bb595854abda8e316742ee99fefe90f87dc7826115bc8b387bad6aeb23295c9'],
};
export const fileFor = system => `portablemc-${VERSION}-${FILES[system][0]}`;

const SYSTEM = `${process.platform}-${process.arch}`, MINE = FILES[SYSTEM];
/** Windows gets the program itself. Elsewhere it stays packed until it is needed: a Mac asks questions about programs out of a download, but not about its own files. */
const brought = () => path.join(process.env.HOLLOW_HELPER || path.join(process.resourcesPath || '', 'helper'), WIN ? 'portablemc.exe' : fileFor(SYSTEM));

/** Can it work on this computer? A virus scanner may have taken it away. */
export const here = () => Boolean(MINE) && fs.existsSync(brought());

/** One file out of a .tar.gz. */
export function untar(packed, name) {
	const tar = zlib.gunzipSync(packed);
	for (let p = 0; p + 512 <= tar.length && tar[p];) {
		const file = tar.toString('utf8', p, p + 100).replace(/\0.*$/s, ''), size = parseInt(tar.toString('latin1', p + 124, p + 136), 8) || 0;
		if (path.posix.basename(file) === name && size) return tar.subarray(p + 512, p + 512 + size);
		p += 512 + Math.ceil(size / 512) * 512;
	}
	return null;
}

const right = f => { try { return crypto.createHash('sha256').update(fs.readFileSync(f)).digest('hex') === MINE[2]; } catch { return false; } };

/** The program, ready to run. Looked at every time, in a few milliseconds: only what its author has made gets to see a sign-in. */
function program() {
	const f = WIN ? brought() : at('helper', `portablemc-${VERSION}`);
	if (!WIN && !right(f)) write(f, untar(fs.readFileSync(brought()), 'portablemc') || '', 0o755);
	if (!right(f)) throw trouble('NO', 'The part of Hollow that signs you in is damaged. Install Hollow again.');
	return f;
}

/** On Windows it needs a library that most computers have. The others get the one that Mojang delivers with Java. */
async function library() {
	const name = 'vcruntime140.dll';
	if (!WIN || fs.existsSync(path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', name))) return null;
	const sha1 = 'd54545c13445fdc86c65c733766e9a1fccf89c78', java = fs.existsSync(at('java')) ? fs.readdirSync(at('java')) : [];
	await download([{ path: at('helper', name), url: `https://piston-data.mojang.com/v1/objects/${sha1}/${name}`, sha1, size: 124496, from: java.map(d => at('java', d, 'bin', name)) }]);
	return at('helper');
}

/** code: NO is final, AWAY may work later, SIGNIN needs the player, REFUSED is Mojang's or Xbox's word against the program. */
const trouble = (code, message) => Object.assign(new Error(message), { code });

/** What went wrong, in plain words. The first complaint is the one that counts; the rest explains it to programmers. */
export function explain(said, ended, last = '') {
	const [what, more = ''] = said.find(l => l[0].startsWith('error_')) || [];
	if (what === 'error_auth_declined') return trouble('NO', 'You said no on the page from Microsoft. Nothing has changed.');
	if (what === 'error_auth_timed_out') return trouble('NO', 'The code has run out. Try again.');
	if (what === 'error_auth_does_not_own_game') return trouble('NO', 'This account has no player in Minecraft: Java Edition yet. If you own the game, choose your player name on minecraft.net first, then try again.');
	if (what === 'error_auth_outdated_token') return trouble('SIGNIN', 'Your sign-in has run out.');
	const status = Number(what === 'error_auth_invalid_status' ? more : /^status:(\d+)/.exec(more)?.[1]) || 0;
	if (status === 429) return trouble('AWAY', 'That was too often in a short time. Wait a few minutes, then try again.');
	if (status >= 500) return trouble('AWAY', `The sign-in of Microsoft and Mojang has a problem right now (${status}). Try again in a few minutes.`);
	if (status === 403 || (what === 'error_auth_unknown' && /^Forbidden access/.test(more))) return trouble('REFUSED', 'Mojang does not let PortableMC sign you in right now. That is the part of Hollow that does it.');
	if (status) return trouble('NO', `Microsoft did not accept this sign-in (${status}). Try again.`);
	if (what === 'error_reqwest') return trouble('AWAY', 'Hollow could not reach Microsoft. Check your internet connection, then try again.');
	// Xbox says no without a word when there is no Xbox profile, or when a child is in no family
	if (what === 'error_auth_unknown' && !more.trim()) return trouble('SIGNIN', 'Xbox did not let this account in. Sign in once on xbox.com with it, then try again. The account of a child also has to be in a family, and a parent has to allow online play.');
	if (what === 'error_auth_unknown') return trouble('SIGNIN', more.split('\n')[0].replace(/^AADSTS\d+: /, ''));
	return trouble('NO', `The sign-in did not work. ${[what && `${what} ${more}`, last.trim().split('\n').at(-1)].find(Boolean) || `PortableMC has ended with ${ended}`}`.slice(0, 300));
}

const children = new Set();

/** Runs the program and listens. Each line is a word for what has happened, and what belongs to it, with tabs in between. */
const talk = (exe, args, { heard, signal, limit, ...o }) => new Promise((resolve, reject) => {
	const child = spawn(exe, args, { ...o, stdio: ['ignore', 'pipe', 'pipe'], windowsHide: true }), said = [];
	let rest = '', last = '', why = null;
	const stop = e => { why ||= e; child.kill(); }, halt = () => stop(trouble('NO', 'Cancelled'));
	const timer = setTimeout(() => stop(trouble('AWAY', 'Microsoft did not answer in time. Try again.')), limit);
	const over = () => { clearTimeout(timer); children.delete(child); signal?.removeEventListener('abort', halt); };
	children.add(child);
	signal?.addEventListener('abort', halt, { once: true });
	child.stdout.setEncoding('utf8').on('data', d => {
		const lines = (rest + d).split('\n');
		rest = lines.pop();
		for (const l of lines) {
			const words = l.replace(/\r$/, '').split('\t').map(w => w.replaceAll('\\n', '\n').replaceAll('\\t', '\t'));
			said.push(words);
			heard(words);
		}
	});
	child.stderr.setEncoding('utf8').on('data', d => { last = (last + d).slice(-2000); });
	child.on('error', e => { over(); reject(trouble('NO', `This computer does not let PortableMC run, the part of Hollow that signs you in. Maybe a virus scanner has stopped it. (${e.code || e.message})`)); });
	child.on('close', ended => { over(); why ? reject(why) : resolve({ said, ended, last }); });
});

/** One errand, in a room of its own that is gone afterwards: the keys lie in there in the open. Resolves with the account it has brought. */
async function errand(words, { account, heard = () => {}, signal, limit }) {
	const exe = program(), extra = await library();
	if (signal?.aborted) throw trouble('NO', 'Cancelled');
	const room = fs.mkdtempSync(path.join(ensure(at('helper')), 'room-')), file = path.join(room, 'accounts.json'), env = { ...process.env };
	// what somebody has set up for a PortableMC of their own is not meant for this one
	for (const k of Object.keys(env)) if (/^PMC_/i.test(k)) delete env[k];
	if (extra) { const k = Object.keys(env).find(x => x.toLowerCase() === 'path') || 'Path'; env[k] = `${extra};${env[k] || ''}`; }
	try {
		if (account) fs.writeFileSync(file, JSON.stringify({ accounts: [account] }), { mode: 0o600 });
		const { said, ended, last } = await talk(exe, ['--output', 'machine', '--main-dir', room, '--msa-db-file', file, ...words], { cwd: room, env, heard, signal, limit });
		const a = readJson(file)?.accounts?.[0];
		if (ended !== 0 || !a?.access_token) throw explain(said, ended, last);
		return { uuid: a.uuid.replaceAll('-', '').toLowerCase(), name: a.username, skin: null, xuid: a.xuid, client: a.app_id, helper: true, refresh: a.refresh_token, token: a.access_token };
	} finally {
		await fs.promises.rm(room, { recursive: true, force: true, maxRetries: 10, retryDelay: 60 }).catch(() => {});
	}
}

/** The page of Microsoft with the code filled in. */
export const filled = (url, code) => (/^https:\/\/(www\.)?microsoft\.com\/link\/?$/i.test(url) ? `${url}?otc=${encodeURIComponent(code)}` : url);

/** Signs somebody in. show({ code, url, page }) gets the code for the page of Microsoft; it is good for a quarter of an hour. */
export const signIn = (show, { signal } = {}) => errand(['auth', 'login', '--no-browser'], { signal, limit: 17 * 60_000, heard: ([what, url, code]) => { if (what === 'auth_device_code' && /^https:/.test(url)) show({ code, url, page: filled(url, code) }); } });

/** A new key for an account that is signed in. early: the old one is still good. */
export async function renew(a, k, early) {
	const id = a.uuid.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5'), words = ['auth', 'refresh', id], limit = 40_000;
	const account = { app_id: a.client, refresh_token: k.refresh, access_token: k.token, uuid: id, username: a.name, xuid: a.xuid || '' };
	// it leaves a key alone that still works, so it gets to see one that does not
	if (early) try { return await errand(words, { account: { ...account, access_token: 'none' }, limit }); } catch (e) { if (e.code === 'AWAY') throw e; }
	return errand(words, { account, limit });
}

/** Rooms that were left behind when Hollow was ended the hard way. */
export function clean() {
	try { for (const f of fs.readdirSync(at('helper'))) if (f.startsWith('room-')) fs.rmSync(at('helper', f), { recursive: true, force: true }); } catch { /* there is nothing yet */ }
}

/** Hollow closes, and nobody waits for an answer any more. */
export function close() {
	for (const c of children) c.kill();
	clean();
}
