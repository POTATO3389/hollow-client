// The same crystals that grow in the game: every one has a dark side, a light side and a tip.
const DARK = ['#24105a', '#5a2bc4'], SIDE = ['#3a1a8c', '#8a50f2'], LIT = ['#5e2fc8', '#c39aff'], TIP = ['#b583ff', '#f6e6ff'];

function dim(hex, l, hue) {
	const n = parseInt(hex.slice(1), 16), k = Math.max(0, Math.min(1, l));
	const c = `rgb(${Math.round((n >> 16 & 255) * k)} ${Math.round((n >> 8 & 255) * k * k)} ${Math.round((n & 255) * (.25 + .75 * k))})`;
	return hue ? `hsl(from ${c} calc(h + ${hue}) s l)` : c;
}

function one(g, x, y, a, len, wide, ridge, light, hue) {
	if (len < 1) return;
	const dx = Math.cos(a), dy = Math.sin(a), nx = -dy, ny = dx, s = len * .7;
	const L = [x - nx * wide, y - ny * wide], R = [x + nx * wide, y + ny * wide], M = [x + nx * wide * ridge, y + ny * wide * ridge], up = (p, d) => [p[0] + dx * d, p[1] + dy * d];
	const ls = up(L, s * .97), rs = up(R, s * 1.04), ms = up(M, s * .9), tip = [x + dx * len, y + dy * len], leftLit = nx * .5 + ny * .86 > 0;
	const other = light > .7 ? SIDE : DARK, l = leftLit ? LIT : other, r = leftLit ? other : LIT;
	const face = (pts, from, to, c0, c1) => {
		const f = g.createLinearGradient(...from, ...to);
		f.addColorStop(0, c0); f.addColorStop(1, c1);
		g.fillStyle = f; g.strokeStyle = f; g.lineWidth = .7;
		g.beginPath(); pts.forEach((p, i) => (i ? g.lineTo(...p) : g.moveTo(...p))); g.closePath(); g.fill(); g.stroke();
	};
	const d = (c, k = light) => dim(c, k, hue);
	face([L, M, ms, ls], M, ms, d(l[0]), d(l[1]));
	face([M, R, rs, ms], M, ms, d(r[0]), d(r[1]));
	face([ls, ms, tip], ms, tip, d(l[1]), d(leftLit ? TIP[1] : TIP[0], .35 + .65 * light));
	face([ms, rs, tip], ms, tip, d(r[1]), d(leftLit ? TIP[0] : TIP[1], .35 + .65 * light));
	g.strokeStyle = d(TIP[1]); g.globalAlpha = .55 * light; g.lineWidth = Math.max(.7, wide * .05);
	g.beginPath(); g.moveTo(...up(M, s * .35)); g.lineTo(...ms); g.lineTo(...tip); g.stroke();
	g.globalAlpha = 1;
}

function random(seed) {
	let s = seed * 48271 % 2147483647 || 1;
	const r = () => (s = s * 16807 % 2147483647) / 2147483647;
	r(); r();
	return { r, n: () => Math.sqrt(-2 * Math.log(r() || 1e-9)) * Math.cos(6.2831853 * r()) };
}

/** A cluster growing from one point. angle: 0 is right, -PI/2 is up. grow and light: 0 to 1. */
export function cluster(g, x, y, angle, size, count, seed, spread, grow = 1, light = 1, hue = 0) {
	const { r, n } = random(seed);
	for (let i = 0; i < count; i++) {
		const f = count === 1 ? 1 : i / (count - 1), off = Math.max(-1.1, Math.min(1.1, n() * .5)), a = angle + off * spread;
		let len = size * (1.05 - .62 * f) * (.82 + .36 * r());
		const come = 1 - Math.max(0, Math.min(1, grow * 1.8 - f * .8));
		len *= 1 - come * come * come;
		const wide = len * (.13 + .06 * r()), along = off * size * .3;
		one(g, x - Math.sin(angle) * along, y + Math.cos(angle) * along, a, len, wide, r() * .5 - .25, (.45 + .55 * f) * light, hue);
	}
}

export function fit(c) {
	const s = devicePixelRatio, w = c.clientWidth, h = c.clientHeight;
	if (c.width !== Math.round(w * s) || c.height !== Math.round(h * s)) { c.width = Math.round(w * s); c.height = Math.round(h * s); }
	const g = c.getContext('2d');
	g.setTransform(s, 0, 0, s, 0, 0);
	g.clearRect(0, 0, w, h);
	g.lineJoin = 'round';
	return [g, w, h];
}

/** Crystals along the lower edge: a quiet few on the inner pages, and many that rise while the game is getting ready. */
export class Growth {
	constructor(canvas) {
		this.c = canvas;
		this.now = [0, 0];
		this.to = [0, 0];
		addEventListener('resize', () => { if (this.now[0] || this.now[1]) this.draw(); });
	}

	/** How far the game is, 0 to 1. */
	set(v) { this.to[0] = Math.max(0, Math.min(1, v)); this.run(); }

	/** Whether an inner page is open. */
	page(inner) { this.to[1] = inner ? 1 : 0; this.run(); }

	run() {
		if (this.running) return;
		this.running = true;
		let last = performance.now();
		const step = t => {
			const dt = Math.min(.1, (t - last) / 1000);
			last = t;
			for (const i of [0, 1]) {
				this.now[i] += (this.to[i] - this.now[i]) * (1 - Math.exp(-(this.to[i] < this.now[i] ? 7 : i ? 5 : 3.2) * dt));
				if (Math.abs(this.to[i] - this.now[i]) < .002) this.now[i] = this.to[i];
			}
			this.draw();
			if (this.now[0] === this.to[0] && this.now[1] === this.to[1]) this.running = false; else requestAnimationFrame(step);
		};
		requestAnimationFrame(step);
	}

	draw() {
		const [g, w, h] = fit(this.c), [v, p] = this.now, grow = (from, to) => Math.max(0, Math.min(1, (v - from) / (to - from)));
		if (p > 0) {
			cluster(g, w + 14, h + 30, -Math.PI + .92, Math.min(h * .52, 420), 10, 23, .6, p, .62);
			cluster(g, -14, h + 34, -.92, Math.min(h * .3, 240), 8, 11, .62, p, .5);
		}
		if (v > 0) {
			cluster(g, -8, h + 26, -.95, h * .46, 9, 11, .62, grow(0, .55), .95);
			cluster(g, w + 8, h + 26, -Math.PI + .95, h * .5, 10, 23, .6, grow(.1, .7), .95);
			cluster(g, w * .26, h + 34, -1.5, h * .2, 7, 5, .62, grow(.35, .85), .85);
			cluster(g, w * .72, h + 34, -1.66, h * .23, 7, 31, .6, grow(.45, 1), .85);
		}
	}
}
