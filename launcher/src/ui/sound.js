import { S } from './dom.js';

let ctx = null;

/** A struck crystal: a few clear partials that ring out at different speeds. */
export function chime(notes = [0], gain = .05, gap = .07) {
	if (!S.settings.sounds) return;
	ctx ||= new AudioContext();
	const out = ctx.createGain(), low = ctx.createBiquadFilter();
	low.type = 'lowpass';
	low.frequency.value = 7200;
	out.gain.value = gain;
	out.connect(low).connect(ctx.destination);
	notes.forEach((n, i) => {
		const at = ctx.currentTime + .005 + i * gap, base = 1046.5 * 2 ** (n / 12);
		for (const [ratio, vol, len] of [[1, 1, 1.1], [2.76, .42, .62], [5.4, .2, .3], [8.93, .09, .16]]) {
			if (base * ratio > 15000) continue;
			const o = ctx.createOscillator(), g = ctx.createGain();
			o.frequency.value = base * ratio * (1 + (Math.random() - .5) * .003);
			g.gain.setValueAtTime(0, at);
			g.gain.linearRampToValueAtTime(vol, at + .003);
			g.gain.exponentialRampToValueAtTime(.0001, at + len);
			o.connect(g).connect(out);
			o.start(at);
			o.stop(at + len + .02);
		}
	});
}
