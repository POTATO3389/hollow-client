// node --test test/unit.mjs : the inner parts of the launcher. Needs no network and touches only a temporary folder.
import assert from 'node:assert/strict';
import { execFile, spawnSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import tcp from 'node:net';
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

const auth = await import('../src/engine/auth.js'), cafe = await import('../src/engine/cafe.js'), { Desk } = await import('../src/engine/desk.js'), launch = await import('../src/engine/launch.js'), mods = await import('../src/engine/mods.js'), nbt = await import('../src/engine/nbt.js'), net = await import('../src/engine/net.js'), news = await import('../src/engine/news.js'), official = await import('../src/engine/official.js'), paths = await import('../src/engine/paths.js'), state = await import('../src/engine/state.js'), versions = await import('../src/engine/versions.js'), worlds = await import('../src/engine/worlds.js'), { Zip } = await import('../src/engine/zip.js');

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
	assert.equal(state.cafe().address, state.CAFE);
	assert.ok(cafe.address(state.CAFE));
	assert.equal(JSON.parse(fs.readFileSync(new URL('../../hollow.json', import.meta.url), 'utf8')).cafe, state.CAFE);
	assert.ok(fs.readFileSync(new URL('../../README.md', import.meta.url), 'utf8').includes(`\`${state.CAFE}\``));
	// a launcher from before, with nothing or with a wrong guess, and one where the player has chosen
	const file = path.join(process.env.HOLLOW_HOME, 'launcher.json'), now = fs.existsSync(file) ? fs.readFileSync(file) : null;
	const as = async saved => { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, JSON.stringify(saved)); const m = await import(`../src/engine/state.js?${Math.random()}`); return { ...m.load(), at: m.cafe().address }; };
	for (const old of [{}, { v: 1 }, { v: 1, cafe: { address: '' } }, { v: 1, cafe: { address: '203.0.113.7', game: '26.3' } }, { v: 2, cafe: { address: 'play.potat-smp.net' } }, { v: 3, cafe: { address: 'play.potat-smp.net', game: '26.3' }, news: { version: '1.1.0', clientId: '' } }]) assert.deepEqual([(await as(old)).at, (await as(old)).v], [state.CAFE, 4]);
	for (const v of [2, 3, 4]) assert.equal((await as({ v, cafe: { address: 'new.example.net' } })).at, 'new.example.net');
	// from now on the project can say where it is, and whoever types in an old address again keeps it
	assert.equal((await as({ v: 4, news: { cafe: 'moved.example.net' } })).at, 'moved.example.net');
	assert.equal((await as({ v: 4, cafe: { address: 'mine.example.net' }, news: { cafe: 'moved.example.net' } })).at, 'mine.example.net');
	assert.equal((await as({ v: 4, cafe: { address: 'play.potat-smp.net' } })).at, 'play.potat-smp.net');
	// up to 1.0.2 the Minecraft Launcher started every game; since then that is a choice
	assert.equal((await as({ v: 2, settings: { way: 'official', sounds: false } })).settings.way, 'auto');
	assert.equal((await as({ v: 3, settings: { way: 'official' } })).settings.way, 'official');
	assert.equal((await as({ v: 2, settings: { sounds: false } })).settings.sounds, false);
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
	// once more, while it is still in the list
	c.address = 'newer.example.net';
	launch.carry(p);
	assert.deepEqual(ips(f), ['newer.example.net', 'mine.example.net']);
	c.address = '';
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
	// a server that has moved keeps its place, unless the entry is the player's own
	assert.equal(nbt.addServer(f, 'First', 'two.example.net', 'one.example.net'), true);
	assert.equal(nbt.addServer(f, 'Other', 'three.example.net', 'two.example.net'), true);
	assert.deepEqual(nbt.servers(f).map(s => `${s.name} ${s.ip}`), ['Other three.example.net', 'Cafe cafe.example.net:25565', 'First two.example.net']);
	// the player has added the new address already: one is enough
	assert.equal(nbt.addServer(f, 'Other', 'TWO.example.net', 'three.example.net'), true);
	assert.equal(nbt.addServer(f, 'Other', 'two.example.net', 'three.example.net'), false);
	assert.equal(nbt.addServer(f, 'First', 'two.example.net', 'Two.example.net'), false);
	assert.deepEqual(nbt.servers(f).map(s => s.name), ['Cafe', 'First']);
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
	assert.equal(official.knows(p), false, 'without the starter it is the plain version');
	// with the starter the click over there leads here, for versions without Fabric as well
	process.env.HOLLOW_BOOT = zip(path.join(home, 'boot.jar'), { x: 'y' });
	const q = state.create({ name: 'Plain', game: 'made-up', loader: 'none' }), json = paths.store('versions', q.game, `${q.game}.json`), base = { id: q.game, releaseTime: '2025-12-09T12:00:00+00:00', libraries: [] };
	const there = () => paths.readJson(paths.store('versions', `hollow-${q.id}`, `hollow-${q.id}.json`)), before = () => fs.readFileSync(list, 'utf8');
	for (const more of [{ mainClass: 'new.Main', arguments: { game: ['--username', '${auth_player_name}'], jvm: ['-cp', '${classpath}'] } }, { mainClass: 'old.Main', minecraftArguments: '${auth_player_name} ${auth_session}' }]) {
		paths.writeJson(json, { ...base, ...more });
		await official.teach(q);
		const v = there();
		assert.deepEqual([v.inheritsFrom, v.mainClass, v.libraries, v.minecraftArguments], [q.game, 'dev.hollow.boot.Door', [{ name: 'dev.hollow:boot:0.1.0' }], more.minecraftArguments]);
		assert.equal(fs.readFileSync(path.join(paths.profileDir(q.id), '.hollow', 'main'), 'utf8').trim(), more.mainClass);
	}
	assert.equal(paths.readJson(list).profiles[`hollow-${q.id}`].lastVersionId, `hollow-${q.id}`);
	assert.equal(official.knows(q), true);
	// while it is open nothing is written, and nothing has to be if it knows enough for a start
	const was = before();
	state.change(q.id, { memory: 7 });
	await official.teach(q, { open: true });
	paths.writeJson(json, { ...base, mainClass: 'new.Main', arguments: { game: [], jvm: [] } });
	await assert.rejects(official.teach(q, { open: true }), e => e.code === 'OPEN');
	assert.equal(before(), was);
	official.untill(q);
	assert.equal(official.knows(q), false);
	delete process.env.HOLLOW_BOOT;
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

const jwt = (hours, more = {}) => ['{"alg":"none"}', JSON.stringify({ exp: Math.floor(Date.now() / 1000 + hours * 3600), ...more }), 'secret-signature'].map(x => Buffer.from(x).toString('base64url')).join('.');
const id = '11111111222233334444555555555555';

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
	// Mojang says no: for a day the Minecraft Launcher signs people in, and another ID gets its own chance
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
	const there = Boolean(official.find());
	assert.equal(way(), there ? 'official' : 'none');
	s.news = { version: '1.0.0', clientId: '22222222-2222-3333-4444-555555555555' };
	assert.equal(way(), 'sign');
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
