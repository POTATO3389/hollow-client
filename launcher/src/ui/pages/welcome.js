import { S, app, btn, call, emit, fill, h, icon, plural, raw, tile, toast } from '../dom.js';
import { chime } from '../sound.js';
import { survey } from './import.js';
import { NAMED, WHY, picture, signIn } from './sign.js';
import { loadVersions } from './versions.js';

/** The first steps: how to play, what to play, and the mods that are here already. */
export default function welcome() {
	const box = h('div.box'), all = h('div.welcome', box);
	document.body.classList.add('first');
	app.scene.go({ zoom: 1.2, px: .5, py: .5, sx: .5, sy: .5, light: .82 });
	const show = (...kids) => { box.style.animation = 'none'; void box.offsetWidth; box.style.animation = ''; fill(box, kids); };
	const end = async () => {
		await call('welcomed');
		document.body.classList.remove('first');
		all.style.transition = 'opacity .35s';
		all.style.opacity = 0;
		setTimeout(() => all.remove(), 360);
		app.now = null;
		app.go('play', null, true);
		emit('current');
		chime([0, 4, 7, 12, 16], .05, .09);
	};

	const hello = () => show(h('img.word', { src: 'art/wordmark.svg', alt: 'Hollow' }), h('p.big', 'Every version of Minecraft, all of Modrinth, and a home made of amethyst. Setting it up takes a minute.'), btn('Let’s go', 'arrow-right', ways, { primary: true }));

	/** Who is playing. They sign in here, once. */
	const ways = () => {
		const row = (...b) => h('div.row', { style: { justifyContent: 'center' } }, b), next = btn('Next', 'arrow-right', pickGames, { primary: true });
		if (S.way === 'direct') return pickGames();
		if (S.way === 'sign') return show(h('h2', 'Who is playing?'), h('p.big', 'You need Minecraft: Java Edition. Sign in with Microsoft once, and from then on Play starts the game.'), h('p.muted.note', S.by === 'helper' ? NAMED : 'Your browser does the signing in, so Hollow never sees your password.'), row(btn('Later', null, pickGames), btn('Sign in with Microsoft', 'log-in', async () => { if (await signIn('', true)) pickGames(); }, { primary: true })));
		if (S.way === 'official') return show(h('h2', S.guest ? `Hi ${S.guest.name}!` : 'Who is playing?'), h('p.big', `${WHY} So about once a day, Play opens the Minecraft Launcher, and you press Play there, too:`), picture(), h('p.big', 'Every other time, Hollow starts Minecraft by itself.'), row(next));
		show(h('h2', 'You need the Minecraft Launcher'), h('p.big', `${WHY} Until then, the Minecraft Launcher does it. Install it, sign in there once and close it again.`), row(btn('Later', null, pickGames), btn('Get it', 'external-link', () => call('getLauncher')), btn('It is there now', 'check', async () => { await call('lookAround'); S.way === 'none' ? toast('Hollow cannot find it yet', true) : ways(); }, { primary: true })));
	};

	const pickGames = async () => {
		show(h('h2', 'What do you want to play?'), h('p.muted', 'Looking up the versions …'));
		const v = await loadVersions().catch(() => null), old = await raw('oldMods').catch(() => 0);
		if (!v) return show(h('h2', 'No connection'), h('p.big', 'Hollow needs the internet for its first steps.'), h('div.row', { style: { justifyContent: 'center' } }, btn('Try again', 'refresh-cw', pickGames, { primary: true }), btn('Skip', null, end)));
		const newest = S.own.includes(v.latest.release) ? v.latest.release : null, games = [];
		games.push({ on: true, name: S.cafe.name, game: S.cafe.game, icon: 'coffee', hue: 28, text: `Minecraft ${S.cafe.game}, ready for the cafe` });
		if (newest && newest !== S.cafe.game) games.push({ on: true, name: 'Newest', game: newest, icon: 'gem', hue: 270, text: `Minecraft ${newest}, the latest release` });
		for (const g of S.own) if (g !== newest && g !== S.cafe.game) games.push({ on: g === '1.21.11', name: 'PvP', game: g, icon: 'swords', hue: 304, text: `Minecraft ${g}` });
		if (!newest) games.push({ on: false, name: 'Newest', game: v.latest.release, icon: 'gem', hue: 270, text: `Minecraft ${v.latest.release}, with the speed mods` });
		const list = h('div.panel'), draw = () => fill(list, games.map(g => choice(tile(g), g.name, g.text, g.on, () => { g.on = !g.on; draw(); }, true)));
		draw();
		show(h('h2', 'What do you want to play?'), h('p.big', 'Each one becomes a profile with its own mods. You can add any other version later.'), list, h('div.row', { style: { justifyContent: 'center' } }, btn('Next', 'arrow-right', async () => {
			const made = [];
			for (const g of games.filter(x => x.on)) made.push(S.profiles.find(p => p.game === g.game && p.name === g.name) || await call('create', { name: g.name, game: g.game, loader: 'fabric', icon: g.icon, hue: g.hue, select: !made.length }));
			old && made.length ? mods(made, old) : end();
		}, { primary: true })));
	};

	const mods = (made, old) => {
		let to = made.find(p => p.game === '1.21.11') || made[0];
		const list = h('div.panel', { style: { padding: '18px', minHeight: '110px' } }), foot = h('div.row', { style: { justifyContent: 'center' } });
		const first = () => {
			fill(list, h('p', 'Hollow looks at each one, gets the right file for the version you choose from Modrinth, and leaves out what it does itself.'), h('div.row.wrap', { style: { marginTop: '14px' } }, made.map(p => h('button.chip', { class: p === to ? 'on' : '', onclick: () => { to = p; first(); } }, `${p.name} · ${p.game}`))));
			fill(foot, btn('Not now', null, end), btn('Have a look', 'search', run, { primary: true }));
		};
		const run = async () => {
			fill(foot);
			const r = await survey(to, undefined, list).catch(() => null);
			if (!r?.take) return first();
			fill(foot, btn('Not now', null, end), btn('Bring them along', 'check', async () => {
				const t = r.take();
				fill(foot);
				const said = h('p.muted', `Getting ${plural(t.length, 'mod')} …`);
				list.prepend(said);
				const done = t.length ? await call('take', to.id, t).catch(() => null) : { added: 0 };
				if (done?.added) toast(`${plural(done.added, 'mod')} added to ${to.name}`);
				end();
			}, { primary: true }));
		};
		show(h('h2', `You have ${old} mods already`), h('p.big', 'Do you want to bring them along?'), list, foot);
		first();
	};

	const choice = (ic, title, text, on, fn, many) => h('button.pick', { class: on ? 'on' : '', role: many ? 'checkbox' : 'radio', 'aria-checked': String(on), onclick: fn }, typeof ic === 'string' ? h('div.tile', { style: { '--h': 262 } }, icon(ic)) : ic, h('div', h('b', title), h('div.small.muted', text)), icon(on ? 'circle-check' : 'circle'));
	hello();
	return all;
}
