import os from 'node:os';
import * as auth from '../engine/auth.js';
import * as launch from '../engine/launch.js';
import * as mods from '../engine/mods.js';
import * as official from '../engine/official.js';
import * as state from '../engine/state.js';

const GB = 1024 ** 3;

/** Who starts the game: Hollow itself with a signed-in account, or the official Minecraft Launcher. */
export function way() {
	const s = state.load().settings;
	if (s.way === 'official') return 'official';
	if (auth.account()) return 'direct';
	return official.find() ? 'official' : 'none';
}

/** Looks after running games and keeps one ready while the launcher is open. */
export class Games {
	constructor(send, { icon, battery = () => false } = {}) {
		this.send = send;
		this.icon = icon;
		this.battery = battery;
		this.runs = new Map();
		this.warm = null;
		this.timer = null;
		this.jobs = 0;
	}

	view(r) { return { profile: r.profile, state: r.state, text: r.text, done: r.done, total: r.total, begun: r.begun, ready: r.ready, warm: r.warm, join: r.join, problem: r.problem || null }; }

	list() { return [...this.runs.values()].map(r => this.view(r)); }

	tell(r, patch) {
		Object.assign(r, patch);
		this.send('game', this.view(r));
	}

	get playing() { return [...this.runs.values()].some(r => ['preparing', 'starting', 'ready'].includes(r.state)); }

	hint() { return { state: this.warm?.state || 'off', profile: this.warm?.profile || null }; }

	/** Gets the current profile ready a little later; called whenever something has changed. */
	soon(ms = 1800) {
		clearTimeout(this.timer);
		this.timer = setTimeout(() => this.prepareWarm().catch(e => console.error('warm start:', e.message)), ms);
	}

	async prepareWarm() {
		const s = state.load(), p = state.current(), how = way();
		if (this.closing) return;
		const wanted = s.settings.warm && p?.loader === 'fabric' && how !== 'none' && !this.playing && !this.jobs && os.totalmem() / GB >= 7 && !this.battery();
		const plan = wanted && launch.boot() ? launch.ready(p) : null;
		if (!plan?.starter || plan.major < 17) return this.drop();
		if (this.warm?.fits(p, plan) && Boolean(this.warm.desk) === (how === 'official')) return;
		await this.drop();
		// leave room for everything else that is open
		if (process.platform === 'win32' && os.freemem() / GB < 2.2) return;
		mods.placeOwn(p);
		const desk = how === 'official' ? official.desk(p) : undefined;
		const w = new launch.Warm(p, plan, { desk, onState: x => this.changed(x) });
		w.desk = desk;
		this.warm = w;
		this.send('warm', this.hint());
	}

	changed(w) {
		if (w !== this.warm) return;
		if (w.state === 'gone' && w.desk && !w.on) this.taken(w);
		if (w.state === 'dead') this.warm = null;
		this.send('warm', this.hint());
	}

	/** Lets go of the waiting game, for example because its files are about to change. */
	async drop() {
		clearTimeout(this.timer);
		const w = this.warm;
		if (!w || w.state === 'gone') return;
		this.warm = null;
		await w.stop();
		this.send('warm', this.hint());
	}

	/** Runs something that changes files of a profile while no game is holding them. */
	async busy(fn) {
		this.jobs++;
		try {
			await this.drop();
			return await fn();
		} finally {
			this.jobs--;
			this.soon();
		}
	}

	hooks(r, p) {
		return {
			onLine: l => { r.lines.push(l); if (r.lines.length > 6000) r.lines.splice(0, 1000); r.fresh.push(l); if (!r.flush) r.flush = setTimeout(() => { r.flush = null; this.send('log', { profile: p.id, lines: r.fresh.splice(0) }); }, 120); },
			onReady: ms => { r.ready = ms; state.change(p.id, { ready: ms }); this.tell(r, { state: 'ready', text: '' }); this.onReady?.(r); },
			onExit: e => this.over(r, p, e),
		};
	}

	over(r, p, e) {
		if (this.warm?.profile === p.id && this.warm.state !== 'warm') this.warm = null;
		if (state.profile(p.id)) state.change(p.id, { seconds: (p.seconds || 0) + e.seconds, played: Date.now() });
		// 0 is a normal end; so is being closed by the player before it was done loading
		const crashed = !r.stopped && e.code !== 0 && ![130, 143].includes(e.code) && e.signal !== 'SIGTERM';
		this.tell(r, { state: 'over', text: '', problem: crashed ? launch.explain(r.lines, launch.dirOf(p), e.begun, e.code, id => mods.list(p).find(m => m.id === id)?.name || id) : null });
		launch.learn(p);
		this.onOver?.(r);
		this.soon(4000);
	}

	async play(id, join = null) {
		const p = state.profile(id);
		if (!p) throw new Error('This profile is gone');
		const old = this.runs.get(id);
		if (old && ['preparing', 'starting', 'ready'].includes(old.state)) throw new Error('This profile is running already');
		const how = way();
		if (how === 'none') throw Object.assign(new Error('Sign in first'), { code: 'SIGNIN' });
		const abort = new AbortController(), r = { profile: id, state: 'preparing', text: 'Getting ready', lines: [], fresh: [], join, begun: Date.now(), abort };
		this.runs.set(id, r);
		this.tell(r, {});
		const tell = q => this.tell(r, { text: q.text, done: q.done || 0, total: q.total || 0 });
		try {
			const [who, plan] = await Promise.all([how === 'direct' ? auth.player() : null, this.install(p, { tell, signal: abort.signal })]);
			if (abort.signal.aborted) throw new Error('Cancelled');
			state.change(id, { starts: (p.starts || 0) + 1, played: Date.now() });
			if (how === 'official') return await this.handOver(p, plan, r);
			const fits = this.warm && !this.warm.desk && this.warm.fits(p, plan);
			if (this.warm && !fits) await this.drop();
			this.tell(r, { state: 'starting', text: 'Starting Minecraft', warm: fits, done: 0, total: 0 });
			r.run = fits ? this.warm.go(who, { join, ...this.hooks(r, p) }) : await launch.start(p, plan, who, { join, ...this.hooks(r, p) });
			r.begun = r.run.begun;
			return { way: 'direct' };
		} catch (e) {
			this.tell(r, { state: 'over', text: '', problem: null });
			this.soon(4000);
			if (abort.signal.aborted) return { way: 'cancelled' };
			throw e;
		}
	}

	/** Everything a profile needs, only what is missing. */
	async install(p, { tell = () => {}, signal } = {}) {
		if (p.loader === 'fabric' && p.boosted !== p.game) {
			// without a connection the game still starts, as long as Fabric's own library is there
			await this.busy(async () => { await mods.renew(p, { tell }); await mods.boost(p, { tell }); }).catch(e => { if (!mods.list(p).some(m => m.id === 'fabric-api')) throw new Error(`The mods for ${p.game} could not be downloaded. ${e.message}`); });
		}
		if (!(this.warm?.profile === p.id && this.warm.state !== 'dead')) mods.placeOwn(p);
		return launch.ready(p) || launch.prepare(p, { tell, signal });
	}

	/** Opens the official launcher with this profile on top of its list. A waiting game takes over when Play is pressed there. */
	async handOver(p, plan, r) {
		const open = await official.isOpen();
		await official.teach(p, { icon: this.icon, open });
		launch.leave(p, plan, r.join);
		if (!this.warm?.fits(p, plan) || !this.warm.desk) await this.prepareNow(p);
		if (!official.open()) throw Object.assign(new Error('The Minecraft Launcher was not found'), { code: 'SIGNIN' });
		this.tell(r, { state: 'handed', text: '', done: 0, total: 0 });
		return { way: 'official', open };
	}

	async prepareNow(p) {
		const s = state.load();
		if (s.current !== p.id) { s.current = p.id; state.save(); }
		this.runs.get(p.id).state = 'handed';
		await this.prepareWarm().catch(() => {});
	}

	/** Play was pressed in the official launcher and the waiting game has taken over. */
	taken(w) {
		const p = state.profile(w.profile);
		if (!p) return;
		const r = { profile: p.id, state: 'starting', text: 'Starting Minecraft', lines: [...w.lines], fresh: [], begun: Date.now(), warm: true };
		this.runs.set(p.id, r);
		w.at = Date.now();
		w.on = this.hooks(r, p);
		r.run = { pid: w.child.pid, kill: () => w.child.kill() };
		this.tell(r, {});
	}

	stop(id) {
		const r = this.runs.get(id);
		if (!r) return;
		r.stopped = true;
		if (r.state === 'preparing') r.abort?.abort();
		else r.run?.kill();
	}

	lines(id) { return this.runs.get(id)?.lines || []; }

	/** The launcher closes. A game somebody plays, or is about to pick up, stays. */
	async close() {
		this.closing = true;
		clearTimeout(this.timer);
		if (this.warm && ![...this.runs.values()].some(r => r.state === 'handed')) await this.drop();
	}
}
