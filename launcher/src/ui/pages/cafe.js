import { S, btn, call, count, emit, field, fill, h, head, icon, iconBtn, on, profile, put, raw, toast } from '../dom.js';
import { start, running } from './play.js';

/** Potato's Cafe: who is there, and one button to go in. */
export default function cafe(scope) {
	const motd = h('div.motd'), facts = h('div.facts'), people = h('div.people'), act = h('div.row'), foot = h('div.under');
	let editing = false, info = S.cafeNow;

	const draw = () => {
		if (editing) {
			fill(motd, 'Has the cafe moved? Type in its new address. Leave it empty to go back to the usual one.');
			fill(facts);
			fill(people);
			const f = field('server', S.cafe.usual, S.cafe.address, () => {}, { enter: v => save(v) });
			f.style.width = '290px';
			fill(act, f, btn('Save', 'check', () => save(f.input.value), { primary: true, class: 'warm' }), iconBtn('x', 'Cancel', () => { editing = false; draw(); }));
			fill(foot);
			setTimeout(() => f.input.focus(), 60);
			return;
		}
		if (info === undefined) fill(motd, 'Knocking on the door …');
		else if (info === null) fill(motd, 'The door is closed right now. Try again in a moment.');
		else fill(motd, info.motd.map(p => h('span', { style: { color: p.color || '', fontWeight: p.bold ? 700 : '' } }, p.text)));
		fill(facts, info && [h('div', h('b', count(info.online)), h('span', info.online === 1 ? 'player inside' : 'players inside')), h('div', h('b', `${info.ms} ms`), h('span', 'ping')), h('div', h('b', S.cafe.game), h('span', 'version'))]);
		fill(people, info?.names?.slice(0, 12).map(n => h('div.person', head(n.id), n.name)));
		const p = mine(), on = p && running(p.id);
		fill(act, btn(on ? 'You are inside' : 'Go in', on ? 'gamepad-2' : 'door-open', () => (on ? null : join()), { primary: true, class: 'warm' }), btn('Look again', 'refresh-cw', () => look(), {}));
		act.firstChild.style.cssText = 'height:56px;font-size:19px;padding:0 34px;border-radius:14px 0';
		act.lastChild.style.height = '44px';
		const w = p && S.warm?.profile === p.id && S.warm.state === 'warm';
		fill(foot, h('span.dot', { class: info ? 'good' : info === null ? 'bad' : 'warmup' }), h('span', S.cafe.address), iconBtn('pencil', 'Change the address', () => { editing = true; draw(); }), w ? h('span.muted', 'The game is waiting for you') : null);
	};

	const save = async v => {
		await call('cafe', { address: v.trim() });
		editing = false;
		info = undefined;
		draw();
		toast('Saved. It is in the server list of your game, too.');
		look();
	};
	const look = async () => {
		const i = await raw('ping', S.cafe.address).catch(() => null);
		S.cafeNow = info = i;
		if (motd.isConnected && !editing) draw();
	};
	/** The profile that fits the server, and the one in use first. */
	const mine = () => { const fit = S.profiles.filter(p => p.game === S.cafe.game && p.loader === 'fabric'); return fit.find(p => p.id === S.current) || fit.sort((a, b) => b.played - a.played)[0] || null; };
	const join = async () => {
		let p = mine();
		if (!p) {
			p = await call('create', { name: S.cafe.name, game: S.cafe.game, loader: 'fabric', icon: 'coffee', hue: 28 });
			emit('current');
		}
		await start(p.id, { server: S.cafe.address });
	};

	draw();
	look();
	const t = setInterval(() => { if (!document.hidden && !editing) look(); }, 20_000);
	scope.push(() => clearInterval(t));
	on('game', () => { if (!editing) draw(); }, scope);
	on('warm', () => { if (!editing) draw(); }, scope);
	void put; void icon; void profile;
	return h('div.left', h('h1', S.cafe.name), motd, facts, people, act, foot);
}
