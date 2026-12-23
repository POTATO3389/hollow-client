package dev.hollow.gfx;

import java.util.Random;

/** Amethyst growing out of the interface, drawn like cut stone: each crystal has a dark side, a light side and a tip. */
public final class Crystals {
	private Crystals() {}

	/** Root and shoulder colour of each side, and the two colours of the tip. */
	private static final int[] DARK = {0xFF24105A, 0xFF5A2BC4}, SIDE = {0xFF3A1A8C, 0xFF8A50F2}, LIT = {0xFF5E2FC8, 0xFFC39AFF}, TIP = {0xFFB583FF, 0xFFF6E6FF};

	/**
	 * @param angle direction it grows in, in radians; 0 is right, down is positive
	 * @param grow 0 to 1 while it comes in
	 */
	public static void cluster(Gfx g, float x, float y, float angle, float size, int count, long seed, float spread, float grow, float light) {
		Random r = new Random(seed);
		for (int i = 0; i < count; i++) {
			// back to front: tall and dark first, small and bright last
			float f = count == 1 ? 1 : (float) i / (count - 1), off = (float) r.nextGaussian() * 0.5f;
			float a = angle + off * spread, len = size * (1.05f - 0.62f * f) * (0.82f + 0.36f * r.nextFloat());
			float in = Math.max(0, Math.min(1, grow * 1.8f - f * 0.8f));
			len *= 1 - (1 - in) * (1 - in) * (1 - in);
			float wide = len * (0.13f + 0.06f * r.nextFloat()), along = off * size * 0.30f;
			one(g, x - (float) Math.sin(angle) * along, y + (float) Math.cos(angle) * along, a, len, wide, r.nextFloat() * 0.5f - 0.25f, (0.45f + 0.55f * f) * light);
		}
	}

	public static void one(Gfx g, float x, float y, float a, float len, float wide, float ridge, float light) {
		if (len < 0.5f) return;
		float dx = (float) Math.cos(a), dy = (float) Math.sin(a), nx = -dy, ny = dx, s = len * 0.70f;
		float lx = x - nx * wide, ly = y - ny * wide, rx = x + nx * wide, ry = y + ny * wide, mx = x + nx * wide * ridge, my = y + ny * wide * ridge;
		float sl = s * 0.97f, sr = s * 1.04f, sm = s * 0.90f;
		float lsx = lx + dx * sl, lsy = ly + dy * sl, rsx = rx + dx * sr, rsy = ry + dy * sr, msx = mx + dx * sm, msy = my + dy * sm, tx = x + dx * len, ty = y + dy * len;
		// the side turned to the upper left catches the light
		boolean leftLit = nx * 0.5f + ny * 0.86f > 0;
		int[] left = leftLit ? LIT : light > 0.7f ? SIDE : DARK, right = leftLit ? light > 0.7f ? SIDE : DARK : LIT;
		int l0 = dim(left[0], light), l1 = dim(left[1], light), r0 = dim(right[0], light), r1 = dim(right[1], light), tip = dim(TIP[1], 0.35f + 0.65f * light), shoulder = dim(TIP[0], light);
		int tl = leftLit ? tip : shoulder, tr = leftLit ? shoulder : tip;
		// the whole outline first, so no background shows between the facets
		g.poly(false, new float[] {lx, ly, lsx, lsy, tx, ty, rsx, rsy, rx, ry}, new int[] {l0, l1, tip, r1, r0});
		float e = 1 / g.px();
		g.poly(false, new float[] {lx, ly, mx, my, msx, msy, lsx, lsy}, new int[] {l0, l0, l1, l1});
		g.poly(false, new float[] {mx, my, rx, ry, rsx, rsy, msx, msy}, new int[] {r0, r0, r1, r1});
		g.poly(false, new float[] {lsx, lsy, msx, msy, tx, ty}, new int[] {l1, leftLit ? shoulder : l1, tl});
		g.poly(false, new float[] {msx, msy, rsx, rsy, tx, ty}, new int[] {leftLit ? r1 : shoulder, r1, tr});
		// the ridge between both sides, brightest where it meets the tip
		g.lineV(mx, my, msx, msy, Math.max(e * 0.7f, wide * 0.05f), Pal.fade(TIP[0], 0.15f * light), Pal.fade(TIP[1], 0.75f * light));
		g.lineV(msx, msy, tx, ty, Math.max(e * 0.7f, wide * 0.05f), Pal.fade(TIP[1], 0.75f * light), Pal.fade(TIP[1], 0.35f * light));
	}

	/** Darker, but never grey: blue stays the longest. */
	private static int dim(int c, float light) {
		float k = Math.max(0, Math.min(1, light));
		return 0xFF000000 | (int) ((c >> 16 & 255) * k) << 16 | (int) ((c >> 8 & 255) * k * k) << 8 | (int) ((c & 255) * (0.25f + 0.75f * k));
	}
}
