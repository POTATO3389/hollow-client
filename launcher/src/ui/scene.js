import { S, on } from './dom.js';

const VERT = `#version 300 es
in vec2 at; out vec2 uv; uniform vec4 view; uniform vec4 pic;
void main() { uv = at; vec2 s = at * view.xy; gl_Position = vec4(s.x / view.x * 2. - 1., 1. - s.y / view.y * 2., 0., 1.); uv = (s - pic.xy) / pic.zw; }`;
const FRAG = `#version 300 es
precision highp float;
in vec2 uv; out vec4 color;
uniform sampler2D back, soft, depth; uniform vec2 eye; uniform float t, life, focus, light, warmth;
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float noise(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f); return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y); }
void main() {
	vec2 p = uv, m = eye * vec2(.014, .010);
	for (int i = 0; i < 4; i++) p = uv + m * (.34 - texture(depth, p).r);
	float d = texture(depth, p).r;
	vec3 c = mix(texture(soft, p).rgb, texture(back, p).rgb, focus);
	float warm = smoothstep(.08, .42, c.r - c.b);
	float flick = noise(p * vec2(13., 9.) + t * vec2(1.7, 2.6)) * .65 + noise(vec2(t * 6., floor(p.x * 7.))) * .35;
	c *= 1. + warm * ((flick - .5) * .36 * life + warmth * .22);
	float violet = smoothstep(.16, .5, c.b - c.g), lum = dot(c, vec3(.3, .5, .2));
	float wave = noise(p * vec2(6., 3.5) - t * vec2(.13, .05)) * noise(p * vec2(2.6, 1.7) + t * vec2(.05, -.07));
	c += c * violet * smoothstep(.22, .62, lum) * (wave - .22) * .9 * life;
	float ang = (p.x - .66) / (p.y + .42);
	float ray = noise(vec2(ang * 13. + t * .05, 1.7)) * noise(vec2(ang * 31. - t * .07, 4.1));
	ray *= smoothstep(.85, 0., p.y) * smoothstep(.55, .05, abs(p.x - .60)) * smoothstep(.1, .5, d);
	c += vec3(.46, .27, .80) * ray * .55 * life;
	c *= light;
	float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715))));
	color = vec4(c + (n - .5) / 255., 1.);
}`;
const FRONT = `#version 300 es
precision highp float; in vec2 uv; out vec4 color; uniform sampler2D back; uniform float light;
void main() { vec4 c = texture(back, uv); color = vec4(c.rgb * c.a * light, c.a); if (uv.x < 0. || uv.y < 0. || uv.x > 1. || uv.y > 1.) color = vec4(0.); }`;
const DUST_V = `#version 300 es
in vec4 mote; in vec2 more; uniform vec4 view; uniform vec2 eye; uniform float t, scale; out float glow; out float hue;
void main() {
	float y = fract(mote.y - t * mote.z), tw = .45 + .55 * sin(t * (.8 + more.x * 1.4) + more.y * 3.), edge = min(1., min(y, 1. - y) * 6.);
	float x = mote.x + sin(t * .35 + more.y) * .024 - eye.x * .014 * mote.w;
	gl_Position = vec4(x * 2. - 1., 1. - (y - eye.y * .016 * mote.w) * 2., 0., 1.); gl_PointSize = 26. * mote.w * scale; glow = tw * edge * mote.w; hue = more.x;
}`;
const DUST_F = `#version 300 es
precision highp float; in float glow, hue; out vec4 color; uniform float light;
void main() { float r = length(gl_PointCoord - .5) * 2.; float a = (exp(-r * r * 5.) * .34 + smoothstep(.13, .05, r)) * glow * light * smoothstep(1., .8, r); color = vec4(mix(vec3(.65, .42, 1.), vec3(1., .8, .9), hue) * a, 0.); }`;

/** The amethyst cavern behind everything: a painted picture with real depth, moving light and dust. */
export class Scene {
	constructor(canvas) {
		this.c = canvas;
		this.now = { zoom: 1.03, px: .5, py: .5, sx: .5, sy: .5, focus: 1, light: 1, warmth: 0 };
		this.to = { ...this.now };
		this.eye = [0, 0];
		this.look = [0, 0];
		this.last = 0;
		this.t = 12; // its own clock, so that it can come to rest
		this.pace = 1;
		this.slow = 0;
		this.heavy = false;
		const gl = this.gl = canvas.getContext('webgl2', { alpha: false, antialias: false, powerPreference: 'low-power', desynchronized: false });
		if (!gl) return; // the still picture stays
		const prog = (v, f) => {
			const p = gl.createProgram();
			for (const [k, s] of [[gl.VERTEX_SHADER, v], [gl.FRAGMENT_SHADER, f]]) { const x = gl.createShader(k); gl.shaderSource(x, s); gl.compileShader(x); gl.attachShader(p, x); }
			gl.bindAttribLocation(p, 0, 'at'); gl.bindAttribLocation(p, 1, 'mote'); gl.bindAttribLocation(p, 2, 'more');
			gl.linkProgram(p);
			if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p));
			const u = {};
			for (let i = 0, n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); i < n; i++) { const { name } = gl.getActiveUniform(p, i); u[name] = gl.getUniformLocation(p, name); }
			return { p, u };
		};
		try { this.main = prog(VERT, FRAG); this.over = prog(VERT, FRONT); this.dust = prog(DUST_V, DUST_F); } catch (e) { console.warn(e); this.gl = null; return; }
		this.quad = gl.createVertexArray();
		gl.bindVertexArray(this.quad);
		gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
		gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([0, 0, 1, 0, 0, 1, 1, 1]), gl.STATIC_DRAW);
		gl.enableVertexAttribArray(0);
		gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
		this.motes = gl.createVertexArray();
		gl.bindVertexArray(this.motes);
		gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
		let seed = 7;
		const r = () => (seed = (seed * 16807) % 2147483647) / 2147483647, m = [];
		for (let i = 0; i < 64; i++) m.push(r(), r(), .008 + r() * .02, .35 + r() * .65, r(), r() * 6.28);
		gl.bufferData(gl.ARRAY_BUFFER, new Float32Array(m), gl.STATIC_DRAW);
		gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 4, gl.FLOAT, false, 24, 0);
		gl.enableVertexAttribArray(2); gl.vertexAttribPointer(2, 2, gl.FLOAT, false, 24, 16);
		this.tex = {};
		const load = async (name, src) => {
			const i = new Image();
			i.src = src;
			await i.decode();
			const t = gl.createTexture();
			gl.bindTexture(gl.TEXTURE_2D, t);
			gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE);
			gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, i);
			gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
			gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
			gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, name === 'back' ? gl.LINEAR_MIPMAP_LINEAR : gl.LINEAR);
			if (name === 'back') gl.generateMipmap(gl.TEXTURE_2D);
			this.tex[name] = t;
		};
		this.loaded = Promise.all([load('soft', 'art/soft.jpg'), load('depth', 'art/depth.jpg'), load('back', 'art/back.jpg'), load('front', 'art/front.png')]).then(() => { canvas.classList.add('on'); this.wake(); }).catch(e => console.warn('scene', e));
		addEventListener('pointermove', e => { this.look = [e.clientX / innerWidth * 2 - 1, e.clientY / innerHeight * 2 - 1]; this.wake(); }, { passive: true });
		addEventListener('resize', () => this.wake());
		document.addEventListener('visibilitychange', () => this.wake());
		addEventListener('focus', () => this.wake());
		on('game', () => this.wake());
	}

	/** A game that starts or is played gets the whole computer: the picture holds its breath until then. */
	rests() { const g = Object.values(S.games); return g.some(x => x.state === 'starting') || (!document.hasFocus() && g.some(x => x.state === 'ready')); }

	/** Where the camera goes: { zoom, px, py: point of the picture, sx, sy: where it appears, focus, light, warmth }. */
	go(to, now) {
		Object.assign(this.to, to);
		if (now) Object.assign(this.now, this.to);
		this.wake();
	}

	wake() {
		if (!this.gl || this.running || document.hidden) return;
		this.running = true;
		this.last = performance.now();
		requestAnimationFrame(t => this.frame(t));
	}

	frame(now) {
		if (document.hidden) { this.running = false; return; }
		const still = !S.settings.motion, rest = this.rests();
		// 60 pictures a second in front, 20 in the background, 15 without a graphics card, and none at all when nothing is allowed to move
		const step = this.heavy ? 66 : !document.hasFocus() ? 50 : this.to.focus < .5 ? 33 : 0, gap = now - this.last;
		if (gap < step - 2) { requestAnimationFrame(t => this.frame(t)); return; }
		if (!step && gap < 400) { this.slow += (gap - this.slow) * .05; if (this.slow > 34 && now > 4000) this.heavy = true; }
		const dt = Math.min(.1, gap / 1000), k = still ? 1 : 1 - Math.exp(-3.6 * dt), q = still ? 1 : 1 - Math.exp(-4 * dt);
		this.last = now;
		this.pace += ((rest ? 0 : 1) - this.pace) * (1 - Math.exp(-6 * dt));
		this.t += dt * this.pace;
		let moving = 0;
		for (const n in this.to) { const d = this.to[n] - this.now[n]; this.now[n] += d * k; moving += Math.abs(d); }
		if (!rest) for (const i of [0, 1]) this.eye[i] += ((still ? 0 : this.look[i]) - this.eye[i]) * q;
		this.draw(still ? 12 : this.t);
		if ((still || (rest && this.pace < .02)) && moving < .002) { this.running = false; return; }
		requestAnimationFrame(t => this.frame(t));
	}

	draw(t) {
		const { gl, tex, now: n } = this;
		if (!tex.back) return;
		const s = Math.min(devicePixelRatio, 2) * (this.heavy ? .7 : 1), W = Math.round(innerWidth * s), H = Math.round(innerHeight * s);
		if (this.c.width !== W || this.c.height !== H) { this.c.width = W; this.c.height = H; }
		gl.viewport(0, 0, W, H);
		const ratio = 16 / 9, pw = Math.max(W, H * ratio) * n.zoom, ph = pw / ratio;
		const x = Math.min(0, Math.max(W - pw, n.sx * W - n.px * pw)), y = Math.min(0, Math.max(H - ph, n.sy * H - n.py * ph));
		const bind = (u, unit, texture) => { gl.activeTexture(gl.TEXTURE0 + unit); gl.bindTexture(gl.TEXTURE_2D, texture); gl.uniform1i(u, unit); };
		gl.disable(gl.BLEND);
		let { p, u } = this.main;
		gl.useProgram(p);
		gl.bindVertexArray(this.quad);
		gl.uniform4f(u.view, W, H, 0, 0); gl.uniform4f(u.pic, x, y, pw, ph); gl.uniform2f(u.eye, -this.eye[0], -this.eye[1]);
		gl.uniform1f(u.t, t); gl.uniform1f(u.life, S.settings.motion ? 1 : .4); gl.uniform1f(u.focus, n.focus); gl.uniform1f(u.light, n.light); gl.uniform1f(u.warmth, n.warmth);
		bind(u.back, 0, tex.back); bind(u.soft, 1, tex.soft); bind(u.depth, 2, tex.depth);
		gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
		gl.enable(gl.BLEND);
		gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
		if (n.focus > .02) {
			({ p, u } = this.over);
			gl.useProgram(p);
			const z = 1.05 + (n.zoom - 1.03) * .9, fw = pw * z, fh = ph * z;
			gl.uniform4f(u.view, W, H, 0, 0); gl.uniform4f(u.pic, x - (fw - pw) * n.px - this.eye[0] * W * .028, y - (fh - ph) * n.py - this.eye[1] * W * .017, fw, fh); gl.uniform1f(u.light, n.light * n.focus);
			bind(u.back, 0, tex.front);
			gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
		}
		({ p, u } = this.dust);
		gl.useProgram(p);
		gl.bindVertexArray(this.motes);
		gl.uniform2f(u.eye, this.eye[0], this.eye[1]); gl.uniform1f(u.t, t); gl.uniform1f(u.scale, H / 740); gl.uniform1f(u.light, .55 + n.light * .45);
		gl.drawArrays(gl.POINTS, 0, S.settings.motion ? 64 : 24);
	}
}
