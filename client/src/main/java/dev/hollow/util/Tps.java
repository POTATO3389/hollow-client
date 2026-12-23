package dev.hollow.util;

/** Server speed, worked out from how often its clock arrives: once every 20 of its ticks. */
public final class Tps {
	private Tps() {}

	private static final float[] LAST = new float[12];
	private static int n;
	private static long at, game;

	public static void clock(long gameTime) {
		long now = System.nanoTime();
		if (at != 0) {
			float s = (now - at) / 1e9f;
			long ticks = gameTime - game;
			if (ticks > 0 && ticks <= 200 && s > 0.05f) LAST[n++ % LAST.length] = Math.min(20, ticks / s);
		}
		at = now;
		game = gameTime;
	}

	public static void clear() { n = 0; at = 0; }

	/** -1 while there is not enough to go on. */
	public static float now() {
		int c = Math.min(n, LAST.length);
		if (c < 2) return -1;
		float t = 0;
		for (int i = 0; i < c; i++) t += LAST[i];
		// nothing for a while means the server is stuck
		float quiet = (System.nanoTime() - at) / 1e9f;
		return quiet > 2.5f ? Math.min(t / c, 20 / quiet) : t / c;
	}
}
