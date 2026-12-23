package dev.hollow.cafe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Crystals;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.play.Points;
import dev.hollow.ui.Sfx;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Everything a server can use to tell a story: chapters, voices, a film camera, a goal, and candles that stand for lives. */
public final class Story {
	private Story() {}

	public record Chapter(String number, String title, String text, int color, float seconds, long from) {}
	private record Line(String who, String text, int color, @Nullable UUID face, float seconds) {}
	public record Step(String text, boolean done) {}
	public record Goal(String title, String text, int color, List<Step> steps, String key) {}
	public static final class Friend {
		public String name = "";
		public @Nullable UUID id;
		public int color, left, total;
		/** How bright each candle burns right now; follows {@link #left} with a delay. */
		public final float[] burn = new float[10];
	}
	private record Moment(String name, int color, int before, int after, int total, long from) {}

	private static @Nullable Chapter chapter, last;
	private static final ArrayDeque<Line> LINES = new ArrayDeque<>();
	private static @Nullable Line line;
	private static long lineFrom;
	private static @Nullable Goal goal;
	private static long goalFrom;
	private static final List<Friend> FRIENDS = new ArrayList<>();
	private static @Nullable Moment moment;

	private static boolean bars, skippable;
	private static float open;
	/** The camera's way: x, y, z, yaw, pitch for every stop. */
	private static float @Nullable [][] way, next;
	private static double[] base = new double[3], nextBase = new double[3];
	private static long wayFrom, cutAt, heard, frame;
	private static float waySeconds, nextSeconds, skip;
	private static boolean leaving, frozen;

	public static @Nullable Chapter latest() { return last; }
	public static @Nullable Goal goal() { return goal; }
	public static long goalFrom() { return goalFrom; }
	public static List<Friend> friends() { return FRIENDS; }

	static void clear() {
		chapter = last = null; line = null; LINES.clear(); goal = null; FRIENDS.clear(); moment = null;
		stop();
		open = 0; cutAt = 0;
	}

	private static float since(long t) { return (System.nanoTime() - t) / 1e9f; }
	private static float clamp(float v) { return Math.max(0, Math.min(1, v)); }
	private static float smooth(float v) { v = clamp(v); return v * v * (3 - 2 * v); }
	private static float out(float v) { v = 1 - clamp(v); return 1 - v * v * v; }

	// ---------------------------------------------------------------- notes
	static void chapter(JsonObject o) {
		if (Link.text(o, "title", 60).isEmpty()) { last = null; return; }
		last = new Chapter(Link.text(o, "number", 30), Link.text(o, "title", 60), Link.text(o, "text", 140), Link.color(o, "color", Pal.SOFT), Link.num(o, "seconds", 5.5f, 2, 15), System.nanoTime());
		// someone who has just joined only needs to know where the story is
		if (Link.flag(o, "quiet", false)) return;
		chapter = last;
		Sfx.story(0.5f, 0); Sfx.story(0.75f, 5); Sfx.story(1, 9); Sfx.story(1.5f, 14);
	}

	static void say(JsonObject o) {
		heard = System.nanoTime();
		String t = Link.text(o, "text", 300);
		if (t.isEmpty()) { LINES.clear(); line = null; return; }
		Line l = new Line(Link.text(o, "who", 40), t, Link.color(o, "color", Pal.SOFT), Link.uuid(o, "face"), Link.num(o, "seconds", Math.max(2.4f, t.length() / 15f + 1.4f), 1, 30));
		if (Link.flag(o, "now", true)) { LINES.clear(); line = l; lineFrom = System.nanoTime(); } else if (LINES.size() < 20) LINES.add(l);
	}

	static void scene(JsonObject o) {
		heard = System.nanoTime();
		if (Link.flag(o, "on", false)) {
			if (!Theme.SCENES.on) return;
			bars = true;
			skippable = Link.flag(o, "skip", true);
		} else end();
	}

	static void camera(JsonObject o) {
		heard = System.nanoTime();
		if (!Theme.SCENES.on || !(o.get("path") instanceof JsonArray a) || a.isEmpty() || a.size() > 100) return;
		String world = Link.text(o, "world", 80);
		if (Mc.level() == null || !world.isEmpty() && !world.equals(Mc.level().dimension().identifier().toString())) return;
		float[][] p = new float[a.size()][5];
		double[] b = new double[3];
		for (int i = 0; i < p.length; i++) {
			JsonArray s = a.get(i).getAsJsonArray();
			for (int k = 0; k < 5; k++) {
				double v = s.get(k).getAsDouble();
				if (!Double.isFinite(v)) return;
				if (k < 3 && i == 0) b[k] = v;
				p[i][k] = (float) (k < 3 ? v - b[k] : v);
			}
			// always turn the short way
			if (i > 0) while (Math.abs(p[i][3] - p[i - 1][3]) > 180) p[i][3] += p[i][3] < p[i - 1][3] ? 360 : -360;
		}
		next = p; nextBase = b; nextSeconds = Link.num(o, "seconds", 5, 0.1f, 180); leaving = false; bars = true;
		skippable = Link.flag(o, "skip", true);
		// the first picture comes out of the dark, later ones are simply cut
		cutAt = System.nanoTime() + (way == null ? 350_000_000L : 0);
	}

	/** Back to the player's own eyes. */
	private static void end() {
		bars = false; next = null;
		if (way != null) { leaving = true; cutAt = System.nanoTime() + 350_000_000L; }
	}

	private static void stop() { bars = false; way = null; next = null; leaving = false; skip = 0; }

	static void goal(JsonObject o) {
		String title = Link.text(o, "title", 60);
		if (title.isEmpty()) { goal = null; return; }
		List<Step> steps = new ArrayList<>();
		for (JsonObject s : Link.list(o, "steps", 12)) steps.add(new Step(Link.text(s, "text", 80), Link.flag(s, "done", false)));
		Goal was = goal;
		goal = new Goal(title, Link.text(o, "text", 160), Link.color(o, "color", Pal.SOFT), steps, Link.text(o, "point", 60));
		if (was == null || !was.title.equals(title)) goalFrom = System.nanoTime();
		if (was != null && was.title.equals(title) && steps.stream().filter(Step::done).count() > was.steps.stream().filter(Step::done).count()) Sfx.story(1.6f, 0);
	}

	static void candles(JsonObject o) {
		boolean quiet = Link.flag(o, "quiet", false);
		List<Friend> now = new ArrayList<>();
		for (JsonObject f : Link.list(o, "people", 24)) {
			Friend n = new Friend();
			n.name = Link.text(f, "name", 24);
			n.id = Link.uuid(f, "id");
			n.color = Link.color(f, "color", Pal.SOFT);
			n.total = (int) Link.num(f, "total", 3, 1, 10);
			n.left = (int) Link.num(f, "left", n.total, 0, n.total);
			Friend was = null;
			for (Friend q : FRIENDS) if (q.name.equals(n.name)) was = q;
			for (int i = 0; i < 10; i++) n.burn[i] = was != null ? was.burn[i] : i < n.left ? 1 : 0;
			if (was != null && was.left != n.left && !quiet) {
				moment = new Moment(n.name, n.color, was.left, n.left, n.total, System.nanoTime());
				if (n.left < was.left) { Sfx.candle(false); Sfx.story(0.5f, 6); Sfx.story(0.6f, 10); } else { Sfx.candle(true); Sfx.story(1.2f, 4); Sfx.story(1.5f, 7); }
			}
			now.add(n);
		}
		FRIENDS.clear();
		FRIENDS.addAll(now);
	}

	// ---------------------------------------------------------------- camera
	/** The game's normal displays make room while the bars are closed. */
	public static boolean quiet() { return bars || open > 0.5f; }
	/** The camera is away, so the player stands still. */
	public static boolean away() { return way != null || next != null; }
	public static boolean flying() { return way != null; }

	/** Before the keys are read. */
	public static void hold() {
		if (away()) { KeyMapping.releaseAll(); frozen = true; } else if (frozen) { frozen = false; if (Mc.screen() == null) KeyMapping.setAll(); }
	}

	/** Once per frame, before the camera is placed. */
	public static void frame() {
		long now = System.nanoTime();
		float dt = frame == 0 ? 0 : Math.min(0.1f, (now - frame) / 1e9f);
		frame = now;
		if (cutAt != 0 && now >= cutAt) {
			if (next != null) { way = next; base = nextBase; waySeconds = nextSeconds; wayFrom = now; next = null; } else if (leaving) { way = null; leaving = false; }
			if (now - cutAt > 700_000_000L) cutAt = 0;
		}
		// nobody stays locked in: a finished shot without a word from the server ends by itself, and so does everything when the player dies
		boolean lost = way != null && !leaving && next == null && since(wayFrom) > waySeconds && since(heard) > waySeconds + 12 || bars && way == null && next == null && since(heard) > 180;
		if ((bars || away()) && !leaving && (lost || Mc.player() == null || Mc.player().isDeadOrDying() || !Theme.SCENES.on)) end();
		open += ((bars ? 1 : 0) - open) * (1 - (float) Math.exp(-7 * dt));
		if (Math.abs(open - (bars ? 1 : 0)) < 0.002f) open = bars ? 1 : 0;
		boolean held = way != null && !leaving && skippable && Mc.screen() == null && Mc.held(Mc.key(Mc.mc().options.keyJump.saveString()));
		skip = held ? skip + dt / 0.8f : Math.max(0, skip - dt * 3);
		if (skip >= 1) {
			skip = 0; LINES.clear(); line = null; chapter = null;
			Link.send("skip", new JsonObject());
			end();
		}
	}

	private static final double[] SPOT = new double[5];
	/** Where the camera is: x, y, z, yaw, pitch; null while the player looks through their own eyes. */
	public static double @Nullable [] spot() {
		float[][] w = way;
		if (w == null) return null;
		float t = clamp(since(wayFrom) / waySeconds);
		t = t * t * (3 - 2 * t);
		float at = t * (w.length - 1);
		int i = Math.min(w.length - 2, (int) at);
		if (w.length == 1) for (int k = 0; k < 5; k++) SPOT[k] = w[0][k];
		else {
			float u = at - i;
			float[] a = w[Math.max(0, i - 1)], b = w[i], c = w[i + 1], d = w[Math.min(w.length - 1, i + 2)];
			for (int k = 0; k < 5; k++) SPOT[k] = 0.5 * (2 * b[k] + (c[k] - a[k]) * u + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * u * u + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * u * u * u);
		}
		for (int k = 0; k < 3; k++) SPOT[k] += base[k];
		SPOT[4] = Math.max(-90, Math.min(90, SPOT[4]));
		return SPOT;
	}

	// ---------------------------------------------------------------- drawing
	public static void draw(Gfx g, float w, float h) {
		if (open > 0) {
			float b = h * 0.115f * open;
			g.rect(0, 0, w, b, 0xFF07040E);
			g.rect(0, h - b, w, b + 1, 0xFF07040E);
			g.rectH(0, b - 0.6f, w * 0.5f, 0.6f, 0x003A2863, Pal.alpha(Pal.EDGE, 0.7f * open));
			g.rectH(w * 0.5f, b - 0.6f, w * 0.5f, 0.6f, Pal.alpha(Pal.EDGE, 0.7f * open), 0x003A2863);
			g.rectH(0, h - b, w * 0.5f, 0.6f, 0x003A2863, Pal.alpha(Pal.EDGE, 0.7f * open));
			g.rectH(w * 0.5f, h - b, w * 0.5f, 0.6f, Pal.alpha(Pal.EDGE, 0.7f * open), 0x003A2863);
			if (way != null && !leaving && skippable && since(wayFrom) > 0.8f) {
				String key = Mc.mc().options.keyJump.getTranslatedKeyMessage().getString();
				float y = h - b / 2;
				g.push();
				g.fade(Math.min(1, since(wayFrom) - 0.8f) * (0.55f + 0.45f * Math.min(1, skip * 6)));
				float tw = g.textRM(Face.BODY, 7.5f, "Hold " + key + " to skip", w - 12, y, Pal.MUTED);
				g.ring(w - 20 - tw, y, 4, 1.1f, 0x60A797CD);
				if (skip > 0) g.arc(w - 20 - tw, y, 4, 1.1f, 0, Math.min(1, skip), Pal.SOFT, Pal.BRIGHT);
				g.pop();
			}
		}
		if (cutAt != 0) {
			// down to black before the cut and up again after it
			float t = (System.nanoTime() - cutAt) / 1e9f, a = t < 0 ? 1 + t / 0.35f : way != null && wayFrom > cutAt + 20_000_000L ? 0 : 1 - t / 0.6f;
			if (next != null || leaving || t >= 0 && t < 0.6f) g.rect(0, 0, w, h, Pal.alpha(0xFF07040E, smooth(a)));
		}
		if (chapter != null) card(g, chapter, w, h);
		if (moment != null) moment(g, moment, w, h);
		talk(g, w, h);
	}

	private static void card(Gfx g, Chapter c, float w, float h) {
		float t = since(c.from), left = c.seconds - t;
		if (left <= 0) { chapter = null; return; }
		float in = out(t / 1.1f), a = smooth(t / 0.5f) * smooth(left / 0.7f), cx = w / 2, cy = h * 0.40f;
		g.push();
		g.fade(a);
		// a quiet band across the whole picture, so the words are readable on snow as well
		g.rectV(0, cy - 104, w, 50, 0x00090512, 0xB8090512);
		g.rect(0, cy - 54, w, 116, 0xB8090512);
		g.rectV(0, cy + 62, w, 50, 0xB8090512, 0x00090512);
		g.orb(cx, cy, w * 0.30f * (0.6f + 0.4f * in), h * 0.24f, 2.2f, Pal.alpha(Pal.mix(c.color, Pal.GLOW, 0.5f), 0.34f));
		float size = 30, tw = g.width(Face.HEAVY, size, c.title);
		if (tw > w * 0.8f) { size *= w * 0.8f / tw; tw = w * 0.8f; }
		float ty = cy - Face.HEAVY.cap * size / 2, half = Math.max(tw / 2 + 14, 90) * in, ly = ty + Face.HEAVY.cap * size + 13;
		if (!c.number.isEmpty()) spaced(g, c.number.toUpperCase(java.util.Locale.ROOT), 9, cx, ty - 20, 3.2f + 2.5f * (1 - in), Pal.alpha(c.color, smooth((t - 0.15f) / 0.6f)));
		// the title is uncovered from the middle, together with the line below it
		g.push();
		g.clip(cx - half, ty - 12, half * 2, size + 24);
		g.textC(Face.HEAVY, size, c.title, cx, ty, Pal.BRIGHT);
		g.pop();
		g.rectH(cx - half, ly, half, 1, Pal.alpha(c.color, 0), c.color);
		g.rectH(cx, ly, half, 1, c.color, Pal.alpha(c.color, 0));
		g.turned(false, cx, ly + 0.5f, 5, 5, (float) Math.PI / 4, 0.8f, Gfx.ALL, Pal.BRIGHT, c.color);
		float grow = out((t - 0.35f) / 1.2f) * smooth(left / 0.9f);
		if (grow > 0.01f) {
			Crystals.cluster(g, cx - half - 3, ly + 2, (float) Math.PI + 0.62f, 31, 7, 7, 0.75f, grow, 0.95f);
			Crystals.cluster(g, cx + half + 3, ly + 2, -0.62f, 31, 7, 12, 0.75f, grow, 0.95f);
		}
		if (!c.text.isEmpty()) {
			float k = smooth((t - 0.7f) / 0.7f), s = 10.5f, y = ly + 13;
			g.fade(k);
			for (String l : wrap(g, Face.BODY, s, c.text, Math.max(230, Math.min(330, half * 2)))) { g.textC(Face.BODY, s, l, cx, y, Pal.BODY); y += s * 1.45f; }
		}
		g.pop();
	}

	private static void spaced(Gfx g, String s, float size, float mid, float y, float gap, int c) {
		float w = 0;
		for (int i = 0; i < s.length(); i++) w += g.width(Face.DISPLAY, size, s.substring(i, i + 1)) + gap;
		float x = mid - (w - gap) / 2;
		for (int i = 0; i < s.length(); i++) x += g.text(Face.DISPLAY, size, s.substring(i, i + 1), x, y, c) + gap;
	}

	private static void talk(Gfx g, float w, float h) {
		if (line == null) {
			if (LINES.isEmpty()) return;
			line = LINES.poll(); lineFrom = System.nanoTime();
		}
		Line l = line;
		float t = since(lineFrom), left = l.seconds - t;
		if (left <= 0) { line = null; return; }
		float a = smooth(t / 0.18f) * smooth(left / 0.25f), s = 11, max = Math.min(300, w * 0.62f), lead = 15;
		List<String> lines = wrap(g, Face.BODY, s, l.text, max);
		float tw = 0;
		for (String q : lines) tw = Math.max(tw, g.width(Face.BODY, s, q));
		Identifier skin = skin(l.face);
		float fw = skin == null ? 0 : 30, bw = Math.max(tw, l.who.isEmpty() ? 0 : g.width(Face.DISPLAY, 8.5f, l.who)) + 24 + fw, bh = lines.size() * lead + 13 + (l.who.isEmpty() ? 0 : 4);
		if (skin != null) bh = Math.max(bh, 36);
		float bottom = h - Math.max(64, h * 0.115f * open + 14) + 18 * open, x = (w - bw) / 2, y = bottom - bh + (1 - smooth(t / 0.25f)) * 5;
		g.push();
		g.fade(a);
		g.gemShadow(x, y, bw, bh, 6, Gfx.GEM, 12, 0x80000000);
		g.gemV(x, y, bw, bh, 6, Gfx.GEM, 0xEE1E1238, 0xEE120A21);
		g.gemLineV(x, y, bw, bh, 6, Gfx.GEM, 1, Pal.alpha(l.color, 0.75f), Pal.alpha(Pal.EDGE, 0.55f));
		if (skin != null) g.head(skin, x + 9, y + (bh - 22) / 2, 22, 4);
		float tx = x + 12 + fw, ty = y + 9;
		if (!l.who.isEmpty()) {
			float nw = g.width(Face.DISPLAY, 8.5f, l.who) + 14;
			g.gem(x + 8 + fw, y - 6.5f, nw, 13, 4, Pal.mix(l.color, 0xFF1A1030, 0.72f));
			g.gemLine(x + 8 + fw, y - 6.5f, nw, 13, 4, Gfx.GEM, 1, Pal.alpha(l.color, 0.9f));
			g.textM(Face.DISPLAY, 8.5f, l.who, x + 15 + fw, y, Pal.mix(l.color, 0xFFFFFFFF, 0.35f));
			ty += 4;
		}
		// letters appear at reading speed
		int show = (int) (Math.max(0, t - 0.1f) * 62);
		for (String q : lines) {
			if (show <= 0) break;
			g.text(Face.BODY, s, q.length() > show ? q.substring(0, show) : q, tx, ty, Pal.BRIGHT);
			show -= q.length(); ty += lead;
		}
		g.pop();
	}

	private static void moment(Gfx g, Moment m, float w, float h) {
		float t = since(m.from), left = 4.6f - t;
		if (left <= 0) { moment = null; return; }
		boolean lost = m.after < m.before;
		String head = lost ? m.after == 0 ? m.name + "'s last candle went out" : m.name + " lost a candle" : m.name + "'s candle burns again";
		float a = smooth(t / 0.35f) * smooth(left / 0.6f), cx = w / 2, y = h * 0.27f + (1 - smooth(t / 0.4f)) * -8, gap = 21, x = cx - gap * (m.total - 1) / 2f, change = smooth((t - 0.9f) / 0.5f), pw = Math.max(150, g.width(Face.DISPLAY, 14, head) + 44), px = cx - pw / 2;
		g.push();
		g.fade(a);
		g.gemShadow(px, y - 34, pw, 98, 10, Gfx.GEM, 14, 0x80000000);
		g.gemV(px, y - 34, pw, 98, 10, Gfx.GEM, 0xEE1E1238, 0xEE100920);
		g.gemLineV(px, y - 34, pw, 98, 10, Gfx.GEM, 1, Pal.alpha(m.color, 0.8f), Pal.alpha(Pal.EDGE, 0.6f));
		g.orb(cx, y - 14, 120, 62, 2, Pal.alpha(m.color, 0.20f * (lost ? 1 - 0.7f * change : 0.4f + 0.6f * change)));
		for (int i = 0; i < m.total; i++) {
			boolean before = i < m.before, after = i < m.after;
			candle(g, x + i * gap, y + 14, 3.1f, m.color, before == after ? before ? 1 : 0 : before ? 1 - change : change, i * 7 + m.name.length());
			if (before && !after && t > 1.0f) smoke(g, x + i * gap, y + 14 - 32, t - 1.0f, i);
		}
		g.textC(Face.DISPLAY, 14, head, cx, y + 26, Pal.BRIGHT);
		String sub = m.after == 0 ? "None left" : lost ? m.after == 1 ? "One left" : m.after + " left" : m.after == 1 ? "One is burning" : m.after + " are burning";
		g.textC(Face.BODY, 9.5f, sub, cx, y + 44, Pal.mix(m.color, 0xFFFFFFFF, 0.3f));
		g.pop();
	}

	private static void smoke(Gfx g, float x, float y, float t, int seed) {
		for (int i = 0; i < 5; i++) {
			float k = t * 0.55f - i * 0.12f;
			if (k <= 0 || k >= 1) continue;
			g.shade(x + (float) Math.sin(k * 5 + seed + i) * 4 * k, y - k * 26, 3 + k * 6, 3 + k * 6, 1.4f, Pal.alpha(0xFFB9ACD9, 0.34f * (1 - k)));
		}
	}

	/** A small wax candle that stands on (x, y); {@code lit} goes from 0 (out) to 1. */
	public static void candle(Gfx g, float x, float y, float s, int color, float lit, int seed) {
		float w = 3.6f * s, h = 7.2f * s, t = (System.nanoTime() / 1_000_000L % 100_000_000L) / 1000f + seed * 1.7f;
		int wax = Pal.mix(Pal.mix(color, 0xFF453761, 0.78f), color, lit);
		g.rectH(x - w / 2, y - h, w, h, Pal.mix(wax, 0xFFFFFFFF, 0.22f), Pal.mix(wax, 0xFF120A21, 0.45f));
		g.rect(x - w / 2, y - h, w, 0.7f * s, Pal.mix(wax, 0xFFFFFFFF, 0.45f));
		g.rect(x - w / 2 + 0.5f * s, y - h, 0.9f * s, (2.2f + seed % 3 * 0.8f) * s, Pal.mix(wax, 0xFFFFFFFF, 0.38f));
		g.rect(x - 0.3f * s, y - h - 1.2f * s, 0.6f * s, 1.2f * s, 0xFF1A1024);
		if (lit < 0.02f) return;
		float flick = 0.9f + 0.1f * (float) Math.sin(t * 9 + Math.sin(t * 5.3) * 2), lean = (float) Math.sin(t * 3.1) * 0.35f * s, fy = y - h - 0.7f * s, fh = 4.4f * s * flick * lit, fw = 1.15f * s * lit;
		g.orb(x, fy - fh * 0.4f, 7.5f * s * flick, 7.5f * s * flick, 2, Pal.alpha(0xFFFF9A45, 0.42f * lit));
		g.poly(false, new float[] {x, fy, x - fw, fy - fh * 0.34f, x + lean, fy - fh, x + fw, fy - fh * 0.34f}, new int[] {0xFFFF9B3D, 0xFFFFB347, 0xFFFFE08A, 0xFFFFB347});
		g.poly(false, new float[] {x, fy - 0.2f * s, x - fw * 0.5f, fy - fh * 0.26f, x + lean * 0.5f, fy - fh * 0.62f, x + fw * 0.5f, fy - fh * 0.26f}, new int[] {0xFFFFF3D0, 0xFFFFF7E0, 0xFFFFFFFF, 0xFFFFF7E0});
	}

	/** The face of someone on the server. */
	public static @Nullable Identifier skin(@Nullable UUID id) {
		var c = Mc.mc().getConnection();
		if (id == null || c == null) return null;
		var p = c.getPlayerInfo(id);
		return p == null ? null : p.getSkin().body().texturePath();
	}

	static List<String> wrap(Gfx g, Face f, float size, String s, float max) {
		List<String> out = new ArrayList<>();
		StringBuilder b = new StringBuilder();
		for (String word : s.split(" ")) {
			if (!b.isEmpty() && g.width(f, size, b + " " + word) > max) { out.add(b.toString()); b.setLength(0); }
			if (!b.isEmpty()) b.append(' ');
			b.append(word);
		}
		if (!b.isEmpty()) out.add(b.toString());
		return out;
	}

	/** Where the goal is, if it is a place in this world. */
	public static Points.@Nullable Point place() {
		if (goal == null || goal.key.isEmpty() || Mc.level() == null) return null;
		Points.Point p = Points.given().get(goal.key);
		return p != null && p.world.equals(Mc.level().dimension().identifier().toString()) ? p : null;
	}
}
