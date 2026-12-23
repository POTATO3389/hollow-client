import { S, app, btn, call, dialog, h, icon, on, profile, raw, tile, toast } from '../dom.js';

export const GUIDE = 'https://github.com/POTATO3389/hollow-client/blob/main/BUILDING.md#signing-in-without-the-minecraft-launcher';

/** Everything around signing in: with Microsoft as soon as Hollow may do that, through the Minecraft Launcher until then. */
export function signIn(why) {
	return S.canSign ? withMicrosoft(why) : throughLauncher();
}

/** The settings use this too, to try an ID that Mojang has not approved yet. */
export function withMicrosoft(why) {
	return dialog('Sign in with Microsoft', close => {
		const scope = [], text = h('p', `${why ? `${why} ` : ''}Your browser opens a page from Microsoft. Hollow never sees your password.`), code = h('div'), other = h('p.small.muted'), body = h('div.body', { style: { width: '460px' } }, text, code, other), foot = h('footer');
		let busy = false;
		on('sign', q => {
			// a word that comes late must not cover the answer
			if (!busy) return;
			if (q?.text) text.textContent = q.text === 'Waiting for your browser' ? 'Your browser is open. Sign in there, then come back.' : `${q.text} …`;
			if (q?.code) code.replaceChildren(h('div.panel', { style: { padding: '18px', margin: '14px 0 4px', textAlign: 'center' } }, h('div.small.muted', 'Open ', h('a', { 'data-href': q.url }, q.url.replace('https://', '')), ' and type in'), h('div.d', { style: { fontSize: '34px', letterSpacing: '.12em', userSelect: 'text', margin: '4px 0 12px' } }, q.code), h('div.row', { style: { justifyContent: 'center' } }, btn('Copy it and open the page', 'copy', async () => { await navigator.clipboard.writeText(q.code).catch(() => {}); await call('browse', q.url); }, { class: 'small' }))));
		}, scope);
		const go = async kind => {
			busy = true;
			other.hidden = true;
			if (kind === 'code') text.textContent = 'You can do this on your phone, too. Hollow never sees your password.';
			foot.replaceChildren(btn('Cancel', null, () => { call('cancelSign'); close(); }));
			try {
				const a = await raw('signIn', kind);
				toast(`Hi ${a.name}!`);
				close(a);
			} catch (e) {
				busy = false;
				code.replaceChildren();
				text.textContent = e.message === 'Cancelled' ? 'You stopped before it was done. Nothing has changed.' : e.message;
				if (e.code === 'NOTYET' && S.launcher) foot.replaceChildren(btn('Go on with the Minecraft Launcher', 'arrow-right', () => close(true), { primary: true, class: 'small' }));
				else start('Try again');
			}
		};
		const start = label => {
			other.hidden = !S.launcher;
			foot.replaceChildren(btn('With a code instead', 'key-round', () => go('code')), btn(label, 'external-link', () => go('browser'), { primary: true, class: 'small' }));
		};
		other.append('Rather not here? ', h('a', { onclick: async () => { await call('settings', { way: 'official' }); close(true); } }, 'Let the Minecraft Launcher sign you in'), ' instead, about once a day.');
		start('Open the browser');
		app.signDone = () => scope.forEach(f => f());
		return [body, foot];
	}).finally(() => app.signDone?.());
}

export const WHY = 'Mojang has to approve every launcher before it may sign people in, and Hollow is not approved yet.';

/** The bar of the Minecraft Launcher, drawn so that everybody finds the button. */
export const picture = (p = profile()) => h('div.there', { 'aria-hidden': 'true' }, h('div.inst', tile(p || { icon: 'gem' }), h('div', h('b.cut', `Hollow: ${p?.name || S.cafe.name}`), h('div.cut', `hollow-${p?.id || 'potato-s-cafe'}`)), icon('chevron-down')), h('div.green', 'PLAY', icon('mouse-pointer-2')));

/** Until then the Minecraft Launcher does it. Resolves with true once it can. */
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
export function overThere(p, open) {
	const scope = [];
	return dialog('One click over there', close => {
		on('game', g => { if (g.profile === p.id && g.state !== 'handed') close(true); }, scope);
		return [
			h('div.body', { style: { width: '540px' } },
				h('p', open ? `The Minecraft Launcher was open already. Choose “Hollow: ${p.name}” at the bottom there and press Play:` : `The Minecraft Launcher is opening. If it says “Hollow: ${p.name}” at the bottom, press Play there. If not, choose it first.`),
				picture(p),
				h('p', S.settings.stay ? 'That signs you in. From then on, Play here starts Minecraft straight away, until the sign-in runs out after about a day.' : 'That signs you in for this one start. Hollow does not keep it, because you have switched that off in the settings.'),
				h('p.small.muted', 'It may warn you that this installation is modified. That is Hollow, so you can go on.')),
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
