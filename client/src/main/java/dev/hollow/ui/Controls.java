package dev.hollow.ui;

import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Setting;
import dev.hollow.module.Setting.*;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Draws the right control for every kind of setting. The same rows are used in the menu, the HUD editor and the client page. */
public final class Controls {
	private static final int[] SWATCHES = {0xFFF6F1FF, 0xFFC79BFF, 0xFFA56BFF, 0xFF7A3DFF, 0xFFFECBE6, 0xFFFF7A9C, 0xFFFFC47A, 0xFFFFF08A, 0xFF8CF0C0, 0xFF7AD7FF, 0xFF6A8BFF, 0xFF1A1030};

	private @Nullable Tint open;
	private float hue, sat, val;

	/** Returns the height used. */
	public float draw(Ui ui, String id, List<Setting> list, float x, float y, float w) {
		float from = y;
		for (Setting s : list) {
			float show = ui.ease(id + s.id + "~in", s.shown() ? 1 : 0, 18);
			if (show < 0.02f) continue;
			ui.g.push();
			ui.g.fade(show);
			y += row(ui, id + s.id, s, x, y, w) * show;
			ui.g.pop();
		}
		return y - from;
	}

	private float row(Ui ui, String id, Setting s, float x, float y, float w) {
		return switch (s) {
			case Bool b -> {
				label(ui, id, s, x, y, w - 42, 28);
				if (ui.toggle(id, x + w - 30, y + 6, b.on, b.name)) b.set(!b.on);
				yield 28;
			}
			case Num n -> {
				label(ui, id, s, x, y, w - 60, 24);
				ui.g.textRM(Face.DISPLAY, 10.5f, n.text(), x + w, y + 12, Pal.SOFT);
				float v = ui.slider(id, x + 3, y + 20, w - 6, n.part());
				if (!Float.isNaN(v)) n.set(n.min + v * (n.max - n.min));
				float wheel = ui.wheel(x, y + 18, w, 20);
				if (wheel != 0) n.set(n.v + Math.signum(wheel) * n.step);
				yield 42;
			}
			case Pick p -> {
				float all = 0;
				for (String o : p.names) all += ui.g.width(Face.DISPLAY, 10, o) + 20;
				if (all <= w) {
					label(ui, id, s, x, y, w, 24);
					ui.g.gem(x, y + 22, w, 24, 6, 0xFF120A21);
					ui.g.gemLine(x, y + 22, w, 24, 6, Gfx.GEM, 1, Pal.LINE);
					float cw = (w - 4) / p.names.length;
					for (int i = 0; i < p.names.length; i++) {
						String k = id + i;
						float cx = x + 2 + cw * i, a = ui.hover(k, cx, y + 24, cw, 20), t = ui.ease(k + "~t", i == p.i ? 1 : 0, 18);
						if (ui.press(k, cx, y + 24, cw, 20)) { p.set(i); ui.sound(1.1f + i * 0.08f); }
						if (t > 0.01f) {
							ui.g.gemV(cx, y + 24, cw, 20, 5, Gfx.GEM, Pal.alpha(0xFF9A62F6, 0.9f * t), Pal.alpha(0xFF7440DC, 0.9f * t));
							ui.g.gemLine(cx, y + 24, cw, 20, 5, Gfx.GEM, 1, Pal.alpha(Pal.SOFT, 0.7f * t));
						}
						ui.g.textCM(Face.DISPLAY, 10, p.names[i], cx + cw / 2, y + 34, Pal.mix(Pal.mix(Pal.MUTED, Pal.BODY, a), 0xFFFFFFFF, t));
					}
					yield 54;
				}
				label(ui, id, s, x, y, w * 0.45f, 32);
				float bw = w * 0.55f, bx = x + w - bw;
				ui.g.gem(bx, y + 4, bw, 24, 6, 0xFF120A21);
				ui.g.gemLine(bx, y + 4, bw, 24, 6, Gfx.GEM, 1, Pal.LINE);
				if (ui.icon(id + "<", "chevron-left", bx + 2, y + 6, 20, null)) p.set(p.i - 1);
				if (ui.icon(id + ">", "chevron-right", bx + bw - 22, y + 6, 20, null)) p.set(p.i + 1);
				ui.g.textCM(Face.DISPLAY, 10.5f, ui.g.fit(Face.DISPLAY, 10.5f, p.now(), bw - 46), bx + bw / 2, y + 16, Pal.BRIGHT);
				yield 34;
			}
			case Tint t -> {
				label(ui, id, s, x, y, w - 60, 30);
				float bx = x + w - 40, a = ui.hover(id, bx, y + 5, 40, 20);
				checker(ui.g, bx + 1, y + 6, 38, 18);
				ui.g.gem(bx, y + 5, 40, 20, 5, t.wave ? (Pal.wave(0) & 0xFFFFFF) | (t.argb & 0xFF000000) : t.argb);
				ui.g.gemLine(bx, y + 5, 40, 20, 5, Gfx.GEM, 1, Pal.mix(Pal.EDGE, Pal.SOFT, Math.max(a, open == t ? 1 : 0)));
				if (ui.press(id, bx, y + 5, 40, 20)) {
					if (open == t) open = null;
					else { open = t; float[] h = Pal.toHsv(t.argb); hue = h[0]; sat = h[1]; val = h[2]; }
					ui.sound(1.25f);
				}
				float o = ui.ease(id + "~open", open == t ? 1 : 0, 16);
				if (o > 0.02f) {
					ui.g.push();
					ui.g.clip(x - 2, y + 30, w + 4, 150 * o);
					picker(ui, id, t, x, y + 32, w);
					ui.g.pop();
				}
				yield 32 + 146 * o;
			}
			case Bind b -> {
				label(ui, id, s, x, y, w - 104, 32);
				String k = ui.keybind(id, b.key, x + w - 98, y + 4, 98, 24);
				if (k != null) b.set(k);
				yield 34;
			}
			case Words o -> {
				label(ui, id, s, x, y, w, 24);
				String v = ui.field(id, null, o.hint, o.text, x, y + 22, w, 26);
				if (!v.equals(o.text)) o.set(v);
				yield 56;
			}
		};
	}

	private void label(Ui ui, String id, Setting s, float x, float y, float w, float h) {
		boolean over = ui.over(x, y, w, h);
		float a = ui.ease(id + "~l", over ? 1 : 0, 16);
		String t = ui.g.fit(Face.BODY, 11, s.name, w - (s.isDefault() ? 0 : 16));
		float tw = ui.g.textM(Face.BODY, 11, t, x, y + h / 2, Pal.mix(Pal.BODY, Pal.BRIGHT, a));
		if (!s.isDefault()) {
			// quiet until needed: a small arrow that puts the original value back
			float bx = x + tw + 4;
			ui.g.push();
			ui.g.fade(0.35f + 0.65f * a);
			if (ui.icon(id + "~r", "rotate-ccw", bx, y + h / 2 - 8, 16, "Back to normal")) s.reset();
			ui.g.pop();
		}
		if (s.help != null && ui.over(x, y, tw, h)) ui.tip(s.help);
	}

	private static void checker(Gfx g, float x, float y, float w, float h) {
		g.rect(x, y, w, h, 0xFF2A1E44);
		float c = 4.75f;
		for (int j = 0; j * c < h - 0.5f; j++) for (int i = j % 2; i * c < w - 0.5f; i += 2) g.rect(x + i * c, y + j * c, Math.min(c, w - i * c), Math.min(c, h - j * c), 0xFF4A3A70);
	}

	private void picker(Ui ui, String id, Tint t, float x, float y, float w) {
		Gfx g = ui.g;
		float bw = w - 22, bh = 78;
		int pure = Pal.hsv(hue, 1, 1);
		boolean moved = false;
		// shade and strength
		g.rectH(x, y, bw, bh, 0xFFFFFFFF, pure);
		g.rectV(x, y, bw, bh, 0x00000000, 0xFF000000);
		g.gemLine(x - 0.5f, y - 0.5f, bw + 1, bh + 1, 0, 0, 1, Pal.EDGE);
		if (ui.drag(id + "sv", x, y, bw, bh)) { sat = clamp((ui.localX() - x) / bw); val = 1 - clamp((ui.localY() - y) / bh); moved = true; }
		g.ring(x + sat * bw, y + (1 - val) * bh, 5, 2, 0xFF120A21);
		g.ring(x + sat * bw, y + (1 - val) * bh, 4, 1.5f, 0xFFFFFFFF);
		// hue
		float hx = x + bw + 8;
		for (int i = 0; i < 6; i++) g.rectV(hx, y + bh * i / 6, 14, bh / 6 + 0.2f, Pal.hsv(i / 6f, 0.85f, 1), Pal.hsv((i + 1) / 6f, 0.85f, 1));
		g.gemLine(hx - 0.5f, y - 0.5f, 15, bh + 1, 0, 0, 1, Pal.EDGE);
		if (ui.drag(id + "hue", hx - 2, y, 18, bh)) { hue = clamp((ui.localY() - y) / bh) * 0.9999f; moved = true; }
		g.gemLine(hx - 2, y + hue * bh - 2.5f, 18, 5, 1.5f, Gfx.ALL, 1.5f, 0xFFFFFFFF);
		// see-through
		float ay = y + bh + 8, al = (t.argb >>> 24) / 255f;
		checker(g, x, ay, w, 9);
		g.rectH(x, ay, w, 9, t.argb & 0xFFFFFF, t.argb | 0xFF000000);
		g.gemLine(x - 0.5f, ay - 0.5f, w + 1, 10, 0, 0, 1, Pal.EDGE);
		if (ui.drag(id + "alpha", x, ay - 2, w, 13)) { al = clamp((ui.localX() - x) / w); moved = true; }
		g.gemLine(x + al * w - 2.5f, ay - 2, 5, 13, 1.5f, Gfx.ALL, 1.5f, 0xFFFFFFFF);
		if (moved) t.set(Pal.alpha(Pal.hsv(hue, sat, val), al));
		// ready-made shades
		float sy = ay + 17, sw = (w + 3) / SWATCHES.length;
		for (int i = 0; i < SWATCHES.length; i++) {
			float sx = x + i * sw, a = ui.hover(id + "s" + i, sx, sy, sw - 3, 14);
			g.gem(sx, sy, sw - 3, 14, 3.5f, SWATCHES[i]);
			g.gemLine(sx, sy, sw - 3, 14, 3.5f, Gfx.GEM, 1, Pal.mix(Pal.alpha(Pal.EDGE, 0.8f), 0xFFFFFFFF, a));
			if (ui.press(id + "s" + i, sx, sy, sw - 3, 14)) {
				t.set(Pal.alpha(SWATCHES[i], al));
				float[] h = Pal.toHsv(SWATCHES[i]);
				hue = h[0]; sat = h[1]; val = h[2];
				ui.sound(1.3f);
			}
		}
		g.textM(Face.BODY, 10.5f, "Drift through amethyst shades", x, sy + 29, Pal.BODY);
		if (ui.toggle(id + "wave", x + w - 30, sy + 21, t.wave, "Drift through amethyst shades")) { t.wave = !t.wave; t.changed.run(); }
	}

	private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
}
