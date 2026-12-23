package dev.hollow.module;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hollow.compat.Mc;

/** Key and mouse presses during play. */
public final class Input {
	private Input() {}

	/** Times of the last clicks, for clicks per second. */
	private static final long[] LEFT = new long[64], RIGHT = new long[64];
	private static int l, r;

	public static void down(InputConstants.Key key) {
		long now = System.nanoTime();
		var o = Mc.mc().options;
		if (key.equals(bound(o.keyAttack))) LEFT[l++ & 63] = now;
		if (key.equals(bound(o.keyUse))) RIGHT[r++ & 63] = now;
		String name = key.getName();
		if (name.equals(dev.hollow.Theme.OPEN.key) && Mc.screen() == null) dev.hollow.ui.Screens.menu();
		Modules.keyDown(name);
	}

	private static InputConstants.Key bound(net.minecraft.client.KeyMapping k) { return Mc.key(k.saveString()); }

	private static int recent(long[] a) {
		long from = System.nanoTime() - 1_000_000_000L;
		int n = 0;
		for (long t : a) if (t > from) n++;
		return n;
	}

	public static int leftCps() { return recent(LEFT); }
	public static int rightCps() { return recent(RIGHT); }
	/** When the use button last went down. */
	public static long rightAt() { return RIGHT[r - 1 & 63]; }
}
