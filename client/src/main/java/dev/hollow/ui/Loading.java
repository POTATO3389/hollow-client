package dev.hollow.ui;

import dev.hollow.gfx.Crystals;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Mark;
import dev.hollow.gfx.Pal;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** While the game loads: the geode opens and crystals grow as far as it has come. */
public final class Loading {
	private Loading() {}

	private static float shown, open;
	private static long last;

	public static void draw(GuiGraphicsExtractor raw, float progress, float a, boolean first) {
		long now = System.nanoTime();
		float dt = last == 0 || now - last > 500_000_000L ? 0.016f : (now - last) / 1e9f;
		if (last == 0 || now - last > 2_000_000_000L) { shown = 0; open = first ? 0 : 1; }
		last = now;
		shown += (progress - shown) * (1 - (float) Math.exp(-9 * dt));
		open = Math.min(1, open + dt * 1.7f);
		float w = raw.guiWidth(), h = raw.guiHeight(), s = Math.min(h / 270f, w / 480f), t = now / 1_000_000L % 3_600_000L / 1000f;
		Gfx g = Gfx.begin(raw);
		g.fade(a);
		g.rectV(0, 0, w, h, 0xFF150B2B, 0xFF0A0514);
		g.orb(w / 2, h * 0.46f, w * 0.42f, h * 0.55f, 1.6f, Pal.alpha(Pal.GLOW, 0.10f + 0.10f * shown));
		Backdrop.dust(g, w, h, t, 0.8f * open);
		float grow = 0.18f + 0.82f * shown;
		Crystals.cluster(g, -4 * s, h + 6 * s, -0.85f, 120 * s, 11, 41, 1.1f, grow, 0.75f);
		Crystals.cluster(g, w + 4 * s, h + 6 * s, -2.29f, 120 * s, 11, 77, 1.1f, grow, 0.75f);
		float mh = 34 * s, mw = mh * Mark.RATIO, x = (w - mw) / 2, y = h * 0.42f - mh / 2;
		Mark.word(g, x, y, mh, t, open);
		float bw = 150 * s, bx = (w - bw) / 2, by = h * 0.62f, bh = 3.2f * s;
		g.gem(bx, by, bw, bh, bh * 0.45f, Gfx.GEM, 0xFF22153F);
		if (shown > 0.01f) {
			float fw = Math.max(bh, bw * shown);
			g.gemGlow(bx, by, fw, bh, bh * 0.45f, Gfx.GEM, 7 * s, Pal.alpha(Pal.GLOW, 0.7f));
			g.gem(bx, by, fw, bh, bh * 0.45f, Gfx.GEM, 0xFF7440DC, 0xFFE9D4FF, 0xFFC79BFF, 0xFF5B2FC0);
		}
		g.textC(Face.BODY, 8 * s, shown < 0.96f ? "Growing crystals" : "Ready", w / 2, by + 9 * s, Pal.alpha(Pal.MUTED, open));
		g.flush();
	}
}
