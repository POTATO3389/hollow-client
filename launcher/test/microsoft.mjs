/**
 * A stand-in for the sign-in of Microsoft, Xbox and Minecraft, for the real PortableMC: a proxy that answers for these four
 * addresses with a certificate of its own. Everything else goes on to the usual proxy, if there is one.
 *
 * As a program: node test/microsoft.mjs <folder> [port]. It writes ca.pem and what to set into the folder, and does what
 * do.json in the folder says.
 */
import { execFileSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import https from 'node:https';
import net from 'node:net';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export const HOSTS = ['login.microsoftonline.com', 'user.auth.xboxlive.com', 'xsts.auth.xboxlive.com', 'api.minecraftservices.com'];
const b64 = o => Buffer.from(JSON.stringify(o)).toString('base64url');

/** A certificate for the four addresses, by an authority that exists only in this folder. */
export function papers(dir) {
	const at = f => path.join(dir, f), ssl = (...a) => execFileSync('openssl', a, { stdio: 'ignore' });
	if (!fs.existsSync(at('cert.pem'))) {
		ssl('req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '30', '-subj', '/CN=Hollow test authority', '-addext', 'basicConstraints=critical,CA:TRUE', '-addext', 'keyUsage=critical,keyCertSign,cRLSign', '-keyout', at('ca.key'), '-out', at('ca.pem'));
		ssl('req', '-newkey', 'rsa:2048', '-nodes', '-subj', '/CN=stand-in', '-keyout', at('key.pem'), '-out', at('csr.pem'));
		fs.writeFileSync(at('ext'), `subjectAltName=${HOSTS.map(h => `DNS:${h}`).join(',')}\nbasicConstraints=CA:FALSE\nextendedKeyUsage=serverAuth\n`);
		ssl('x509', '-req', '-in', at('csr.pem'), '-CA', at('ca.pem'), '-CAkey', at('ca.key'), '-CAcreateserial', '-days', '30', '-extfile', at('ext'), '-out', at('cert.pem'));
	}
	return { key: fs.readFileSync(at('key.pem')), cert: fs.readFileSync(at('cert.pem')), ca: at('ca.pem') };
}

/**
 * w is the world it plays: waits (how often it says "not yet") and every (the seconds in between), says (yes, no or late), xbox
 * (true lets everybody in), mojang (the status of the last door), owns, hours (how long a key is good), name, uuid, renews
 * (false: the long key is worth nothing).
 */
export async function standIn(dir, w = {}, { port = 0, upstream = null } = {}) {
	const { key, cert, ca } = papers(dir), log = [], good = new Map();
	Object.assign(w, { waits: 1, every: 1, says: 'yes', xbox: true, mojang: 200, owns: true, hours: 24, name: 'Potato', uuid: 'c0ffee00c0ffee004c0ffee00c0ffee0', renews: true, down: false, ...w });
	let asked = 0, refresh = 'long-0', n = 0;
	const tokens = () => ({ token_type: 'Bearer', scope: 'XboxLive.signin', expires_in: 3600, access_token: `ms-${++n}`, refresh_token: (refresh = `long-${n}`) });
	const no = (error, text) => [400, { error, error_description: text, error_codes: [70000], timestamp: 'now', trace_id: 't', correlation_id: 'c', error_uri: 'https://login.microsoftonline.com/error' }];
	const xui = [{ uhs: '1234567890' }], pass = t => ({ IssueInstant: '2026-01-01T00:00:00Z', NotAfter: '2036-01-01T00:00:00Z', Token: t, DisplayClaims: { xui } });
	const doors = {
		'login.microsoftonline.com/consumers/oauth2/v2.0/devicecode': () => { asked = 0; return [200, { device_code: 'device-1', user_code: 'HK7PTAT0', verification_uri: 'https://www.microsoft.com/link', expires_in: 900, interval: w.every, message: 'To sign in, use a web browser to open the page https://www.microsoft.com/link and enter the code HK7PTAT0 to authenticate.' }]; },
		'login.microsoftonline.com/consumers/oauth2/v2.0/token': q => {
			if (q.grant_type === 'refresh_token') return w.renews && q.refresh_token === refresh ? [200, tokens()] : no('invalid_grant', 'AADSTS70000: The provided value for the input parameter \'refresh_token\' or \'assertion\' is not valid.');
			if (asked++ < w.waits) return no('authorization_pending', 'AADSTS70016: OAuth 2.0 device flow error. Authorization is pending. Continue polling.');
			return w.says === 'no' ? no('authorization_declined', 'AADSTS70018') : w.says === 'late' ? no('expired_token', 'AADSTS70020') : [200, tokens()];
		},
		'user.auth.xboxlive.com/user/authenticate': q => (q.Properties?.RpsTicket?.startsWith('d=ms-') ? [200, pass('xbl')] : [400, {}]),
		'xsts.auth.xboxlive.com/xsts/authorize': () => (w.xbox ? [200, pass('xsts')] : [401, { Identity: '0', XErr: 2148916238, Message: '', Redirect: 'https://start.ui.xboxlive.com/AddChildToFamily' }]),
		'api.minecraftservices.com/authentication/login_with_xbox': () => {
			if (w.mojang !== 200) return [w.mojang, { path: '/authentication/login_with_xbox', error: 'FORBIDDEN', errorMessage: 'Invalid app registration, see https://aka.ms/AppRegInfo for more information' }];
			const until = Date.now() + w.hours * 3600_000, t = `${b64({ alg: 'RS256' })}.${b64({ xuid: '2535400000000001', exp: Math.floor(until / 1000), n })}.stand-in-signature`;
			good.set(t, until);
			return [200, { username: crypto.randomUUID(), roles: [], access_token: t, token_type: 'Bearer', expires_in: w.hours * 3600 }];
		},
		'api.minecraftservices.com/minecraft/profile': (q, req) => {
			if (!(good.get((req.headers.authorization || '').replace(/^Bearer /, '')) > Date.now())) return [401, { path: '/minecraft/profile', errorMessage: 'Unauthorized' }];
			return w.owns ? [200, { id: w.uuid, name: w.name, skins: [], capes: [] }] : [404, { path: '/minecraft/profile', error: 'NOT_FOUND' }];
		},
	};
	const site = https.createServer({ key, cert }, (req, res) => {
		let body = '';
		req.on('data', d => { body += d; }).on('end', () => {
			const what = `${req.headers.host}${req.url}`, json = /json/.test(req.headers['content-type'] || ''), q = body ? (json ? JSON.parse(body) : Object.fromEntries(new URLSearchParams(body))) : {};
			const [status, answer] = w.down ? [503, {}] : doors[what]?.(q, req) || [404, {}];
			log.push({ what: what.split('/').at(-1), status, agent: req.headers['user-agent'], grant: q.grant_type, client: q.client_id });
			res.writeHead(status, { 'content-type': 'application/json' }).end(JSON.stringify(answer));
		});
	});
	const proxy = http.createServer((req, res) => {
		// a plain request goes on as it is
		if (!upstream) return res.writeHead(502).end();
		const u = new URL(upstream);
		req.pipe(http.request({ host: u.hostname, port: u.port, method: req.method, path: req.url, headers: req.headers }, r => { res.writeHead(r.statusCode, r.headers); r.pipe(res); }).on('error', () => res.destroy()));
	});
	proxy.on('connect', (req, socket, head) => {
		const host = req.url.replace(/:443$/, '');
		socket.on('error', () => {});
		if (HOSTS.includes(host)) {
			if (w.gone) return socket.destroy();
			socket.write('HTTP/1.1 200 OK\r\n\r\n');
			if (head.length) socket.unshift(head);
			return site.emit('connection', socket);
		}
		if (!upstream) return socket.end('HTTP/1.1 403 Forbidden\r\n\r\n');
		const u = new URL(upstream), on = net.connect(Number(u.port), u.hostname, () => { on.write(`CONNECT ${req.url} HTTP/1.1\r\nHost: ${req.url}\r\n\r\n`); if (head.length) on.write(head); on.pipe(socket); socket.pipe(on); }).on('error', () => socket.destroy());
		socket.on('close', () => on.destroy());
	});
	await new Promise(ok => proxy.listen(port, '127.0.0.1', ok));
	/** From now on the keys it has given out are worth nothing. */
	const forget = () => good.clear();
	return { w, log, ca, forget, url: `http://127.0.0.1:${proxy.address().port}`, close: () => { proxy.close(); proxy.closeAllConnections(); site.closeAllConnections(); } };
}

if (process.argv[1] && fileURLToPath(import.meta.url) === path.resolve(process.argv[1])) {
	const dir = path.resolve(process.argv[2]), plan = path.join(dir, 'do.json');
	fs.mkdirSync(dir, { recursive: true });
	const s = await standIn(dir, {}, { port: Number(process.argv[3]) || 0, upstream: process.env.HTTPS_PROXY || null });
	let was = '';
	const look = () => { try { const t = fs.readFileSync(plan, 'utf8'); if (t !== was) { was = t; const j = JSON.parse(t); if (j.forget) s.forget(); Object.assign(s.w, j); } } catch { /* nothing to do */ } };
	look();
	setInterval(() => { look(); fs.writeFileSync(path.join(dir, 'log.json'), JSON.stringify(s.log)); }, 100);
	console.log(s.url);
}
