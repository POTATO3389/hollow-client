package dev.hollow.gfx;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The HOLLOW lettering, with a cut geode for each O. */
public final class Mark {
	private record Piece(float[] at, int[] colors, float ring) {}

	private static final List<Piece> WORD = new ArrayList<>();
	private static final float[] RINGS = new float[2];
	/** Width when it is one unit high. */
	public static final float RATIO;

	static {
		float ratio = 5.73f;
		try (BufferedReader r = new BufferedReader(new InputStreamReader(Mark.class.getResourceAsStream("/assets/hollowclient/word.txt"), StandardCharsets.UTF_8))) {
			String[] head = r.readLine().split(" ");
			ratio = Float.parseFloat(head[0]);
			for (int i = 0; i < 2; i++) RINGS[i] = Float.parseFloat(head[i + 1]);
			for (String l; (l = r.readLine()) != null; ) {
				String[] p = l.split(" ");
				int n = p.length / 3;
				float[] at = new float[n * 2];
				int[] c = new int[n];
				float mid = 0;
				for (int i = 0; i < n; i++) {
					at[i * 2] = Float.parseFloat(p[i * 3]);
					at[i * 2 + 1] = Float.parseFloat(p[i * 3 + 1]);
					c[i] = 0xFF000000 | Integer.parseInt(p[i * 3 + 2], 16);
					mid += at[i * 2] / n;
				}
				float ring = -1;
				for (float k : RINGS) if (Math.abs(mid - k) < 0.52f) ring = k;
				WORD.add(new Piece(at, c, ring));
			}
		} catch (Exception e) {
			dev.hollow.Hollow.LOG.error("Could not read the wordmark", e);
		}
		RATIO = ratio;
	}

	private Mark() {}

	/** {@code open} from 0 to 1 lets the geodes grow in from the left. */
	public static void word(Gfx g, float x, float y, float h, float time, float open) {
		float[] at = new float[16];
		for (Piece p : WORD) {
			float mid = p.at[0] / RATIO, k = Math.max(0, Math.min(1, open * 1.9f - mid * 0.9f)), e = 1 - (1 - k) * (1 - k) * (1 - k);
			if (e <= 0) continue;
			for (int i = 0; i < p.at.length; i += 2) {
				float px = p.at[i], py = p.at[i + 1];
				if (p.ring >= 0) { px = p.ring + (px - p.ring) * (0.35f + 0.65f * e); py = 0.5f + (py - 0.5f) * (0.35f + 0.65f * e); }
				else py += (1 - e) * 0.25f;
				at[i] = x + px * h;
				at[i + 1] = y + py * h;
			}
			g.push();
			g.fade(e);
			g.poly(false, java.util.Arrays.copyOf(at, p.at.length), p.colors);
			g.pop();
		}
		for (int i = 0; i < 2; i++) {
			float k = Math.max(0, Math.min(1, open * 1.9f - 0.5f - i * 0.4f));
			if (k > 0) spark(g, x + RINGS[i] * h, y + h / 2, h, time + i * 2.1f, k);
		}
	}

	/** The light in the middle of a geode. */
	public static void spark(Gfx g, float cx, float cy, float h, float time, float k) {
		float pulse = 0.82f + 0.18f * (float) Math.sin(time * 1.3f);
		g.orb(cx, cy, h * 0.42f, 1.8f, Pal.alpha(Pal.GLOW, 0.55f * pulse * k));
		g.orb(cx, cy, h * 0.20f, 2.4f, Pal.alpha(Pal.SHINE, 0.75f * pulse * k));
		star(g, cx, cy, h * 0.125f * (0.85f + 0.15f * pulse) * k, 0xFFFFF4FB);
	}

	/** A four-pointed sparkle. */
	public static void star(Gfx g, float cx, float cy, float r, int c) {
		float q = r * 0.17f;
		int[] col = {c};
		g.poly(true, new float[] {cx, cy - r, cx + q, cy, cx, cy + r, cx - q, cy}, col);
		g.poly(true, new float[] {cx - r, cy, cx, cy - q, cx + r, cy, cx, cy + q}, col);
	}
}
