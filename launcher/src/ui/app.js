import { S, app, bar, call, emit, fill, h, head, icon, iconBtn, menu, on, pathOf, profile, put, raw, toast, when } from './dom.js';
import { Growth } from './crystals.js';
import { Scene } from './scene.js';
import cafe from './pages/cafe.js';
import discover from './pages/discover.js';
import play from './pages/play.js';
import profiles from './pages/profiles.js';
import settings from './pages/settings.js';
import { crashed } from './pages/console.js';
import { signIn, switchPlayer } from './pages/sign.js';
import { loadVersions } from './pages/versions.js';
import welcome from './pages/welcome.js';

const PAGES = { play, profiles, discover, cafe, settings };
// where the camera looks on each page: the cavern, or right at the door of the cafe
const VIEW = {
	play: { zoom: 1.03, px: .5, py: .5, sx: .5, sy: .5, focus: 1, light: 1, warmth: 0 },
	cafe: { zoom: 1.62, px: .618, py: .53, sx: .69, sy: .5, focus: 1, light: .96, warmth: 1 },
	inner: { zoom: 1.14, px: .5, py: .5, sx: .5, sy: .5, focus: 0, light: .92, warmth: 0 },
};

document.body.classList.add({ win32: 'win', darwin: 'mac' }[S.platform] || 'linux');
document.body.classList.toggle('still', !S.settings.motion);
on('state', () => document.body.classList.toggle('still', !S.settings.motion));

app.scene = new Scene(document.getElementById('scene'));
app.growth = new Growth(document.getElementById('growth'));

// ---- the bar at the top
const TABS = [['play', 'Play'], ['profiles', 'Profiles'], ['discover', 'Discover'], ['cafe', S.cafe.name]];
const slide = h('div.slide'), tabs = Object.fromEntries(TABS.map(([id, label]) => [id, h('button', { onclick: () => app.go(id) }, label)]));
const nav = h('nav', Object.values(tabs), slide);
const job = h('div.job', { hidden: true }), who = h('button.who', { onclick: () => (S.way === 'sign' && !S.accounts.length ? signIn() : accountMenu()) }), gear = iconBtn('settings', 'Settings', () => app.go('settings'));
put(document.getElementById('top'), h('img.mark', { src: 'art/mark.svg', alt: 'Hollow', draggable: false }), nav, h('div.grow'), job, who, gear);

function mark(page) {
	for (const [id, b] of Object.entries(tabs)) b.classList.toggle('on', id === page);
	gear.classList.toggle('on', page === 'settings');
	const b = tabs[page];
	slide.hidden = !b;
	if (!b) return;
	slide.classList.toggle('warm', page === 'cafe');
	slide.style.width = `${b.offsetWidth - 30}px`;
	slide.style.transform = `translateX(${b.offsetLeft + 15}px)`;
}

const line = bar(null), words = h('span.cut');
put(job, words, line);
on('job', q => { job.hidden = !q; if (q) { words.textContent = q.text; line.show(q); } });

function drawWho() {
	const p = S.way === 'direct' ? S.accounts.find(x => x.uuid === S.account) : S.way === 'official' ? S.guest : null;
	fill(who, p ? head(p.uuid) : icon('user-round'), h('span.cut', p?.name || (S.way === 'official' ? 'Minecraft Launcher' : 'Sign in')));
}
on('state', drawWho);

function accountMenu() {
	const now = S.accounts.find(a => a.uuid === S.account), chosen = { on: true, end: icon('check') };
	const items = S.accounts.map(a => [head(a.uuid), a.name, () => call('account', a.uuid), { sub: a.lent ? `signed in until ${when(a.until)}` : 'signed in with Microsoft', ...(a === now ? chosen : {}) }]);
	if (S.way === 'official') items.push([S.guest ? head(S.guest.uuid) : 'monitor', S.guest?.name || 'Minecraft Launcher', () => signIn(), { sub: 'signs in with the next Play', ...chosen }]);
	if (items.length) items.push(null);
	if (S.by) items.push(['log-in', S.accounts.some(a => !a.lent) ? 'Add an account' : 'Sign in with Microsoft', () => signIn()]);
	else if (now) items.push(['refresh-cw', 'Play as somebody else', () => switchPlayer(now.name)]);
	else if (S.way === 'none') items.push(['log-in', 'Sign in', () => signIn()]);
	items.push(['user-round', 'Accounts', () => app.go('settings', 'account')]);
	menu(who, items, { right: true, width: 250 });
}

// ---- pages
let scope = [], past = [];
app.go = (page, what = null, back) => {
	const now = app.now;
	if (now && now.page === page && JSON.stringify(now.what) === JSON.stringify(what)) return;
	if (now && !back) { past.push(now); if (past.length > 30) past.shift(); }
	scope.splice(0).forEach(f => f());
	document.querySelectorAll('#page > .view.leave').forEach(e => e.remove());
	const old = document.querySelector('#page > .view'), look = page === 'play' ? 'home' : page === 'cafe' ? 'cafe' : 'inner';
	if (old) { old.classList.add('leave'); old.inert = true; setTimeout(() => old.remove(), 120); }
	document.body.classList.remove('home', 'cafe', 'inner');
	document.body.classList.add(look);
	const view = h('div.view', { class: look });
	app.now = { page, what };
	app.scene.go(VIEW[page] || VIEW.inner, !now);
	app.growth.page(look === 'inner');
	if (page !== 'play') app.growth.set(0);
	scope = [];
	put(view, PAGES[page](scope, what));
	document.getElementById('page').append(view);
	mark(page);
	emit('page', app.now);
};
app.back = () => { const p = past.pop(); p ? app.go(p.page, p.what, true) : app.go('play', null, true); };
app.patch = what => { app.now.what = what; };
app.redraw = () => { const n = app.now; app.now = null; past = past.slice(); app.go(n.page, n.what, true); };

addEventListener('mouseup', e => { if (e.button === 3) app.back(); });
addEventListener('keydown', e => {
	const mod = S.platform === 'darwin' ? e.metaKey : e.ctrlKey, n = Number(e.key);
	if (mod && n >= 1 && n <= TABS.length) app.go(TABS[n - 1][0]);
	else if (mod && e.key === ',') app.go('settings');
	else if ((mod && e.key === 'f') || (e.key === '/' && !/INPUT|TEXTAREA/.test(document.activeElement?.tagName))) document.querySelector('dialog[open] .field input, .view:not(.leave) .field input')?.focus();
	else if (e.altKey && e.key === 'ArrowLeft') app.back();
	else return;
	e.preventDefault();
});

// ---- files dropped onto the window
let over = 0;
const files = e => [...(e.dataTransfer?.types || [])].includes('Files');
addEventListener('dragenter', e => { if (files(e) && ++over === 1) document.body.classList.add('dropping'); });
addEventListener('dragleave', e => { if (files(e) && --over <= 0) { over = 0; document.body.classList.remove('dropping'); } });
addEventListener('dragover', e => { if (files(e)) { e.preventDefault(); e.dataTransfer.dropEffect = 'copy'; } });
addEventListener('drop', async e => {
	over = 0;
	document.body.classList.remove('dropping');
	if (!files(e)) return;
	e.preventDefault();
	const to = app.now?.page === 'profiles' && app.now.what?.id ? profile(app.now.what.id) : profile();
	if (!to) return toast('Make a profile first', true);
	const added = await call('bring', to.id, [...e.dataTransfer.files].map(pathOf).filter(Boolean));
	if (!added.length) return toast('Hollow can take .jar and .zip files', true);
	toast(added.length === 1 ? `${added[0].name} is in ${to.name}` : `${added.length} files are in ${to.name}`);
	emit('content', to.id);
});

// ---- links anywhere on a page
addEventListener('click', e => { const a = e.target.closest?.('a[data-href]'); if (a) { e.preventDefault(); call('browse', a.dataset.href); } });
addEventListener('contextmenu', e => { if (!e.target.closest('input, textarea, .md, .lines')) e.preventDefault(); });

on('game', g => {
	if (g.state !== 'over') return;
	if (g.problem) return crashed(g);
	// after the first start that went through the Minecraft Launcher
	const a = S.accounts.find(x => x.uuid === S.account);
	if (!a?.lent || localStorage.signed) return;
	localStorage.signed = '1';
	toast(`You are signed in until ${when(a.until)}. Until then, Play starts Minecraft straight away.`);
});

drawWho();
if (S.welcome || !S.profiles.length) {
	app.go('play');
	document.body.append(welcome());
} else app.go('play');
// the page is laid out once the letters are there
document.fonts.ready.then(() => mark(app.now.page));
addEventListener('resize', () => mark(app.now.page));
loadVersions().catch(() => {});
void raw;
