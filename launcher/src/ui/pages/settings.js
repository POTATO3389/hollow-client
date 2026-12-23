import { S, app, ask, btn, call, dialog, field, fill, h, head, icon, iconBtn, on, put, seg, toast, toggle } from '../dom.js';
import { chime } from '../sound.js';
import { memory } from './profiles.js';
import { APPROVE, AZURE, signIn } from './sign.js';

const PARTS = [['launcher', 'gem', 'Launcher'], ['game', 'gamepad-2', 'Game'], ['speed', 'zap', 'Speed'], ['account', 'user-round', 'Accounts'], ['about', 'info', 'About']];
const opt = (title, text, ...ctl) => h('div.opt', h('div', h('b', title), text && h('div.muted', text)), ctl);
const set = patch => call('settings', patch);
const sw = (key, title, text, then) => opt(title, text, toggle(S.settings[key], x => set({ [key]: x }).then(() => then?.(x)), title));

const DRAW = {
	launcher: () => [
		opt('When the game is there', 'What this window does while you play.', seg([['hide', 'Hide'], ['keep', 'Stay'], ['close', 'Close']], S.settings.after, v => set({ after: v }))),
		sw('share', 'Share with your normal Minecraft', 'Worlds, packs and screenshots are the same in both. Profiles can choose for themselves, too.'),
		sw('motion', 'Moving pictures', 'The living cavern and all the small movements.', () => app.scene.wake()),
		sw('sounds', 'Sounds', 'The amethyst chime when you press Play.', x => x && chime([0, 7], .05)),
	],
	game: () => {
		const size = (k, label) => { const f = field(null, label, S.settings[k] || '', v => set({ [k]: Math.max(0, Math.min(16384, parseInt(v, 10) || 0)) }), { small: true, wait: 500 }); f.style.width = '92px'; return f; };
		return [
			h('div.opt.tall', h('div', h('b', 'Memory'), h('div.muted', `Your computer has ${Math.round(S.memory)} GB. All the way left, Hollow chooses: ${S.auto} GB. More is not faster; it only helps with many mods or a far view.`)), memory(S.settings.memory, v => set({ memory: v }), 'Automatic')),
			opt('Window size', 'Empty: Minecraft decides.', size('width', 'Width'), h('span.muted', '×'), size('height', 'Height')),
			sw('fullscreen', 'Start in full screen', null),
			h('div.opt.tall', h('div', h('b', 'Java arguments'), h('div.muted', 'For all profiles. Leave this empty if you are not sure.')), field('terminal', 'none', S.settings.args, v => set({ args: v }), { small: true, wait: 700 })),
		];
	},
	speed: () => [
		sw('warm', 'Have the game waiting', `As soon as Hollow is open, it starts everything of Minecraft that does not need a window. When you press Play, only the last bit is left. Uses about 1 GB while it waits${S.memory < 7 ? '; your computer has too little memory for it' : ''}.`),
		S.platform === 'win32' && sw('gpu', 'Use the fast graphics card', 'Laptops with two graphics cards often give Minecraft the slow one. This tells Windows to use the fast one.'),
		opt('Speed mods', 'Sodium, Lithium, FerriteCore and nine more come with every Fabric profile, straight from Modrinth.', btn('Look at them', 'package', () => app.go('profiles', S.current ? { id: S.current, tab: 'mod' } : null), { class: 'small' })),
	],
	account: () => {
		const way = S.settings.way === 'official' ? 'official' : 'auto', key = field('key-round', '00000000-0000-0000-0000-000000000000', S.settings.clientId, v => { v = v.trim(); if (v && !/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(v)) return; set({ clientId: v }); }, { small: true, wait: 400 });
		return [
			opt('Who starts the game', S.way === 'official' ? 'Hollow prepares everything, the Minecraft Launcher starts it. One extra click, works right away.' : S.way === 'direct' ? 'Hollow starts the game itself with your account.' : 'Sign in, or install the Minecraft Launcher.', seg([['auto', 'Hollow'], ['official', 'Minecraft Launcher']], S.way === 'official' ? 'official' : way, v => {
				if (v === 'auto' && !S.accounts.length) { signIn().then(() => app.redraw()); return; }
				set({ way: v }).then(() => app.redraw());
			})),
			S.accounts.map(a => h('div.item', head(a.uuid), h('div.mid', h('b', a.name), h('div.small.muted', a.uuid === S.account ? 'In use' : 'Click “Use” to play as this account')), a.uuid !== S.account && btn('Use', null, () => call('account', a.uuid).then(() => app.redraw()), { class: 'small' }), iconBtn('log-out', 'Sign out', async () => { if (await ask(`Sign ${a.name} out?`, 'You can sign in again at any time.', 'Sign out')) { await call('forget', a.uuid); app.redraw(); } }))),
			opt(S.accounts.length ? 'Another account' : 'Your Microsoft account', 'Your browser does the signing in. Hollow never sees the password, and the key it gets is locked away by your system.', btn('Sign in', 'log-in', () => signIn().then(a => a && app.redraw()), { class: 'small' })),
			h('div.opt.tall', h('div', h('b', 'Client ID'), h('div.muted', 'Every launcher needs its own ID from Microsoft, and Mojang has to approve it once. Until then, playing goes through the Minecraft Launcher.')), key,
				h('div.muted.small', '1. ', h('a', { 'data-href': AZURE }, 'Register an app'), ' (free, personal accounts only, with the redirect address ', h('b', { style: { display: 'inline', font: 'inherit', color: 'var(--bright)', userSelect: 'text' } }, 'http://localhost'), ' under “Mobile and desktop”).  2. ', h('a', { 'data-href': APPROVE }, 'Ask Mojang to approve it'), '.  3. Paste the ID here.')),
		];
	},
	about: () => [
		h('div.opt', h('img', { src: 'art/icon.png', width: 58, height: 58, alt: '' }), h('div', { style: { flex: 1 } }, h('b', { style: { fontSize: '19px' } }, 'Hollow Client'), h('div.muted', `Version ${S.version}${S.own.length ? ` · in the game for ${S.own.join(', ')}` : ''}`))),
		opt('Folder of Hollow', S.root, btn('Open', 'folder-open', () => call('folder'), { class: 'small' })),
		opt('Folder of Minecraft', S.minecraft),
		opt('Set up again', 'Shows the first steps once more. Nothing gets deleted.', btn('Start', 'rotate-ccw', async () => { const { default: w } = await import('./welcome.js'); document.body.append(w()); }, { class: 'small' })),
		opt('Licences', 'Hollow is open source (MIT). It uses Electron, Fabric, the fonts Chakra Petch and Figtree, and Lucide icons.', btn('Show', 'scroll-text', licences, { class: 'small' })),
		h('p.small.muted', { style: { padding: '6px 4px' } }, 'Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft. Mods come from Modrinth and belong to their authors.'),
	],
};

async function licences() {
	const text = await (await fetch('licences.txt')).text();
	return dialog('Licences', () => h('div.lines', text), { class: 'console' });
}

export default function settings(scope, what) {
	let part = PARTS.some(p => p[0] === what) ? what : 'launcher';
	const side = h('aside'), box = h('div.set');
	const draw = () => { fill(side, PARTS.map(([id, ic, label]) => h('button', { class: id === part ? 'on' : '', onclick: () => { part = id; app.patch(id); draw(); } }, icon(ic), label))); fill(box, DRAW[part]()); };
	draw();
	let ways = S.way + S.accounts.length;
	on('state', () => { if (part === 'account' && ways !== S.way + S.accounts.length) { ways = S.way + S.accounts.length; draw(); } }, scope);
	void put; void toast;
	return h('div.sheet', h('header', h('h1', 'Settings')), h('div.settings', side, box));
}
