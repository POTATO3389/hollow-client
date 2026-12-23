package dev.hollow.ui;

import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Art;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The amethyst cavern behind menus. */
public final class Backdrop {
	private Backdrop() {}

	private static float px, py;
	private static long last;

	private static void look() {
		long now = System.nanoTime();
		float dt = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		var w = Mc.mc().getWindow();
		float tx = Theme.PARALLAX.on ? (float) (Mc.mouseX() / Math.max(1, w.getGuiScaledWidth())) * 2 - 1 : 0, ty = Theme.PARALLAX.on ? (float) (Mc.mouseY() / Math.max(1, w.getGuiScaledHeight())) * 2 - 1 : 0;
		float k = 1 - (float) Math.exp(-4 * dt);
		px += (Math.max(-1, Math.min(1, tx)) - px) * k;
		py += (Math.max(-1, Math.min(1, ty)) - py) * k;
	}

	private static float time() { return System.nanoTime() / 1_000_000L % 3_600_000L / 1000f; }

	/** Out of focus, so that whatever is in front stays easy to read. */
	public static void draw(GuiGraphicsExtractor raw) {
		Gfx g = Gfx.begin(raw);
		draw(g, raw.guiWidth(), raw.guiHeight(), 1);
		g.flush();
	}

	public static void draw(Gfx g, float w, float h, float light) {
		look();
		g.rectV(0, 0, w, h, 0xFF1B0F38, 0xFF0A0514);
		var v = Art.SOFT.view();
		if (v != null) cover(g, v, Art.SOFT.ratio(), w, h, 1.10f, 0.03f, Theme.MIST.on ? 0.5f : 0, 0xFFFFFFFF);
		g.rectV(0, 0, w, h, 0x59120A21, 0xA60C0716);
		if (Theme.MIST.on) {
			g.mist(0, 0, w, h, 0.45f * light, 0xFFFFFFFF);
			dust(g, w, h, time(), light);
		}
	}

	/** The full picture, for the home screen. Returns where it ended up as {left, top, width, height}. */
	public static float[] scene(Gfx g, float w, float h, float light) {
		look();
		g.rectV(0, 0, w, h, 0xFF1B0F38, 0xFF0A0514);
		var soft = Art.SOFT.view();
		var back = Art.BACK.view();
		float[] at = {0, 0, w, h};
		if (soft != null && (back == null || shown < 1)) cover(g, soft, Art.SOFT.ratio(), w, h, 1.03f, 0, 0, 0xFFFFFFFF);
		if (back != null) {
			shown = Math.min(1, shown + 0.04f);
			at = cover(g, back, Art.BACK.ratio(), w, h, 1.03f, 0.004f, Theme.MIST.on ? 1 : 0, Pal.alpha(0xFFFFFFFF, shown));
			var front = Art.FRONT.view();
			if (front != null) {
				float k = 0.028f, zoom = 1.05f;
				float fw = at[2] * zoom, fh = at[3] * zoom;
				g.image(front, true, false, at[0] - (fw - at[2]) / 2 - px * w * k, at[1] - (fh - at[3]) / 2 - py * w * k * 0.6f, fw, fh, 0, 0, 1, 1, 0, 0, Pal.alpha(0xFFFFFFFF, shown));
			}
		}
		if (Theme.MIST.on) dust(g, w, h, time(), light);
		return at;
	}

	private static float shown;

	private static float[] cover(Gfx g, com.mojang.renderpearl.api.textures.GpuTextureView v, float ratio, float w, float h, float zoom, float drift, float life, int tint) {
		float pw = Math.max(w, h * ratio) * zoom, ph = pw / ratio;
		float x = (w - pw) / 2 - px * w * drift, y = (h - ph) / 2 - py * h * drift;
		float u0 = -x / pw, v0 = -y / ph, u1 = (w - x) / pw, v1 = (h - y) / ph;
		g.scene(v, 0, 0, w, h, u0, v0, u1, v1, -px, -py, life, tint);
		return new float[] {x, y, pw, ph};
	}

	/** Motes drifting up, each with its own path and twinkle. */
	public static void dust(Gfx g, float w, float h, float t, float light) {
		Random r = new Random(7);
		float s = h / 270f;
		for (int i = 0; i < 46; i++) {
			float depth = 0.35f + r.nextFloat() * 0.65f, speed = 3 + r.nextFloat() * 7, x0 = r.nextFloat(), y0 = r.nextFloat(), sway = r.nextFloat() * 6.28f, hue = r.nextFloat();
			float y = (y0 - t * speed / 270f) % 1f;
			if (y < 0) y += 1;
			float x = x0 * w + (float) Math.sin(t * 0.35f + sway) * 12 * s - px * 10 * depth * s;
			float tw = 0.45f + 0.55f * (float) Math.sin(t * (0.8f + hue * 1.4f) + sway * 3), edge = Math.min(1, Math.min(y, 1 - y) * 6);
			int c = Pal.mix(Pal.ACCENT, Pal.SHINE, hue);
			float a = tw * edge * depth * light;
			if (a <= 0.02f) continue;
			float yy = y * h - py * 6 * depth * s;
			g.orb(x, yy, 5.5f * depth * s, 2.2f, Pal.alpha(c, 0.30f * a));
			float q = 1.1f * depth * s;
			g.turned(true, x, yy, q, q, 0.785f, 0, 0, Pal.alpha(c, 0.9f * a), Pal.alpha(c, 0.9f * a));
		}
	}
}
