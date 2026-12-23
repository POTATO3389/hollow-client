import { S, dialog, emit, field, h, put, raw, seg } from '../dom.js';

let loading = null;

/** Every version of Minecraft there has ever been. Fetched once, then kept fresh by the main program. */
export function loadVersions(force) {
	if (S.versions && !force) return Promise.resolve(S.versions);
	return (loading ||= raw('versions', force).then(v => {
		S.versions = v;
		emit('versions', v);
		return v;
	}).finally(() => { loading = null; }));
}

const KIND = { release: 'Release', snapshot: 'Snapshot', old_beta: 'Beta', old_alpha: 'Alpha' };
const ROW = 42;
let last = 'release';

export const day = t => new Date(t).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });

export const tags = v => [
	S.own.includes(v.id) && h('span.tag', 'Hollow'),
	v.id === S.versions?.latest.release && h('span.tag.good', 'Newest'),
	v.id === S.versions?.latest.snapshot && v.type === 'snapshot' && h('span.tag.good', 'Newest snapshot'),
	v.id === S.cafe.game && h('span.tag.warm', S.cafe.name),
	!v.fabric && h('span.tag.dim', 'without mods'),
];

/** Lets the player choose from all versions. Resolves with one of them, or nothing. */
export function pickVersion(current, title = 'Which Minecraft?') {
	return dialog(title, close => {
		let kind = last, word = '', shown = [];
		const list = h('div.vlist', { tabIndex: 0 }), space = h('div'), none = h('div.empty', h('h3', 'No version like that'), h('p', 'Try something shorter, like 1.8.'));
		list.append(space);
		const draw = () => {
			const from = Math.max(0, Math.floor(list.scrollTop / ROW) - 4), to = Math.min(shown.length, from + Math.ceil(list.clientHeight / ROW) + 9);
			space.replaceChildren(...shown.slice(from, to).map((v, i) => h('button.vrow', { class: v.id === current ? 'on' : '', style: { top: `${(from + i) * ROW}px` }, onclick: () => close(v) }, h('b.cut', v.id), h('time', day(v.at)), h('div.tags', tags(v)), h('span.small.muted', v.here ? 'installed' : KIND[v.type]))));
		};
		const filter = () => {
			const w = word.trim().toLowerCase();
			shown = S.versions.list.filter(v => (kind === 'all' || (kind === 'old' ? v.type.startsWith('old') : v.type === kind)) && (!w || v.id.toLowerCase().includes(w)));
			// what starts with the word comes first: 1.8 before 1.18
			if (w) shown.sort((a, b) => Number(b.id.toLowerCase().startsWith(w)) - Number(a.id.toLowerCase().startsWith(w)));
			space.style.height = `${shown.length * ROW}px`;
			none.remove();
			if (!shown.length) list.append(none);
			list.scrollTop = 0;
			draw();
		};
		const search = field('search', 'Search all versions', '', v => { word = v; if (v && kind !== 'all' && !S.versions.list.some(x => (kind === 'old' ? x.type.startsWith('old') : x.type === kind) && x.id.toLowerCase().includes(v.trim().toLowerCase()))) { kind = 'all'; tabs.children[3].click(); } filter(); }, { enter: () => shown[0] && close(shown[0]) });
		const tabs = seg([['release', 'Releases'], ['snapshot', 'Snapshots'], ['old', 'Beta & Alpha'], ['all', 'All']], kind, v => { kind = last = v; filter(); });
		list.addEventListener('scroll', () => requestAnimationFrame(draw), { passive: true });
		loadVersions().then(() => {
			const mine = S.versions.list.find(v => v.id === current);
			if (mine) { const k = mine.type.startsWith('old') ? 'old' : mine.type; if (k !== kind) tabs.children[['release', 'snapshot', 'old'].indexOf(k)].click(); }
			filter();
			const i = shown.indexOf(mine);
			if (i > 4) { list.scrollTop = i * ROW - list.clientHeight / 2; draw(); }
			search.input.focus();
		}).catch(() => put(list, h('div.empty', h('h3', 'The list of versions could not be loaded'), h('p', 'Check your connection and try again.'))));
		return [h('div.tools', search, tabs), list, h('div', { style: { height: '14px' } })];
	}, { class: 'versions' });
}
