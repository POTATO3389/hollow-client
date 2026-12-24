// Signing in, and the ways to a started game: npm test. Needs no network and touches only a temporary folder.
import assert from 'node:assert/strict';
import { execFile, spawnSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import tcp from 'node:net';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import zlib from 'node:zlib';
import { standIn } from './microsoft.mjs';
import { home, serve } from './room.mjs';

const auth = await import('../src/engine/auth.js'), { Desk } = await import('../src/engine/desk.js'), helper = await import('../src/engine/helper.js'), launch = await import('../src/engine/launch.js'), news = await import('../src/engine/news.js'), official = await import('../src/engine/official.js'), paths = await import('../src/engine/paths.js'), state = await import('../src/engine/state.js');

test('signing in, renewing, no connection, and an end', async t => {
	let mode = 'fine', renewed = 0;
	const url = await serve(t, (q, r, b) => {
		const send = (code, j) => { r.writeHead(code, { 'content-type': 'application/json' }); r.end(JSON.stringify(j)); }, f = new URLSearchParams(b);
		if (mode === 'down') return r.destroy();
		if (q.url === '/token') { if (f.get('grant_type') === 'refresh_token') { if (mode === 'over') return send(400, { error: 'invalid_grant' }); renewed++; } return send(200, { access_token: 'ms', refresh_token: `r${renewed}`, expires_in: 3600 }); }
		if (q.url === '/xbl') return send(200, { Token: 'x', DisplayClaims: { xui: [{ uhs: 'h' }] } });
		if (q.url === '/xsts') return send(200, { Token: 'y', DisplayClaims: { xui: [{ uhs: 'h', xid: '7' }] } });
		if (q.url === '/mc/authentication/login_with_xbox') return send(200, { access_token: `secret-${renewed}`, expires_in: mode === 'short' ? 0 : 86400 });
		send(200, { id: '0123456789abcdef0123456789abcdef', name: 'Tester', skins: [] });
	});
	process.env.HOLLOW_TEST_AUTH = url;
	state.load().settings.clientId = '11111111-2222-3333-4444-555555555555';
	const enter = () => auth.browser(async u => { const p = new URL(u).searchParams; assert.equal(p.get('code_challenge_method'), 'S256'); await fetch(`${p.get('redirect_uri')}/?code=c&state=${p.get('state')}`); });
	mode = 'short'; // its key has run out as soon as it arrives
	auth.keep(await enter());
	assert.equal((await auth.player()).token, 'secret-1');
	mode = 'down';
	assert.deepEqual(await auth.player(), { name: 'Tester', uuid: '0123456789abcdef0123456789abcdef', xuid: '7', token: 'secret-1' });
	mode = 'over';
	await assert.rejects(auth.player(), e => e.code === 'SIGNIN');
	state.flush();
	assert.doesNotMatch(fs.readFileSync(path.join(process.env.HOLLOW_HOME, 'launcher.json'), 'utf8'), /secret-|"r\d"/, 'no key is written down in the open');
	const wrong = auth.browser(async u => { const p = new URL(u).searchParams; await fetch(`${p.get('redirect_uri')}/?code=c&state=forged`).catch(() => {}); await fetch(`${p.get('redirect_uri')}/?error=access_denied&state=${p.get('state')}`).catch(() => {}); });
	await assert.rejects(wrong, /Cancelled/);
});

const jwt = (hours, more = {}) => ['{"alg":"none"}', JSON.stringify({ exp: Math.floor(Date.now() / 1000 + hours * 3600), ...more }), 'secret-signature'].map(x => Buffer.from(x).toString('base64url')).join('.');
const id = '11111111222233334444555555555555';

/** The real PortableMC, as npm run build has fetched it, and a stand-in for Microsoft that only it gets to see. */
const real = fileURLToPath(new URL('../assets/helper', import.meta.url)), missing = `${process.platform}-${process.arch}` !== 'linux-x64' || !fs.existsSync(path.join(real, helper.fileFor('linux-x64'))) || spawnSync('openssl', ['version']).status !== 0;
async function microsoft(t, w) {
	const dir = path.join(home, 'microsoft'), was = ['HTTPS_PROXY', 'https_proxy', 'NO_PROXY', 'no_proxy', 'SSL_CERT_FILE', 'HOLLOW_HELPER'].map(k => [k, process.env[k]]);
	fs.mkdirSync(dir, { recursive: true });
	const m = await standIn(dir, { waits: 0, every: 0, ...w });
	Object.assign(process.env, { HTTPS_PROXY: m.url, https_proxy: m.url, SSL_CERT_FILE: m.ca, HOLLOW_HELPER: real, NO_PROXY: '', no_proxy: '' });
	t.after(() => { m.close(); for (const [k, v] of was) if (v === undefined) delete process.env[k]; else process.env[k] = v; });
	return m;
}

test('PortableMC signs in, renews, and leaves nothing behind', { skip: missing }, async t => {
	const m = await microsoft(t, { waits: 2 }), asked = () => m.log.splice(0).map(l => l.what), shown = [];
	process.env.PMC_MSA_AZURE_APP_ID = 'somebody-elses';
	t.after(() => { delete process.env.PMC_MSA_AZURE_APP_ID; });
	const a = await helper.signIn(c => shown.push(c));
	assert.deepEqual(shown, [{ code: 'HK7PTAT0', url: 'https://www.microsoft.com/link', page: 'https://www.microsoft.com/link?otc=HK7PTAT0' }]);
	assert.deepEqual([a.uuid, a.name, a.xuid, a.refresh, a.helper], ['c0ffee00c0ffee004c0ffee00c0ffee0', 'Potato', '2535400000000001', 'long-1', true]);
	assert.ok(m.log.every(l => l.agent === `portablemc/${helper.VERSION}` && l.client !== 'somebody-elses'), 'it is PortableMC itself that asks');
	assert.deepEqual(asked(), ['devicecode', 'token', 'token', 'token', 'authenticate', 'authorize', 'login_with_xbox', 'profile']);
	// a key that still works stays, unless a new one is wanted early
	assert.equal((await helper.renew(a, a, false)).token, a.token);
	m.w.name = 'NewName';
	const b = await helper.renew(a, a, true);
	assert.deepEqual([b.token !== a.token, b.refresh, b.name], [true, 'long-2', 'NewName']);
	m.forget();
	const c = await helper.renew(b, b, false);
	assert.deepEqual([c.token !== b.token, c.refresh], [true, 'long-3']);
	// early, but the long key is worth nothing any more: the one that still works is better than none
	m.w.renews = false;
	assert.equal((await helper.renew(c, c, true)).token, c.token);
	m.forget();
	await assert.rejects(helper.renew(c, c, false), e => e.code === 'SIGNIN');
	const stop = new AbortController();
	m.w.waits = 1e9;
	await assert.rejects(helper.signIn(() => stop.abort(), { signal: stop.signal }), /^Error: Cancelled$/);
	assert.deepEqual(fs.readdirSync(paths.at('helper')), [`portablemc-${helper.VERSION}`], 'no room with keys in it is left');
	// a room from the day the computer crashed
	fs.mkdirSync(paths.at('helper', 'room-old'));
	helper.clean();
	assert.equal(fs.existsSync(paths.at('helper', 'room-old')), false);
});

test('what PortableMC says when it does not work', { skip: missing }, async t => {
	const m = await microsoft(t), tries = [[{ says: 'no' }, 'NO', /You said no/], [{ says: 'late' }, 'NO', /run out/], [{ xbox: false }, 'SIGNIN', /xbox\.com/], [{ mojang: 403 }, 'REFUSED', /Mojang does not let/], [{ mojang: 429 }, 'AWAY', /too often/], [{ mojang: 500 }, 'AWAY', /500/], [{ owns: false }, 'NO', /minecraft\.net/], [{ down: true }, 'AWAY', /503/], [{ gone: true }, 'AWAY', /internet connection/]], usual = { ...m.w };
	for (const [w, code, text] of tries) {
		Object.assign(m.w, usual, w);
		await assert.rejects(helper.signIn(() => {}), e => { assert.deepEqual([e.code, text.test(e.message)], [code, true], `${JSON.stringify(w)}: ${e.code} ${e.message}`); return true; });
	}
});

test('the rare answers of PortableMC', () => {
	const says = (...l) => { const e = helper.explain(l.map(x => x.split('|')), 1, 'thread panicked\nat the disk'); return `${e.code} ${e.message}`; };
	assert.match(says('auth_wait', 'error_auth_unknown|AADSTS70000: The user has to\nsign in.', 'error_io|x'), /^SIGNIN The user has to$/);
	assert.match(says('error_auth_unknown|Forbidden access to api.minecraftservices.com, likely because'), /^REFUSED /);
	assert.match(says('error_reqwest|status:502|url:https://x'), /^AWAY .*502/);
	assert.match(says('error_auth_invalid_status|400'), /^NO .*400/);
	assert.match(says('error_io|permission_denied'), /^NO .*error_io permission_denied/);
	assert.match(says(), /^NO .*at the disk/);
	assert.equal(helper.filled('https://www.microsoft.com/link', 'A B'), 'https://www.microsoft.com/link?otc=A%20B');
	assert.equal(helper.filled('https://login.live.com/x', 'AB'), 'https://login.live.com/x');
});

test('only what the author of PortableMC has made gets to run', { skip: missing }, async t => {
	const m = await microsoft(t), fresh = await import(`../src/engine/helper.js?${Math.random()}`), mine = paths.at('helper', `portablemc-${helper.VERSION}`);
	// somebody has put another program in its place: it is replaced, not started
	fs.mkdirSync(path.dirname(mine), { recursive: true });
	fs.writeFileSync(mine, '#!/bin/sh\ntouch "$HOME/started"\n', { mode: 0o755 });
	assert.equal((await fresh.signIn(() => {})).name, m.w.name);
	assert.ok(fs.statSync(mine).size > 1e6);
	// what came with the download is something else, too
	const other = path.join(home, 'other-helper'), again = await import(`../src/engine/helper.js?${Math.random()}`);
	fs.mkdirSync(other);
	fs.writeFileSync(path.join(other, helper.fileFor(`linux-${process.arch}`)), zlib.gzipSync(Buffer.alloc(1024)));
	fs.writeFileSync(mine, 'x');
	process.env.HOLLOW_HELPER = other;
	assert.equal(again.here(), true);
	await assert.rejects(again.signIn(() => {}), /damaged/);
	assert.match(fs.readFileSync(new URL('../assets/licences.txt', import.meta.url), 'utf8'), new RegExp(`PORTABLEMC\n.*version ${helper.VERSION.replaceAll('.', '\\.')}, unchanged`));
});

test('signed in once, and Play goes on for good', { skip: missing }, async t => {
	const m = await microsoft(t), s = state.load(), saved = () => { state.flush(); return fs.readFileSync(path.join(process.env.HOLLOW_HOME, 'launcher.json'), 'utf8'); }, asked = () => m.log.splice(0).filter(l => l.what === 'login_with_xbox').length;
	Object.assign(s, { accounts: [], account: null, refused: null, news: null });
	s.settings.clientId = '';
	Object.assign(auth.safe, { ready: () => true, seal: x => Buffer.from(x).map(b => b ^ 90).toString('base64'), open: x => Buffer.from(x, 'base64').map(b => b ^ 90).toString() });
	t.after(() => { Object.assign(auth.safe, { ready: () => false, seal: x => x, open: x => x }); Object.assign(s, { accounts: [], account: null }); });
	assert.equal(auth.by(), 'helper');
	auth.keep(await auth.through(() => {}));
	const first = await auth.player();
	assert.deepEqual([first.name, asked()], ['Potato', 1]);
	assert.doesNotMatch(saved(), /long-\d|stand-in-signature/, 'no key is written down in the open');
	// nothing to do while the key is good for the rest of the day
	await auth.freshen();
	assert.deepEqual([(await auth.player()).token === first.token, asked()], [true, 0]);
	// opened again in the evening: a new key is there before anybody presses Play
	const evening = async () => { const x = await import(`../src/engine/auth.js?${Math.random()}`); Object.assign(x.safe, auth.safe); return x; };
	const short = async hours => { m.w.hours = hours; m.forget(); auth.keep(await auth.through(() => {})); m.w.hours = 24; asked(); return evening(); };
	let later = await short(5);
	await later.freshen();
	assert.equal(asked(), 1);
	assert.ok(later.account().until > Date.now() + 23 * 3600_000);
	const good = (await later.player()).token;
	await later.freshen();
	assert.equal(asked(), 0);
	// pressed in the morning, twice, and with nobody having looked after it: one new key for both
	later = await short(.01);
	const [x, y] = await Promise.all([later.player(), later.player()]);
	assert.deepEqual([x.token === y.token, x.token === good, asked()], [true, false, 1]);
	// no connection: worlds of your own still work
	later = await short(.01);
	m.w.gone = true;
	const old = JSON.parse(auth.safe.open(s.accounts[0].sealed)).token;
	assert.equal((await later.player()).token, old);
	m.w.gone = false;
	// the sign-in is over, or not wanted any more: the last minutes of the key still count, then they are asked again
	m.w.renews = false;
	assert.equal((await later.player()).token, old);
	m.forget();
	await assert.rejects(later.player(), e => e.code === 'SIGNIN');
	m.w.renews = true;
	m.w.mojang = 403;
	await assert.rejects(later.player(), e => e.code === 'SIGNIN');
	m.w.mojang = 200;
	assert.equal(s.accounts.length, 1);
	// signed out while a new key is on its way: it does not come back
	later = await short(.01);
	const way = later.player();
	later.forget(s.accounts[0].uuid);
	await way;
	assert.deepEqual([s.accounts, later.account()], [[], null]);
});

test('the player in the arguments of a game, new and old', () => {
	const who = (...a) => { const w = official.guestIn(a); return w && [w.name, w.uuid, w.token, w.xuid, w.demo]; };
	assert.deepEqual(who('--version', 'x', '--username', 'Potato', '--accessToken', 'k', '--uuid', '11111111-2222-3333-4444-555555555555', '--xuid', '9'), ['Potato', id, 'k', '9', false]);
	assert.deepEqual(who('--username', 'Potato', '--session', `token:a.b-c:${id}`, '--version', '1.6.4'), ['Potato', id, 'a.b-c', '', false]);
	assert.deepEqual(who('Potato', `token:k:${id}`, '--gameDir', '/x'), ['Potato', id, 'k', '', false]);
	assert.equal(who('--username', 'Potato', '--accessToken', 'k', '--uuid', id, '--demo')[4], true);
	for (const bad of [[], ['--username', 'Potato'], ['--username', 'Potato', '--accessToken', '', '--uuid', id], ['--username', 'Potato', '--accessToken', 'k', '--uuid', '../x']]) assert.equal(who(...bad), null);
});

test('the sign-in of the Minecraft Launcher stays until it runs out', async () => {
	const s = state.load(), who = { name: 'Potato', uuid: id, xuid: '9', token: jwt(24) }, saved = () => { state.flush(); return fs.readFileSync(path.join(process.env.HOLLOW_HOME, 'launcher.json'), 'utf8'); };
	s.accounts = [];
	s.account = null;
	assert.equal(auth.account(), null);
	auth.lend(who);
	assert.deepEqual(await auth.player(), { name: 'Potato', uuid: id, xuid: '9', token: who.token });
	assert.ok(Math.abs(auth.account().until - Date.now() - 23 * 3600_000) < 5000, 'an hour less, so that it lasts while somebody plays');
	assert.ok(!saved().includes(who.token.split('.')[2]), 'not written down in the open');
	// a safe of the system: it survives a restart
	auth.safe.ready = () => true;
	auth.safe.seal = x => Buffer.from(x).map(b => b ^ 90).toString('base64');
	auth.safe.open = x => Buffer.from(x, 'base64').map(b => b ^ 90).toString();
	auth.lend(who);
	assert.ok(!saved().includes(who.token));
	const later = await import(`../src/engine/auth.js?${Math.random()}`);
	Object.assign(later.safe, auth.safe);
	assert.equal((await later.player()).token, who.token);
	// a server did not take it
	auth.spoil(id);
	assert.equal(auth.account(), null);
	// almost over, and over
	assert.equal(auth.lend({ ...who, token: jwt(.5) }), null);
	auth.lend({ ...who, token: jwt(1.0005) });
	await new Promise(r => setTimeout(r, 2000));
	assert.equal(auth.account(), null);
	await assert.rejects(auth.player().then(p => { if (!p) throw Object.assign(new Error(), { code: 'SIGNIN' }); }), e => e.code === 'SIGNIN');
	auth.giveBack();
	assert.deepEqual(s.accounts, []);
	// a key that does not say how long it is good
	assert.ok(auth.lend({ ...who, token: 'something-else' }).until > Date.now() + 6 * 3600_000);
	auth.giveBack(true);
	assert.deepEqual(s.accounts, []);
	// an account of its own is better, and somebody who does not want this gets asked every time
	auth.keep({ uuid: id, name: 'Own', xuid: '', client: 'c', refresh: 'r', token: 'own', until: Date.now() + 1e6 });
	assert.equal(auth.lend(who), null);
	assert.equal((await auth.player()).token, 'own');
	auth.forget(id);
	s.settings.stay = false;
	assert.equal(auth.lend(who), null);
	s.settings.stay = true;
	Object.assign(auth.safe, { ready: () => false, seal: x => x, open: x => x });
});

test('what the project tells every launcher', async t => {
	let says = '{}';
	process.env.HOLLOW_TEST_NEWS = await serve(t, (q, r) => r.end(says));
	const s = state.load(), one = '22222222-2222-3333-4444-555555555555';
	s.settings.clientId = '';
	assert.deepEqual([['1.1.0', '1.0.9'], ['1.10.0', '1.9.9'], ['2.0.0', '1.9.9'], ['1.1.0', '1.1.0'], ['1.0.9', '1.1.0']].map(x => news.newer(...x)), [true, true, true, false, false]);
	for (const [text, version, client] of [['{}', null, ''], ['{"version":"99.0.0","clientId":""}', '99.0.0', ''], [`{"version":"0.0.1","clientId":"${one}"}`, null, one], ['{"version":"<b>","clientId":"https://x"}', null, ''], ['[]', null, ''], ['null', null, '']]) {
		says = text;
		await news.look();
		assert.deepEqual([news.update(), auth.clientId()], [version, client], text);
	}
	// where the cafe is, for everybody who has not typed in another address
	for (const [text, at] of [['{"cafe":"moved.example.net:25570"}', 'moved.example.net:25570'], ['{"cafe":"<b>"}', state.CAFE], ['{"cafe":{}}', state.CAFE], ['{"cafe":"moved.example.net"}', 'moved.example.net'], ['{}', state.CAFE]]) {
		says = text;
		await news.look();
		assert.deepEqual([state.usual(), state.cafe().address, launch.own().includes(`-Dhollow.cafe=${at}`)], [at, at, at !== state.CAFE], text);
	}
	says = 'not found';
	await assert.rejects(news.look());
	// Mojang says no: for a day PortableMC does it again, and another ID gets its own chance
	s.news = { version: '1.0.0', clientId: one };
	s.refused = { id: one, at: Date.now() - 1000 };
	assert.equal(auth.clientId(), '');
	s.refused.at -= 86400_000;
	assert.equal(auth.clientId(), one);
	s.refused = { id: 'other', at: Date.now() };
	assert.equal(auth.clientId(), one);
	s.refused = s.news = null;
});

/** Speaks to a desk like the starter does, or like somebody who should not be there. */
function visit(port, { word, name, args, ask = 'ab'.repeat(24) }) {
	return new Promise(done => {
		const c = tcp.connect(port, '127.0.0.1'), said = [];
		c.setEncoding('utf8').on('error', () => {}).on('close', () => done({ said: said.join(''), closed: true })).on('data', d => {
			said.push(d);
			if (said.length === 1) { c.write(`${word}\n${name}\n${args.map(a => `.${a.replaceAll('\\', '\\\\').replaceAll('\n', '\\n')}\n`).join('')}\n`); }
			else done({ said: said.join(''), socket: c });
		});
		c.write(`${ask}\n`);
	});
}

test('the way from the Minecraft Launcher to Hollow', async t => {
	const got = [], desk = new Desk((who, args, line) => { got.push([who, args]); if (args[0] === 'no') return false; if (args[0] === 'at once') line.runs(4242); setTimeout(() => line.end(), 60); return true; });
	t.after(() => desk.close());
	const p = state.create({ name: 'Desk', game: '26.3' }), file = path.join(paths.profileDir(p.id), '.hollow', 'desk');
	await desk.lay([p.id]);
	const [port, word, name] = fs.readFileSync(file, 'utf8').split('\n');
	assert.equal(name, p.id);
	if (process.platform !== 'win32') assert.equal(fs.statSync(file).mode & 0o777, 0o600);
	const args = ['--gameDir', 'C:\\Users\\nina\\new\\\\x', '', 'two\nlines', 'Pötato \\'];
	const yes = await visit(port, { word, name, args });
	assert.equal(yes.said, `${crypto.createHash('sha256').update(word + 'ab'.repeat(24)).digest('hex')}\n\n`);
	assert.deepEqual(got.pop(), [p.id, args]);
	yes.socket.destroy();
	// the waiting game runs before the answer is out, and the answer still comes first
	const quick = await visit(port, { word, name, args: ['at once'] });
	assert.match(quick.said, /^[0-9a-f]{64}\n\n4242\n$/);
	quick.socket.destroy();
	// a no, a wrong password, another profile, and noise
	assert.ok((await visit(port, { word, name, args: ['no'] })).closed);
	got.length = 0;
	for (const bad of [{ word: 'x'.repeat(48), name, args }, { word: '', name, args }, { word, name: '../other', args }, { word, name, args, ask: 'GET / HTTP/1.1' }]) assert.ok((await visit(port, bad)).closed);
	assert.deepEqual(got, []);
	desk.close();
	assert.equal(fs.existsSync(file), false);
	assert.ok((await visit(port, { word, name, args })).closed);
});

const java = ['java', '/usr/lib/jvm/java-25-openjdk-amd64/bin/java'].find(j => spawnSync(j, ['-version']).status === 0), jar = new URL('../assets/hollow-boot.jar', import.meta.url);

test('the starter itself', { skip: !java || !fs.existsSync(jar) }, async t => {
	const room = path.join(home, 'nights and days'), hollow = path.join(room, '.hollow'), classes = path.join(home, 'classes');
	fs.mkdirSync(hollow, { recursive: true });
	fs.mkdirSync(classes);
	fs.writeFileSync(path.join(classes, 'Game.java'), 'public class Game { public static void main(String[] a) { System.out.println("GAME " + String.join("|", a)); } }');
	assert.equal(spawnSync(java.replace(/java$/, 'javac'), ['-d', classes, path.join(classes, 'Game.java')]).status, 0);
	fs.writeFileSync(path.join(hollow, 'main'), 'Game\n');
	const run = (...args) => new Promise(done => execFile(java, ['-cp', [new URL(jar).pathname, classes].join(path.delimiter), 'dev.hollow.boot.Door', ...args], { cwd: room, env: { ...process.env, LC_ALL: 'C.UTF-8' } }, (e, out) => done({ code: e?.code || 0, out: out.trim() })));
	const args = ['--gameDir', 'C:\\Users\\nina\\new', '--name', 'Pötato', ''];
	// Hollow is closed: the game starts as it is, with the server somebody has clicked on
	fs.writeFileSync(path.join(hollow, 'join'), '.--server\n.cafe\\\\new\n\n');
	assert.deepEqual(await run(...args), { code: 0, out: `GAME ${args.join('|')}|--server|cafe\\new` });
	assert.equal(fs.existsSync(path.join(hollow, 'join')), false, 'it counts once');
	// Hollow is open
	const got = [], desk = new Desk((who, a, line) => { got.push(a); if (a.includes('no')) return false; line.runs(process.pid + 1e6); setTimeout(() => line.end(), 700); return true; });
	t.after(() => desk.close());
	const p = state.create({ name: 'Starter', game: '1.8.9', loader: 'none' });
	await desk.lay([p.id]);
	const file = path.join(paths.profileDir(p.id), '.hollow', 'desk'), here = path.join(hollow, 'desk');
	fs.copyFileSync(file, here);
	const begun = Date.now();
	assert.deepEqual(await run(...args), { code: 0, out: '[Hollow] Hollow starts the game' });
	assert.ok(Date.now() - begun > 700, 'it stays as long as the game does');
	assert.deepEqual(got.pop(), args);
	// Hollow is busy
	assert.equal((await run('no')).out, 'GAME no');
	// a file from yesterday, with somebody else at that address who takes whatever comes
	let heard = '';
	const other = tcp.createServer(c => c.on('error', () => {}).on('data', d => { heard += d; c.write('0'.repeat(64) + '\n\n'); }));
	await new Promise(ok => other.listen(0, '127.0.0.1', ok));
	t.after(() => other.close());
	fs.writeFileSync(here, `${other.address().port}\n${desk.word}\n${p.id}\n`);
	assert.equal((await run('--accessToken', 'secret')).out, 'GAME --accessToken|secret');
	assert.doesNotMatch(heard, /secret/);
	assert.ok(!heard.includes(desk.word));
	assert.ok(heard.length > 20);
	// nobody there, and nonsense
	for (const text of [`1\nx\n${p.id}\n`, 'x', '']) { fs.writeFileSync(here, text); assert.equal((await run('a')).out, 'GAME a'); }
});

test('who starts the game', async t => {
	const { Games, way } = await import('../src/main/games.js'), s = state.load(), games = new Games(() => {});
	t.after(() => games.close());
	Object.assign(s, { accounts: [], account: null, refused: null, news: null });
	Object.assign(s.settings, { clientId: '', way: 'auto', stay: true });
	const there = Boolean(official.find()), empty = path.join(home, 'no-helper'), brought = path.join(home, 'helper');
	t.after(() => { delete process.env.HOLLOW_HELPER; });
	// a virus scanner has taken PortableMC away: then the Minecraft Launcher has to do it
	process.env.HOLLOW_HELPER = empty;
	assert.deepEqual([auth.by(), way()], ['', there ? 'official' : 'none']);
	fs.mkdirSync(brought);
	for (const f of ['portablemc.exe', ...Object.keys(helper.FILES).map(helper.fileFor)]) fs.writeFileSync(path.join(brought, f), '');
	process.env.HOLLOW_HELPER = brought;
	assert.deepEqual([auth.by(), way()], ['helper', 'sign']);
	s.news = { version: '1.0.0', clientId: '22222222-2222-3333-4444-555555555555' };
	assert.deepEqual([auth.by(), way()], ['own', 'sign']);
	s.refused = { id: s.news.clientId, at: Date.now() };
	assert.deepEqual([auth.by(), way()], ['helper', 'sign'], 'not approved yet: PortableMC goes on doing it');
	s.settings.way = 'official';
	assert.equal(way(), there ? 'official' : 'sign');
	auth.lend({ name: 'Potato', uuid: id, xuid: '', token: jwt(24) });
	assert.equal(way(), 'direct');
	auth.giveBack(true);
	// what arrives from the Minecraft Launcher
	const p = state.create({ name: 'Arrives', game: '26.3' }), q = state.create({ name: 'Other', game: '26.3' }), args = ['--username', 'Potato', '--accessToken', jwt(24), '--uuid', id];
	games.runs.set(q.id, { profile: q.id, state: 'handed', begun: Date.now() });
	assert.equal(games.taken(p.id, [...args, '--demo'], {}), false);
	assert.equal(auth.account(), null, 'a demo is not a sign-in');
	assert.equal(games.taken('gone', args, {}), false);
	assert.equal(games.taken(p.id, args, {}), false, 'its files are not here yet, so the starter goes on');
	assert.equal(auth.account().name, 'Potato', 'but the next start is up to Hollow');
	Object.assign(s, { accounts: [], account: null, news: null });
	s.settings.way = 'auto';
});
