import { S, ago, app, btn, call, count, emit, fill, h, head, icon, iconBtn, menu, on, pic, plural, profile, put, raw, tile, toast } from '../dom.js';
import { chime } from '../sound.js';
import { showLog } from './console.js';
import { newProfile } from './profiles.js';
import { WHY, closeFirst, overThere, signIn } from './sign.js';
import { loadVersions, pickVersion } from './versions.js';

export const about = p => [p.game, p.loader === 'fabric' ? (p.hollow && S.own.includes(p.game) ? 'Hollow' : 'Fabric') : 'without mods'].join(' · ');
const BUSY = ['preparing', 'starting', 'ready'];
export const running = id => BUSY.includes(S.games[id]?.state);
/** Nobody can play yet: somebody has to sign in first. */
const unknown = () => S.way === 'sign' || S.way === 'none';

/** Starts a profile and deals with everything that can come up on the way. */
export async function start(id, join = null) {
	const p = profile(id);
	if (!p) return newProfile();
	if (running(p.id)) return toast(`${p.name} is running already`, true);
	if (unknown() && !(await signIn())) return;
	chime([0, 4, 7, 12], .055, .075);
	if (S.current !== p.id) call('select', p.id);
	for (;;) {
		try {
			const r = await raw('play', p.id, join);
			if (r.way === 'official') overThere(p, r.open, start);
			return r;
		} catch (e) {
			if (e.code !== 'SIGNIN' && e.code !== 'OPEN') return toast(e.message, true);
			if (!(await (e.code === 'OPEN' ? closeFirst(e.message) : signIn(e.message)))) return;
		}
	}
}

function greeting() {
	const t = new Date().getHours(), who = (S.accounts.find(a => a.uuid === S.account) || S.guest)?.name;
	const say = t < 5 ? 'Still up' : t < 11 ? 'Good morning' : t < 18 ? 'Welcome back' : t < 22 ? 'Good evening' : 'Good night';
	return who ? `${say}, ${who}${t < 5 ? '?' : ''}` : `${say}${t < 5 ? '?' : ''}`;
}

export default function play(scope) {
	const choose = h('button.choose', { onclick: () => pick(choose) }), go = h('button.primary.play', { onclick: () => press() }), under = h('div.under'), right = h('div.right'), hello = h('div.hello', greeting());
	const press = () => { if (S.games[S.current]?.state !== 'handed') return start(S.current); call('openLauncher'); overThere(profile(), false, start); };

	const drawChoice = () => {
		const p = profile();
		fill(choose, ...(p ? [tile(p), h('div', { style: { flex: 1, minWidth: 0 } }, h('b.cut', p.name), h('div.small.muted.cut', about(p)))] : [h('div.tile', icon('plus')), h('div', { style: { flex: 1 } }, h('b', 'No profile yet'), h('div.small.muted', 'Choose a version to play'))]), icon('chevron-down'));
	};

	let ticking = null;
	const drawPlay = () => {
		const p = profile(), g = S.games[p?.id], st = g?.state || 'over';
		clearInterval(ticking);
		go.className = `primary play${st === 'preparing' || st === 'starting' ? ' work' : st === 'ready' ? ' on' : ''}`;
		const face = (ic, text, small) => fill(go, h('div.lay', ic && icon(ic), h('div.txt', h('span', text), small && h('small', small))));
		if (st === 'preparing') {
			const share = g.total ? g.done / g.total : 0;
			go.classList.toggle('idle', !g.total);
			go.style.setProperty('--p', share);
			face(null, g.text, g.total ? `${Math.floor(share * 100)} %  ·  ${g.total > 5e6 ? `${(g.done / 1e6).toFixed(0)} of ${(g.total / 1e6).toFixed(0)} MB` : ''}`.replace(/ {2}· {2}$/, '') : ' ');
			app.growth.set(.12 + .55 * share);
			fill(under, h('span', 'Only what is missing gets downloaded.'), h('div.grow'), btn('Cancel', 'x', () => call('stop', p.id), { class: 'small' }));
		} else if (st === 'starting') {
			go.classList.add('idle');
			const small = h('small', '');
			const tick = () => { small.textContent = `${((Date.now() - g.begun) / 1000).toFixed(1)} s`; };
			fill(go, h('div.lay', h('div.txt', h('span', g.warm ? 'Here it comes' : 'Starting Minecraft'), small)));
			tick();
			ticking = setInterval(tick, 100);
			app.growth.set(.82);
			fill(under, h('div.grow'), btn('Log', 'terminal', () => showLog(p.id), { class: 'small' }), btn('Stop', 'x', () => call('stop', p.id), { class: 'small' }));
		} else if (st === 'ready') {
			face('gamepad-2', 'Playing', `started in ${(g.ready / 1000).toFixed(1)} s`);
			app.growth.set(1);
			setTimeout(() => app.growth.set(0), 900);
			fill(under, h('div.grow'), btn('Log', 'terminal', () => showLog(p.id), { class: 'small' }), btn('Stop', 'x', () => call('stop', p.id), { class: 'small bad' }));
		} else if (st === 'handed') {
			face('external-link', 'Press Play over there', `“Hollow: ${p.name}” in the Minecraft Launcher`);
			app.growth.set(0);
			drawHint(p);
		} else {
			face('play', 'Play');
			app.growth.set(0);
			drawHint(p);
		}
	};

	/** The line under the button: how quick the next start is going to be. */
	const drawHint = p => {
		if (!p) return fill(under);
		const w = S.warm?.profile === p.id ? S.warm.state : 'off', last = p.ready ? `${(p.ready / 1000).toFixed(1)} s` : '';
		const say = S.way === 'official' ? ['', 'One click in the Minecraft Launcher', S.by ? 'You have chosen that it signs you in, about once a day. Under Settings, Accounts you can change that.' : `${WHY} So about once a day, the Minecraft Launcher signs you in.`] : S.way === 'sign' ? ['', 'You sign in once, then this is one click'] : w === 'warm' ? ['good', 'The game is waiting for you'] : w === 'starting' ? ['warmup', 'Getting the game ready'] : ['', p.starts ? (last ? `Last start: ${last}` : `Last played ${ago(p.played)}`) : 'The first start downloads the game'];
		fill(under, h('span.dot', { class: say[0] }), h('span', { tip: say[2] }, say[1]), h('div.grow'), S.games[p.id]?.lines !== 0 && S.games[p.id] ? iconBtn('terminal', 'What the game said', () => showLog(p.id)) : null, iconBtn('package', 'Mods', () => app.go('profiles', { id: p.id, tab: 'mod' })), iconBtn('folder-open', 'Open the folder', () => call('folder', p.id)));
	};

	const cafe = h('button.card.hot.mini.cafe', { onclick: () => app.go('cafe') });
	const drawCafe = info => fill(cafe, info?.icon ? h('img.pic', { src: info.icon, alt: '' }) : h('div.pic', icon('coffee')), h('div', h('b.cut', S.cafe.name), h('div.small.cut', { style: { color: '#e9cdbd' } }, info === undefined ? 'Looking who is there …' : info ? (info.online ? `${plural(info.online, 'player')} inside` : 'Open, nobody inside yet') : 'Closed right now')), info?.names?.length ? h('div.heads', info.names.slice(0, 4).map(n => head(n.id, n.name))) : icon('chevron-right'));
	drawCafe();
	let timer;
	const ask = () => { raw('ping', S.cafe.address).catch(() => null).then(i => { S.cafeNow = i; if (cafe.isConnected) drawCafe(i); }); };
	if (S.cafeNow) drawCafe(S.cafeNow);
	ask();
	timer = setInterval(() => { if (!document.hidden) ask(); }, 30_000);
	scope.push(() => clearInterval(timer), () => clearInterval(ticking));

	const again = h('div'), news = h('div');
	/** What was played last, one click away. */
	const drawAgain = async () => {
		const p = profile();
		if (!p) return fill(again);
		const l = await raw('last', p.id).catch(() => null);
		if (!l || l.type === 'realm' || (l.type === 'server' && l.id === S.cafe.address)) {
			const w = (await raw('worlds', p.id).catch(() => []))[0];
			if (!w || Date.now() - w.played > 40 * 86400_000) return fill(again);
			return card(w.icon, 'box', w.name, `World · ${ago(w.played)}`, { world: w.id });
		}
		if (l.type === 'world') {
			const w = (await raw('worlds', p.id).catch(() => [])).find(x => x.id === l.id);
			if (!w) return fill(again);
			return card(w.icon, 'box', w.name, `World · ${ago(w.played)}`, { world: w.id });
		}
		card(null, 'server', l.name, `Server · ${ago(l.at)}`, { server: l.id });
		const i = await raw('ping', l.id).catch(() => null);
		if (i && again.isConnected && profile()?.id === p.id) card(i.icon, 'server', l.name, `${count(i.online)} of ${count(i.max)} players · ${i.ms} ms`, { server: l.id });
	};
	const card = (img, ic, name, sub, join) => fill(again, h('button.card.hot.mini', { tip: 'Continue here', onclick: () => start(S.current, join) }, pic(img, ic), h('div', h('b.cut', name), h('div.small.muted.cut', sub)), h('span.go', icon('play'))));

	/** A new version is out, of Hollow or of the game, and nobody here has it yet. */
	const drawNews = () => {
		if (S.update && localStorage.later !== S.update) return fill(news, h('div.card.mini', h('div.tile', icon('gem')), h('div', h('b.cut', `Hollow ${S.update} is out`), h('div.small.muted.cut', 'Install it over this one')), btn('Get it', null, () => call('getUpdate'), { class: 'small' }), iconBtn('x', 'Not now', () => { localStorage.later = S.update; drawNews(); })));
		const v = S.versions?.list[0];
		if (!v || Date.now() - Date.parse(v.at) > 12 * 86400_000 || S.profiles.some(p => p.game === v.id) || localStorage.seen === v.id) return fill(news);
		fill(news, h('div.card.mini', h('div.tile', { style: { '--h': 292 } }, icon('sparkles')), h('div', h('b.cut', `${v.id} is out`), h('div.small.muted.cut', `${v.type === 'snapshot' ? 'Snapshot' : 'New version'} · ${ago(Date.parse(v.at))}`)), btn('Try it', null, () => playVersion(v), { class: 'small' }), iconBtn('x', 'Not now', () => { localStorage.seen = v.id; drawNews(); })));
	};

	let told = S.update;
	const all = () => { hello.textContent = greeting(); drawChoice(); drawPlay(); if (told !== S.update) { told = S.update; drawNews(); } };
	on('state', all, scope);
	on('game', g => { if (g.profile === S.current) drawPlay(); if (g.state === 'over') setTimeout(drawAgain, 1500); }, scope);
	on('warm', () => { const st = S.games[S.current]?.state; if (!BUSY.includes(st)) drawHint(profile()); }, scope);
	on('versions', drawNews, scope);
	on('current', drawAgain, scope);
	all();
	drawAgain();
	drawNews();
	put(right, news, again, cafe);
	return [h('div.left', h('img.word', { src: 'art/wordmark.svg', alt: 'Hollow', draggable: false }), hello, choose, go, under), right];
}

/** The list of profiles under the button. */
function pick(anchor) {
	const items = [...S.profiles].sort((a, b) => b.played - a.played).map(p => [tile(p), p.name, async () => { await call('select', p.id); emit('current'); }, { sub: `${about(p)}${running(p.id) ? ' · running' : ''}`, on: p.id === S.current }]);
	if (items.length) items.push(null);
	items.push(['globe', 'Any version …', async () => { const v = await pickVersion(profile()?.game); if (v) playVersion(v, true); }], ['plus', 'New profile', () => newProfile()]);
	menu(anchor, items, { width: anchor.offsetWidth });
}

/** One click to a version: uses the profile that has it, or makes one. */
export async function playVersion(v, quiet) {
	const has = S.profiles.find(p => p.game === v.id);
	if (has) await call('select', has.id);
	else {
		await loadVersions();
		await call('create', { name: v.type === 'release' ? `Minecraft ${v.id}` : v.id, game: v.id, loader: v.fabric ? 'fabric' : 'none', icon: v.type === 'release' ? 'gem' : v.type === 'snapshot' ? 'wand-sparkles' : 'mountain', hue: v.type === 'release' ? 270 : v.type === 'snapshot' ? 292 : 236 });
	}
	emit('current');
	toast(quiet ? `${v.id} is chosen` : `${v.id} is ready to play`);
}
