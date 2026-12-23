package dev.hollow.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;

/**
 * Hollow's interface kit. A page simply draws itself every frame and asks "was this clicked?" while doing so; this
 * class keeps the little bit of memory needed for hover fades, dragging, typing and keyboard focus.
 */
public final class Ui {
	/** Something that fills the screen. */
	public interface Page {
		void draw(Gfx g, Ui ui);
		/** Return true to swallow the key. */
		default boolean key(Ui ui, KeyEvent e) { return false; }
	}

	private static final class Anim { float v; float to; boolean seen; }
	private record Press(int button, float x, float y, boolean twice) {}

	public Gfx g;
	/** Design size of the window; at least about 960 x 540, however the player set the GUI scale. */
	public float w = 960, h = 540;
	public float mx, my, dt, time;
	private float unit = 1;
	/** GUI units per design unit. */
	public float unit() { return unit; }
	/** Text box that takes over when the player simply starts typing. */
	public @Nullable String typeInto;
	private String typeIntoNow = "";
	private long last;

	private final HashMap<String, Anim> anims = new HashMap<>();
	private final ArrayDeque<Press> presses = new ArrayDeque<>();
	private @Nullable Press press;
	private boolean down, released;
	private float wheel, wheelIn;
	private @Nullable String held;
	private float holdX, holdY;

	/** Popups claim their area so that nothing below reacts to the mouse. */
	private float[] cover, coverNext;
	private boolean inCover;

	// keyboard focus
	private @Nullable String focus;
	private final List<String> order = new ArrayList<>(), orderNow = new ArrayList<>();
	private boolean enter, showFocus;
	// typing
	private @Nullable String typing;
	private final StringBuilder text = new StringBuilder();
	private int caret, mark;
	private boolean changed, submitted;
	private float caretBlink;
	// key capture
	private @Nullable String capturing;
	private InputConstants.@Nullable Key captured;

	private @Nullable CursorType cursor;
	private @Nullable String tip;
	private float tipTime;
	private @Nullable String tipLast;

	// ---------------------------------------------------------------- frame
	public void frame(GuiGraphicsExtractor raw, Page page) {
		long now = System.nanoTime();
		dt = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f);
		last = now;
		time += dt;
		g = Gfx.begin(raw);
		float gs = Mc.guiScale(), fw = raw.guiWidth() * gs, fh = raw.guiHeight() * gs;
		float s = Math.max(0.75f, Math.min(fw / 960f, fh / 540f)) * dev.hollow.Theme.menuScale();
		s = Math.min(s, Math.min(fw / 760f, fh / 430f));
		unit = s / gs;
		w = fw / s;
		h = fh / s;
		mx = (float) (Mc.mouseX() / unit);
		my = (float) (Mc.mouseY() / unit);
		press = presses.poll();
		if (press != null) { mx = press.x; my = press.y; caretBlink = 0; }
		wheel = wheelIn;
		wheelIn = 0;
		cover = coverNext;
		coverNext = null;
		inCover = false;
		cursor = null;
		tip = null;
		orderNow.clear();
		caretBlink += dt;
		g.push();
		g.scale(unit);
		page.draw(g, this);
		drawTip();
		g.pop();
		g.flush();
		if (press != null && typing != null && press.button == 0) stopTyping();
		if (press != null && press.button == 0) focus = null;
		press = null;
		order.clear();
		order.addAll(orderNow);
		enter = false;
		submitted = false;
		if (released) { held = null; released = false; }
		if (cursor != null) raw.requestCursor(cursor);
	}

	// ---------------------------------------------------------------- events from the game
	public boolean mouseDown(double guiX, double guiY, int button, boolean twice) {
		int b = button == Mc.LEFT ? 0 : button == Mc.RIGHT ? 1 : button == Mc.MIDDLE ? 2 : button;
		if (capturing != null) {
			if (b > 1) { captured = InputConstants.Type.MOUSE.getOrCreate(button); return true; }
			capturing = null;
		}
		presses.add(new Press(b, (float) (guiX / unit), (float) (guiY / unit), twice));
		if (b == 0) down = true;
		showFocus = false;
		return true;
	}

	public boolean mouseUp(int button) {
		if (button == Mc.LEFT) { down = false; released = true; }
		return true;
	}

	public boolean scroll(double amount) { wheelIn += (float) amount; return true; }

	public boolean key(KeyEvent e, Page page) {
		if (capturing != null) {
			captured = e.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(e);
			return true;
		}
		if (typing != null && typeKey(e)) return true;
		if (page.key(this, e)) return true;
		if (e.isCycleFocus() && !order.isEmpty()) {
			int i = order.indexOf(focus);
			i = e.hasShiftDown() ? (i <= 0 ? order.size() - 1 : i - 1) : (i + 1) % order.size();
			focus = order.get(i);
			showFocus = true;
			String n = names.get(focus);
			if (n != null) Mc.mc().getNarrator().saySystemNow(net.minecraft.network.chat.Component.literal(n));
			return true;
		}
		if (focus != null && e.isSelection()) { enter = true; return true; }
		return false;
	}

	public boolean character(CharacterEvent e) {
		if (!e.isAllowedChatCharacter()) return false;
		if (typing == null) {
			if (typeInto == null || e.codepoint() == ' ') return false;
			startTyping(typeInto, typeIntoNow);
			mark = caret;
		}
		replace(e.codepointAsString());
		return true;
	}

	/** Called when the screen goes away. */
	public void close() { stopTyping(); capturing = null; held = null; down = false; }

	// ---------------------------------------------------------------- memory for animation
	/** A value that eases towards a target; {@code speed} is roughly "how many times per second it gets there". */
	public float ease(String id, float target, float speed) {
		Anim a = anims.get(id);
		if (a == null) { a = new Anim(); a.v = target; anims.put(id, a); }
		a.to = target;
		a.v += (target - a.v) * (1 - (float) Math.exp(-speed * dev.hollow.Theme.speed() * dt));
		if (Math.abs(target - a.v) < 0.001f) a.v = target;
		return a.v;
	}

	/** Same, but starts from a given value the first time. */
	public float ease(String id, float from, float target, float speed) {
		if (!anims.containsKey(id)) { Anim a = new Anim(); a.v = from; anims.put(id, a); }
		return ease(id, target, speed);
	}

	public void set(String id, float v) { Anim a = anims.computeIfAbsent(id, k -> new Anim()); a.v = v; }

	// ---------------------------------------------------------------- pointing
	/** Covers this area until next frame: widgets drawn outside of {@code cover}/{@code uncover} ignore the mouse there. */
	public void cover(float x, float y, float cw, float ch) {
		coverNext = new float[] {g.toGuiX(x), g.toGuiY(y), g.toGuiX(x + cw), g.toGuiY(y + ch)};
		inCover = true;
	}
	public void uncover() { inCover = false; }

	public float localX() { return (mx * unit - g.toGuiX(0)) / (g.toGuiX(1) - g.toGuiX(0)); }
	public float localY() { return (my * unit - g.toGuiY(0)) / (g.toGuiY(1) - g.toGuiY(0)); }

	public boolean over(float x, float y, float ww, float hh) {
		float gx = mx * unit, gy = my * unit;
		if (cover != null && !inCover && gx >= cover[0] && gx < cover[2] && gy >= cover[1] && gy < cover[3]) return false;
		return g.visible(x, y, ww, hh) && gx >= g.toGuiX(x) && gx < g.toGuiX(x + ww) && gy >= g.toGuiY(y) && gy < g.toGuiY(y + hh) && inClip(gx, gy);
	}

	private boolean inClip(float gx, float gy) { return clip == null || gx >= clip[0] && gy >= clip[1] && gx < clip[2] && gy < clip[3]; }
	private float @Nullable [] clip;

	public boolean clicked(float x, float y, float ww, float hh) { return clicked(x, y, ww, hh, 0); }
	public boolean clicked(float x, float y, float ww, float hh, int button) {
		if (press == null || press.button != button || !over(x, y, ww, hh)) return false;
		press = null;
		return true;
	}

	public boolean clickedTwice(float x, float y, float ww, float hh) {
		if (press == null || press.button != 0 || !press.twice || !over(x, y, ww, hh)) return false;
		press = null;
		return true;
	}

	/** Any press this frame that nobody took; used to close popups. */
	public boolean clickedAnywhere() { return press != null; }
	public void eat() { press = null; }

	/** Starts and follows a drag. True while the button stays down. */
	public boolean drag(String id, float x, float y, float ww, float hh) {
		if (held == null && press != null && press.button == 0 && over(x, y, ww, hh)) {
			held = id;
			holdX = localX() - x;
			holdY = localY() - y;
			press = null;
		}
		return id.equals(held);
	}
	public boolean dragging(String id) { return id.equals(held); }
	public boolean dropped(String id) { return released && id.equals(held); }
	public @Nullable String held() { return held; }
	public float holdX() { return holdX; }
	public float holdY() { return holdY; }

	public float wheel(float x, float y, float ww, float hh) {
		if (wheel == 0 || !over(x, y, ww, hh)) return 0;
		float v = wheel;
		wheel = 0;
		return v;
	}

	public void hand() { cursor = CursorTypes.POINTING_HAND; }
	public void cursor(CursorType c) { cursor = c; }

	/** Names for the narrator, by widget. */
	private final HashMap<String, String> names = new HashMap<>();
	private void name(String id, @Nullable String s) { if (s != null && !s.isEmpty()) names.put(id, s); }

	/** Registers something clickable: mouse, keyboard focus and pointer in one. */
	public boolean press(String id, float x, float y, float ww, float hh) {
		orderNow.add(id);
		if (over(x, y, ww, hh)) hand();
		if (clicked(x, y, ww, hh)) return true;
		if (enter && id.equals(focus)) { enter = false; return true; }
		return false;
	}

	public boolean focused(String id) { return showFocus && id.equals(focus); }
	public float hover(String id, float x, float y, float ww, float hh) { return ease(id + "~h", over(x, y, ww, hh) && (held == null || held.equals(id)) || focused(id) ? 1 : 0, 16); }

	public void tip(String s) { tip = s; }

	private void drawTip() {
		if (tip == null) { tipTime = 0; tipLast = null; return; }
		if (!tip.equals(tipLast)) { tipLast = tip; tipTime = Math.min(tipTime, 0.35f); }
		tipTime += dt;
		float a = Math.max(0, Math.min(1, (tipTime - 0.35f) * 8));
		if (a <= 0) return;
		List<String> lines = wrap(Face.BODY, 9.5f, tip, 210);
		float tw = 0;
		for (String l : lines) tw = Math.max(tw, g.width(Face.BODY, 9.5f, l));
		float bw = tw + 16, bh = lines.size() * 13 + 9;
		float x = Math.min(w - bw - 6, Math.max(6, mx + 12)), y = my + 16 + bh > h ? my - bh - 8 : my + 16;
		g.push();
		g.fade(a);
		g.gemShadow(x, y, bw, bh, 5, Gfx.GEM, 10, 0x90000000);
		g.gem(x, y, bw, bh, 5, Pal.VOID);
		g.gemLine(x, y, bw, bh, 5, Gfx.GEM, 1, Pal.EDGE);
		for (int i = 0; i < lines.size(); i++) g.text(Face.BODY, 9.5f, lines.get(i), x + 8, y + 8 + i * 13, Pal.BODY);
		g.pop();
	}

	// ---------------------------------------------------------------- widgets
	public void sound(float pitch) { Sfx.chime(pitch); }

	private void focusRing(String id, float x, float y, float ww, float hh, float cut) {
		if (focused(id)) g.gemLine(x - 2, y - 2, ww + 4, hh + 4, cut + 1, Gfx.GEM, 1.5f, Pal.SHINE);
	}

	/** The main action: a lit crystal. */
	public boolean primary(String id, @Nullable String icon, String label, float x, float y, float ww, float hh) {
		name(id, label);
		float a = hover(id, x, y, ww, hh);
		boolean hit = press(id, x, y, ww, hh);
		float p = ease(id + "~p", down && over(x, y, ww, hh) ? 1 : 0, 30);
		float cut = Math.min(10, hh * 0.28f);
		g.gemGlow(x, y, ww, hh, cut, Gfx.GEM, 14 + 6 * a, Pal.alpha(Pal.GLOW, 0.20f + 0.22f * a));
		int top = Pal.mix(0xFFB07BFF, 0xFFC79BFF, a), bot = Pal.mix(0xFF7E46E8, 0xFF9258FA, a);
		g.gem(x, y, ww, hh, cut, Gfx.GEM, Pal.mix(top, 0xFFFFFFFF, 0.08f), top, bot, Pal.mix(bot, 0xFF000000, 0.06f));
		// facets: a lighter plane across the upper left, like a cut stone catching light
		g.push();
		g.clip(x, y, ww, hh);
		float slide = ww * (0.26f + 0.10f * a);
		g.poly(false, new float[] {x + cut, y, x + slide + hh * 0.5f, y, x + slide - hh * 0.5f, y + hh, x, y + hh, x, y + cut}, new int[] {0x30FFFFFF, 0x26FFFFFF, 0x08FFFFFF, 0x04FFFFFF, 0x20FFFFFF});
		g.pop();
		g.gemLineV(x, y, ww, hh, cut, Gfx.GEM, 1, Pal.alpha(Pal.SHINE, 0.75f), Pal.alpha(Pal.FACET, 0.18f));
		if (p > 0) g.gem(x, y, ww, hh, cut, Pal.alpha(0xFF1A0838, 0.22f * p));
		label(icon, label, x, y, ww, hh, Math.min(15, hh * 0.40f), 0xFFFFFFFF, 0xFFFFFFFF);
		focusRing(id, x, y, ww, hh, cut);
		if (hit) sound(1.0f);
		return hit;
	}

	/** Everything else: dark stone that lights up at the edge. */
	public boolean button(String id, @Nullable String icon, String label, float x, float y, float ww, float hh) { return button(id, icon, label, x, y, ww, hh, Pal.BODY); }
	public boolean button(String id, @Nullable String icon, String label, float x, float y, float ww, float hh, int ink) {
		name(id, label);
		float a = hover(id, x, y, ww, hh);
		boolean hit = press(id, x, y, ww, hh);
		float cut = Math.min(8, hh * 0.28f);
		g.gemV(x, y, ww, hh, cut, Gfx.GEM, Pal.fade(Pal.mix(Pal.RAISED, Pal.HOVER, a), 0.94f), Pal.fade(Pal.mix(Pal.PANEL, Pal.RAISED, a), 0.94f));
		g.gemLineV(x, y, ww, hh, cut, Gfx.GEM, 1, Pal.mix(Pal.EDGE, Pal.SOFT, a), Pal.mix(Pal.LINE, Pal.ACCENT, a));
		label(icon, label, x, y, ww, hh, Math.min(13, hh * 0.40f), Pal.mix(ink, Pal.BRIGHT, a), Pal.mix(Pal.MUTED, Pal.SOFT, a));
		focusRing(id, x, y, ww, hh, cut);
		if (hit) sound(1.15f);
		return hit;
	}

	private void label(@Nullable String icon, String label, float x, float y, float ww, float hh, float size, int ink, int iconInk) {
		float is = size * 1.15f, gap = icon != null && !label.isEmpty() ? size * 0.55f : 0;
		label = g.fit(Face.DISPLAY, size, label, ww - 12 - (icon != null ? is + gap : 0));
		float tw = label.isEmpty() ? 0 : g.width(Face.DISPLAY, size, label), all = tw + gap + (icon != null ? is : 0);
		float cx = x + (ww - all) / 2;
		if (icon != null) { g.icon(icon, cx, y + (hh - is) / 2, is, iconInk); cx += is + gap; }
		g.textM(Face.DISPLAY, size, label, cx, y + hh / 2, ink);
	}

	/** A bare icon that lights up. */
	public boolean icon(String id, String icon, float x, float y, float size, @Nullable String tip) { return icon(id, icon, x, y, size, Pal.MUTED, tip); }
	public boolean icon(String id, String icon, float x, float y, float size, int ink, @Nullable String tip) {
		name(id, tip);
		float a = hover(id, x, y, size, size);
		boolean hit = press(id, x, y, size, size);
		if (a > 0) {
			g.gem(x, y, size, size, size * 0.24f, Pal.alpha(Pal.ACCENT, 0.16f * a));
			g.gemLine(x, y, size, size, size * 0.24f, Gfx.GEM, 1, Pal.alpha(Pal.SOFT, 0.45f * a));
		}
		float is = size * 0.58f;
		g.icon(icon, x + (size - is) / 2, y + (size - is) / 2, is, Pal.mix(ink, Pal.BRIGHT, a));
		focusRing(id, x, y, size, size, size * 0.24f);
		if (tip != null && over(x, y, size, size)) tip(tip);
		if (hit) sound(1.3f);
		return hit;
	}

	/** On/off. The knob is a small crystal that lights when on. */
	public boolean toggle(String id, float x, float y, boolean on) { return toggle(id, x, y, on, null); }
	public boolean toggle(String id, float x, float y, boolean on, @Nullable String label) {
		name(id, label == null ? null : label + (on ? ", on" : ", off"));
		float ww = 30, hh = 16;
		float a = hover(id, x, y, ww, hh), t = ease(id + "~t", on ? 1 : 0, 18);
		boolean hit = press(id, x, y, ww, hh);
		if (t > 0.01f) g.gemGlow(x, y, ww, hh, 5, Gfx.GEM, 8, Pal.alpha(Pal.GLOW, 0.35f * t));
		g.gemV(x, y, ww, hh, 5, Gfx.GEM, Pal.mix(0xFF140C26, 0xFF9A62F6, t), Pal.mix(0xFF1B1230, 0xFF7440DC, t));
		g.gemLine(x, y, ww, hh, 5, Gfx.GEM, 1, Pal.mix(Pal.mix(Pal.LINE, Pal.EDGE, a), Pal.SOFT, t));
		float k = 10, kx = x + 3 + (ww - k - 6) * t, ky = y + (hh - k) / 2;
		g.gemV(kx, ky, k, k, 3.2f, Gfx.GEM, Pal.mix(0xFF7C6AA6, 0xFFFFFFFF, t), Pal.mix(0xFF5C4B86, 0xFFE9D8FF, t));
		focusRing(id, x, y, ww, hh, 5);
		if (hit) sound(on ? 0.8f : 1.5f);
		return hit;
	}

	/** Returns the new value, or NaN if untouched. */
	public float slider(String id, float x, float y, float ww, float v) {
		float hh = 16;
		boolean drag = drag(id, x - 5, y, ww + 10, hh);
		boolean over = over(x - 5, y, ww + 10, hh);
		if (over || drag) hand();
		float a = ease(id + "~h", over || drag ? 1 : 0, 16);
		float out = Float.NaN;
		if (drag) { v = Math.max(0, Math.min(1, (localX() - x) / ww)); out = v; }
		float s = ease(id + "~v", v, drag ? 40 : 22), cy = y + hh / 2;
		g.gem(x, cy - 2, ww, 4, 1.5f, 0xFF120A21);
		g.gemLine(x, cy - 2, ww, 4, 1.5f, Gfx.GEM, 1, Pal.LINE);
		if (s > 0.01f) g.gem(x, cy - 2, ww * s, 4, 1.5f, Gfx.GEM, 0xFF7440DC, 0xFFC79BFF, 0xFFB07BFF, 0xFF6433C8);
		float k = 11 + a, kx = x + ww * s;
		if (a > 0) g.orb(kx, cy, 16, 2, Pal.alpha(Pal.GLOW, 0.5f * a));
		g.turned(false, kx, cy, k, k, (float) Math.PI / 4, 2, Gfx.ALL, 0xFFFFFFFF, 0xFFDCC4FF);
		return out;
	}

	/** A choice shown as a row of tabs. Returns the picked index or -1. */
	public int tabs(String id, String[] names, int now, float x, float y, float hh, float size) {
		int hit = -1;
		float cx = x;
		for (int i = 0; i < names.length; i++) {
			float tw = g.width(Face.DISPLAY, size, names[i]) + size * 1.7f;
			String k = id + i;
			float a = hover(k, cx, y, tw, hh), t = ease(k + "~t", i == now ? 1 : 0, 16);
			if (press(k, cx, y, tw, hh)) { hit = i; sound(1.1f + i * 0.06f); }
			if (t > 0.01f) {
				g.gemV(cx, y, tw, hh, 5, Gfx.GEM, Pal.alpha(0xFF9A62F6, 0.85f * t), Pal.alpha(0xFF7440DC, 0.85f * t));
				g.gemLine(cx, y, tw, hh, 5, Gfx.GEM, 1, Pal.alpha(Pal.SOFT, 0.7f * t));
			}
			g.textCM(Face.DISPLAY, size, names[i], cx + tw / 2, y + hh / 2, Pal.mix(Pal.mix(Pal.MUTED, Pal.BODY, a), 0xFFFFFFFF, t));
			focusRing(k, cx, y, tw, hh, 5);
			cx += tw + 3;
		}
		return hit;
	}

	// ---------------------------------------------------------------- scrolling
	public static final class Scroll { public float to, pos, max; float barHold; }

	/** Opens a scrolling area; everything until {@link #endScroll} moves with it. Content height is given after. */
	public void beginScroll(Scroll s, String id, float x, float y, float ww, float hh) {
		float d = wheel(x, y, ww, hh);
		if (d != 0) s.to -= d * 42;
		s.to = Math.max(0, Math.min(s.max, s.to));
		s.pos += (s.to - s.pos) * (1 - (float) Math.exp(-18 * dt));
		if (Math.abs(s.to - s.pos) < 0.2f) s.pos = s.to;
		g.push();
		g.clip(x, y, ww, hh);
		clip = new float[] {g.toGuiX(x), g.toGuiY(y), g.toGuiX(x + ww), g.toGuiY(y + hh)};
		g.move(0, -g.snapY(s.pos) + g.snapY(0));
	}

	public void endScroll(Scroll s, String id, float x, float y, float ww, float hh, float content) {
		g.pop();
		clip = null;
		s.max = Math.max(0, content - hh);
		if (s.max <= 0) return;
		float bh = Math.max(24, hh * hh / content), by = y + (hh - bh) * (s.pos / s.max), bx = x + ww - 4;
		boolean drag = drag(id, bx - 5, y, 12, hh);
		if (drag) s.to = s.pos = Math.max(0, Math.min(s.max, (localY() - y - bh / 2) / (hh - bh) * s.max));
		float a = ease(id + "~h", drag || over(bx - 5, y, 12, hh) ? 1 : 0, 14);
		g.gem(bx, y, 3, hh, 1.4f, Pal.alpha(Pal.LINE, 0.35f));
		g.gem(bx - a * 0.5f, by, 3 + a, bh, 1.4f, Pal.mix(Pal.EDGE, Pal.SOFT, a));
	}

	// ---------------------------------------------------------------- typing
	/** A text box; returns the text as it is now. */
	public String field(String id, @Nullable String icon, String hint, String value, float x, float y, float ww, float hh) {
		boolean on = id.equals(typing);
		if (id.equals(typeInto)) typeIntoNow = value;
		float a = ease(id + "~h", on ? 1 : over(x, y, ww, hh) ? 0.5f : 0, 16), size = Math.min(12, hh * 0.45f), pad = icon != null ? hh * 0.95f : 9;
		if (over(x, y, ww, hh)) cursor = CursorTypes.IBEAM;
		orderNow.add(id);
		if (clicked(x, y, ww, hh) || enter && id.equals(focus) && !on) {
			enter = false;
			if (!on) startTyping(id, value);
			on = true;
			caret = mark = indexAt(value, size, localX() - x - pad);
			caretBlink = 0;
		}
		g.gem(x, y, ww, hh, Math.min(6, hh * 0.26f), Pal.mix(0xFF120A21, 0xFF170D2B, a));
		g.gemLine(x, y, ww, hh, Math.min(6, hh * 0.26f), Gfx.GEM, 1, Pal.mix(Pal.LINE, Pal.SOFT, a));
		if (icon != null) g.icon(icon, x + hh * 0.28f, y + hh * 0.26f, hh * 0.48f, Pal.mix(Pal.MUTED, Pal.SOFT, a));
		String s = on ? text.toString() : value;
		g.push();
		g.clip(x + pad - 1, y, ww - pad - 6, hh);
		float caretX = on ? g.width(Face.BODY, size, s.substring(0, caret)) : 0, shift = on ? Math.max(0, caretX - (ww - pad - 12)) : 0;
		if (s.isEmpty()) g.textM(Face.BODY, size, hint, x + pad, y + hh / 2, Pal.alpha(Pal.MUTED, 0.75f));
		if (on && caret != mark) {
			float m = g.width(Face.BODY, size, s.substring(0, mark));
			g.rect(x + pad - shift + Math.min(m, caretX), y + hh * 0.2f, Math.abs(m - caretX), hh * 0.6f, Pal.alpha(Pal.ACCENT, 0.45f));
		}
		g.textM(Face.BODY, size, s, x + pad - shift, y + hh / 2, Pal.BRIGHT);
		if (on && caretBlink % 1.06f < 0.6f) g.rect(x + pad - shift + caretX, y + hh * 0.24f, Math.max(1, 1 / g.px()), hh * 0.52f, Pal.SHINE);
		g.pop();
		focusRing(id, x, y, ww, hh, 5);
		return s;
	}

	private int indexAt(String s, float size, float x) {
		int best = 0;
		float bd = Float.MAX_VALUE;
		for (int i = 0; i <= s.length(); i++) {
			float d = Math.abs(g.width(Face.BODY, size, s.substring(0, i)) - x);
			if (d < bd) { bd = d; best = i; }
		}
		return best;
	}

	public void startTyping(String id, String value) {
		typing = id;
		text.setLength(0);
		text.append(value);
		caret = value.length();
		mark = 0;
		//#if MC >= 260300
		Mc.mc().textInputManager().startTextInput(this);
		//#endif
	}

	public void stopTyping() {
		if (typing == null) return;
		typing = null;
		//#if MC >= 260300
		Mc.mc().textInputManager().stopTextInput(this);
		//#endif
	}

	public boolean typing(String id) { return id.equals(typing); }
	public boolean typing() { return typing != null; }
	public void retype(String s) { text.setLength(0); text.append(s); caret = mark = s.length(); }
	/** Enter was pressed in the active text box. */
	public boolean submitted() { return submitted; }

	private void replace(String s) {
		int a = Math.min(caret, mark), b = Math.max(caret, mark);
		if (text.length() - (b - a) + s.length() > 256) return;
		text.replace(a, b, s);
		caret = mark = a + s.length();
		caretBlink = 0;
	}

	private boolean typeKey(KeyEvent e) {
		int len = text.length();
		boolean shift = e.hasShiftDown(), jump = e.hasControlDownWithQuirk();
		caretBlink = 0;
		if (e.isEscape()) { stopTyping(); return true; }
		if (e.isConfirmation()) { submitted = true; return true; }
		if (e.isSelectAll()) { mark = 0; caret = len; return true; }
		if (e.isCopy() || e.isCut()) {
			int a = Math.min(caret, mark), b = Math.max(caret, mark);
			if (a != b) { Mc.mc().keyboardHandler.setClipboard(text.substring(a, b)); if (e.isCut()) replace(""); }
			return true;
		}
		if (e.isPaste()) { replace(Mc.mc().keyboardHandler.getClipboard().replaceAll("[\\r\\n]+", " ")); return true; }
		if (e.isLeft() || e.isRight()) {
			int d = e.isLeft() ? -1 : 1, c = caret;
			if (!shift && caret != mark) c = d < 0 ? Math.min(caret, mark) : Math.max(caret, mark);
			else do c = Math.max(0, Math.min(len, c + d)); while (jump && c > 0 && c < len && text.charAt(c - 1) != ' ');
			caret = c;
			if (!shift) mark = c;
			return true;
		}
		String key = InputConstants.getKey(e).getName();
		if (key.equals("key.keyboard.home") || key.equals("key.keyboard.end")) { caret = key.endsWith("home") ? 0 : len; if (!shift) mark = caret; return true; }
		if (key.equals("key.keyboard.backspace") || key.equals("key.keyboard.delete")) {
			if (caret == mark) {
				int d = key.endsWith("backspace") ? -1 : 1, c = caret;
				do c = Math.max(0, Math.min(len, c + d)); while (jump && c > 0 && c < len && text.charAt(c - 1) != ' ');
				mark = c;
			}
			replace("");
			return true;
		}
		// letters arrive as characters; keep them away from shortcuts meanwhile
		return !e.isCycleFocus();
	}

	// ---------------------------------------------------------------- choosing a key
	/** Shows a key and lets the player press a new one. Returns the new key name, or null. */
	public @Nullable String keybind(String id, String value, float x, float y, float ww, float hh) {
		boolean on = id.equals(capturing);
		String out = null;
		if (on && captured != null) {
			out = captured == InputConstants.UNKNOWN ? "" : captured.getName();
			captured = null;
			capturing = null;
			on = false;
			sound(1.5f);
		}
		float a = Math.max(hover(id, x, y, ww, hh), ease(id + "~c", on ? 1 : 0, 16));
		if (press(id, x, y, ww, hh)) { capturing = id; captured = null; sound(1.2f); }
		g.gem(x, y, ww, hh, 5, Pal.mix(0xFF120A21, 0xFF2C1C4F, a));
		g.gemLine(x, y, ww, hh, 5, Gfx.GEM, 1, on ? Pal.wave(0) : Pal.mix(Pal.LINE, Pal.SOFT, a));
		String s = on ? "Press a key" : keyName(value);
		g.textCM(Face.DISPLAY, Math.min(11, hh * 0.45f), g.fit(Face.DISPLAY, Math.min(11, hh * 0.45f), s, ww - 8), x + ww / 2, y + hh / 2, on ? Pal.SHINE : value.isEmpty() ? Pal.MUTED : Pal.BRIGHT);
		focusRing(id, x, y, ww, hh, 5);
		if (over(x, y, ww, hh) && !on) tip("Click, then press a key. Escape clears it.");
		return out;
	}

	public boolean capturing() { return capturing != null; }

	public static String keyName(String key) {
		if (key.isEmpty()) return "None";
		return Mc.key(key).getDisplayName().getString();
	}

	// ---------------------------------------------------------------- text helpers
	public List<String> wrap(Face f, float size, String s, float max) {
		List<String> out = new ArrayList<>();
		for (String para : s.split("\n")) {
			StringBuilder line = new StringBuilder();
			for (String word : para.split(" ")) {
				String next = line.isEmpty() ? word : line + " " + word;
				if (!line.isEmpty() && g.width(f, size, next) > max) { out.add(line.toString()); line.setLength(0); line.append(word); }
				else { line.setLength(0); line.append(next); }
			}
			out.add(line.toString());
		}
		return out;
	}

	public float paragraph(Face f, float size, String s, float x, float y, float max, float lead, int c) {
		for (String l : wrap(f, size, s, max)) { g.text(f, size, l, x, y, c); y += lead; }
		return y;
	}
}
