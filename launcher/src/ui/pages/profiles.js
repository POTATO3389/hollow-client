import { S, ago, app, ask, btn, call, dialog, emit, field, fill, h, icon, iconBtn, mb, menu, on, pic, plural, profile, put, raw, seg, span, tile, toast, toggle } from '../dom.js';
import { cluster, fit } from '../crystals.js';
import { about, running, start } from './play.js';
import { showLog } from './console.js';
import { importMods } from './import.js';
import { loadVersions, pickVersion, tags } from './versions.js';

export const LOOKS = ['gem', 'pickaxe', 'swords', 'sword', 'shield', 'crown', 'coffee', 'flame', 'moon', 'star', 'sparkles', 'wand-sparkles', 'heart', 'tree-pine', 'mountain', 'compass', 'rocket', 'ghost', 'skull', 'rabbit', 'bomb', 'snowflake', 'gamepad-2', 'drumstick'];
const HUES = [270, 254, 238, 212, 286, 304, 322, 342, 28, 160];

export default function profiles(scope, what) {
	const p = what?.id && profile(what.id);
	return p ? detail(scope, p, what.tab || 'mod') : grid(scope);
}

// ---- all of them
function grid(scope) {
	const box = h('div.grid');
	const draw = () => {
		fill(box, S.profiles.map(p => card(p)), h('button.card.prof.add', { onclick: () => newProfile() }, icon('plus'), 'New profile'));
		requestAnimationFrame(() => box.querySelectorAll('canvas[data-seed]').forEach(c => { const [g, w, hh] = fit(c); cluster(g, w - 26, hh + 12, -2.12, hh * .86, 9, Number(c.dataset.seed), .62, 1, .92, Number(c.dataset.hue) - 270); }));
	};
	draw();
	let last = JSON.stringify(S.profiles) + S.current;
	on('state', () => { const now = JSON.stringify(S.profiles) + S.current; if (now !== last) { last = now; draw(); } }, scope);
	on('game', draw, scope);
	return h('div.sheet', h('header', h('h1', 'Profiles'), h('div.grow'), btn('Mod pack', 'package-open', () => app.go('discover', { type: 'modpack' })), btn('New profile', 'plus', () => newProfile(), { primary: true, class: 'small' })), box);
}

const seed = s => [...s].reduce((a, c) => (a * 31 + c.charCodeAt(0)) % 99991, 7) + 3;

function card(p) {
	const more = iconBtn('ellipsis', 'More', () => menu(more, [
		['folder-open', 'Open the folder', () => call('folder', p.id)],
		['copy', 'Copy', () => copy(p)],
		['terminal', 'What the game said', () => showLog(p.id)],
		null,
		['trash-2', 'Delete', () => remove(p)],
	], { right: true }));
	return h('div.card.hot.prof', { class: p.id === S.current ? 'now' : '', role: 'button', tabIndex: 0, onclick: () => app.go('profiles', { id: p.id }), onkeydown: e => { if (e.key === 'Enter' && e.target === e.currentTarget) app.go('profiles', { id: p.id }); } },
		h('canvas', { 'data-seed': String(seed(p.id)), 'data-hue': String(p.hue) }), tile(p), h('h3.cut', p.name), h('div.small.muted', about(p)), h('div.small.muted', running(p.id) ? h('span.tag.good', 'Running') : p.played ? `${ago(p.played)} · ${span(p.seconds)}` : 'Not played yet'),
		h('div.btnrow.row', { style: { gap: '4px' } }, more, btn('Play', 'play', () => start(p.id), { primary: true, class: 'small' })));
}

async function copy(p) {
	const c = await call('copy', p.id);
	toast(`${c.name} is ready`);
}

export async function remove(p) {
	const yes = await ask(`Delete ${p.name}?`, [(p.share ?? S.settings.share) ? 'Its mods and settings go to the bin. Your worlds, packs and screenshots stay in the normal Minecraft folder.' : 'Its folder goes to the bin, with the worlds, mods and screenshots in it.'], 'Delete', { bad: true, icon: 'trash-2' });
	if (!yes) return;
	await call('remove', p.id);
	toast(`${p.name} is gone`);
	if (app.now.page === 'profiles' && app.now.what) app.go('profiles');
}

// ---- one of them
const TABS = [['mod', 'Mods'], ['resourcepack', 'Packs'], ['shader', 'Shaders'], ['worlds', 'Worlds'], ['shots', 'Screenshots'], ['settings', 'Settings']];

function detail(scope, p, tab) {
	const head = h('div.profhead'), body = h('div'), sheet = h('div.sheet', head, h('div.bar2', seg(TABS.filter(t => p.loader === 'fabric' || t[0] !== 'mod'), p.loader !== 'fabric' && tab === 'mod' ? (tab = 'worlds') : tab, v => { tab = v; app.patch({ id: p.id, tab }); sheet.scrollTop = 0; show(); })), body);
	const drawHead = () => {
		const now = profile(p.id);
		if (!now) return;
		p = now;
		const look = h('button', { class: 'plain', style: { border: 0, background: 'none', padding: 0 }, tip: 'Change its look', onclick: () => looks(p) }, tile(p));
		fill(head, iconBtn('arrow-left', 'All profiles', () => app.go('profiles')), look, h('div', { style: { flex: 1, minWidth: 0 } }, h('h1.cut', p.name), h('div.muted', about(p), p.played ? ` · ${span(p.seconds)} played` : '')), iconBtn('folder-open', 'Open the folder', () => call('folder', p.id)), running(p.id) ? btn('Running', 'gamepad-2', () => app.go('play'), { class: 'small' }) : btn('Play', 'play', () => { start(p.id); app.go('play'); }, { primary: true }));
	};
	let mine = [];
	const show = () => {
		mine.splice(0).forEach(f => f());
		body.replaceChildren();
		put(body, tab === 'worlds' ? worldsTab(p) : tab === 'shots' ? shotsTab(p) : tab === 'settings' ? settingsTab(p, mine) : contentTab(p, tab, mine));
	};
	on('state', drawHead, scope);
	on('game', drawHead, scope);
	scope.push(() => mine.forEach(f => f()));
	drawHead();
	show();
	return sheet;
}

const NOUN = { mod: 'mod', resourcepack: 'resource pack', shader: 'shader' };

/** Mods, resource packs or shaders of a profile. */
function contentTab(p, type, scope) {
	let all = [], word = '', newer = null;
	const list = h('div'), top = h('div.bar2'), upd = h('span');
	const search = field('search', `Search your ${NOUN[type]}s`, '', v => { word = v.toLowerCase(); draw(); }, { small: true });
	search.style.width = '260px';
	put(top, search, h('div.grow'), upd, type === 'mod' ? btn('From another folder', 'folder-open', () => importMods(p), { class: 'small' }) : null, btn('Add a file', 'plus', async () => { if ((await call('pick', p.id)).length) load(); }, { class: 'small' }), btn(`Find ${NOUN[type]}s`, 'search', () => app.go('discover', { type, to: p.id }), { primary: true, class: 'small' }));
	const drawUpd = () => fill(upd, newer === null ? btn('Look for updates', 'refresh-cw', async () => { newer = await call('updates', p.id); if (!newer.length) { toast('Everything is up to date'); newer = null; } drawUpd(); draw(); }, { class: 'small' }) : btn(`Update ${newer.length}`, 'download', async () => { await call('update', p.id, newer); toast(newer.length === 1 ? `${newer[0].name} is up to date` : `${newer.length} are up to date`); newer = null; drawUpd(); load(); }, { class: 'small' }));
	const row = m => {
		const n = newer?.find(x => x.file === m.file && x.type === type), t = type === 'mod' && toggle(m.on, async on => {
			// Hollow itself is switched in the profile, not by renaming a file
			if (m.own) { await call('change', p.id, { hollow: on }); return load(); }
			await call('toggle', p.id, type, m.file, on).catch(() => {});
			load();
		}, `${m.name} on or off`);
		return h('div.item', { class: m.on ? '' : 'off' }, m.own ? h('div.pic', h('img', { src: 'art/icon.png', width: 40, height: 40, alt: '' })) : pic(m.icon, type === 'mod' ? 'package' : 'image'),
			h('div.mid', h('div.row', { style: { gap: '8px' } }, h('b.cut', m.own ? 'Hollow Client' : m.name), m.version && !m.own && h('span.small.muted.cut', { style: { maxWidth: '180px' } }, m.version), n && h('span.tag.good', `${n.to} is out`), m.waits && h('span.tag.warm', `waits for ${m.waits}`), m.other && h('span.tag.warm', `made for ${m.other}`)), h('div.small.muted.cut', m.own ? 'HUD, menus, home screen and everything that is built in' : m.why || m.about || m.file)),
			h('div.acts', m.slug && iconBtn('info', 'About', () => app.go('discover', { type, to: p.id, open: m.slug })), !m.own && iconBtn('trash-2', 'Remove', async () => {
				const by = m.id && all.filter(x => x.on && !x.own && x.needsIds?.includes(m.id));
				if (by?.length && !(await ask(`Remove ${m.name}?`, `${by.map(x => x.name).slice(0, 4).join(', ')} ${by.length === 1 ? 'needs' : 'need'} it and will not start without it.`, 'Remove anyway', { bad: true }))) return;
				await call('drop', p.id, type, m.file);
				load();
			}, { class: 'bad' })), t);
	};
	const part = (title, items) => items.length ? [h('h3', { style: { fontSize: '14px', margin: '20px 0 9px', color: 'var(--muted)' } }, `${title} · ${items.length}`), h('div.list', items.map(row))] : null;
	const draw = () => {
		const s = all.filter(m => !word || `${m.name} ${m.file} ${m.about} ${m.why}`.toLowerCase().includes(word));
		if (!all.length) return fill(list, h('div.empty', icon(type === 'mod' ? 'package' : type === 'shader' ? 'sun' : 'image'), h('h3', `No ${NOUN[type]}s yet`), h('p', 'Find some on Modrinth, or drop files into this window.')));
		if (!s.length) return fill(list, h('div.empty', h('h3', 'Nothing with that name')));
		if (type !== 'mod') return fill(list, h('div.list', s.map(row)), type === 'resourcepack' ? h('p.small.muted', { style: { marginTop: '12px' } }, 'Switch packs on and off in the game under Options → Resource Packs.') : null);
		const own = s.filter(m => m.own), fast = s.filter(m => m.boost && !m.own), needed = s.filter(m => m.needed && !m.boost && !m.own), mine = s.filter(m => !m.own && !m.boost && !m.needed);
		fill(list, own.length ? h('div.list', own.map(row)) : null, part('Your mods', mine), part('For more speed', fast), part('Needed by the others', needed));
	};
	const load = async () => {
		all = await call('mods', p.id, type);
		if (type === 'mod' && !all.some(m => m.own) && p.loader === 'fabric' && S.own.includes(p.game)) all.unshift({ own: true, on: p.hollow, name: 'Hollow Client', file: '', about: '' });
		draw();
	};
	on('content', id => { if (id === p.id) load(); }, scope);
	load().then(() => { if (type === 'mod' && all.some(m => !m.own && !m.project)) raw('label', p.id).then(load).catch(() => {}); });
	drawUpd();
	return [top, type === 'mod' && p.loader === 'fabric' && p.boosted !== p.game ? h('div.opt', { style: { marginBottom: '8px' } }, icon('zap'), h('div', h('b', 'Speed mods are not installed yet'), h('div.muted', 'Hollow gets them from Modrinth with the first start. You can do it now, too.')), btn('Install', 'download', async () => { await call('boost', p.id); toast('Installed'); app.redraw(); }, { class: 'small' })) : null, list];
}

function worldsTab(p) {
	const box = h('div');
	call('worlds', p.id).then(list => fill(box, list.length ? h('div.list', list.map(w => h('div.item', w.icon ? h('img.pic', { src: w.icon, alt: '', style: { imageRendering: 'auto' } }) : pic(null, 'box'), h('div.mid', h('b.cut', w.name), h('div.small.muted.cut', [w.mode, w.version, ago(w.played)].filter(Boolean).join(' · '))), w.version && w.version !== p.game ? h('span.tag.dim', { tip: 'Minecraft may have to convert it. Make a copy first.' }, `from ${w.version}`) : null, btn('Play', 'play', () => { start(p.id, { world: w.id }); app.go('play'); }, { class: 'small' })))) : h('div.empty', icon('box'), h('h3', 'No worlds yet'), h('p', 'Worlds you make in the game show up here.'))));
	return [h('div.bar2', h('div.muted', (p.share ?? S.settings.share) ? 'These are the worlds of your normal Minecraft.' : 'These worlds belong to this profile only.')), box];
}

function shotsTab(p) {
	const box = h('div');
	call('shots', p.id).then(list => fill(box, list.length ? h('div.shots', list.map(s => h('button', { tip: `${ago(s.at)} · opens the folder`, onclick: () => call('openShot', p.id, s.name) }, h('img', { src: s.url, loading: 'lazy', alt: s.name })))) : h('div.empty', icon('camera'), h('h3', 'No screenshots yet'), h('p', 'Press F2 in the game.'))));
	return box;
}

const opt = (title, text, ...ctl) => h('div.opt', h('div', h('b', title), text && h('div.muted', text)), ctl);

export function memory(value, fn, auto) {
	const max = Math.max(4, Math.floor(S.memory - 2)), say = h('div.d', { style: { width: '92px', textAlign: 'right' } });
	const show = v => { say.textContent = v ? `${v} GB` : auto; r.style.setProperty('--v', `${v / max * 100}%`); };
	const r = h('input', { type: 'range', min: 0, max, step: .5, value: value || 0, 'aria-label': 'Memory', oninput: e => show(Number(e.target.value)), onchange: e => fn(Number(e.target.value)) });
	show(value || 0);
	return h('div.row', { style: { gap: '18px' } }, r, say);
}

function settingsTab(p, scope) {
	const box = h('div.set', { style: { maxWidth: '760px' } });
	const set = patch => call('change', p.id, patch);
	const draw = () => {
		p = profile(p.id);
		if (!p) return;
		const v = S.versions?.list.find(x => x.id === p.game), share = p.share ?? S.settings.share;
		const name = field(null, 'Name', p.name, x => { if (x.trim()) set({ name: x.trim() }); }, { small: true, wait: 500 });
		name.style.width = '260px';
		fill(box, opt('Name', null, name),
			opt('Version', v ? h('span.row', { style: { gap: '6px', marginTop: '4px' } }, tags(v)) : null, btn(p.game, 'chevron-down', async () => { const n = await pickVersion(p.game); if (n && n.id !== p.game) { await set({ game: n.id, ...(n.fabric ? {} : { loader: 'none' }) }); toast(`${p.name} is now ${n.id}`); moved(p.id, n); } }, { class: 'end' })),
			opt('Mods', v && !v.fabric ? 'There is no Fabric for this version.' : 'Fabric loads your mods, Hollow included.', toggle(p.loader === 'fabric', x => set({ loader: x ? 'fabric' : 'none' }).then(() => app.redraw()), 'Mods')),
			p.loader === 'fabric' && opt('Hollow in the game', S.own.includes(p.game) ? 'HUD, menus, home screen and all built-in features.' : `Made for ${S.own.join(', ')}. Here you get the speed mods and your own ones.`, toggle(p.hollow && S.own.includes(p.game), x => set({ hollow: x }), 'Hollow in the game')),
			opt('Share worlds, packs and screenshots', 'Uses the ones of your normal Minecraft. Off: this profile has its own.', toggle(share, x => set({ share: x }), 'Share')),
			h('div.opt.tall', h('div', h('b', 'Memory'), h('div.muted', 'All the way left uses the amount from the settings.')), memory(p.memory, x => set({ memory: x }), 'Standard')),
			h('div.opt.tall', h('div', h('b', 'Java arguments'), h('div.muted', 'For people who know what they are doing.')), field('terminal', 'none', p.args, x => set({ args: x }), { small: true, wait: 700 })),
			opt('Delete this profile', null, btn('Delete', 'trash-2', () => remove(p), { class: 'bad small' })));
	};
	draw();
	let last = JSON.stringify(p);
	on('state', () => { const n = JSON.stringify(profile(p.id)); if (n !== last && !box.contains(document.activeElement?.closest('input[type=text], input[type=range]'))) draw(); last = n; }, scope);
	on('versions', draw, scope);
	return box;
}

/** After a new version was chosen: brings the mods along and says what happened to them. */
async function moved(id, v) {
	if (!v.fabric || profile(id)?.loader !== 'fabric') return;
	const r = await call('renew', id);
	emit('content', id);
	if (r.waiting.length) dialog(`Not ready for ${v.id} yet`, close => [h('div.body', { style: { width: '460px' } }, h('p', `${r.waiting.length === 1 ? 'This mod has' : 'These mods have'} no file for ${v.id} on Modrinth. ${r.waiting.length === 1 ? 'It is' : 'They are'} switched off, so the game starts, and ${r.waiting.length === 1 ? 'comes' : 'come'} back when you choose a version ${r.waiting.length === 1 ? 'it knows' : 'they know'}.`), h('ul', { style: { margin: '12px 0 0', paddingLeft: '18px' } }, r.waiting.map(n => h('li', n)))), h('footer', btn('All right', 'check', () => close(), { primary: true, class: 'small' }))]);
	else if (r.fresh) toast(`${plural(r.fresh, 'mod')} updated for ${v.id}`);
}

/** Icon and colour. */
function lookPicker(now, fn) {
	const box = h('div', { style: { display: 'grid', gap: '12px' } });
	const draw = () => fill(box,
		h('div.row.wrap', { style: { gap: '8px' } }, HUES.map(x => h('button', { 'aria-label': `Colour ${x}`, style: { border: 0, padding: '3px', background: now.hue === x ? '#f6f1ff' : 'none', borderRadius: '9px 0', cornerShape: 'bevel' }, onclick: () => { now.hue = x; fn(now); draw(); } }, h('div', { style: { width: '26px', height: '26px', borderRadius: '7px 0', cornerShape: 'bevel', background: `linear-gradient(135deg, hsl(${x} 96% 78%), hsl(${x} 72% 46%))` } })))),
		h('div.row.wrap', { style: { gap: '6px' } }, LOOKS.map(x => h('button.icon', { class: x === now.icon ? 'on' : '', 'aria-label': x, style: x === now.icon ? { background: '#6b3bd0', color: '#fff' } : {}, onclick: () => { now.icon = x; fn(now); draw(); } }, icon(x)))));
	draw();
	return box;
}

const looks = p => dialog('Its look', close => { const now = { icon: p.icon, hue: p.hue }; return [h('div.body', { style: { width: '470px' } }, lookPicker(now, n => call('change', p.id, { ...n }))), h('footer', btn('Done', 'check', () => close(), { primary: true, class: 'small' }))]; });

export function newProfile() {
	return dialog('New profile', close => {
		const now = { name: '', game: null, fabric: true, loader: 'fabric', icon: 'gem', hue: 270 };
		const shape = h('div'), ver = h('div'), mods = h('div');
		const draw = () => {
			fill(shape, tile(now));
			fill(ver, btn(now.game || 'Choose', 'chevron-down', async () => { const v = await pickVersion(now.game); if (v) use(v); }, { class: 'end' }));
			fill(mods, toggle(now.loader === 'fabric', x => { now.loader = x ? 'fabric' : 'none'; }, 'Mods'));
			mods.firstChild.disabled = !now.fabric;
			name.input.placeholder = now.game ? `Minecraft ${now.game}` : 'Name';
		};
		const use = v => { now.game = v.id; now.fabric = v.fabric; now.loader = v.fabric ? 'fabric' : 'none'; draw(); };
		const name = field(null, 'Name', '', x => { now.name = x; });
		loadVersions().then(v => { if (!now.game) use(v.list.find(x => x.id === (S.own.includes(v.latest.release) ? v.latest.release : S.own.at(-1) || v.latest.release)) || v.list[0]); }).catch(() => {});
		draw();
		setTimeout(() => name.input.focus(), 30);
		return [h('div.body', { style: { width: '540px', display: 'grid', gap: '10px' } },
			h('div.row', { style: { gap: '14px' } }, shape, h('div', { style: { flex: 1 } }, name)),
			opt('Version', 'Every release, snapshot, beta and alpha.', ver), opt('Mods', 'Fabric, Hollow and the speed mods.', mods),
			h('div', { style: { padding: '8px 2px 2px' } }, lookPicker(now, () => draw()))),
		h('footer', btn('Cancel', null, () => close()), btn('Create', 'check', async () => {
			if (!now.game) return toast('Choose a version first', true);
			const p = await call('create', { name: now.name.trim() || `Minecraft ${now.game}`, game: now.game, loader: now.loader, icon: now.icon, hue: now.hue });
			close(p);
			emit('current');
			toast(`${p.name} is ready`);
		}, { primary: true, class: 'small' }))];
	});
}

void mb; void plural;
