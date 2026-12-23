import { S, app, btn, call, dialog, h, icon, on, profile, put, seg, toast } from '../dom.js';

/** The game's own words, live. */
export function showLog(id) {
	const scope = [], p = profile(id);
	let follow = true, only = 'all', lines = [];
	const box = h('div.lines', { tabIndex: 0 });
	const shown = l => only === 'all' || /WARN|ERROR|FATAL/.test(l.level || '');
	const row = l => h('div', { class: l.level || '' }, l.time && h('i', `${l.time} `), l.text);
	const add = more => {
		lines.push(...more);
		const f = document.createDocumentFragment();
		for (const l of more) if (shown(l)) f.append(row(l));
		box.append(f);
		while (box.childElementCount > 3000) box.firstChild.remove();
		if (follow) box.scrollTop = box.scrollHeight;
	};
	const all = () => { box.replaceChildren(); const l = lines; lines = []; add(l); };
	box.addEventListener('scroll', () => { follow = box.scrollHeight - box.scrollTop - box.clientHeight < 40; }, { passive: true });
	const d = dialog(`What ${p?.name || 'the game'} says`, () => box, {
		class: 'console',
		head: [seg([['all', 'Everything'], ['bad', 'Problems']], only, v => { only = v; all(); }), btn('Copy', 'copy', async () => { await navigator.clipboard.writeText(lines.map(l => `${l.time ? `[${l.time}] ` : ''}${l.level ? `${l.level}: ` : ''}${l.text}`).join('\n')); toast('Copied'); }, { class: 'small' })],
	});
	raw(id).then(l => { if (l.length) add(l); else put(box, h('div.muted', 'Nothing yet. The words appear here while the game runs.')); });
	on('log', e => { if (e.profile === id) add(e.lines); }, scope);
	d.then(() => scope.forEach(f => f()));
	return d;
}
const raw = id => call('log', id).catch(() => []);

/** The game has stopped by itself: what happened and what helps, in plain words. */
export function crashed(g) {
	const p = profile(g.profile), x = g.problem;
	if (!p || !x) return;
	dialog(null, close => [
		h('div.body', { style: { width: '520px', paddingTop: '26px' } },
			h('div.row', { style: { alignItems: 'flex-start', gap: '16px' } }, h('div.tile', { style: { '--h': 344 } }, icon('triangle-alert')), h('div', h('h2', x.title), h('p', { style: { marginTop: '6px' } }, x.hint))),
			x.more?.length ? h('div.panel', { style: { padding: '12px 16px', marginTop: '16px', userSelect: 'text' } }, x.more.map(m => h('div.small', m))) : null),
		h('footer', x.report && btn('Crash report', 'scroll-text', () => call('report', x.report)), btn('What the game said', 'terminal', () => { close(); showLog(p.id); }), btn('Mods', 'package', () => { close(); app.go('profiles', { id: p.id, tab: 'mod' }); }), btn('OK', null, () => close(), { primary: true, class: 'small' })),
	]);
	void S;
}
