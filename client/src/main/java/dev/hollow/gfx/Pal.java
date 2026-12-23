package dev.hollow.gfx;

/** Hollow's colours, all taken from the inside of an amethyst geode. */
public final class Pal {
	private Pal() {}

	public static final int VOID = 0xFF0C0716, DEEP = 0xFF120A21, PANEL = 0xFF1A1030, RAISED = 0xFF23163F, HOVER = 0xFF2C1C4F, LINE = 0xFF3A2863, EDGE = 0xFF54398A;
	public static final int MUTED = 0xFF9C8BC4, BODY = 0xFFD9CDF2, BRIGHT = 0xFFF6F1FF;
	public static final int ACCENT = 0xFFA56BFF, SOFT = 0xFFC79BFF, GLOW = 0xFF7A3DFF, FACET = 0xFFCFA0F3, SHINE = 0xFFFECBE6;
	/** Candlelight; only Potato's Cafe uses it. */
	public static final int WARM = 0xFFFFC47A;
	public static final int GOOD = 0xFF8CF0C0, WARN = 0xFFFFC47A, BAD = 0xFFFF7A9C;

	public static int alpha(int c, float a) { return (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24) | (c & 0xFFFFFF); }
	/** Multiplies the alpha that is already there. */
	public static int fade(int c, float a) { return (Math.round((c >>> 24) * Math.max(0, Math.min(1, a))) << 24) | (c & 0xFFFFFF); }

	public static int mix(int a, int b, float t) {
		if (t <= 0) return a;
		if (t >= 1) return b;
		int r = 0;
		for (int s = 24; s >= 0; s -= 8) {
			int x = a >>> s & 255, y = b >>> s & 255;
			r |= Math.round(x + (y - x) * t) << s;
		}
		return r;
	}

	static int mix4(int tl, int tr, int br, int bl, float x, float y) { return mix(mix(tl, tr, x), mix(bl, br, x), y); }

	public static int hsv(float h, float s, float v) {
		h = (h - (float) Math.floor(h)) * 6;
		int i = (int) h;
		float f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
		float r, g, b;
		switch (i) {
			case 0 -> { r = v; g = t; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = t; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = t; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
	}

	public static float[] toHsv(int c) {
		float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min, h = 0;
		if (d > 0) {
			if (max == r) h = ((g - b) / d + 6) % 6;
			else if (max == g) h = (b - r) / d + 2;
			else h = (r - g) / d + 4;
		}
		return new float[] {h / 6f, max == 0 ? 0 : d / max, max};
	}

	/** A slow wave through the amethyst shades, instead of a rainbow. */
	public static int wave(float offset) {
		float t = (System.nanoTime() / 1_000_000L % 4000L) / 4000f + offset;
		t = (t - (float) Math.floor(t)) * 4;
		int[] w = {ACCENT, SOFT, SHINE, GLOW | 0xFF000000};
		int i = (int) t;
		float f = t - i;
		return mix(w[i & 3], w[i + 1 & 3], f * f * (3 - 2 * f));
	}
}
