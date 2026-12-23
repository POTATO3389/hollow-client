// node --test test/unit.mjs : the inner parts of the launcher. Needs no network and touches only a temporary folder.
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import test, { after } from 'node:test';
import zlib from 'node:zlib';

const home = fs.mkdtempSync(path.join(os.tmpdir(), 'hollow-test-'));
process.env.HOLLOW_HOME = path.join(home, 'hollow');
process.env.HOLLOW_MINECRAFT = path.join(home, 'minecraft');
fs.mkdirSync(process.env.HOLLOW_MINECRAFT);
after(() => fs.rmSync(home, { recursive: true, force: true }));

/** A small web server for one test. */
async function serve(t, answer) {
	const s = http.createServer(async (q, r) => { let b = ''; for await (const c of q) b += c; answer(q, r, b); });
	await new Promise(ok => s.listen(0, '127.0.0.1', ok));
	t.after(() => { s.closeAllConnections(); s.close(); });
	return `http://127.0.0.1:${s.address().port}`;
}

/** Writes a zip file: { name: text }. */
function zip(file, entries) {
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

const auth = await import('../src/engine/auth.js'), cafe = await import('../src/engine/cafe.js'), launch = await import('../src/engine/launch.js'), mods = await import('../src/engine/mods.js'), nbt = await import('../src/engine/nbt.js'), net = await import('../src/engine/net.js'), official = await import('../src/engine/official.js'), paths = await import('../src/engine/paths.js'), state = await import('../src/engine/state.js'), versions = await import('../src/engine/versions.js'), worlds = await import('../src/engine/worlds.js'), { Zip } = await import('../src/engine/zip.js');

test('profiles get a folder name every system can use', () => {
	const id = name => state.create({ name, game: '26.3' }).id;
	assert.equal(id('Potato’s Cafe!'), 'potato-s-cafe');
	assert.equal(id('Potato’s Cafe?'), 'potato-s-cafe-2');
	assert.equal(id('../../etc'), 'etc');
	assert.equal(id('CON'), 'my-con');
	assert.equal(id('nul.txt'), 'my-nul.txt');
	assert.equal(id('ポテト'), 'profile');
	assert.doesNotMatch(id('a very long name that ends right at . a dot'), /[-.]$/);
});

test('Mojang’s rules pick the right system', () => {
	const win = { os: 'windows', arch: 'x86_64', version: '10.0.26100' }, mac = { os: 'osx', arch: 'arm64', version: '15.1' };
	const notMac = [{ action: 'allow' }, { action: 'disallow', os: { name: 'osx' } }];
	assert.equal(versions.allowed(notMac, win), true);
	assert.equal(versions.allowed(notMac, mac), false);
	assert.equal(versions.allowed([{ action: 'allow', os: { name: 'osx' } }], win), false);
	assert.equal(versions.allowed([{ action: 'allow', features: { is_demo_user: true } }], win), false);
	assert.equal(versions.allowed([{ action: 'allow', features: { is_demo_user: true } }], win, { is_demo_user: true }), true);
	const v = { libraries: [{ name: 'org.lwjgl:lwjgl:3.3.3:natives-windows', url: 'https://x/' }, { name: 'org.lwjgl:lwjgl:3.3.3:natives-windows-arm64', url: 'https://x/' }, { name: 'org.lwjgl:lwjgl:3.3.3:natives-macos-arm64', url: 'https://x/', rules: [{ action: 'allow', os: { name: 'osx' } }] }] };
	assert.deepEqual(versions.libraries(v, win).classpath.map(f => path.basename(f)), ['lwjgl-3.3.3-natives-windows.jar']);
});

test('library names become paths, and none leaves its folder', () => {
	assert.equal(versions.maven('a.b:c:1.0:natives@zip'), 'a/b/c/1.0/c-1.0-natives.zip');
	assert.throws(() => versions.libraries({ libraries: [{ name: 'x:y:1', downloads: { artifact: { path: '../../evil.jar', url: 'https://x/' } } }] }), /Refused/);
	assert.throws(() => paths.inside('/a/b', '../c'), /Refused/);
	assert.throws(() => paths.inside('/a/b', '/etc/passwd'), /Refused/);
});

test('one version number everywhere', async () => {
	const { VERSION } = await import('../src/engine/net.js'), at = f => fs.readFileSync(new URL(`../${f}`, import.meta.url), 'utf8');
	assert.equal(JSON.parse(at('package.json')).version, VERSION);
	assert.match(at('../client/gradle.properties'), new RegExp(`^version=${VERSION.replaceAll('.', '\\.')}$`, 'm'));
});

test('everybody knows where the cafe is', async () => {
	const state = await import('../src/engine/state.js'), java = fs.readFileSync(new URL('../../client/src/main/java/dev/hollow/cafe/Cafe.java', import.meta.url), 'utf8');
	assert.equal(/ADDRESS = "(.+)"/.exec(java)[1], state.CAFE);
	assert.equal(state.load().cafe.address, state.CAFE);
	assert.ok(cafe.address(state.CAFE));
	// a launcher from before, with nothing or with a wrong guess, and one where the player has chosen
	const file = path.join(process.env.HOLLOW_HOME, 'launcher.json'), now = fs.existsSync(file) ? fs.readFileSync(file) : null;
	const as = async saved => { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, JSON.stringify(saved)); return (await import(`../src/engine/state.js?${Math.random()}`)).load(); };
	for (const old of [{}, { v: 1 }, { v: 1, cafe: { address: '' } }, { v: 1, cafe: { address: '203.0.113.7', game: '26.3' } }]) assert.deepEqual([(await as(old)).cafe.address, (await as(old)).v], [state.CAFE, 2]);
	assert.equal((await as({ v: 2, cafe: { address: 'new.example.net' } })).cafe.address, 'new.example.net');
	now ? fs.writeFileSync(file, now) : fs.rmSync(file);
});

test('the cafe is in the server list of every profile, until somebody takes it out', async () => {
	const state = await import('../src/engine/state.js'), { profileDir } = await import('../src/engine/paths.js'), c = state.load().cafe;
	const p = state.create({ name: 'List', game: '26.3' }), q = state.create({ name: 'List', game: '1.21.11' }), f = path.join(profileDir(p.id), 'servers.dat'), g = path.join(profileDir(q.id), 'servers.dat'), old = path.join(process.env.HOLLOW_MINECRAFT, 'servers.dat');
	const at = (file, s) => fs.utimesSync(file, new Date(Date.now() + s * 1000), new Date(Date.now() + s * 1000)), ips = file => nbt.servers(file).map(s => s.ip);
	nbt.addServer(old, 'Mine', 'mine.example.net');
	at(old, -900);
	launch.carry(p);
	assert.deepEqual(nbt.servers(f), [{ name: "Potato's Cafe", ip: state.CAFE }, { name: 'Mine', ip: 'mine.example.net' }]);
	assert.deepEqual(ips(old), ['mine.example.net'], 'the normal Minecraft stays as it is');
	// taken out by the player
	fs.copyFileSync(old, f);
	launch.carry(p);
	assert.deepEqual(ips(f), ['mine.example.net']);
	// the server moves
	c.address = 'new.example.net';
	launch.carry(p);
	assert.deepEqual(ips(f), ['new.example.net', 'mine.example.net']);
	assert.ok(launch.own().includes('-Dhollow.cafe=new.example.net'));
	c.address = state.CAFE;
	assert.ok(!launch.own().some(a => a.startsWith('-Dhollow.cafe')));
	// a list that is broken does not keep the game from starting
	fs.rmSync(f);
	fs.rmSync(old);
	fs.mkdirSync(profileDir(q.id), { recursive: true });
	fs.writeFileSync(g, 'broken');
	launch.carry(q);
	assert.equal(fs.readFileSync(g, 'utf8'), 'broken');
	for (const x of [p, q]) fs.rmSync(profileDir(x.id), { recursive: true, force: true });
	state.load().profiles = state.load().profiles.filter(x => x !== p && x !== q);
	state.load().current = state.load().profiles[0]?.id || null;
});

test('the version a server names', () => {
	for (const [says, want] of [['Paper 26.3', '26.3'], ['Purpur 26.4.1', '26.4.1'], ['26.3', '26.3'], ['Velocity 1.7.2-26.3', null], ['BungeeCord 1.8.x-1.21.x', null], ['1.21.x', null], ['1.8 - 26', null], ['Maintenance', null], ['', null], [undefined, null]]) assert.equal(cafe.game(says), want, says);
});

test('server addresses', () => {
	assert.deepEqual(cafe.address(' play.example.net '), { host: 'play.example.net', port: null, text: 'play.example.net' });
	assert.equal(cafe.address('https://play.example.net:25570/join').port, 25570);
	for (const bad of ['', 'two words', 'a:99999', '-Dx=1 --foo', 'a;b', '$(x)']) assert.equal(cafe.address(bad), null, bad);
});

test('version rules of mods', () => {
	for (const [rule, game, want] of [['>=1.21.9 <26', '1.21.11', true], ['>=1.21.9 <26', '26.3', false], ['1.21.x', '1.21.4', true], ['~26.3', '26.3', true], ['~26.3', '26.4.1', false], [['1.20', '26.3'], '26.3', true], ['*', '26.3', null], ['>=26', '26w40a', null]]) assert.equal(mods.fits(rule, game), want, `${rule} for ${game}`);
});

test('Java arguments', () => {
	assert.deepEqual(launch.split(`-Da="b c" 'd e' -Xmx2G it's`), ['-Da=b c', 'd e', '-Xmx2G', "it's"]);
	assert.ok(launch.tune(21, { memory: 4 }, 16, 8).includes('-Xmx4096M'));
	assert.ok(launch.tune(21, {}, 16, 8).includes('-XX:+UseZGC'));
	assert.ok(launch.tune(8, {}, 16, 8).includes('-XX:+UseG1GC'));
	assert.equal(launch.tune(21, { args: '-Xmx9G' }, 16, 8).filter(a => a.startsWith('-Xmx')).length, 1);
});

test('joining a server or a world', () => {
	assert.deepEqual(launch.joining({ quick: true }, { server: 'a.b:25570' }), ['--quickPlayMultiplayer', 'a.b:25570']);
	assert.deepEqual(launch.joining({ quick: false }, { server: 'a.b' }), ['--server', 'a.b', '--port', '25565']);
	assert.deepEqual(launch.joining({ quick: true }, { world: 'My world' }), ['--quickPlaySingleplayer', 'My world']);
	assert.deepEqual(launch.joining({ quick: false }, { world: 'My world' }), []);
});

test('the words of a game, new and old', () => {
	const out = [], read = launch.reader(l => out.push(l));
	read('[12:00:01] [Render thread/WARN]: Careful\n[12:00:02] [main/INFO] (FabricLoader) Loa');
	read('ding\n<log4j:Event logger="a" timestamp="1700000000000" level="ERROR" thread="Client thread">\n\t<log4j:Message><![CDATA[Oh no]]></log4j:Message>\n</log4j:Event>\n');
	assert.deepEqual(out.map(l => [l.level, l.from, l.text]), [['WARN', 'Render thread', 'Careful'], ['INFO', 'FabricLoader', 'Loading'], ['ERROR', 'Client thread', 'Oh no']]);
});

test('crashes in plain words', () => {
	const why = (...t) => launch.explain(t.map(text => ({ text })), home, Date.now(), 1, id => ({ zoomer: 'Zoomer' })[id] || id);
	assert.equal(why(`- Mod 'Iris' (iris) 1.10 requires version 0.9 or later of sodium, which is missing!`).more[0], 'Iris needs sodium');
	assert.equal(why(`Could not execute entrypoint stage 'main' due to errors, provided by 'zoomer' at 'a.B'!`).title, 'The mod "Zoomer" crashed');
	assert.match(why('java.lang.OutOfMemoryError: Java heap space').title, /memory/);
	assert.match(why('# C  [nvoglv64.dll+0x1234]').hint, /graphics driver/);
	assert.match(why('nothing special').hint, /code 1/);
});

test('the server list keeps what is in it', () => {
	const f = path.join(home, 'servers.dat');
	assert.equal(nbt.addServer(f, 'First', 'one.example.net'), true);
	assert.equal(nbt.addServer(f, 'Cafe', 'cafe.example.net:25565'), true);
	assert.equal(nbt.addServer(f, 'Cafe again', 'CAFE.example.net'), false);
	assert.deepEqual(nbt.servers(f), [{ name: 'Cafe', ip: 'cafe.example.net:25565' }, { name: 'First', ip: 'one.example.net' }]);
	const all = nbt.parse(fs.readFileSync(f));
	assert.deepEqual(nbt.parse(nbt.build(all)), all);
});

test('zip files: reading, and nothing lands outside', () => {
	const f = zip(path.join(home, 'a.jar'), { 'fabric.mod.json': '{"id":"x"}', '../evil.txt': 'no', 'dir/b.txt': 'yes' }), z = new Zip(f);
	assert.equal(z.json('fabric.mod.json').id, 'x');
	assert.throws(() => z.unpack(path.join(home, 'out')), /Refused/);
	z.close();
	assert.equal(fs.existsSync(path.join(home, 'evil.txt')), false);
	fs.writeFileSync(path.join(home, 'no.zip'), 'nothing');
	assert.throws(() => new Zip(path.join(home, 'no.zip')), /not a zip/);
});

test('downloads are checked, and tried again when they break', async t => {
	const body = 'hello hollow', sha1 = crypto.createHash('sha1').update(body).digest('hex');
	let n = 0;
	const url = await serve(t, (q, r) => { n++; if (q.url === '/late' && n < 3) { r.writeHead(503); return r.end(); } r.end(q.url === '/wrong' ? 'hello forgery' : body); });
	const file = path.join(home, 'dl', 'x');
	await net.download([{ url: `${url}/late`, path: file, sha1, size: body.length }]);
	assert.equal(fs.readFileSync(file, 'utf8'), body);
	await assert.rejects(net.download([{ url: `${url}/wrong`, path: `${file}2`, sha1, size: 13 }], {}), /damaged/);
	assert.equal(fs.existsSync(`${file}2`), false);
	assert.deepEqual(fs.readdirSync(path.dirname(file)), ['x']);
});

test('worlds are shared through links, and never deleted with a profile', () => {
	const p = state.create({ name: 'Links', game: '26.3' }), dir = paths.profileDir(p.id), world = path.join(paths.minecraft, 'saves', 'World');
	fs.mkdirSync(world, { recursive: true });
	fs.writeFileSync(path.join(world, 'level.dat'), 'x');
	launch.link(p);
	assert.ok(fs.existsSync(path.join(dir, 'saves', 'World', 'level.dat')));
	assert.deepEqual(worlds.worlds(p), []); // not a real world, and no reason to stumble
	p.share = false;
	launch.link(p);
	assert.equal(fs.existsSync(path.join(dir, 'saves', 'World')), false);
	assert.ok(fs.existsSync(world));
	fs.mkdirSync(path.join(dir, 'saves', 'Own'));
	p.share = true;
	launch.link(p);
	assert.ok(fs.existsSync(path.join(dir, 'saves', 'Own')), 'a folder with something in it stays');
});

test('mods: reading, switching off and removing', () => {
	const p = state.create({ name: 'Mods', game: '26.3' }), jar = zip(path.join(home, 'drop', 'zoomer-1.0.jar'), { 'fabric.mod.json': JSON.stringify({ schemaVersion: 1, id: 'zoomer', name: 'Zoomer', version: '1.0', depends: { sodium: '*' } }) });
	mods.bring(p, [jar]);
	let [m] = mods.list(p);
	assert.deepEqual([m.name, m.id, m.version, m.on, m.needsIds], ['Zoomer', 'zoomer', '1.0', true, ['sodium']]);
	mods.toggle(p, 'mod', m.file, false);
	[m] = mods.list(p);
	assert.equal(m.on, false);
	assert.ok(fs.existsSync(path.join(paths.profileDir(p.id), 'mods', 'zoomer-1.0.jar.disabled')));
	assert.throws(() => mods.remove(p, 'mod', '../../../launcher.json'));
	mods.remove(p, 'mod', m.file);
	assert.deepEqual(mods.list(p), []);
});

test('the official launcher learns a profile without losing its own', async () => {
	const list = path.join(paths.minecraft, 'launcher_profiles.json');
	fs.writeFileSync(list, JSON.stringify({ profiles: { mine: { name: 'Mine', lastVersionId: '1.8.9' } }, settings: { keepLauncherOpen: true }, version: 3 }));
	const p = state.create({ name: 'Plain', game: '1.21.11', loader: 'none' });
	paths.writeJson(paths.store('versions', '1.21.11', '1.21.11.json'), { id: '1.21.11', type: 'release', releaseTime: '2025-12-09T12:00:00+00:00', javaVersion: { majorVersion: 21 }, libraries: [], downloads: {} });
	try {
		await official.teach(p);
	} catch (e) {
		if (/ENOTFOUND|EAI_AGAIN|ECONN|403|fetch|answer/.test(e.message)) return; // needs Mojang's list once
		throw e;
	}
	const j = JSON.parse(fs.readFileSync(list, 'utf8'));
	assert.equal(j.profiles.mine.name, 'Mine');
	assert.equal(j.settings.keepLauncherOpen, true);
	assert.equal(j.profiles[`hollow-${p.id}`].lastVersionId, '1.21.11');
	official.untill(p);
	assert.deepEqual(Object.keys(JSON.parse(fs.readFileSync(list, 'utf8')).profiles), ['mine']);
	fs.writeFileSync(list, '{ broken');
	await assert.rejects(official.teach(p), /cannot be read/);
	assert.equal(fs.readFileSync(list, 'utf8'), '{ broken');
});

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
