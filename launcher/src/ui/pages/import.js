import { S, app, btn, call, dialog, emit, fill, h, icon, on, pic, plural, toast } from '../dom.js';

const FATE = {
	get: ['download', 'Hollow gets them from Modrinth', 'the right file for this version'],
	copy: ['copy', 'Copied as they are', 'not on Modrinth, but they fit'],
	inside: ['gem', 'Already built into Hollow', 'you do not need these any more'],
	have: ['check', 'Already here', ''],
	none: ['x', 'Not available for this version', ''],
};

/** Shows what becomes of the mods in a folder. Resolves with the ones to take, or nothing. */
export function survey(p, where, box) {
	const text = h('p.muted', 'Reading your mods …'), scope = [];
	fill(box, text);
	on('job', q => { if (q) text.textContent = `${q.text}${q.total > 1 ? ` · ${q.done} of ${q.total}` : ''}`; }, scope);
	return call('survey', p.id, where).then(list => {
		if (!list) return null;
		if (!list.length) { fill(box, h('div.empty', icon('package'), h('h3', 'No mods in this folder'))); return []; }
		const skip = new Set();
		fill(box, Object.entries(FATE).map(([k, [ic, title, more]]) => {
			const part = list.filter(m => m.fate === k);
			if (!part.length) return null;
			const free = k === 'get' || k === 'copy';
			return h('div', { style: { marginBottom: '16px' } }, h('div.row', { style: { margin: '0 0 8px' } }, icon(ic), h('b.d', `${title} · ${part.length}`), more && h('span.small.muted', more)), h('div.row.wrap', { style: { gap: '7px' } }, part.map(m => {
				const c = h(free ? 'button.chip' : 'div.chip', { class: free ? 'on' : '', tip: k === 'inside' ? `Hollow: ${m.inside}` : free ? 'Click to leave it out' : '', style: { display: 'inline-flex', alignItems: 'center', gap: '7px', paddingLeft: '6px', opacity: k === 'none' ? .55 : 1 }, onclick: () => { if (!free) return; skip.has(m) ? skip.delete(m) : skip.add(m); c.classList.toggle('on', !skip.has(m)); } }, small(m.icon), m.name);
				return c;
			})));
		}));
		return { list, take: () => list.filter(m => (m.fate === 'get' || m.fate === 'copy') && !skip.has(m)) };
	}).finally(() => scope.forEach(f => f()));
}
const small = src => { const e = pic(src, 'package'); e.className = ''; Object.assign(e.style, { width: '18px', height: '18px', objectFit: 'cover', borderRadius: '4px', fontSize: '14px' }); return e; };

export async function importMods(p) {
	const old = await call('oldMods');
	return dialog(`Bring mods to ${p.name}`, close => {
		const body = h('div.body', { style: { width: '640px', minHeight: '120px' } }), foot = h('footer');
		const run = async where => {
			fill(foot);
			const r = await survey(p, where, body).catch(() => null);
			if (!r) return first();
			const n = r.take?.().length ? r : null;
			fill(foot, btn('Another folder', 'folder-open', () => run('choose')), n ? btn('Bring them along', 'check', async () => {
				const t = r.take();
				fill(foot, h('div.muted.grow', `Getting ${plural(t.length, 'mod')} …`));
				const done = await call('take', p.id, t).catch(() => null);
				close(done);
				if (done) { toast(`${plural(done.added, 'mod')} added`); emit('content', p.id); }
			}, { primary: true, class: 'small' }) : btn('OK', null, () => close(), { primary: true, class: 'small' }));
		};
		const first = () => { fill(body, h('p', 'Hollow looks at every mod, finds the right file for this version on Modrinth and leaves out what it does itself.')); fill(foot, btn('Choose a folder', 'folder-open', () => run('choose')), old ? btn(`My ${old} mods from Minecraft`, 'package', () => run(), { primary: true, class: 'small' }) : null); };
		first();
		return [body, foot];
	});
}
void S; void app;
