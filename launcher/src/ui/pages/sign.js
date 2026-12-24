import { S, app, btn, call, dialog, fill, h, icon, on, profile, raw, tile, toast } from '../dom.js';

export const GUIDE = 'https://github.com/POTATO3389/hollow-client/blob/main/BUILDING.md#an-id-of-hollows-own';
export const HELPER = 'https://github.com/theorzr/portablemc';

/** Signing in, once. The Minecraft Launcher only does it where nothing else works, or for those who want that. */
export const signIn = (why, now) => (S.by ? withMicrosoft(why, S.by, now) : throughLauncher());

export const NAMED = 'The page of Microsoft will say PortableMC. That is right: it is the small open-source launcher inside of Hollow that does the signing in. Only Microsoft sees your password.';

/**
 * by: helper is PortableMC, with a code; own is an ID of Hollow's own, and the settings use that to try one that Mojang has
 * not approved yet. now: everything is said already, so the browser opens at once.
 */
export function withMicrosoft(why, by = 'own', now = false) {
	const scope = [], helper = by === 'helper';
	let busy = false;
	return dialog('Sign in once', close => {
		const body = h('div.body', { style: { width: '480px' } }), foot = h('footer'), first = helper ? 'helper' : 'browser';
		const other = async () => { await call('settings', { way: 'official' }); close(true); };
		const box = (say, code, ...more) => h('div.panel', { style: { padding: '18px', margin: '14px 0 4px', textAlign: 'center' } }, h('div.small.muted', say), h('div.d', { style: { fontSize: '34px', letterSpacing: '.12em', userSelect: 'text', margin: '4px 0 12px' } }, code), h('div.row', { style: { justifyContent: 'center' } }, more));
		on('sign', q => {
			// a word that comes late must not cover the answer
			if (!busy || !q) return;
			if (q.code && helper) fill(body, h('p', 'Your browser is open. Sign in there and agree to PortableMC. Then Hollow goes on by itself.'), box('If the page wants a code, it is this one. It is copied already:', q.code, btn('Open the page again', 'external-link', () => call('signPage'), { class: 'small' })));
			else if (q.code) fill(body, h('p', 'You can do this on your phone, too. Hollow never sees your password.'), box(['Open ', h('a', { 'data-href': q.url }, q.url.replace('https://', '')), ' and type in'], q.code, btn('Copy it and open the page', 'copy', async () => { await navigator.clipboard.writeText(q.code).catch(() => {}); await call('browse', q.url); }, { class: 'small' })));
			else if (q.text) fill(body, h('p', q.text === 'Waiting for your browser' ? 'Your browser is open. Sign in there, then come back.' : `${q.text} …`));
		}, scope);
		const go = async kind => {
			busy = true;
			fill(body, h('p', 'Asking Microsoft …'));
			fill(foot, btn('Cancel', null, () => close()));
			try {
				const a = await raw('signIn', kind);
				busy = false;
				toast(`Hi ${a.name}!`);
				close(a);
			} catch (e) {
				busy = false;
				start(e.message === 'Cancelled' ? 'You stopped before it was done. Nothing has changed.' : e.message, S.launcher && ['REFUSED', 'NOTYET'].includes(e.code));
			}
		};
		const start = (problem, stuck) => {
			fill(body, problem ? h('p', problem) : [h('p', `${why ? `${why} ` : ''}Sign in with Microsoft once. From then on, Play starts Minecraft, and no other launcher opens.`), h('p.muted', helper ? NAMED : 'Your browser opens a page from Microsoft. Hollow never sees your password.')],
				S.launcher && !stuck && h('p.small.muted', 'Rather not here? ', h('a', { onclick: other }, 'Let the Minecraft Launcher sign you in'), ' instead, about once a day.'));
			fill(foot, !helper && btn('With a code instead', 'key-round', () => go('code')), btn(problem ? 'Try again' : 'Sign in with Microsoft', problem ? 'refresh-cw' : 'external-link', () => go(first), { primary: !stuck, class: 'small' }), stuck && btn('Use the Minecraft Launcher', 'arrow-right', other, { primary: true, class: 'small' }));
		};
		now ? go(first) : start();
		return [body, foot];
	}).finally(() => { scope.forEach(f => f()); if (busy) call('cancelSign'); });
}

export const WHY = 'Mojang has to approve every launcher before it may sign people in, and Hollow is not approved yet.';

/** The bar of the Minecraft Launcher, drawn so that everybody finds the button. */
export const picture = (p = profile()) => h('div.there', { 'aria-hidden': 'true' }, h('div.inst', tile(p || { icon: 'gem' }), h('div', h('b.cut', `Hollow: ${p?.name || S.cafe.name}`), h('div.cut', `hollow-${p?.id || 'potato-s-cafe'}`)), icon('chevron-down')), h('div.green', 'PLAY', icon('mouse-pointer-2')));

/** Nothing in Hollow can sign anybody in on this computer, so the Minecraft Launcher does it. Resolves with true once it can. */
function throughLauncher() {
	if (S.launcher) return dialog('The Minecraft Launcher signs you in', close => [
		h('div.body', { style: { width: '540px' } }, h('p', `${WHY} So about once a day, Play opens the Minecraft Launcher, and you press Play there, too:`), picture(), h('p', 'After that, Hollow starts Minecraft by itself.')),
		h('footer', btn('All right', 'check', () => close(true), { primary: true, class: 'small' })),
	]);
	return dialog('You need the Minecraft Launcher', close => [
		h('div.body', { style: { width: '480px' } }, h('p', `${WHY} Until then, the Minecraft Launcher does it.`), h('p', 'Install it, sign in there once and close it again. Then come back here.')),
		h('footer', btn('Get it', 'external-link', () => call('getLauncher')), btn('It is there now', 'check', async () => { await call('lookAround'); S.launcher ? close(true) : toast('Hollow cannot find it yet', true); }, { primary: true, class: 'small' })),
	]);
}

/** Play was pressed and nobody is signed in: the one click in the Minecraft Launcher. Goes away by itself once it is done. */
export function overThere(p, open, start) {
	const scope = [];
	return dialog('One click over there', close => {
		on('game', g => { if (g.profile === p.id && g.state !== 'handed') close(true); }, scope);
		return [
			h('div.body', { style: { width: '540px' } },
				h('p', open ? `The Minecraft Launcher was open already. Choose “Hollow: ${p.name}” at the bottom there and press Play:` : `The Minecraft Launcher is opening. If it says “Hollow: ${p.name}” at the bottom, press Play there. If not, choose it first.`),
				picture(p),
				h('p', S.settings.stay ? 'That signs you in. From then on, Play here starts Minecraft straight away, until the sign-in runs out after about a day.' : 'That signs you in for this one start. Hollow does not keep it, because you have switched that off in the settings.'),
				h('p.small.muted', 'It may warn you that this installation is modified. That is Hollow, so you can go on.'),
				S.by && h('p.small.muted', 'You can also ', h('a', { onclick: async () => { await call('stop', p.id); await call('settings', { way: 'auto' }); close(); start(p.id); } }, 'sign in here'), ' once, and then never go over there again.')),
			h('footer', btn('Cancel', null, () => { call('stop', p.id); close(); }), btn('Open it again', 'external-link', () => call('openLauncher'))),
		];
	}).finally(() => scope.forEach(f => f()));
}

/** Somebody else wants to play, or a server does not take the sign-in any more. */
export const switchPlayer = name => dialog('Play as somebody else', close => [
	h('div.body', { style: { width: '460px' } }, h('p', `Choose the other account in the Minecraft Launcher. When you press Play here the next time, it opens, and one click there signs that account in.`), h('p.muted', `Hollow forgets the sign-in of ${name}.`)),
	h('footer', btn('Cancel', null, () => close()), btn('Do that', 'check', async () => { await call('forget', S.account); close(true); }, { primary: true, class: 'small' })),
]);

/** The Minecraft Launcher is open and does not know this profile yet. */
export const closeFirst = message => dialog('One moment', close => [
	h('div.body', { style: { width: '430px' } }, h('p', message), h('p.muted', 'This is only needed the first time you play a new profile.')),
	h('footer', btn('Cancel', null, () => close(false)), btn('It is closed', 'check', () => close(true), { primary: true, class: 'small' })),
]);
