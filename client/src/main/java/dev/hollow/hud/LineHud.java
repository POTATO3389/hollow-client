package dev.hollow.hud;

import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import java.util.ArrayList;
import java.util.List;

/** Rows of "value label" text, which is what most small displays are. */
public abstract class LineHud extends HudModule {
	private record Bit(String s, boolean strong) {}

	private final List<List<Bit>> rows = new ArrayList<>();
	private int used;
	/** Keeps numbers from making the panel jitter. */
	private float widest;
	private long widestAt;

	protected LineHud(String id, String name, String icon, boolean startsOn, String about, float ax, float ay, float x, float y) { super(id, name, icon, startsOn, about, ax, ay, x, y); }
	protected LineHud(String id, String name, Cat cat, String icon, boolean startsOn, String about, float ax, float ay, float x, float y) { super(id, name, cat, icon, startsOn, about, ax, ay, x, y); }

	/** Fill in the rows with {@link #row}, {@link #val} and {@link #lab}. */
	protected abstract void lines(boolean sample);

	public LineHud row() {
		if (used == rows.size()) rows.add(new ArrayList<>());
		rows.get(used++).clear();
		return this;
	}
	public LineHud val(String s) { rows.get(used - 1).add(new Bit(s, true)); return this; }
	public LineHud lab(String s) { rows.get(used - 1).add(new Bit(s, false)); return this; }

	@Override public boolean empty() { return used == 0; }

	@Override public void measure(Gfx g, boolean sample) {
		used = 0;
		lines(sample);
		float max = 0;
		for (int i = 0; i < used; i++) max = Math.max(max, width(g, rows.get(i)));
		long now = System.nanoTime();
		if (max >= widest || now - widestAt > 1_200_000_000L) { widest = max; widestAt = now; }
		else if (max > widest - 0.5f) widestAt = now;
		w = widest + PAD * 2;
		h = used * 11 + 3.5f;
	}

	private float width(Gfx g, List<Bit> r) {
		float t = 0;
		for (int i = 0; i < r.size(); i++) t += wide(g, Face.DISPLAY, SIZE, r.get(i).s) + (i > 0 ? 2.6f : 0);
		return t;
	}

	@Override public void paint(Gfx g, boolean sample) {
		panel(g, 0, 0, w, h);
		for (int i = 0; i < used; i++) {
			List<Bit> r = rows.get(i);
			float tw = width(g, r), tx = PAD + (w - PAD * 2 - tw) * ax, ty = 4.1f + i * 11;
			for (int k = 0; k < r.size(); k++) {
				Bit b = r.get(k);
				if (k > 0) tx += 2.6f;
				tx += put(g, Face.DISPLAY, SIZE, b.s, tx, ty, b.strong ? ink.get(i * 0.08f) : label.get(i * 0.08f + 0.2f));
			}
		}
	}
}
