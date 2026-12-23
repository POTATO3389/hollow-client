import { spawn } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import * as cafe from './cafe.js';
import * as fabric from './fabric.js';
import * as java from './java.js';
import { download, VERSION } from './net.js';
import { WIN, at, ensure, minecraft, profileDir, readJson, shared, store, write, writeJson } from './paths.js';
import * as state from './state.js';
import * as versions from './versions.js';
import { Zip } from './zip.js';

const PLAN = 7;
const BOOT = 'dev/hollow/boot/0.1.0/boot-0.1.0.jar';
const GB = 1024 ** 3;

/** Memory for the game, when nobody has chosen an amount: enough for a modded game, never more than the computer can spare. */
export function autoMemory(total = os.totalmem() / GB) {
	return total < 5 ? 1.5 : total < 7 ? 2 : total < 10 ? 3 : total < 14 ? 4 : total < 20 ? 5 : 6;
}

/** The arguments for Java itself. */
export function tune(major, { memory = 0, args = '' } = {}, total = os.totalmem() / GB, cores = os.cpus().length) {
	const own = split(args), has = re => own.some(a => re.test(a));
	const mb = Math.round((memory || Math.min(autoMemory(total), major <= 8 ? 3 : 64)) * 1024), out = [];
	if (!has(/^-Xmx/)) out.push(`-Xmx${mb}M`);
	// starting small costs no time and keeps the waiting game light
	if (!has(/^-Xms/)) out.push(`-Xms${Math.min(mb, 256)}M`);
	if (!has(/^-XX:\+Use\w+GC$/)) {
		// short pauses instead of the last bit of throughput, as long as there are cores for it
		if (major >= 21 && total >= 11 && cores >= 6) out.push('-XX:+UseZGC', ...(major < 23 ? ['-XX:+ZGenerational'] : []));
		else out.push('-XX:+UnlockExperimentalVMOptions', '-XX:+UseG1GC', '-XX:G1NewSizePercent=20', '-XX:G1ReservePercent=20', '-XX:MaxGCPauseMillis=50', '-XX:G1HeapRegionSize=16M');
	}
	if (major >= 25 && !has(/CompactObjectHeaders/)) out.push('-XX:+UseCompactObjectHeaders');
	if (major >= 21 && !has(/StringDeduplication/)) out.push('-XX:+UseStringDeduplication');
	return [...out, ...own];
}

/** Splits a line of arguments; quotes keep spaces together. */
export function split(line) {
	return [...String(line || '').matchAll(/(?:"[^"]*"|'[^']*'|\S)+/g)].map(m => m[0].replace(/"([^"]*)"|'([^']*)'/g, (all, a, b) => a ?? b));
}

export const dirOf = p => profileDir(p.id);

const LINKS = ['saves', 'resourcepacks', 'shaderpacks', 'screenshots'];

/** Lets a profile use the worlds and packs of the normal Minecraft folder, or gives it its own. */
export function link(p) {
	const dir = ensure(profileDir(p.id)), share = p.share ?? state.load().settings.share;
	for (const name of LINKS) {
		const mine = path.join(dir, name), theirs = store(name);
		let kind = null;
		try { kind = fs.lstatSync(mine).isSymbolicLink() ? 'link' : 'folder'; } catch { /* nothing there */ }
		if (share && !kind) {
			ensure(theirs);
			try { fs.symlinkSync(theirs, mine, WIN ? 'junction' : 'dir'); } catch { ensure(mine); }
		} else if (share && kind === 'folder' && !fs.readdirSync(mine).length) {
			ensure(theirs);
			fs.rmdirSync(mine);
			try { fs.symlinkSync(theirs, mine, WIN ? 'junction' : 'dir'); } catch { ensure(mine); }
		} else if (!share && kind === 'link') {
			fs.unlinkSync(mine);
			ensure(mine);
		} else if (!share) ensure(mine);
	}
}

const time = f => { try { return fs.statSync(f).mtimeMs; } catch { return 0; } };

/** Key bindings and the server list follow the player from one profile to the next. */
export function carry(p) {
	const dir = ensure(profileDir(p.id)), others = [minecraft, ...state.load().profiles.filter(o => o.id !== p.id).map(o => profileDir(o.id))];
	const newest = name => others.map(d => path.join(d, name)).filter(f => time(f)).sort((a, b) => time(b) - time(a))[0];
	const options = path.join(dir, 'options.txt');
	if (!fs.existsSync(options)) {
		const from = newest('options.txt');
		if (from) fs.copyFileSync(from, options);
		else fs.writeFileSync(options, 'onboardAccessibility:false\ntutorialStep:none\nguiScale:0\n');
	}
	const servers = path.join(dir, 'servers.dat'), from = newest('servers.dat');
	if (from && time(from) > time(servers)) {
		fs.copyFileSync(from, servers);
		// the list of the normal Minecraft does not know the cafe
		if (path.dirname(from) === minecraft) state.change(p.id, { listed: null });
	}
	cafe.list(p);
}

/** Hollow's starter, next to the other libraries. Returns its place, or null while the launcher runs without it. */
export function boot() {
	const from = process.env.HOLLOW_BOOT || path.join(process.resourcesPath || '', 'hollow-boot.jar'), to = store('libraries', BOOT);
	if (!fs.existsSync(from)) return null;
	if (!fs.existsSync(to) || !fs.readFileSync(to).equals(fs.readFileSync(from))) { ensure(path.dirname(to)); fs.copyFileSync(from, to); }
	return to;
}

const stamp = f => { try { const s = fs.statSync(f); return `${s.size}:${Math.round(s.mtimeMs)}`; } catch { return ''; } };

function key(p) {
	const { settings: s, cafe: c } = state.load();
	return state.fingerprint(PLAN, minecraft, p.game, p.loader, p.loaderVersion, p.memory || s.memory, p.args, s.args, p.share ?? s.share, c.address);
}

/** The plan of the last start, if nothing it depends on has changed. This is what makes the second start quick. */
export function ready(p) {
	const plan = readJson(state.plans(p.id));
	if (!plan || plan.v !== PLAN || plan.key !== key(p)) return null;
	return plan.stamps.every(([f, s]) => stamp(f) === s) ? plan : null;
}

/**
 * Brings everything a profile needs to this computer and writes down how to start it.
 * tell({ text, done, total }) reports what is happening.
 */
export async function prepare(p, { tell = () => {}, signal, deep = false } = {}) {
	tell({ text: 'Looking up the version' });
	const [base, child] = await Promise.all([versions.describe(p.game), p.loader === 'fabric' ? fabric.describe(p.game, p.loaderVersion) : null]);
	const v = versions.merge(base, child), pc = versions.chip(base), libs = versions.libraries(v, pc), jar = versions.jar(base);
	const [assets, rt] = await Promise.all([versions.assets(base), java.runtime(base, pc)]);
	const files = [jar, ...libs.files, ...rt.files];
	const modern = (v.releaseTime || '') >= '2021-12-10' && rt.major >= 17;
	const log = v.logging?.client;
	let config = null;
	if (log && !modern) {
		// older versions need Mojang's log settings: they close the Log4Shell hole
		config = store('assets', 'log_configs', log.file.id);
		files.push({ path: config, url: log.file.url, sha1: log.file.sha1, size: log.file.size });
	}
	await download([...files, ...assets.files], { signal, deep, onProgress: q => tell({ text: q.done > q.total * 0.98 ? 'Almost there' : 'Downloading Minecraft', ...q }) });
	tell({ text: 'Setting things up' });
	rt.done();
	const dir = ensure(profileDir(p.id));
	link(p);
	carry(p);
	const natives = ensure(at('natives', `${p.game}-${pc.arch}`));
	for (const s of ['java', 'jna', 'lwjgl', 'netty']) ensure(path.join(natives, s));
	for (const n of libs.natives) Zip.with(n.file, z => z.unpack(natives, name => n.skip.some(s => name.startsWith(s)) || fs.existsSync(path.join(natives, name)) ? null : name));
	const legacy = await versions.layOut(assets, dir);
	const s = state.load().settings;
	const fill = { natives_directory: natives, launcher_name: 'hollow', launcher_version: VERSION, classpath: [...libs.classpath, jar.path].join(path.delimiter), classpath_separator: path.delimiter, library_directory: store('libraries'), version_name: p.loader === 'fabric' ? `${p.game}-hollow` : p.game, game_directory: dir, assets_root: store('assets'), assets_index_name: assets.id, game_assets: legacy || store('assets'), version_type: 'Hollow', user_type: 'msa', user_properties: '{}' };
	const put = a => a.replace(/\$\{([^}]+)\}/g, (all, k) => fill[k] ?? all);
	const jvm = [
		...tune(rt.major, { memory: p.memory || s.memory, args: `${s.args} ${p.args}` }),
		...(pc.os === 'osx' ? ['-Xdock:name=Hollow Client'] : []),
		...(config ? [log.argument.replace('${path}', config)] : []),
		...own(),
		// Fabric's own window would keep a broken game open; the launcher says what is wrong
		...(p.loader === 'fabric' ? ['-Dfabric.noGui=true'] : []),
		...(v.arguments?.jvm ? versions.list(v.arguments.jvm, pc) : [...(pc.os === 'windows' ? ['-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump'] : []), '-Djava.library.path=${natives_directory}', '-Dminecraft.launcher.brand=${launcher_name}', '-Dminecraft.launcher.version=${launcher_version}', '-cp', '${classpath}', ...versions.list(child?.arguments?.jvm, pc)]).map(put),
	];
	const starter = p.loader === 'fabric' ? boot() : null;
	if (starter) jvm[jvm.indexOf('-cp') + 1] += path.delimiter + starter;
	const quick = JSON.stringify(v.arguments?.game || []).includes('quickPlayMultiplayer');
	const game = (v.arguments?.game ? versions.list(v.arguments.game, pc, { has_quick_plays_support: quick }) : split(v.minecraftArguments)).map(put);
	const plan = {
		v: PLAN, key: key(p), made: Date.now(), game: p.game, major: rt.major, java: rt.path, jvm, main: starter ? 'dev.hollow.boot.Boot' : v.mainClass, starter: Boolean(starter), args: game, cwd: dir, quick, xml: Boolean(config),
		stamps: [rt.path, jar.path, ...libs.classpath, ...(starter ? [starter] : [])].map(f => [f, stamp(f)]),
	};
	writeJson(state.plans(p.id), plan);
	return plan;
}

/** What the launcher tells Hollow inside of the game. */
export function own() {
	const { address } = state.load().cafe;
	return [`-Dhollow.home=${ensure(shared())}`, ...(address !== state.CAFE ? [`-Dhollow.cafe=${address}`] : [])];
}

/** Changes as soon as a mod is added, removed, updated or switched off. */
export function modsKey(p) {
	const dir = path.join(profileDir(p.id), 'mods');
	try { return state.fingerprint(p.game, fs.readdirSync(dir).filter(f => f.endsWith('.jar')).sort().map(f => [f, stamp(path.join(dir, f))])); } catch { return state.fingerprint(p.game); }
}

const notes = (p, name) => path.join(profileDir(p.id), '.hollow', name);

/** Turns Java's record of loaded classes into the list for the next warm start. */
export function learn(p) {
	const log = notes(p, 'classes.log');
	let text;
	try { text = fs.readFileSync(log, 'latin1'); } catch { return false; }
	fs.rmSync(log, { force: true });
	const names = new Set();
	for (const [, name, source] of text.matchAll(/^\[[^\]]*\] ([\w.$]+) source: (\S+)/gm)) {
		if (source.startsWith('jrt:') || source.startsWith('shared') || /^(java|jdk|sun|dev\.hollow\.boot)\.|\$\$Lambda|LambdaForm|\$Proxy|HiddenClass|^org\.spongepowered\.asm\.synthetic/.test(name)) continue;
		names.add(name);
	}
	if (names.size < 2000) return false;
	write(notes(p, 'classes.txt'), [...names].join('\n') + '\n');
	write(notes(p, 'classes.key'), modsKey(p));
	return true;
}

const learnt = p => { try { return fs.readFileSync(notes(p, 'classes.key'), 'utf8') === modsKey(p); } catch { return false; } };

/** The arguments that lead straight into a server or a world. */
export function joining(plan, join) {
	if (join?.server) {
		if (plan.quick) return ['--quickPlayMultiplayer', join.server];
		const [, host, port] = /^(.*?)(?::(\d+))?$/.exec(join.server);
		return ['--server', host, '--port', port || '25565'];
	}
	return join?.world && plan.quick ? ['--quickPlaySingleplayer', join.world] : [];
}

const joinNote = p => notes(p, 'join');

/** Leaves the wish where the starter finds it, for a start by the official launcher. */
export function leave(p, plan, join) {
	const args = joining(plan, join);
	if (args.length) write(joinNote(p), args.map(escape).join('\n') + '\n\n');
	else fs.rmSync(joinNote(p), { force: true });
}

/** Finishes the arguments for one start. who: { name, uuid, token, xuid }, join: { server } or { world }. */
export function command(plan, who, join = null, settings = state.load().settings) {
	const now = Date.now(), id = who.uuid.replaceAll('-', '');
	const fill = { auth_player_name: who.name, auth_uuid: id, auth_access_token: who.token || '0', auth_session: who.token ? `token:${who.token}:${id}` : '-', clientid: '', auth_xuid: who.xuid || '', quickPlayPath: path.join('quickPlay', 'java', `${now}.json`) };
	const args = plan.args.map(a => a.replace(/\$\{([^}]+)\}/g, (all, k) => fill[k] ?? all));
	if (settings.fullscreen) args.push('--fullscreen');
	else if (settings.width && settings.height) args.push('--width', String(settings.width), '--height', String(settings.height));
	args.push(...joining(plan, join));
	if (who.demo) args.push('--demo');
	return { file: plan.java, jvm: plan.jvm, main: plan.main, game: args, args: [...plan.jvm, plan.main, ...args] };
}

/** Windows laptops give Java the slow graphics chip unless they are told otherwise. */
export function fastGraphics(exe) {
	if (!WIN || !state.load().settings.gpu) return;
	spawn('reg', ['add', 'HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences', '/v', exe, '/t', 'REG_SZ', '/d', 'GpuPreference=2;', '/f'], { windowsHide: true, stdio: 'ignore' }).on('error', () => {});
}

/** Turns the game's output into lines of { time, level, from, text }. */
export function reader(emit) {
	let rest = '', event = null;
	const plain = line => {
		const m = /^\[(\d\d:\d\d:\d\d)\] \[([^\]]*?)\/(\w+)\]:? ?(?:\(([^)]*)\) )?(.*)$/.exec(line);
		if (m) emit({ time: m[1], from: m[4] || m[2], level: m[3], text: m[5] });
		else if (line.trim()) emit({ text: line });
	};
	return chunk => {
		rest += chunk;
		const lines = rest.split(/\r?\n/);
		rest = lines.pop();
		if (rest.length > 1 << 20) rest = '';
		for (const line of lines) {
			if (event) {
				event.body += `${line}\n`;
				if (!line.includes('</log4j:Event>')) continue;
				const t = /<log4j:Message><!\[CDATA\[([\s\S]*?)\]\]><\/log4j:Message>/.exec(event.body), x = /<log4j:Throwable><!\[CDATA\[([\s\S]*?)\]\]><\/log4j:Throwable>/.exec(event.body);
				emit({ time: new Date(event.at).toTimeString().slice(0, 8), level: event.level, from: event.from, text: (t?.[1] || '') + (x ? `\n${x[1]}` : '') });
				event = null;
			} else if (line.includes('<log4j:Event')) {
				const a = n => new RegExp(`${n}="([^"]*)"`).exec(line)?.[1];
				event = { at: Number(a('timestamp')) || Date.now(), level: a('level'), from: a('thread'), body: '' };
			} else plain(line);
		}
	};
}

function environment() {
	const env = { ...process.env };
	for (const k of ['ELECTRON_RUN_AS_NODE', 'NODE_OPTIONS', 'JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS']) if (!process.env.HOLLOW_KEEP_ENV) delete env[k];
	return env;
}

// Hollow says so itself. Without it the menu is there once its pictures or the sound are; versions before 1.13 only name their graphics library.
const READY = /\[Hollow\] ready|Created: \d+x\d+x\d+ .*gui\.png-atlas|Sound engine started|Starting up SoundSystem|SoundSystem Author/i;

/** Listens to a running game. */
function follow(child, who, begun, { onLine = () => {}, onReady = () => {}, onExit = () => {} }, late = 90_000) {
	let told = false;
	const ready = () => { if (!told) { told = true; clearTimeout(timer); onReady(Date.now() - begun); } };
	// some versions never say a word
	const timer = setTimeout(ready, late);
	timer.unref();
	const line = l => {
		if (who?.token?.length > 8 && l.text.includes(who.token)) l.text = l.text.replaceAll(who.token, '***');
		onLine(l);
		if (!told && READY.test(l.text)) ready();
	};
	for (const s of [child.stdout, child.stderr]) { s.setEncoding('utf8'); s.on('data', reader(line)); s.on('error', () => {}); }
	child.once('close', (code, sig) => { told = true; clearTimeout(timer); onExit({ code, signal: sig, seconds: Math.round((Date.now() - begun) / 1000), begun }); });
}

/** The arguments that let Java write down which classes a start needs. */
function record(p, plan) {
	if (!plan.starter || plan.major < 11 || !state.load().settings.warm || learnt(p)) return [];
	fs.rmSync(notes(p, 'classes.log'), { force: true });
	// a path from the game folder: colons and spaces of a full one would confuse Java here
	return ['-Xlog:class+load=info:file=.hollow/classes.log:uptime:filecount=0'];
}

/** Starts the game. Resolves once the process runs. */
export function start(p, plan, who, { join, ...on } = {}) {
	const c = command(plan, who, join), begun = Date.now();
	learn(p);
	fastGraphics(c.file);
	return new Promise((resolve, reject) => {
		const child = spawn(c.file, [...record(p, plan), ...c.jvm, c.main, ...c.game], { cwd: plan.cwd, detached: true, stdio: ['ignore', 'pipe', 'pipe'], env: environment(), windowsHide: false });
		child.once('error', e => reject(new Error(`Java did not start: ${e.message}`)));
		child.once('spawn', () => {
			follow(child, who, begun, on, plan.major <= 8 && !plan.starter ? 9000 : 90_000);
			child.unref();
			resolve({ pid: child.pid, begun, warm: false, kill: () => child.kill() });
		});
	});
}

const NOBODY = { name: 'Player', uuid: '00000000-0000-0000-0000-000000000000', token: '' };
const escape = a => `.${a.replaceAll('\\', '\\\\').replaceAll('\n', '\\n')}`;

/**
 * A game that has done everything it can do before Play is pressed. desk: a file through which the official launcher
 * finds it; without one it waits for go().
 */
export class Warm {
	constructor(p, plan, { desk, onState = () => {} } = {}) {
		this.profile = p.id;
		this.key = `${plan.key} ${modsKey(p)}`;
		this.plan = plan;
		this.state = 'starting';
		this.begun = Date.now();
		this.lines = [];
		learn(p);
		const c = command(plan, NOBODY), list = notes(p, 'classes.txt');
		fastGraphics(c.file);
		const own = ['-Dhollow.warm=1', ...(desk ? [`-Dhollow.desk=${desk}`] : []), ...(fs.existsSync(list) ? [`-Dhollow.classes=${list}`] : []), ...record(p, plan)];
		const jvm = desk ? c.jvm.filter(a => !a.startsWith('-Dhollow.desk=')) : c.jvm;
		this.child = spawn(c.file, [...own, ...jvm, c.main, ...c.game], { cwd: plan.cwd, detached: true, stdio: ['pipe', 'pipe', 'pipe'], env: environment(), windowsHide: true });
		this.child.on('error', () => { this.state = 'dead'; onState(this); });
		this.child.stdin.on('error', () => {});
		try { os.setPriority(this.child.pid, os.constants.priority.PRIORITY_BELOW_NORMAL); } catch { /* then at the normal pace */ }
		follow(this.child, null, this.begun, {
			onLine: l => {
				if (this.on) return this.on.onLine?.(l);
				this.lines.push(l);
				if (this.lines.length > 400) this.lines.shift();
				if (/\[Hollow\] warm after/.test(l.text)) { this.state = 'warm'; this.took = Date.now() - this.begun; onState(this); }
				if (/\[Hollow\] go$/.test(l.text)) { this.state = 'gone'; onState(this); }
			},
			onReady: () => this.on?.onReady?.(Date.now() - this.at),
			onExit: e => { const was = this.state; this.state = 'dead'; if (this.on) this.on.onExit?.({ ...e, begun: this.at, seconds: Math.round((Date.now() - this.at) / 1000) }); else if (was !== 'dead') onState(this); },
		}, 2 ** 31 - 1);
		this.child.unref();
	}

	/** Can this one be used for a start right now? */
	fits(p, plan) { return ['starting', 'warm'].includes(this.state) && this.profile === p.id && this.key === `${plan.key} ${modsKey(p)}`; }

	/** Play has been pressed. */
	go(who, { join, ...on } = {}) {
		this.at = Date.now();
		this.state = 'gone';
		for (const l of this.lines) on.onLine?.(l);
		this.on = { ...on, onLine: l => { if (who.token?.length > 8 && l.text.includes(who.token)) l.text = l.text.replaceAll(who.token, '***'); on.onLine?.(l); } };
		try { os.setPriority(this.child.pid, os.constants.priority.PRIORITY_NORMAL); } catch { /* fine */ }
		this.child.stdin.end(command(this.plan, who, join).game.map(escape).join('\n') + '\n\n');
		return { pid: this.child.pid, begun: this.at, warm: true, kill: () => this.child.kill() };
	}

	/** Not needed any more. Resolves once the files are free again. */
	stop() {
		if (['gone', 'dead'].includes(this.state) || this.on) return Promise.resolve();
		this.state = 'dead';
		return new Promise(done => {
			const t = setTimeout(done, 4000);
			this.child.once('close', () => { clearTimeout(t); done(); });
			this.child.kill('SIGKILL');
		});
	}
}

/** Reads the last lines after a crash and says in plain words what went wrong. */
export function explain(lines, dir, begun, code, called = id => id) {
	const text = lines.map(l => l.text).join('\n');
	const report = newest(path.join(dir, 'crash-reports'), begun);
	const crash = report ? fs.readFileSync(report, 'utf8') : '', all = `${text}\n${crash}`;
	const out = (title, hint, more) => ({ title, hint, report, more, code });
	const needs = [...all.matchAll(/Mod '([^']+)' \(([^)]+)\) \S+ requires (.+?), which is missing!/g)].map(m => `${m[1]} needs ${m[3].replace(/^any version of |^version .+? of /, '')}`);
	if (needs.length) return out('A mod is missing something', 'Install what is missing or switch the mod off.', [...new Set(needs)].slice(0, 6));
	const clash = [...all.matchAll(/^\s*- (?:Mod|Replace mod|Remove mod|Install) .+$/gm)].map(m => m[0].trim().replace(/^- /, ''));
	if (/Incompatible mods found|ModResolutionException|incompatible mod set/i.test(all)) return out('Some mods do not fit together', 'Update them, or switch one of them off.', [...new Set(clash)].slice(0, 6));
	const entry = /Could not execute entrypoint stage '[^']+' due to errors, provided by '([^']+)'/.exec(all);
	if (entry) return out(`The mod "${called(entry[1])}" crashed`, 'Look for an update, or switch it off.');
	if (/OutOfMemoryError|There is insufficient memory/.test(all)) return out('The game ran out of memory', 'Give it more memory in the settings, or close other programs.');
	const mixin = /Mixin apply for mod (\S+) failed|from mod (\S+) failed injection check/i.exec(all);
	if (mixin) return out(`The mod "${called((mixin[1] || mixin[2]).replace(/[^\w.-]/g, ''))}" does not work here`, 'Look for an update, or switch it off.');
	if (!/Using graphics backend|Backend library/.test(text) && /WGL: The driver does not appear to support OpenGL|GLFW error 6554[23]|Failed to create window|No supported graphics/i.test(all)) return out('The graphics driver is not up to it', 'Install the newest driver for your graphics card.');
	const dll = /# C {2}\[(\S+?)\+0x/.exec(all) || /# C {2}\[(\S+?)\+0x/.exec(hsErr(dir, begun));
	if (dll) return out(`${dll[1]} crashed`, /^(ig|nvogl|atio|amd)/i.test(dll[1]) ? 'That is the graphics driver. A newer one usually helps.' : 'A program that hooks into games can cause this. Close overlays and try again.');
	const why = /^(?:Description|---- Minecraft Crash Report ----[\s\S]*?Description): (.+)$/m.exec(crash)?.[1];
	return out('The game stopped by itself', why || (code != null ? `Java ended with code ${code}.` : 'It was closed from outside.'));
}

function newest(dir, since) {
	try {
		return fs.readdirSync(dir).map(f => path.join(dir, f)).filter(f => time(f) >= since).sort((a, b) => time(b) - time(a))[0] || null;
	} catch {
		return null;
	}
}

function hsErr(dir, since) {
	try {
		const f = fs.readdirSync(dir).filter(n => /^hs_err_pid\d+\.log$/.test(n)).map(n => path.join(dir, n)).filter(n => time(n) >= since)[0];
		return f ? fs.readFileSync(f, 'utf8').slice(0, 20_000) : '';
	} catch {
		return '';
	}
}
