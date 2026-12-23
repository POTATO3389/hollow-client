import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import path from 'node:path';
import { ensure, profileDir } from './paths.js';

const place = id => path.join(profileDir(id), '.hollow', 'desk');
const sha = s => crypto.createHash('sha256').update(s).digest('hex');
const same = (a, b) => crypto.timingSafeEqual(Buffer.from(sha(a), 'hex'), Buffer.from(sha(b), 'hex'));
const unescape = l => l.slice(1).replace(/\\(.)/g, (all, c) => (c === 'n' ? '\n' : c));

/**
 * Where a start by the official Minecraft Launcher arrives. That launcher gives every game the name of the player and a key
 * for the day; Hollow's starter brings them here, and Hollow starts the game. Only reachable from this computer, and only for
 * who can read the file with the password: the player.
 *
 * The starter asks first, and gets proof that this side knows the password. Then it sends the password, the profile and the
 * arguments. An empty line says yes; after it comes the number of the game's process, and the line stays open until the game ends.
 */
export class Desk {
	/** take(profile, args, line) answers right away: true when the game is going to be started here. */
	constructor(take) {
		this.take = take;
		this.word = crypto.randomBytes(24).toString('hex');
		this.laid = new Set();
		this.lines = new Set();
	}

	port() {
		return this.opening ??= new Promise((ok, no) => {
			this.server = net.createServer(c => this.hear(c)).on('error', no).listen(0, '127.0.0.1', () => { this.server.unref(); ok(this.server.address().port); });
		});
	}

	/** Tells the starters of these profiles where to go. */
	async lay(ids) {
		const port = await this.port();
		for (const id of this.closed ? [] : ids) {
			if (this.laid.has(id) && fs.existsSync(place(id))) continue;
			ensure(path.dirname(place(id)));
			// a new file, so that nobody else has it open or may read it
			fs.rmSync(place(id), { force: true });
			fs.writeFileSync(place(id), `${port}\n${this.word}\n${id}\n`, { mode: 0o600, flag: 'wx' });
			this.laid.add(id);
		}
	}

	hear(c) {
		const said = [], late = setTimeout(() => c.destroy(), 5000);
		let rest = '', size = 0, done = false;
		c.setEncoding('utf8').setNoDelay().on('error', () => {}).on('close', () => clearTimeout(late)).on('data', d => {
			if (done) return;
			rest += d;
			if ((size += d.length) > 1 << 18) return c.destroy();
			for (let i; !done && (i = rest.indexOf('\n')) >= 0; rest = rest.slice(i + 1)) {
				const l = rest.slice(0, i), n = said.push(l);
				if (n === 1) {
					if (!/^[0-9a-f]{32,128}$/.test(l)) return c.destroy();
					c.write(`${sha(this.word + l)}\n`);
				} else if (n === 2) {
					if (!same(l, this.word)) return c.destroy();
				} else if (n > 3 && !l) {
					done = true;
					clearTimeout(late);
					this.accept(c, said[2], said.slice(3, -1).map(unescape));
				}
			}
		});
	}

	accept(c, id, args) {
		// what is said before the yes has to wait for it: the waiting game runs at once
		const early = [], line = { runs: pid => { if (early.said) c.write(`${pid}\n`); else early.push(pid); }, end: () => { this.lines.delete(c); c.end(); } };
		let yes = false;
		try { yes = !this.closed && this.laid.has(id) && this.take(id, args, line); } catch (e) { console.error('desk:', e.message); }
		if (!yes) return c.destroy();
		this.lines.add(c);
		c.unref();
		c.write(`\n${early.map(pid => `${pid}\n`).join('')}`);
		early.said = true;
	}

	/** Hollow closes. Games go on; from now on their starters watch them by themselves. */
	close() {
		this.closed = true;
		for (const id of this.laid) fs.rmSync(place(id), { force: true });
		this.laid.clear();
		this.server?.close();
		for (const c of this.lines) c.destroy();
	}
}
