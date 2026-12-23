import { S, ago, app, btn, call, count, dialog, emit, field, fill, h, icon, iconBtn, menu, on, pic, plural, profile, put, raw, seg, tile, toast } from '../dom.js';
import { markdown } from '../markdown.js';
import { about, start } from './play.js';

const TYPES = [['mod', 'Mods'], ['resourcepack', 'Resource packs'], ['shader', 'Shaders'], ['modpack', 'Mod packs']];
const SORTS = { relevance: 'Best match', downloads: 'Most downloads', follows: 'Most loved', newest: 'Newest', updated: 'Just updated' };
const NICE = { 'game-mechanics': 'Game play', 'worldgen': 'World', 'equipment': 'Gear', 'mobs': 'Mobs', 'optimization': 'Speed', 'decoration': 'Decoration', 'adventure': 'Adventure', 'utility': 'Helpers', 'technology': 'Technology', 'magic': 'Magic', 'food': 'Food', 'storage': 'Storage', 'social': 'Chat', 'transportation': 'Travel', 'management': 'Management', 'minigame': 'Mini games', 'economy': 'Economy', 'library': 'Libraries', 'cursed': 'Cursed', 'kitchen-sink': 'Everything', 'lightweight': 'Light', 'multiplayer': 'Multiplayer', 'challenging': 'Hard', 'quests': 'Quests', 'combat': 'Combat', 'vanilla-like': 'Like vanilla', 'simplistic': 'Simple', 'realistic': 'Realistic', 'themed': 'Themed', 'tweaks': 'Tweaks', 'cartoon': 'Cartoon', 'fantasy': 'Fantasy', 'semi-realistic': 'Half realistic' };
const nice = c => NICE[c] || c[0].toUpperCase() + c.slice(1).replaceAll('-', ' ');
// the search is still there when you come back
const now = { type: 'mod', query: '', cats: [], sort: 'relevance', to: null };
let cats = null;

export default function discover(scope, what) {
	if (what?.type && what.type !== now.type) Object.assign(now, { type: what.type, cats: [], query: '' });
	if (what?.to) now.to = what.to;
	const target = () => profile(now.to) || profile();
	let have = new Map(), run = 0, offset = 0, total = 0, busy = false;
	const grid = h('div.results'), end = h('div'), chips = h('div.row.wrap', { style: { gap: '6px', marginTop: '11px' } }), to = h('button.btn', { onclick: () => menu(to, S.profiles.map(p => [tile(p), p.name, () => { now.to = p.id; drawTo(); begin(); }, { sub: about(p), on: p.id === target()?.id }]), { right: true, width: 250 }) });
	const drawTo = () => { const p = target(); to.hidden = now.type === 'modpack' || !p; if (p) { const t = tile(p); Object.assign(t.style, { width: '22px', height: '22px', borderRadius: '6px 0' }); t.firstChild.style.fontSize = '12px'; fill(to, t, h('span.cut', { style: { maxWidth: '150px' } }, `For ${p.name}`), icon('chevron-down')); } };
	const sheet = h('div.sheet');

	const loadHave = async () => {
		const p = target();
		have = new Map();
		if (!p || now.type === 'modpack') return;
		for (const m of await raw('mods', p.id, now.type).catch(() => [])) if (m.project) have.set(m.project, m);
	};
	const install = async (hit, b) => {
		const p = target();
		if (now.type === 'modpack') {
			const made = await call('pack', hit.project_id || hit.id);
			toast(`${made.name} is ready to play`);
			emit('current');
			return app.go('play');
		}
		if (!p) return toast('Make a profile first', true);
		const r = await call('add', p.id, [{ id: hit.project_id || hit.id }], now.type);
		if (!r.added.length) return toast(`${hit.title} has no file for ${p.game}`, true);
		toast(r.added.length > 1 ? `${hit.title} is in ${p.name}, with ${plural(r.added.length - 1, 'mod')} it needs` : `${hit.title} is in ${p.name}`);
		if (r.missing.length) toast(`It also needs ${r.missing.join(', ')}, which ${r.missing.length === 1 ? 'has' : 'have'} no file for ${p.game}`, true);
		await loadHave();
		if (b?.isConnected) b.replaceWith(action(hit));
		grid.querySelectorAll('[data-id]').forEach(e => { const x = have.has(e.dataset.id), a = e.querySelector('.act'); if (x && a && !a.classList.contains('tag')) a.replaceWith(action({ project_id: e.dataset.id, title: '', slug: '' })); });
	};
	const action = hit => {
		const inside = now.type === 'mod' && target()?.hollow && S.own.includes(target().game) && S.inside[hit.slug];
		if (have.has(hit.project_id || hit.id)) return h('span.tag.good.act', icon('check'), 'Installed');
		if (inside) return h('span.tag.act', { tip: `Hollow does this itself: ${inside}` }, icon('gem'), 'Built in');
		const b = btn(now.type === 'modpack' ? 'Install' : 'Add', now.type === 'modpack' ? 'download' : 'plus', () => install(hit, b), { class: 'small act' });
		return b;
	};
	const card = hit => h('div.card.hot.res', { role: 'button', tabIndex: 0, 'data-id': hit.project_id, onclick: () => show(hit.project_id, hit), onkeydown: e => { if (e.key === 'Enter' && e.target === e.currentTarget) show(hit.project_id, hit); } },
		pic(hit.icon_url), h('div', { style: { flex: 1, minWidth: 0 } }, h('h3.cut', hit.title), h('p', hit.description), h('div.meta', h('span', icon('download'), count(hit.downloads)), h('span', icon('heart'), count(hit.follows)), h('span.cut', `by ${hit.author}`))), action(hit));

	const more = async () => {
		if (busy || (offset && offset >= total)) return;
		busy = true;
		const mine = run, p = target();
		fill(end, h('div.empty', { style: { padding: '30px' } }, h('div.bar.idle', { style: { width: '160px' } }, h('i'))));
		try {
			const r = await raw('search', { query: now.query, type: now.type, game: now.type === 'modpack' ? undefined : p?.game, loader: 'fabric', categories: now.cats, sort: now.sort, offset });
			if (mine !== run) return;
			total = r.total_hits;
			offset += r.hits.length;
			put(grid, r.hits.map(card));
			end.replaceChildren();
			if (!total) fill(end, h('div.empty', icon('search'), h('h3', 'Nothing found'), h('p', now.query ? `Nothing called “${now.query}” for ${p?.game || 'this version'}.` : `Nothing here for ${p?.game || 'this version'} yet.`)));
		} catch (e) {
			if (mine === run) fill(end, h('div.empty', icon('wifi-off'), h('h3', 'Modrinth does not answer'), h('p', e.message), btn('Try again', 'refresh-cw', () => more(), { class: 'small' })));
		} finally {
			if (mine === run) { busy = false; if (sheet.scrollHeight <= sheet.clientHeight + 200 && offset < total) more(); }
		}
	};
	const begin = async () => {
		run++;
		busy = false;
		offset = total = 0;
		await loadHave();
		grid.replaceChildren();
		sheet.scrollTop = 0;
		more();
	};
	const drawChips = async () => {
		cats ||= await raw('categories').catch(() => null);
		const list = (cats || []).filter(c => c.project_type === (now.type === 'shader' ? 'shader' : now.type) && ['categories', 'style', 'features'].includes(c.header) && c.name in NICE).map(c => c.name);
		fill(chips, list.slice(0, 18).map(c => h('button.chip', { class: now.cats.includes(c) ? 'on' : '', onclick: e => { now.cats = now.cats.includes(c) ? now.cats.filter(x => x !== c) : [...now.cats, c]; e.currentTarget.classList.toggle('on'); begin(); } }, nice(c))));
	};
	const search = field('search', 'Search Modrinth', now.query, v => { if (v === now.query) return; now.query = v; begin(); }, { wait: 260 });
	search.style.flex = '1';
	const sort = h('button.btn', { onclick: () => menu(sort, Object.entries(SORTS).map(([k, l]) => ['arrow-up-down', l, () => { now.sort = k; sort.lastChild.textContent = l; begin(); }, { on: k === now.sort }]), { right: true }) }, icon('arrow-up-down'), h('span', SORTS[now.sort]));
	put(sheet, h('div.tools2', h('div.row', { style: { marginBottom: '12px' } }, seg(TYPES, now.type, v => { Object.assign(now, { type: v, cats: [] }); app.patch({ type: v }); drawTo(); drawChips(); begin(); }), h('div.grow'), to), h('div.row', search, sort), chips), grid, end);
	sheet.addEventListener('scroll', () => { if (sheet.scrollTop + sheet.clientHeight > sheet.scrollHeight - 700) more(); }, { passive: true });

	// ---- one project, in a drawer on the right
	let drawer = null;
	const shut = () => { drawer?.remove(); drawer = null; };
	const show = async (id, hit) => {
		shut();
		const box = h('div.in'), acts = h('div.acts');
		drawer = h('div.drawer', box, acts);
		sheet.after(drawer);
		const top = p => {
			const art = (p.gallery || []).find(g => g.featured) || p.gallery?.[0], src = typeof art === 'string' ? art : art?.url;
			return [src ? h('img.hero', { src, alt: '', onerror: e => e.target.replaceWith(h('div.hero.none')) }) : h('div.hero.none'), h('div.titl', pic(p.icon_url), h('div', { style: { minWidth: 0 } }, h('h2.cut', { style: { fontSize: '21px' } }, p.title), h('div.meta', h('span', icon('download'), count(p.downloads)), h('span', icon('heart'), count(p.followers ?? p.follows)), h('span', `updated ${ago(Date.parse(p.updated || p.date_modified))}`))))];
		};
		const close = iconBtn('x', 'Close', shut, { style: { position: 'absolute', right: '14px', top: '12px', zIndex: 2, background: '#0c0716b3' } });
		drawer.append(close);
		if (hit) fill(box, top(hit), h('p', { style: { margin: '16px 0' } }, hit.description));
		const p = await call('project', id).catch(() => null);
		if (!drawer || !box.isConnected) return;
		if (!p) return shut();
		const pictures = (p.gallery || []).filter(g => g.url);
		fill(box, top(p), h('p', { style: { margin: '16px 0', color: 'var(--bright)' } }, p.description), pictures.length ? h('div.thumbs', pictures.slice(0, 16).map(g => h('img', { src: g.url, alt: g.title || '', loading: 'lazy', onclick: () => zoom(g.raw_url || g.url) }))) : null, h('div.md', markdown(p.body || '')));
		const like = { ...p, project_id: p.id };
		fill(acts, action(like), h('div.grow'), [['Website', p.wiki_url], ['Source', p.source_url], ['Help', p.discord_url || p.issues_url]].filter(l => /^https?:/.test(l[1] || '')).map(([l, u]) => btn(l, null, () => call('browse', u), { class: 'small' })), btn('Modrinth', 'external-link', () => call('browse', `https://modrinth.com/${p.project_type}/${p.slug}`), { class: 'small' }));
	};
	const zoom = src => dialog(null, close => h('img', { src, alt: '', onclick: () => close() }), { class: 'zoomed' });
	const key = e => { if (e.key === 'Escape' && drawer && !document.querySelector('dialog[open]')) shut(); };
	addEventListener('keydown', key);
	scope.push(() => removeEventListener('keydown', key));
	sheet.addEventListener('pointerdown', e => { if (drawer && !e.target.closest('.res')) shut(); });

	on('content', id => { if (id === target()?.id) loadHave(); }, scope);
	drawTo();
	drawChips();
	begin();
	if (what?.open) show(what.open);
	void start;
	return sheet;
}
