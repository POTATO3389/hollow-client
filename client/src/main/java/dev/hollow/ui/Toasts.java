package dev.hollow.ui;

import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Small notes that slide in at the top: "Zoom on", "Saved", messages from the server. */
public final class Toasts {
	private Toasts() {}

	private static final class Toast { String id, title; @Nullable String body; String icon; int color; long from; float life, y = -1, show; }
	private static final List<Toast> LIST = new ArrayList<>();
	private static long last;

	public static void show(String id, String icon, String title, @Nullable String body, int color, float seconds) {
		Toast t = null;
		for (Toast o : LIST) if (o.id.equals(id)) t = o;
		if (t == null) { t = new Toast(); LIST.add(t); if (LIST.size() > 5) LIST.remove(0); }
		t.id = id; t.icon = icon; t.title = title; t.body = body; t.color = color; t.life = seconds; t.from = System.nanoTime();
	}

	public static void say(String icon, String title, @Nullable String body) { show("say", icon, title, body, Pal.SOFT, 2.6f); }

	public static void flip(Module m) {
		String why = m.blockedBy != null ? "Not allowed on " + m.blockedBy : null;
		show("flip:" + m.id, m.icon, m.name + (m.wanted() ? " on" : " off"), why, m.wanted() ? Pal.SOFT : Pal.MUTED, 1.4f);
		Sfx.chime(m.wanted() ? 1.4f : 0.8f);
	}

	/** Drawn over everything, in GUI units. */
	public static void draw(Gfx g, float w) {
		if (LIST.isEmpty()) { last = 0; return; }
		long now = System.nanoTime();
		float dt = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f), y = 6;
		last = now;
		for (Iterator<Toast> it = LIST.iterator(); it.hasNext(); ) {
			Toast t = it.next();
			float age = (now - t.from) / 1e9f;
			boolean out = age > t.life;
			t.show += ((out ? 0 : 1) - t.show) * (1 - (float) Math.exp(-14 * dt));
			if (out && t.show < 0.02f) { it.remove(); continue; }
			if (t.y < 0) t.y = y;
			t.y += (y - t.y) * (1 - (float) Math.exp(-14 * dt));
			float tw = g.width(Face.DISPLAY, 9.5f, t.title), bw = t.body == null ? 0 : g.width(Face.BODY, 8, t.body), ww = Math.max(tw, bw) + 32, hh = t.body == null ? 20 : 29;
			float x = (w - ww) / 2, yy = t.y - (1 - t.show) * 12;
			g.push();
			g.fade(t.show);
			g.gemShadow(x, yy, ww, hh, 5, Gfx.GEM, 8, 0x70000000);
			g.gemV(x, yy, ww, hh, 5, Gfx.GEM, 0xF0261745, 0xF0150C28);
			g.gemLineV(x, yy, ww, hh, 5, Gfx.GEM, 1, Pal.alpha(t.color, 0.9f), Pal.alpha(Pal.EDGE, 0.7f));
			g.orb(x + 13, yy + hh / 2, 14, 2, Pal.alpha(t.color, 0.35f));
			g.iconC(t.icon, x + 13, yy + hh / 2, 10.5f, t.color);
			g.text(Face.DISPLAY, 9.5f, t.title, x + 24, yy + (t.body == null ? hh / 2 - 3.3f : 6.5f), Pal.BRIGHT);
			if (t.body != null) g.text(Face.BODY, 8, t.body, x + 24, yy + 18, Pal.MUTED);
			g.pop();
			y += (hh + 4) * t.show;
		}
	}
}
