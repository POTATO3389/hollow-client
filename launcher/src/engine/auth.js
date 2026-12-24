import crypto from 'node:crypto';
import http from 'node:http';
import * as helper from './helper.js';
import { get, HttpError } from './net.js';
import * as state from './state.js';

// Tests talk to a stand-in for these; a finished launcher always uses the real ones.
const at = (name, url) => (process.env.HOLLOW_TEST_AUTH ? `${process.env.HOLLOW_TEST_AUTH}/${name}` : url);
const AUTHORIZE = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize';
const TOKEN = () => at('token', 'https://login.microsoftonline.com/consumers/oauth2/v2.0/token');
const DEVICE = () => at('devicecode', 'https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode');
const XBL = () => at('xbl', 'https://user.auth.xboxlive.com/user/authenticate');
const XSTS = () => at('xsts', 'https://xsts.auth.xboxlive.com/xsts/authorize');
const MC = () => at('mc', 'https://api.minecraftservices.com');
const SCOPE = 'XboxLive.signin offline_access';

/** How secrets are written to disk. The window part of the launcher replaces this with the system's own safe. */
export const safe = { ready: () => false, seal: s => s, open: s => s };

export class SignInError extends Error {}

const XERR = {
	2148916227: 'This account is banned from Xbox.',
	2148916229: 'A parent has to allow online play for this account first.',
	2148916233: 'This Microsoft account has no Xbox profile yet. Sign in once on xbox.com, then try again.',
	2148916235: 'Xbox is not available in the country of this account.',
	2148916236: 'This account has to prove its age on xbox.com first.',
	2148916237: 'This account has to prove its age on xbox.com first.',
	2148916238: 'This account belongs to a child and has to be added to a family first.',
};

/** The ID Microsoft knows this launcher by: typed in, or published with the project once Mojang has approved it. */
const known = () => { const s = state.load(); return s.settings.clientId.trim() || s.news?.clientId || ''; };

/** The same, but nothing while Mojang does not approve it. */
export function clientId() {
	const { refused } = state.load(), id = known();
	return refused?.id === id && Date.now() - refused.at < 86400_000 ? '' : id;
}

/** Who does the signing in here: own is Hollow itself, helper the PortableMC inside of it. Nothing: only the Minecraft Launcher can. */
export const by = () => (clientId() ? 'own' : helper.here() ? 'helper' : '');

async function form(url, fields) {
	try {
		return await get(url, { form: fields, tries: 2 });
	} catch (e) {
		if (!(e instanceof HttpError)) throw e;
		let j = {};
		try { j = JSON.parse(e.body); } catch { /* not JSON */ }
		const err = new SignInError(j.error === 'unauthorized_client' || j.error === 'invalid_client' ? 'Microsoft does not know this client ID.' : (j.error_description || `Microsoft answered with ${e.status}`).split(/\r?\n/)[0]);
		err.code = j.error;
		throw err;
	}
}

/** Signs in with PortableMC. show({ code, url, page }) gets the code for the page of Microsoft; resolves with the finished account. */
export const through = async (show, o) => dated(await helper.signIn(show, o));

/** Signs in with the browser. open(url) shows the page; resolves with the finished account. */
export async function browser(open, { signal, tell = () => {} } = {}) {
	const id = known();
	if (!id) throw new SignInError('No client ID yet');
	const verifier = crypto.randomBytes(48).toString('base64url'), check = crypto.randomBytes(16).toString('base64url');
	const server = http.createServer();
	await new Promise((ok, no) => server.once('error', no).listen(0, '127.0.0.1', ok));
	const redirect = `http://localhost:${server.address().port}`;
	const url = `${AUTHORIZE}?${new URLSearchParams({ client_id: id, response_type: 'code', redirect_uri: redirect, response_mode: 'query', scope: SCOPE, state: check, code_challenge: crypto.createHash('sha256').update(verifier).digest('base64url'), code_challenge_method: 'S256', prompt: 'select_account' })}`;
	tell({ text: 'Waiting for your browser' });
	try {
		const code = await new Promise((resolve, reject) => {
			const timer = setTimeout(() => reject(new SignInError('Nobody signed in, so Hollow stopped waiting.')), 10 * 60_000);
			signal?.addEventListener('abort', () => { clearTimeout(timer); reject(new SignInError('Cancelled')); }, { once: true });
			server.on('request', (req, res) => {
				const u = new URL(req.url, redirect), q = u.searchParams;
				if (u.pathname !== '/' || (!q.get('code') && !q.get('error'))) { res.writeHead(404).end(); return; }
				const fine = q.get('state') === check && q.get('code');
				res.writeHead(200, { 'content-type': 'text/html; charset=utf-8', 'content-security-policy': "default-src 'none'; style-src 'unsafe-inline'", connection: 'close' });
				res.end(PAGE(fine ? 'You are signed in' : 'That did not work', fine ? 'You can close this page and go back to Hollow.' : 'Go back to Hollow and try again.'));
				if (q.get('state') !== check) return;
				clearTimeout(timer);
				q.get('code') ? resolve(q.get('code')) : reject(new SignInError(q.get('error') === 'access_denied' ? 'Cancelled' : q.get('error_description') || q.get('error')));
			});
			open(url);
		});
		tell({ text: 'Signing in' });
		return await finish(id, await form(TOKEN(), { client_id: id, grant_type: 'authorization_code', code, redirect_uri: redirect, code_verifier: verifier, scope: SCOPE }), tell);
	} finally {
		server.close();
		server.closeAllConnections?.();
	}
}

/** Signs in with a short code on another page or device. show({ code, url }) displays it. */
export async function device(show, { signal, tell = () => {} } = {}) {
	const id = known();
	if (!id) throw new SignInError('No client ID yet');
	const d = await form(DEVICE(), { client_id: id, scope: SCOPE });
	show({ code: d.user_code, url: d.verification_uri });
	const until = Date.now() + d.expires_in * 1000;
	for (let wait = d.interval || 5; Date.now() < until;) {
		await new Promise(r => setTimeout(r, wait * 1000));
		if (signal?.aborted) throw new SignInError('Cancelled');
		try {
			return await finish(id, await form(TOKEN(), { client_id: id, grant_type: 'urn:ietf:params:oauth:grant-type:device_code', device_code: d.device_code }), tell);
		} catch (e) {
			if (e.code === 'slow_down') wait += 5;
			else if (e.code !== 'authorization_pending') throw e;
		}
	}
	throw new SignInError('The code has expired. Try again.');
}

/** From a Microsoft token to a Minecraft account. */
async function finish(client, ms, tell) {
	tell({ text: 'Asking Xbox' });
	const xbl = await get(XBL(), { json: { Properties: { AuthMethod: 'RPS', SiteName: 'user.auth.xboxlive.com', RpsTicket: `d=${ms.access_token}` }, RelyingParty: 'http://auth.xboxlive.com', TokenType: 'JWT' } });
	let xsts;
	try {
		xsts = await get(XSTS(), { json: { Properties: { SandboxId: 'RETAIL', UserTokens: [xbl.Token] }, RelyingParty: 'rp://api.minecraftservices.com/', TokenType: 'JWT' } });
	} catch (e) {
		let j = {};
		try { j = JSON.parse(e.body); } catch { /* not JSON */ }
		if (j.XErr) throw new SignInError(XERR[j.XErr] || `Xbox refused this account (${j.XErr})`);
		throw e;
	}
	tell({ text: 'Asking Minecraft' });
	let mc;
	try {
		mc = await get(`${MC()}/authentication/login_with_xbox`, { json: { identityToken: `XBL3.0 x=${xsts.DisplayClaims.xui[0].uhs};${xsts.Token}` } });
	} catch (e) {
		if (e.status !== 403) throw e;
		state.load().refused = { id: client, at: Date.now() };
		state.save();
		throw Object.assign(new SignInError('Mojang has not approved this client ID yet.'), { code: 'NOTYET' });
	}
	if (state.load().refused) { state.load().refused = null; state.save(); }
	const bearer = { authorization: `Bearer ${mc.access_token}` };
	let profile;
	try {
		profile = await get(`${MC()}/minecraft/profile`, { headers: bearer });
	} catch (e) {
		if (e.status === 404) throw new SignInError('This account does not own Minecraft: Java Edition.');
		throw e;
	}
	const skin = profile.skins?.find(s => s.state === 'ACTIVE');
	return { uuid: profile.id, name: profile.name, skin: skin?.url?.replace(/^http:/, 'https:') || null, xuid: xsts.DisplayClaims.xui[0].xid || '', client, refresh: ms.refresh_token, token: mc.access_token, until: Date.now() + (mc.expires_in - 600) * 1000 };
}

// The keys stay in memory; on disk they are sealed by the operating system, or not kept at all.
const keys = new Map();

function put(a) {
	const s = state.load(), { refresh, token, ...open } = a, k = { refresh, token, until: a.until }, i = s.accounts.findIndex(x => x.uuid === a.uuid);
	keys.set(a.uuid, k);
	open.sealed = safe.ready() ? safe.seal(JSON.stringify(k)) : null;
	s.accounts = i < 0 ? [...s.accounts, open] : s.accounts.with(i, open);
	return open;
}

/** Somebody has signed in: from now on they play. */
export function keep(a) {
	const open = put(a);
	state.load().account = a.uuid;
	state.save();
	return open;
}

/** A key that runs out while somebody plays would keep them from joining the next server. */
const SPARE = 3600_000;
/** When Minecraft stops taking a key. It says so itself. */
export const ends = token => { try { const { exp } = JSON.parse(Buffer.from(token.split('.')[1], 'base64url')); if (exp > 0) return exp * 1000; } catch { /* it does not say */ } return Date.now() + 8 * SPARE; };

const dated = a => ({ ...a, until: ends(a.token) - 600_000 });

/**
 * Keeps what the Minecraft Launcher has given to a game: the player's name and a key that is good for about a day. Until it
 * runs out, Hollow starts the game without anybody else. It is locked away like the other keys, and never leaves this computer.
 */
export function lend({ name, uuid, xuid, token }) {
	const s = state.load(), until = ends(token) - SPARE;
	// an account that is signed in here has better keys
	if (!s.settings.stay || until < Date.now() || s.accounts.some(a => a.uuid === uuid && !a.lent)) return null;
	keys.set(uuid, { token, until });
	const open = { uuid, name, xuid, lent: true, until, sealed: safe.ready() ? safe.seal(JSON.stringify({ token, until })) : null };
	s.accounts = [...s.accounts.filter(a => a.uuid !== uuid), open];
	s.account = uuid;
	state.save();
	return open;
}

/** Drops borrowed keys that have run out, or all of them. */
export function giveBack(all = false) {
	const s = state.load(), stay = s.accounts.filter(a => !a.lent || (!all && a.until > Date.now() && (a.sealed || keys.has(a.uuid))));
	if (stay.length === s.accounts.length) return;
	for (const a of s.accounts) if (!stay.includes(a)) keys.delete(a.uuid);
	s.accounts = stay;
	state.save();
}

function drop(uuid) {
	const s = state.load();
	keys.delete(uuid);
	s.accounts = s.accounts.filter(a => a.uuid !== uuid);
	state.save();
}

/** A server did not accept the key of this account: the next start gets a new one. */
export function spoil(uuid) {
	const a = state.load().accounts.find(x => x.uuid === uuid), k = keys.get(uuid);
	if (a?.lent) drop(uuid);
	else if (k) k.until = 0;
}

/** Signs out. */
export function forget(uuid) {
	const s = state.load();
	if (s.account === uuid) s.account = s.accounts.find(a => a.uuid !== uuid)?.uuid || null;
	drop(uuid);
}

/** Who plays, as long as Hollow can start the game for them. */
export function account() {
	const s = state.load(), a = s.accounts.find(x => x.uuid === s.account);
	return a && (!a.lent || a.until > Date.now()) ? a : null;
}

/** The account stays in the list, unless its key cannot be renewed from here: then somebody else has to sign the player in. */
const again = gone => { if (gone) drop(gone.uuid); return Object.assign(new SignInError('Your sign-in has run out.'), { code: 'SIGNIN' }); };

/** The key of an account, out of memory or out of the system's safe. */
function keyOf(a) {
	if (!keys.has(a.uuid) && a.sealed && safe.ready()) try { keys.set(a.uuid, JSON.parse(safe.open(a.sealed))); } catch { /* sealed on another computer */ }
	return keys.get(a.uuid);
}

const renewals = new Map();

/** Gets a new key for an account that is signed in here. Never two at once: the second would come with a key that is used up. */
function renew(a, k) {
	if (!renewals.has(a.uuid)) renewals.set(a.uuid, (async () => {
		const fresh = a.helper ? dated(await helper.renew(a, k, ends(k.token) > Date.now()))
			: await finish(a.client, await form(TOKEN(), { client_id: a.client, grant_type: 'refresh_token', refresh_token: k.refresh, scope: SCOPE }), () => {});
		// they may have signed out in the meantime
		if (state.load().accounts.some(x => x.uuid === fresh.uuid && !x.lent)) { put(fresh); state.save(); }
		return fresh;
	})().finally(() => renewals.delete(a.uuid)));
	return renewals.get(a.uuid);
}

/** The account with a key that is good for the next hours. Without a connection the old key stays: worlds of your own do not need a new one. */
export async function player() {
	const a = account();
	if (!a) return null;
	const k = keyOf(a), as = (x, token) => ({ name: x.name, uuid: x.uuid, xuid: x.xuid, token });
	if (Date.now() < k?.until) return as(a, k.token);
	if (!k || a.lent) throw again(a.lent && a);
	try {
		const fresh = await renew(a, k);
		return as(fresh, fresh.token);
	} catch (e) {
		if (['SIGNIN', 'REFUSED', 'invalid_grant', 'interaction_required'].includes(e.code)) throw again();
		if (e.code === 'NOTYET') throw again(a);
		if (e.code === 'NO' || e instanceof SignInError || (e instanceof HttpError && e.status < 500)) throw e;
		return as(a, k.token);
	}
}

/** So long a key should be good for when somebody presses Play. They last a day. */
const EARLY = 12 * SPARE;
let rest = 0;

/** Renews the key while nobody is waiting for it, so that Play does not have to. */
export async function freshen() {
	const a = account();
	if (!a || a.lent || a.until - Date.now() > EARLY || Date.now() < rest) return;
	const k = keyOf(a);
	if (!k || k.until - Date.now() > EARLY) return;
	rest = Date.now() + 20 * 60_000;
	// if this does not work, the next Play says why
	await renew(a, k).catch(() => {});
}

const PAGE = (title, text) => `<!doctype html><html lang="en"><meta charset="utf-8"><title>Hollow Client</title><style>html{height:100%;background:#0c0718 radial-gradient(60% 60% at 50% 45%,#2b1658,#0c0718)}body{height:100%;margin:0;display:grid;place-content:center;text-align:center;font:500 16px/1.5 Figtree,"Segoe UI",system-ui,sans-serif;color:#b9a8e0}h1{margin:0 0 6px;font:600 30px/1.2 "Chakra Petch","Segoe UI",system-ui,sans-serif;color:#f5eeff}i{display:block;width:22px;height:22px;margin:0 auto 26px;background:linear-gradient(135deg,#efe3ff,#a66bff 45%,#5b22c4);transform:rotate(45deg);box-shadow:0 0 42px #a66bff}</style><i></i><h1>${title}</h1><div>${text}</div></html>`;
