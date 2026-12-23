import { S, app, btn, call, dialog, h, icon, on, raw, toast } from '../dom.js';

const APPROVE = 'https://aka.ms/mce-reviewappid', AZURE = 'https://entra.microsoft.com/#view/Microsoft_AAD_RegisteredApps/ApplicationsListBlade';

/** Everything around signing in: with Microsoft, or by letting the Minecraft Launcher do it. */
export function signIn(why) {
	if (!S.settings.clientId) return noKey();
	return dialog('Sign in with Microsoft', close => {
		const scope = [], text = h('p', `${why ? `${why} ` : ''}Your browser opens a page from Microsoft. Hollow never sees your password.`), code = h('div'), body = h('div.body', { style: { width: '460px' } }, text, code), foot = h('footer');
		let busy = false;
		on('sign', q => {
			// a word that comes late must not cover the answer
			if (!busy) return;
			if (q?.text) text.textContent = q.text === 'Waiting for your browser' ? 'Your browser is open. Sign in there, then come back.' : `${q.text} …`;
			if (q?.code) code.replaceChildren(h('div.panel', { style: { padding: '18px', margin: '14px 0 4px', textAlign: 'center' } }, h('div.small.muted', 'Open ', h('a', { 'data-href': q.url }, q.url.replace('https://', '')), ' and type in'), h('div.d', { style: { fontSize: '34px', letterSpacing: '.12em', userSelect: 'text', margin: '4px 0 12px' } }, q.code), h('div.row', { style: { justifyContent: 'center' } }, btn('Copy it and open the page', 'copy', async () => { await navigator.clipboard.writeText(q.code).catch(() => {}); await call('browse', q.url); }, { class: 'small' }))));
		}, scope);
		const go = async kind => {
			busy = true;
			if (kind === 'code') text.textContent = 'You can do this on your phone, too. Hollow never sees your password.';
			foot.replaceChildren(btn('Cancel', null, () => { call('cancelSign'); close(); }));
			try {
				const a = await raw('signIn', kind);
				if (S.way !== 'direct') await call('settings', { way: 'auto' });
				toast(`Hi ${a.name}!`);
				close(a);
			} catch (e) {
				busy = false;
				code.replaceChildren();
				text.textContent = e.message === 'Cancelled' ? 'You stopped before it was done. Nothing has changed.' : e.message;
				start('Try again');
			}
		};
		const start = label => foot.replaceChildren(btn('With a code instead', 'key-round', () => go('code')), btn(label, 'external-link', () => go('browser'), { primary: true, class: 'small' }));
		start('Open the browser');
		setTimeout(() => close.result, 0);
		app.signDone = () => scope.forEach(f => f());
		return [body, foot];
	}).finally(() => app.signDone?.());
}

/** Without a client ID of its own Hollow may not ask Microsoft. That is a rule of Mojang's, so this explains it. */
function noKey() {
	return dialog('Two ways to play', close => [
		h('div.body', { style: { width: '560px', display: 'grid', gap: '10px' } },
			way('monitor', 'Through the Minecraft Launcher', S.launcher ? `Works right away. Hollow prepares everything, the Minecraft Launcher starts it${S.guest ? ` as ${S.guest.name}` : ''}.` : 'Works right away once the Minecraft Launcher is installed and you have signed in there.', S.launcher ? btn('Use this', 'check', async () => { await call('settings', { way: 'official' }); close(true); }, { primary: true, class: 'small' }) : btn('Get it', 'external-link', () => call('getLauncher'), { class: 'small' })),
			way('key-round', 'Straight from Hollow', 'One click, no second window. Mojang has to approve every launcher once before it may sign people in, so this needs a client ID.', btn('Set it up', 'settings', () => { close(); app.go('settings', 'account'); }, { class: 'small' }))),
		h('div', { style: { height: '4px' } }),
	]);
}
const way = (ic, title, text, act) => h('div.opt', icon(ic), h('div', { style: { flex: 1 } }, h('b', title), h('div.muted', text)), act);

export { APPROVE, AZURE };

/** The Minecraft Launcher is open and does not know this profile yet. */
export const closeFirst = message => dialog('One moment', close => [
	h('div.body', { style: { width: '430px' } }, h('p', message), h('p.muted', 'This is only needed the first time you play a new profile.')),
	h('footer', btn('Cancel', null, () => close(false)), btn('It is closed', 'check', () => close(true), { primary: true, class: 'small' })),
]);
