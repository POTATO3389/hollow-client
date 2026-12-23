package dev.hollow.hud;

import com.google.gson.JsonObject;
import dev.hollow.Theme;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;

/** A feature that shows something on screen and can be dragged around in the HUD editor. */
public abstract class HudModule extends Module {
	/** Which part of the screen it is attached to (0 left/top, 0.5 middle, 1 right/bottom) and the distance from there. */
	public float ax, ay, x, y;
	private final float dax, day, dx, dy;
	/** Size after the last measure, before scaling. */
	public float w = 40, h = 14;

	public final Num scale = add(new Num("scale", "Size", 1f, 0.5f, 3f, 0.05f, "%", null));
	public final Pick style;
	public final Tint ink, label, back;

	protected HudModule(String id, String name, String icon, boolean startsOn, String about, float ax, float ay, float x, float y) { this(id, name, Cat.HUD, icon, startsOn, about, ax, ay, x, y); }

	protected HudModule(String id, String name, Cat cat, String icon, boolean startsOn, String about, float ax, float ay, float x, float y) {
		super(id, name, cat, icon, startsOn, about);
		this.ax = dax = ax; this.ay = day = ay; this.x = dx = x; this.y = dy = y;
		style = styled() ? pick("style", "Background", 0, "Gem", "Flat", "None") : null;
		back = styled() ? this.<Tint>add(new Tint("back", "Background colour", 0xB01A1030, false, null)).when(() -> style.i != 2) : null;
		ink = styled() ? tint("ink", "Text colour", 0xFFF6F1FF) : null;
		label = styled() ? tint("label", "Label colour", 0xFFB79BEA) : null;
	}

	/** Its own settings first, the look they all share after. */
	@Override public java.util.List<dev.hollow.module.Setting> ordered() {
		int shared = styled() ? 5 : 1;
		var out = new java.util.ArrayList<>(settings.subList(shared, settings.size()));
		out.addAll(settings.subList(0, shared));
		return out;
	}

	/** False for elements that draw their own look and do not need the common colours. */
	protected boolean styled() { return true; }

	/** Works out {@link #w} and {@link #h}. {@code sample}: the editor is open, so show example content. */
	public abstract void measure(Gfx g, boolean sample);
	public abstract void paint(Gfx g, boolean sample);
	/** Nothing to show right now, for example no armour on. */
	public boolean empty() { return false; }

	public float left(float sw) { return ax * sw + x - ax * w * scale.v; }
	public float top(float sh) { return ay * sh + y - ay * h * scale.v + flow; }

	/** Things that all live at the top in the middle make room for each other, until they are moved by hand. */
	private float flow;
	protected int queue() { return 0; }
	/** Hangs at the top in the middle. */
	public boolean top() { return queue() > 0 && !moved(); }
	/** Below the story's goal in the upper right corner. */
	private boolean corner() { return dax == 1 && day == 0 && !moved(); }
	private boolean moved() { return ax != dax || ay != day || x != dx || y != dy; }
	public static void queue(java.util.List<HudModule> all, Gfx g, boolean sample) {
		float y = 0;
		for (int n = 1; n <= 4; n++) for (int i = 0; i < all.size(); i++) {
			HudModule m = all.get(i);
			if (m.queue() != n) continue;
			m.flow = 0;
			if (!(sample ? m.wanted() : m.on()) || m.moved()) continue;
			m.measure(g, sample);
			if (!sample && m.empty()) continue;
			m.flow = y;
			y += m.h * m.scale.v + 3;
		}
		y = 0;
		for (int i = 0; i < all.size(); i++) {
			HudModule m = all.get(i);
			if (!(m instanceof Tale.Goal)) continue;
			m.flow = 0;
			if (!m.corner() || !(sample ? m.wanted() : m.on())) continue;
			m.measure(g, sample);
			if (sample || !m.empty()) y = m.h * m.scale.v + 4;
		}
		for (int i = 0; i < all.size(); i++) { HudModule m = all.get(i); if (m.queue() == 0 && !(m instanceof Tale.Goal)) m.flow = m.corner() ? y : 0; }
	}

	/** Attaches to the nearest edge or middle, so it stays in place when the window changes size. */
	public void place(float left, float top, float sw, float sh) {
		float ww = w * scale.v, hh = h * scale.v, cx = left + ww / 2, cy = top + hh / 2;
		ax = cx < sw / 3 ? 0 : cx > sw * 2 / 3 ? 1 : 0.5f;
		ay = cy < sh / 3 ? 0 : cy > sh * 2 / 3 ? 1 : 0.5f;
		x = left - ax * sw + ax * ww;
		y = top - ay * sh + ay * hh;
		flow = 0;
	}

	public void home() { ax = dax; ay = day; x = dx; y = dy; }

	@Override public void reset() { super.reset(); home(); }

	@Override public JsonObject save() {
		JsonObject o = super.save();
		if (ax != dax || ay != day || x != dx || y != dy) {
			var a = new com.google.gson.JsonArray();
			for (float f : new float[] {ax, ay, Math.round(x * 100) / 100f, Math.round(y * 100) / 100f}) a.add(f);
			o.add("at", a);
		}
		return o;
	}

	@Override public void load(JsonObject o) {
		super.load(o);
		home();
		if (o.has("at") && o.get("at").isJsonArray() && o.getAsJsonArray("at").size() == 4) {
			var a = o.getAsJsonArray("at");
			ax = a.get(0).getAsFloat(); ay = a.get(1).getAsFloat(); x = a.get(2).getAsFloat(); y = a.get(3).getAsFloat();
		}
	}

	// ---------------------------------------------------------------- shared look
	protected static final float SIZE = 9f, PAD = 6f;

	protected void panel(Gfx g, float px, float py, float pw, float ph) {
		if (style == null || style.i == 2) return;
		int c = back.get();
		float a = (c >>> 24) / 255f;
		if (style.i == 1) { g.rect(px, py, pw, ph, c); return; }
		float cut = Math.min(4.5f, ph * 0.3f);
		g.gemV(px, py, pw, ph, cut, Gfx.GEM, Pal.mix(c, (c & 0xFF000000) | 0x3A2863, 0.35f), c);
		g.gemLineV(px, py, pw, ph, cut, Gfx.GEM, 1, Pal.alpha(Pal.FACET, 0.55f * a), Pal.alpha(Pal.EDGE, 0.45f * a));
	}

	/** Text in the chosen lettering, with a thin shadow when there is no background behind it. */
	protected float put(Gfx g, Face f, float size, String s, float tx, float ty, int c) {
		boolean bare = style != null && style.i == 2;
		if (Theme.gameFont()) {
			float k = size * f.cap / 7f;
			g.mc(s, tx, ty, k, c, bare);
			return dev.hollow.compat.Mc.font().width(s) * k;
		}
		if (bare) g.text(f, size, s, tx + 0.7f, ty + 0.7f, Pal.fade(0xC0100620, (c >>> 24) / 255f));
		return g.text(f, size, s, tx, ty, c);
	}

	protected float wide(Gfx g, Face f, float size, String s) {
		return Theme.gameFont() ? dev.hollow.compat.Mc.font().width(s) * size * f.cap / 7f : g.width(f, size, s);
	}
}
