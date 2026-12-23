import os from 'node:os';
import * as auth from '../engine/auth.js';
import { Desk } from '../engine/desk.js';
import * as launch from '../engine/launch.js';
import * as mods from '../engine/mods.js';
import * as official from '../engine/official.js';
import * as state from '../engine/state.js';

const GB = 1024 ** 3;

const BUSY = ['preparing', 'starting', 'ready'];

/**
 * How the next start goes. direct: somebody is signed in, Hollow starts the game. sign: they have to sign in here first.
 * official: the Minecraft Launcher signs them in, with one click over there. none: there is nothing to sign in with.
 */
export function way() {
	if (auth.account()) return 'direct';
	const other = Boolean(official.find());
	if (auth.clientId() && !(other && state.load().settings.way === 'official')) return 'sign';
	return other ? 'official' : 'none';
}

/** Starts the games, looks after them, and keeps one ready while the launcher is open. */
export class Games {
	constructor(send, { icon, battery = () => false } = {}) {
		this.send = send;
		this.icon = icon;
		this.battery = battery;
		this.runs = new Map();
		this.warm = null;
		this.timer = null;
		this.jobs = 0;
		this.desk = new Desk((id, args, line) => this.taken(id, args, line));
	}

	/** From now on the Minecraft Launcher finds Hollow, whichever of its profiles somebody starts over there. */
	open() { return this.meet(state.load().profiles.filter(official.knows)); }

	/** Without this the starter just goes on by itself, so a problem here must not keep anybody from playing. */
	meet(profiles) { return this.desk.lay(profiles.map(p => p.id)).catch(e => console.error('desk:', e.message)); }

	view(r) { return { profile: r.profile, state: r.state, text: r.text, done: r.done, total: r.total, begun: r.begun, ready: r.ready, warm: r.warm, join: r.join, problem: r.problem || null }; }

	list() { return [...this.runs.values()].map(r => this.view(r)); }

	tell(r, patch) {
		Object.assign(r, patch);
		this.send('game', this.view(r));
	}

	get playing() { return [...this.runs.values()].some(r => BUSY.includes(r.state)); }

	hint() { return { state: this.warm?.state || 'off', profile: this.warm?.profile || null }; }

	/** Gets the current profile ready a little later; called whenever something has changed. */
	soon(ms = 1800) {
		clearTimeout(this.timer);
		this.timer = setTimeout(() => this.prepareWarm().catch(e => console.error('warm start:', e.message)), ms);
	}

	async prepareWarm() {
		const s = state.load(), p = state.current();
		if (this.closing) return;
		const wanted = s.settings.warm && p?.loader === 'fabric' && way() !== 'none' && !this.playing && !this.jobs && os.totalmem() / GB >= 7 && !this.battery();
		const plan = wanted && launch.boot() ? launch.ready(p) : null;
		if (!plan?.starter || plan.major < 17) return this.drop();
		if (this.warm?.fits(p, plan)) return;
		await this.drop();
		// leave room for everything else that is open
		if (process.platform === 'win32' && os.freemem() / GB < 2.2) return;
		mods.placeOwn(p);
		this.warm = new launch.Warm(p, plan, { onState: x => this.changed(x) });
		this.send('warm', this.hint());
	}

	changed(w) {
		if (w !== this.warm) return;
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
			onLine: l => {
				// the game's own words when a server does not know the player any more
				if (r.who && l.text.includes('[Hollow] the sign-in has run out')) auth.spoil(r.who);
				r.lines.push(l);
				if (r.lines.length > 6000) r.lines.splice(0, 1000);
				r.fresh.push(l);
				r.flush ??= setTimeout(() => { r.flush = null; this.send('log', { profile: p.id, lines: r.fresh.splice(0) }); }, 120);
			},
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
		r.line?.end();
		this.onOver?.(r);
		this.soon(4000);
	}

	async play(id, join = null) {
		const p = state.profile(id);
		if (!p) throw new Error('This profile is gone');
		if (BUSY.includes(this.runs.get(id)?.state)) throw new Error('This profile is running already');
		if (['sign', 'none'].includes(way())) throw Object.assign(new Error('Sign in first'), { code: 'SIGNIN' });
		const abort = new AbortController(), r = { profile: id, state: 'preparing', text: 'Getting ready', lines: [], fresh: [], join, begun: Date.now(), abort };
		this.runs.set(id, r);
		this.tell(r, {});
		const tell = q => this.tell(r, { text: q.text, done: q.done || 0, total: q.total || 0 });
		try {
			const [who, plan] = await Promise.all([this.who(), this.install(p, { tell, signal: abort.signal })]);
			if (abort.signal.aborted) throw new Error('Cancelled');
			if (!who) return await this.handOver(p, plan, r);
			await this.begin(p, plan, who, r);
			return { way: 'direct' };
		} catch (e) {
			const cancelled = abort.signal.aborted;
			// whatever is still being downloaded is not needed now
			abort.abort();
			this.tell(r, { state: 'over', text: '', problem: null });
			this.soon(4000);
			if (cancelled) return { way: 'cancelled' };
			throw e;
		}
	}

	/** The player's name and key, or null when the Minecraft Launcher has to bring them. */
	async who() {
		if (way() === 'official') return null;
		try {
			return await auth.player();
		} catch (e) {
			if (e.code === 'SIGNIN' && way() === 'official') return null;
			throw e;
		}
	}

	/** Starts the game: the waiting one if it fits, a new one otherwise. */
	async begin(p, plan, who, r) {
		const fits = Boolean(this.warm?.fits(p, plan)), on = this.hooks(r, p);
		if (this.warm && !fits) await this.drop();
		// a wish that was left for the Minecraft Launcher must not come true another time
		launch.leave(p, plan, null);
		r.who = who.uuid;
		this.tell(r, { state: 'starting', text: 'Starting Minecraft', warm: fits, done: 0, total: 0 });
		r.run = fits ? this.warm.go(who, { join: r.join, ...on }) : await launch.start(p, plan, who, { join: r.join, ...on });
		r.begun = r.run.begun;
		r.line?.runs(r.run.pid);
		state.change(p.id, { starts: (p.starts || 0) + 1, played: Date.now() });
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

	/** Nobody is signed in here. The Minecraft Launcher opens with this profile chosen, and when Play is pressed there, taken() goes on. */
	async handOver(p, plan, r) {
		const open = await official.isOpen();
		await official.teach(p, { icon: this.icon, open });
		launch.leave(p, plan, r.join);
		await this.meet([p]);
		if (!official.open()) throw Object.assign(new Error('The Minecraft Launcher was not found'), { code: 'SIGNIN' });
		this.tell(r, { state: 'handed', text: '', done: 0, total: 0, begun: Date.now() });
		// the game is loading while the player is over there
		if (state.load().current !== p.id) { state.load().current = p.id; state.save(); }
		this.prepareWarm().catch(() => {});
		return { way: 'official', open };
	}

	/** Play was pressed in the Minecraft Launcher, and its starter has brought the player's name and key. */
	taken(id, args, line) {
		const p = state.profile(id), old = this.runs.get(id), who = official.guestIn(args), plan = p && launch.ready(p);
		// a demo stays what it is: only the Minecraft Launcher knows how much of it is left
		if (!p || !who || who.demo || this.closing) return false;
		// from now on nobody has to go there, until this key runs out
		auth.lend(who);
		// when Hollow is not ready for it, the starter goes on by itself
		if (!plan || BUSY.includes(old?.state)) return false;
		const asked = old?.state === 'handed' && Date.now() - old.begun < 15 * 60_000;
		// they may have chosen another profile over there
		for (const r of this.runs.values()) if (r.state === 'handed' && r !== old) this.tell(r, { state: 'over' });
		const r = { profile: id, state: 'starting', text: 'Starting Minecraft', lines: [], fresh: [], join: asked ? old.join : null, begun: Date.now(), line };
		this.runs.set(id, r);
		this.begin(p, plan, who, r).catch(e => { this.tell(r, { state: 'over', text: '', problem: { title: 'Minecraft did not start', hint: e.message } }); line.end(); this.soon(4000); });
		return true;
	}

	stop(id) {
		const r = this.runs.get(id);
		if (!r) return;
		r.stopped = true;
		if (r.state === 'preparing') r.abort?.abort();
		else if (r.state === 'handed') {
			if (state.profile(id)) launch.leave(state.profile(id), null, null);
			this.tell(r, { state: 'over' });
		} else r.run?.kill();
	}

	lines(id) { return this.runs.get(id)?.lines || []; }

	/** The launcher closes. A game that somebody plays stays. */
	async close() {
		this.closing = true;
		clearTimeout(this.timer);
		this.desk.close();
		await this.drop();
	}
}
