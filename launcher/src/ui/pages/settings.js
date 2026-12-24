import { S, app, ask, btn, call, dialog, field, fill, h, head, icon, iconBtn, on, seg, toggle, when } from '../dom.js';
import { chime } from '../sound.js';
import { memory } from './profiles.js';
import { GUIDE, HELPER, WHY, signIn, switchPlayer, withMicrosoft } from './sign.js';

const ID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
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
		const line = (who, name, sub, ...acts) => h('div.item', who, h('div.mid', h('b', name), h('div.small.muted', sub)), acts), now = S.accounts.find(a => a.uuid === S.account);
		const out = a => iconBtn('log-out', 'Sign out', async () => { if (await ask(`Sign ${a.name} out?`, 'You can sign in again at any time.', 'Sign out')) await call('forget', a.uuid); });
		return [
			S.accounts.map(a => line(head(a.uuid), a.name, a.lent ? `Signed in by the Minecraft Launcher, until ${when(a.until)}` : `Signed in with Microsoft${a.helper ? ', through PortableMC' : ''}`, a !== now && btn('Use', null, () => call('account', a.uuid), { class: 'small' }), out(a))),
			S.way === 'official' && line(S.guest ? head(S.guest.uuid) : icon('monitor'), S.guest?.name || 'Minecraft Launcher', 'Signs in with the next Play, with one click in the Minecraft Launcher'),
			S.by ? opt(S.accounts.some(a => !a.lent) ? 'Another account' : 'Your Microsoft account', 'You sign in once, and Hollow keeps it going by itself. Only Microsoft sees your password, and your system locks the key away.', btn('Sign in', 'log-in', () => signIn(), { class: 'small' }))
				: opt('How you sign in', `${WHY} Until then, the Minecraft Launcher does it, about once a day. Every other start is up to Hollow alone.`, !S.launcher ? btn('Get it', 'external-link', () => call('getLauncher'), { class: 'small' }) : now && btn('Somebody else', 'users', () => switchPlayer(now.name), { class: 'small' })),
			S.by === 'helper' && opt('PortableMC', 'The small open-source launcher inside of Hollow that does the signing in. Mojang has to approve every launcher for that, and Hollow is not approved yet. Nothing else goes through it.', btn('Its page', 'external-link', () => call('browse', HELPER), { class: 'small' })),
			S.by && S.launcher && opt('Who signs you in', 'If you would rather not sign in here, the Minecraft Launcher can do it, about once a day.', seg([['auto', 'Hollow'], ['official', 'Minecraft Launcher']], S.settings.way, v => set({ way: v }))),
			S.launcher && (S.way === 'official' || S.settings.way === 'official' || S.accounts.some(a => a.lent)) && sw('stay', 'Keep the sign-in of the Minecraft Launcher', 'Until it runs out, Hollow can start the game by itself. It is locked away by your system and never leaves this computer. If you switch this off, every start needs the click over there.'),
			h('div.opt.tall', h('div', h('b', 'Client ID'), h('div.muted', 'Only for the makers of Hollow: once Mojang has approved an ID for Hollow, PortableMC is not needed any more. ', h('a', { 'data-href': GUIDE }, 'How to get one'), '. To try it before everybody has it, enter it here.')),
				h('div.row', field('key-round', '00000000-0000-0000-0000-000000000000', S.settings.clientId, v => { v = v.trim(); if (!v || ID.test(v)) set({ clientId: v }); }, { small: true, wait: 400 }), btn('Try it', 'log-in', () => ID.test(S.settings.clientId) && withMicrosoft()))),
		];
	},
	about: () => [
		h('div.opt', h('img', { src: 'art/icon.png', width: 58, height: 58, alt: '' }), h('div', { style: { flex: 1 } }, h('b', { style: { fontSize: '19px' } }, 'Hollow Client'), h('div.muted', `Version ${S.version}${S.own.length ? ` · in the game for ${S.own.join(', ')}` : ''}`)), S.update && btn(`Get ${S.update}`, 'download', () => call('getUpdate'), { class: 'small' })),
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
	const people = () => JSON.stringify([S.way, S.account, S.accounts, S.by, S.launcher, S.settings.way]);
	let before = people();
	on('state', () => { if (part === 'account' && before !== people()) draw(); before = people(); }, scope);
	return h('div.sheet', h('header', h('h1', 'Settings')), h('div.settings', side, box));
}
