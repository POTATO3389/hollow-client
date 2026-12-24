import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { app, BrowserWindow, clipboard, dialog, ipcMain, Menu, nativeImage, powerMonitor, safeStorage, screen, session, shell } from 'electron';
import * as auth from '../engine/auth.js';
import * as cafe from '../engine/cafe.js';
import * as fabric from '../engine/fabric.js';
import * as helper from '../engine/helper.js';
import * as launch from '../engine/launch.js';
import * as modrinth from '../engine/modrinth.js';
import * as mods from '../engine/mods.js';
import * as news from '../engine/news.js';
import * as official from '../engine/official.js';
import { MAC, WIN, at, minecraft, profileDir, root, store } from '../engine/paths.js';
import { skin } from '../engine/skins.js';
import * as state from '../engine/state.js';
import * as versions from '../engine/versions.js';
import * as worlds from '../engine/worlds.js';
import { Games, way } from './games.js';

const DEV = !app.isPackaged;
const res = (...p) => path.join(DEV ? path.join(app.getAppPath(), 'assets') : process.resourcesPath, ...p);
if (DEV) {
	process.env.HOLLOW_BOOT ||= res('hollow-boot.jar');
	process.env.HOLLOW_MODS ||= res('mods');
	process.env.HOLLOW_HELPER ||= res('helper');
}
app.setName('Hollow Client');
app.setPath('userData', at('window'));
// nothing here needs these; leaving them out makes the window appear sooner
app.commandLine.appendSwitch('disable-features', 'SpareRendererForSitePerProcess,HardwareMediaKeyHandling,MediaRouter,Translate,CalculateNativeWinOcclusion');
if (!app.requestSingleInstanceLock()) app.exit(0);

let win = null, games = null, changes = 0;
const send = (type, data) => { if (win && !win.isDestroyed()) win.webContents.send('event', type, data); };

/** What the window may know: everything but the keys of the accounts. */
function view() {
	const s = state.load();
	return { n: changes, settings: s.settings, cafe: { ...state.cafe(), usual: state.usual() }, welcome: s.welcome, profiles: s.profiles.map(p => ({ ...p })), current: state.current()?.id || null, accounts: s.accounts.map(({ uuid, name, lent, helper: h, until }) => ({ uuid, name, lent: Boolean(lent), helper: Boolean(h), until: until || 0 })), account: auth.account()?.uuid || null, way: way(), by: auth.by(), launcher: Boolean(official.find()), guest: official.player(), update: news.update(), own: mods.ownGames() };
}

/** Time has passed, or the player comes back from somewhere else: a sign-in may have run out, or the Minecraft Launcher is there now. */
let seen = '';
function lookAround() {
	auth.giveBack();
	auth.freshen();
	const now = JSON.stringify([way(), official.player()]);
	if (seen !== now && seen) { changes++; send('state', view()); }
	seen = now;
}

const need = id => { const p = state.profile(id); if (!p) throw new Error('This profile is gone'); return p; };
/** The same, with the shared folders in place: a new profile has them before its first start, too. */
const room = id => { const p = need(id); launch.link(p); return p; };
const text = (v, max = 200) => String(v ?? '').slice(0, max);

const api = {
	state: () => view(),
	async versions(force) {
		const [m, f] = await Promise.all([versions.manifest(force), fabric.games().catch(() => new Set())]);
		return { latest: m.latest, list: m.versions.map(v => ({ id: v.id, type: v.type, at: v.releaseTime, fabric: f.has(v.id), here: fs.existsSync(store('versions', v.id, `${v.id}.jar`)) })) };
	},

	// ---- profiles
	async create(o) {
		const p = state.create({ name: text(o.name, 48), game: text(o.game, 40), loader: o.loader === 'none' ? 'none' : 'fabric', hollow: o.hollow !== false, icon: o.icon, hue: o.hue });
		if (o.select !== false) { state.load().current = p.id; state.save(); }
		return p;
	},
	select(id) { need(id); state.load().current = id; state.save(); games.soon(700); },
	async change(id, patch) {
		const p = need(id), before = { ...p }, clean = {};
		for (const k of ['name', 'game', 'loader', 'icon', 'args']) if (typeof patch[k] === 'string') clean[k] = text(patch[k], k === 'args' ? 2000 : 48);
		for (const k of ['hollow', 'share']) if (typeof patch[k] === 'boolean' || patch[k] === null) clean[k] = patch[k];
		for (const k of ['hue', 'memory']) if (Number.isFinite(patch[k])) clean[k] = patch[k];
		state.change(id, clean);
		if (before.game !== p.game || before.loader !== p.loader || before.hollow !== p.hollow || before.share !== p.share) await games.busy(async () => { mods.placeOwn(p); launch.link(p); });
		else games.soon();
		return p;
	},
	async copy(id) {
		const p = need(id), c = state.create({ name: `${p.name} 2`.slice(0, 48), game: p.game, loader: p.loader, hollow: p.hollow, icon: p.icon, hue: p.hue });
		state.change(c.id, { memory: p.memory, args: p.args, share: p.share, loaderVersion: p.loaderVersion, boosted: p.boosted, listed: p.listed });
		const from = profileDir(p.id), to = profileDir(c.id);
		fs.mkdirSync(to, { recursive: true });
		// mods and settings, but not the worlds: those are shared, or belong to the other one
		for (const f of ['mods', 'config', 'options.txt', 'servers.dat', path.join('.hollow', 'content.json')]) if (fs.existsSync(path.join(from, f))) await fs.promises.cp(path.join(from, f), path.join(to, f), { recursive: true });
		return c;
	},
	async remove(id) {
		const p = need(id);
		if (games.list().some(g => g.profile === id && ['preparing', 'starting', 'ready'].includes(g.state))) throw new Error('Close the game first');
		await games.busy(async () => {
			const dir = profileDir(id);
			// take the links to the normal Minecraft folder out first, so that nothing behind them is touched
			if (fs.existsSync(dir)) {
				for (const f of fs.readdirSync(dir)) if (fs.lstatSync(path.join(dir, f)).isSymbolicLink()) fs.unlinkSync(path.join(dir, f));
				await shell.trashItem(dir);
			}
			official.untill(p);
			const s = state.load();
			s.profiles = s.profiles.filter(x => x.id !== id);
			if (s.current === id) s.current = s.profiles[0]?.id || null;
			state.save();
		});
	},
	folder(id, type) { shell.openPath(id ? mods.folder(room(id), type) : root); },
	worlds: id => worlds.worlds(room(id)),
	last: id => worlds.last(room(id)),
	shots: id => worlds.shots(room(id)).map(s => ({ name: s.name, at: s.at, url: `shot://${need(id).id}/${encodeURIComponent(s.name)}` })),
	openShot(id, name) { shell.showItemInFolder(path.join(profileDir(need(id).id), 'screenshots', path.basename(name))); },

	// ---- mods
	mods: (id, type) => mods.list(room(id), type),
	label: id => mods.label(need(id)),
	add: (id, wanted, type) => games.busy(() => mods.add(room(id), wanted, { type, tell: q => send('job', q) })).finally(() => send('job', null)),
	drop: (id, type, file) => games.busy(async () => mods.remove(need(id), type, text(file))),
	toggle: (id, type, file, on) => games.busy(async () => mods.toggle(need(id), type, text(file), Boolean(on))),
	updates: id => mods.updates(need(id)),
	update: (id, items) => games.busy(() => mods.update(need(id), items, { tell: q => send('job', q) })).finally(() => send('job', null)),
	/** The version has changed: brings the mods along. */
	renew: id => games.busy(async () => { const p = need(id), o = { tell: q => send('job', q) }, r = await mods.renew(p, o); await mods.boost(p, o); return r; }).finally(() => send('job', null)),
	boost: id => games.busy(() => mods.boost(need(id), { tell: q => send('job', q) })).finally(() => send('job', null)),
	bring: (id, files) => games.busy(async () => { const r = mods.bring(room(id), files.map(f => text(f, 1000))); await mods.label(need(id)).catch(() => {}); return r; }),
	async pick(id) {
		const r = await dialog.showOpenDialog(win, { title: 'Add files', properties: ['openFile', 'multiSelections'], filters: [{ name: 'Mods and packs', extensions: ['jar', 'zip'] }] });
		return r.canceled ? [] : api.bring(id, r.filePaths);
	},
	async survey(id, where) {
		let dir = path.join(minecraft, 'mods');
		if (where === 'choose') {
			const r = await dialog.showOpenDialog(win, { title: 'Choose a mods folder', defaultPath: minecraft, properties: ['openDirectory'] });
			if (r.canceled) return null;
			dir = r.filePaths[0];
		}
		return mods.survey(need(id), dir, { tell: q => send('job', q) }).finally(() => send('job', null));
	},
	take: (id, list) => games.busy(() => mods.take(need(id), list, { tell: q => send('job', q) })).finally(() => send('job', null)),
	oldMods() { try { return fs.readdirSync(path.join(minecraft, 'mods')).filter(f => /\.jar$/i.test(f)).length; } catch { return 0; } },
	pack: (project, version) => mods.pack(text(project, 60), { version, tell: q => send('job', q) }).then(p => { state.load().current = p.id; state.save(); return p; }).finally(() => send('job', null)),

	// ---- Modrinth
	search: o => modrinth.search(o),
	project: id => modrinth.project(text(id, 60)),
	builds: (id, o) => modrinth.versions(text(id, 60), o),
	categories: () => modrinth.categories(),
	members: id => modrinth.team(text(id, 60)),

	// ---- playing
	play: (id, join) => games.play(id, join && { server: join.server ? cafe.address(join.server)?.text : undefined, world: join.world ? path.basename(text(join.world)) : undefined }),
	stop: id => games.stop(id),
	games: () => games.list(),
	log: id => games.lines(id).slice(-3000),
	report(file) { if (path.resolve(file).startsWith(path.resolve(at('profiles')))) shell.openPath(file); },
	install: async id => { await games.install(need(id), { tell: q => send('job', q) }).finally(() => send('job', null)); games.soon(300); },

	// ---- accounts
	/** kind: helper (PortableMC and a code), or with an ID of Hollow's own browser or code. */
	async signIn(kind) {
		signing?.abort();
		const mine = signing = new AbortController(), o = { signal: mine.signal, tell: q => send('sign', q) };
		try {
			const a = kind === 'helper' ? await auth.through(c => { shown = c; api.signPage(); send('sign', { code: c.code, url: c.url }); }, o) : kind === 'code' ? await auth.device(c => send('sign', c), o) : await auth.browser(u => shell.openExternal(u), o);
			auth.keep(a);
			front();
			games.soon();
			return { name: a.name, uuid: a.uuid };
		} finally {
			if (signing === mine) signing = shown = null;
			send('sign', null);
		}
	},
	cancelSign() { signing?.abort(); },
	/** The page of Microsoft, with the code filled in, and also ready to be pasted. */
	signPage() { if (shown) { clipboard.writeText(shown.code); shell.openExternal(shown.page); } },
	account(uuid) { const s = state.load(); if (s.accounts.some(a => a.uuid === uuid)) { s.account = uuid; state.save(); games.soon(); } },
	forget: uuid => auth.forget(uuid),
	skin: uuid => skin(uuid),
	getLauncher: () => shell.openExternal('https://www.minecraft.net/download'),
	openLauncher: () => official.open(),
	lookAround,
	getUpdate: () => shell.openExternal(news.PAGE),

	// ---- Potato's Cafe
	async ping(a) {
		const i = await cafe.ping(a), c = state.load().cafe, g = a === state.cafe().address && cafe.game(i.version);
		// the server has moved on to another version: so does the way in
		if (g && g !== c.game && (await versions.manifest().catch(() => null))?.versions.some(v => v.id === g)) { c.game = g; state.save(); }
		return i;
	},
	async cafe(o) {
		const s = state.load();
		if (o.address !== undefined) {
			const a = o.address ? cafe.address(o.address) : null;
			if (o.address && !a) throw new Error('This is not a server address');
			// the usual one is not kept, so that Hollow follows when the cafe moves
			s.cafe.address = a && a.text !== state.usual() ? a.text : '';
			// also into the lists of the game, so that it is there without Hollow's help
			for (const p of s.profiles) cafe.list(p);
		}
		if (o.game) s.cafe.game = text(o.game, 40);
		state.save();
	},

	// ---- the rest
	settings(patch) {
		const s = state.load().settings;
		for (const [k, v] of Object.entries(patch)) if (k in s && typeof v === typeof s[k]) s[k] = v;
		if (patch.stay === false) auth.giveBack(true);
		// a new ID gets its own chance
		if ('clientId' in patch) state.load().refused = null;
		state.save();
		games.soon();
	},
	welcomed() { state.load().welcome = false; state.save(); games.soon(500); },
	browse(url) { const u = new URL(url); if (u.protocol === 'https:' || u.protocol === 'http:') shell.openExternal(u.href); },
	window(what) {
		if (what === 'close') win.close();
		else if (what === 'min') win.minimize();
		else if (what === 'max') win.isMaximized() ? win.unmaximize() : win.maximize();
	},
};
let signing = null, shown = null;

/** Brings the window back in front of the browser. */
function front() {
	if (!win) return;
	win.show();
	// Windows lets nobody push into the foreground, but a window may be the topmost one for a moment
	if (WIN) { win.setAlwaysOnTop(true); win.setAlwaysOnTop(false); }
	app.focus({ steal: true });
	win.focus();
}

function first() {
	return { ...view(), platform: process.platform, version: app.getVersion(), memory: os.totalmem() / 1024 ** 3, auto: launch.autoMemory(), inside: mods.INSIDE, games: games?.list() || [], warm: games?.hint() || null, root, minecraft, dev: DEV };
}

function open() {
	const area = screen.getPrimaryDisplay().workAreaSize;
	win = new BrowserWindow({
		width: Math.min(1200, area.width), height: Math.min(740, area.height), minWidth: 980, minHeight: 620, show: false, backgroundColor: '#0c0716', title: 'Hollow Client', autoHideMenuBar: true,
		frame: MAC, titleBarStyle: MAC ? 'hiddenInset' : 'hidden', ...(MAC ? { trafficLightPosition: { x: 18, y: 19 } } : { titleBarOverlay: { color: '#00000000', symbolColor: '#d9cdf2', height: 52 } }),
		...(process.platform === 'linux' ? { icon: res('icon.png') } : {}),
		webPreferences: { preload: path.join(app.getAppPath(), 'dist', 'preload.cjs'), contextIsolation: true, sandbox: true, nodeIntegration: false, spellcheck: false, v8CacheOptions: 'bypassHeatCheck' },
	});
	win.once('ready-to-show', () => { win.show(); if (DEV) process.stdout.write(`window after ${Math.round(performance.now())} ms\n`); });
	win.on('closed', () => { win = null; });
	win.on('focus', () => lookAround());
	win.webContents.on('will-navigate', e => e.preventDefault());
	win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
	win.loadFile(path.join(app.getAppPath(), 'dist', 'index.html'));
}

ipcMain.on('first', e => { e.returnValue = first(); });
ipcMain.handle('call', async (e, name, args) => {
	if (e.senderFrame !== win?.webContents.mainFrame || !Object.hasOwn(api, name)) return { error: { message: 'Not allowed' } };
	const before = changes;
	try {
		const value = await api[name](...args);
		// this answer can overtake the event that tells about a change, so it brings the change along
		return { value, ...(changes === before ? {} : { state: view() }) };
	} catch (err) {
		if (DEV) console.error(name, err);
		return { error: { message: err.message || String(err), code: err.code } };
	}
});

app.on('second-instance', () => { if (!win) open(); else { if (win.isMinimized()) win.restore(); win.show(); win.focus(); } });
app.on('window-all-closed', () => app.quit());
app.on('activate', () => { if (!win) open(); else win.show(); });

let gone = false;
app.on('before-quit', e => {
	if (gone) return;
	e.preventDefault();
	state.flush();
	helper.close();
	games.close().finally(() => { gone = true; app.quit(); });
});

app.whenReady().then(() => {
	state.load();
	// asked only once somebody signs in: this takes a moment, and a Mac may show a question
	let sealed = null;
	auth.safe.ready = () => (sealed ??= safeStorage.isEncryptionAvailable() && (process.platform !== 'linux' || safeStorage.getSelectedStorageBackend() !== 'basic_text'));
	auth.safe.seal = s => safeStorage.encryptString(s).toString('base64');
	auth.safe.open = s => safeStorage.decryptString(Buffer.from(s, 'base64'));
	let icon;
	try { icon = `data:image/png;base64,${fs.readFileSync(res('icon-128.png')).toString('base64')}`; } catch { /* the default one then */ }
	games = new Games(send, { icon, battery: () => powerMonitor.isOnBatteryPower() });
	games.onReady = () => { const a = state.load().settings.after; if (a === 'hide') win?.hide(); else if (a === 'close') app.quit(); };
	games.onOver = r => { if (win && (!win.isVisible() || r.problem)) win.show(); };
	Menu.setApplicationMenu(MAC ? Menu.buildFromTemplate([{ role: 'appMenu' }, { role: 'editMenu' }, { role: 'windowMenu' }]) : null);
	session.defaultSession.setSpellCheckerEnabled(false);
	session.defaultSession.setPermissionRequestHandler((w, p, done) => done(false));
	session.defaultSession.protocol.handle('shot', async req => {
		// small pictures of the player's own screenshots
		const u = new URL(req.url), p = state.profile(u.hostname), f = p && path.join(profileDir(p.id), 'screenshots', path.basename(decodeURIComponent(u.pathname)));
		if (!f || !fs.existsSync(f)) return new Response('', { status: 404 });
		const small = () => nativeImage.createFromPath(f).resize({ width: 420 }), img = nativeImage.createThumbnailFromPath ? await nativeImage.createThumbnailFromPath(f, { width: 420, height: 236 }).catch(small) : small();
		return new Response(img.toJPEG(84), { headers: { 'content-type': 'image/jpeg' } });
	});
	state.onChange(() => { changes++; send('state', view()); });
	auth.giveBack();
	open();
	// what can wait until the window is there
	setTimeout(() => {
		versions.manifest().catch(() => {});
		games.open();
		games.soon(400);
		const ask = () => news.look().catch(() => {});
		ask();
		setInterval(ask, 6 * 3600_000);
		// the key for the next start is there before anybody presses Play
		helper.clean();
		auth.freshen();
		setInterval(auth.freshen, 1800_000);
	}, 900);
});
