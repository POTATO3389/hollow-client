import list from './icons.txt';

const ICONS = Object.fromEntries(list.trim().split('\n').map(l => { const [n, c] = l.trim().split(/\s+/); return [n, String.fromCodePoint(Number(c))]; }));

/** h('div.card', { onclick }, 'text', child, ...) */
export function h(tag, props, ...kids) {
	const [name, ...classes] = tag.split('.');
	const e = document.createElement(name || 'div');
	if (classes.length) e.className = classes.join(' ');
	if (props instanceof Node || Array.isArray(props) || (props !== null && props !== undefined && typeof props !== 'object')) { kids.unshift(props); props = null; }
	for (const [k, v] of Object.entries(props || {})) {
		if (v === undefined || v === null || v === false) continue;
		if (k.startsWith('on')) e.addEventListener(k.slice(2), v);
		else if (k === 'class') e.className += ` ${v}`;
		else if (k === 'style') for (const [n, x] of Object.entries(v)) n.startsWith('--') ? e.style.setProperty(n, x) : (e.style[n] = x);
		else if (k === 'tip') { e.dataset.tip = v; if (!e.textContent) e.setAttribute('aria-label', v); } else if (k in e && k !== 'list') e[k] = v;
		else e.setAttribute(k, v);
	}
	put(e, kids);
	return e;
}

export function put(e, ...kids) {
	for (const k of kids.flat(5)) if (k !== null && k !== undefined && k !== false && k !== '') e.append(k);
	return e;
}

export const fill = (e, ...kids) => { e.replaceChildren(); return put(e, ...kids); };
export const icon = name => h('span.i', { 'aria-hidden': 'true' }, ICONS[name] || ICONS.gem);

/** Shared by all pages: go(page, what), scene, growth. Filled in by app.js. */
export const app = {};

// ---- the state everything is drawn from
export const S = { ...window.hollow.first, versions: null, job: null };
S.games = Object.fromEntries((S.games || []).map(g => [g.profile, g]));
const ears = new Map();
export function on(topic, fn, scope) {
	if (!ears.has(topic)) ears.set(topic, new Set());
	ears.get(topic).add(fn);
	scope?.push(() => ears.get(topic).delete(fn));
}
export const emit = (topic, data) => ears.get(topic)?.forEach(f => f(data));

const { first, ...rest } = window.hollow;
void first;
/** Takes over a newer state, and never an older one. */
const learn = s => { if (s && s.n >= S.n) Object.assign(S, s); };
window.hollow.on((type, data) => {
	if (type === 'state') learn(data);
	else if (type === 'game') S.games[data.profile] = data;
	else if (type === 'warm') S.warm = data;
	else if (type === 'job') S.job = data;
	emit(type, data);
});
export const pathOf = rest.pathOf;
export async function raw(name, ...args) {
	const r = await rest.ask(name, ...args);
	learn(r.state);
	if (r.error) throw Object.assign(new Error(r.error.message), { code: r.error.code });
	return r.value;
}

/** Calls the main program. Problems end up as a note on the screen. */
export async function call(name, ...args) {
	try {
		return await raw(name, ...args);
	} catch (e) {
		if (e.code !== 'SIGNIN') toast(e.message, true);
		throw e;
	}
}

export const profile = id => S.profiles.find(p => p.id === (id ?? S.current)) || null;

// ---- small parts
export const btn = (label, ic, onclick, o = {}) => h(`button.${o.primary ? 'primary' : 'btn'}`, { ...o, primary: null, class: o.class, onclick: guard(onclick) }, ic && icon(ic), label);
export const iconBtn = (ic, tip, onclick, o = {}) => h('button.icon', { ...o, tip, onclick: guard(onclick) }, icon(ic));

/** A button that is working cannot be pressed twice. */
function guard(fn) {
	return async e => {
		const b = e.currentTarget;
		e.stopPropagation();
		const r = fn?.(e);
		if (r instanceof Promise) {
			b.disabled = true;
			try { await r; } catch (x) { console.warn(x.message); } finally { b.disabled = false; }
		}
	};
}

export const toggle = (value, fn, label) => h('input.toggle', { type: 'checkbox', checked: value, 'aria-label': label, onchange: e => fn(e.target.checked), onclick: e => e.stopPropagation() });

export function seg(options, value, fn) {
	const e = h('div.seg', { role: 'tablist' });
	for (const [v, label] of options) e.append(h('button', { class: v === value ? 'on' : '', role: 'tab', onclick: ev => { e.querySelectorAll('.on').forEach(x => x.classList.remove('on')); ev.currentTarget.classList.add('on'); fn(v); } }, label));
	return e;
}

export function field(ic, placeholder, value, fn, o = {}) {
	let t;
	const input = h('input', { type: 'text', placeholder, value: value ?? '', spellcheck: false, 'aria-label': placeholder, ...o.input, oninput: e => { clearTimeout(t); t = setTimeout(() => fn(e.target.value), o.wait ?? 0); }, onkeydown: e => { if (e.key === 'Enter') { clearTimeout(t); fn(e.target.value); o.enter?.(e.target.value); } } });
	const e = h('label.field', { class: o.small ? 'small' : '' }, ic && icon(ic), input, o.after);
	e.input = input;
	return e;
}

export const pic = (src, ic = 'package') => src ? h('img.pic', { src, alt: '', loading: 'lazy', onerror: e => e.target.replaceWith(h('div.pic', icon(ic))) }) : h('div.pic', icon(ic));
export const tile = p => h('div.tile', { style: { '--h': p.hue ?? 270 } }, icon(p.icon || 'gem'));
export const bar = q => { const i = h('i'), e = h('div.bar', i); e.show = x => { e.classList.toggle('idle', !x?.total); i.style.transform = `scaleX(${x?.total ? x.done / x.total : 0})`; }; e.show(q); return e; };

const heads = new Map();
/** The face of a player, cut out of the skin. */
export function head(uuid, name) {
	const c = h('canvas.head', { width: 8, height: 8, tip: name });
	const g = c.getContext('2d');
	// a friendly amethyst face until the skin is there
	g.fillStyle = '#7a4fd0'; g.fillRect(0, 0, 8, 8); g.fillStyle = '#a67bf0'; g.fillRect(0, 0, 8, 3); g.fillStyle = '#1a1030'; g.fillRect(1, 4, 2, 1); g.fillRect(5, 4, 2, 1);
	if (uuid) {
		if (!heads.has(uuid)) heads.set(uuid, raw('skin', uuid).then(src => src && new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; })).catch(() => null));
		heads.get(uuid).then(i => { if (i) { g.imageSmoothingEnabled = false; g.drawImage(i, 8, 8, 8, 8, 0, 0, 8, 8); g.drawImage(i, 40, 8, 8, 8, 0, 0, 8, 8); } });
	}
	return c;
}

export function toast(text, bad) {
	const t = h('div.toast', { class: bad ? 'bad' : '' }, icon(bad ? 'triangle-alert' : 'check'), h('span', text));
	document.getElementById('toasts').append(t);
	const bye = () => { t.classList.add('bye'); setTimeout(() => t.remove(), 220); };
	t.onclick = bye;
	setTimeout(bye, bad ? 7000 : 3200);
}

// ---- dialogs and menus
export function dialog(title, build, o = {}) {
	const d = h('dialog', { class: o.class || '', style: o.style });
	const close = v => { if (!d.isConnected) return; d.close(); d.remove(); done(v); };
	let done;
	d.result = new Promise(r => (done = r));
	if (title) d.append(h('header', h('h2', title), h('div.grow'), o.head, iconBtn('x', 'Close', () => close())));
	put(d, build(close));
	d.addEventListener('cancel', e => { e.preventDefault(); close(); });
	d.addEventListener('mousedown', e => { if (e.target === d && !o.fixed) { const r = d.getBoundingClientRect(); if (e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom) close(); } });
	document.body.append(d);
	d.showModal();
	(d.querySelector('[autofocus]') || d.querySelector('footer .primary'))?.focus({ focusVisible: false });
	return d.result;
}

export const ask = (title, text, yes, o = {}) => dialog(title, close => [
	h('div.body', { style: { width: '440px' } }, [text].flat().map(t => h('p', t))),
	h('footer', btn(o.no || 'Cancel', null, () => close(false)), btn(yes, o.icon, () => close(true), o.bad ? { class: 'bad' } : { primary: true })),
]);

/** A small list under a button. items: [icon or element, label, action, more] or null for a line. */
export function menu(anchor, items, o = {}) {
	document.querySelector('.menu')?.remove();
	const m = h('div.menu', { role: 'menu', style: { minWidth: o.width ? `${o.width}px` : '' } });
	const bye = () => { m.remove(); removeEventListener('pointerdown', out, true); removeEventListener('keydown', key, true); removeEventListener('blur', bye); };
	const out = e => { if (!m.contains(e.target)) { bye(); if (anchor.contains(e.target)) { e.stopPropagation(); addEventListener('click', x => x.stopPropagation(), { capture: true, once: true }); } } };
	const key = e => {
		const b = [...m.querySelectorAll('button')], i = b.indexOf(document.activeElement);
		if (e.key === 'Escape') { bye(); anchor.focus(); } else if (e.key === 'ArrowDown') b[(i + 1) % b.length].focus(); else if (e.key === 'ArrowUp') b[(i - 1 + b.length) % b.length].focus(); else return;
		e.preventDefault();
		e.stopPropagation();
	};
	for (const it of items) {
		if (!it) { m.append(h('hr')); continue; }
		const [ic, label, fn, more] = it;
		m.append(h('button', { role: 'menuitem', class: more?.on ? 'on' : '', onclick: () => { bye(); fn(); } }, typeof ic === 'string' ? icon(ic) : ic, more?.sub ? h('div', { style: { flex: 1, minWidth: 0 } }, h('div.cut', label), h('div.small.muted.cut', more.sub)) : h('div.cut', { style: { flex: 1 } }, label), more?.end));
	}
	document.body.append(m);
	const a = anchor.getBoundingClientRect(), r = m.getBoundingClientRect();
	m.style.left = `${Math.max(8, Math.min(innerWidth - r.width - 8, o.right ? a.right - r.width : a.left))}px`;
	m.style.top = `${a.bottom + r.height + 12 > innerHeight && a.top - r.height > 8 ? a.top - r.height - 6 : Math.min(a.bottom + 6, innerHeight - r.height - 8)}px`;
	addEventListener('pointerdown', out, true);
	addEventListener('keydown', key, true);
	addEventListener('blur', bye);
}

// ---- words
export const mb = n => n >= 1e9 ? `${(n / 1e9).toFixed(1)} GB` : `${Math.max(n / 1e6, 0.1).toFixed(n < 1e7 ? 1 : 0)} MB`;
export const count = n => n >= 1e6 ? `${(n / 1e6).toFixed(n < 1e7 ? 1 : 0)}M` : n >= 1e3 ? `${(n / 1e3).toFixed(n < 1e4 ? 1 : 0)}k` : String(n ?? 0);
export function ago(t) {
	const s = (Date.now() - t) / 1000;
	if (!t) return 'never';
	if (s < 90) return 'just now';
	if (s < 5400) return `${Math.round(s / 60)} min ago`;
	if (s < 129600) { const n = Math.round(s / 3600); return n === 1 ? '1 hour ago' : `${n} hours ago`; }
	const n = Math.round(s / 86400);
	return n < 32 ? (n === 1 ? 'yesterday' : `${n} days ago`) : new Date(t).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
}
/** The time of day, with the day unless it is today. */
export function when(t) {
	const d = new Date(t), at = d.toLocaleTimeString(undefined, { hour: 'numeric', minute: '2-digit' }), days = Math.round((new Date(t).setHours(0, 0, 0, 0) - new Date().setHours(0, 0, 0, 0)) / 86400_000);
	return days <= 0 ? at : days === 1 ? `tomorrow, ${at}` : `${d.toLocaleDateString(undefined, { day: 'numeric', month: 'short' })}, ${at}`;
}
export const span = s => s < 60 ? 'less than a minute' : s < 3600 ? `${Math.round(s / 60)} min` : `${(s / 3600).toFixed(s < 36000 ? 1 : 0)} h`;
export const plural = (n, one, many = `${one}s`) => `${n} ${n === 1 ? one : many}`;

// ---- hints for things without words
let tipTimer;
addEventListener('pointerover', e => {
	const t = e.target.closest?.('[data-tip]'), box = document.getElementById('tip');
	clearTimeout(tipTimer);
	box.classList.remove('on');
	if (!t) return;
	tipTimer = setTimeout(() => {
		if (!t.isConnected) return;
		// dialogs lie above everything, so the hint has to move into them
		(t.closest('dialog') || document.body).append(box);
		box.textContent = t.dataset.tip;
		const a = t.getBoundingClientRect(), r = box.getBoundingClientRect();
		box.style.left = `${Math.max(6, Math.min(innerWidth - r.width - 6, a.left + a.width / 2 - r.width / 2))}px`;
		box.style.top = `${a.bottom + r.height + 14 > innerHeight ? a.top - r.height - 7 : a.bottom + 7}px`;
		box.classList.add('on');
	}, 320);
}, true);
addEventListener('pointerdown', () => { clearTimeout(tipTimer); document.getElementById('tip').classList.remove('on'); }, true);
