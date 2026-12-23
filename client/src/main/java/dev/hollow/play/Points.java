package dev.hollow.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.hud.Panels;
import dev.hollow.module.Module;
import dev.hollow.module.Modules;
import dev.hollow.module.Setting.*;
import dev.hollow.ui.HScreen;
import dev.hollow.ui.PointPage;
import dev.hollow.ui.Toasts;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Places worth finding again, and the spot where you died last. */
public final class Points extends Module {
	public static final int[] COLORS = {0xFFC79BFF, 0xFFFECBE6, 0xFFFF7A9C, 0xFFFFC47A, 0xFFFFF08A, 0xFF8CF0C0, 0xFF7AD7FF, 0xFFF6F1FF};

	public static final class Point {
		public String name = "", world = "";
		public double x, y, z;
		public int color = COLORS[0];
		public boolean shown = true, death;
		public @Nullable String icon;
		String picture() { return icon != null ? icon : death ? "skull" : "map-pin"; }

		JsonObject save() {
			JsonObject o = new JsonObject();
			o.addProperty("name", name);
			o.addProperty("world", world);
			o.addProperty("x", Math.round(x * 100) / 100.0);
			o.addProperty("y", Math.round(y * 100) / 100.0);
			o.addProperty("z", Math.round(z * 100) / 100.0);
			o.addProperty("color", String.format("#%06X", color & 0xFFFFFF));
			if (!shown) o.addProperty("shown", false);
			if (death) o.addProperty("death", true);
			return o;
		}
		static Point load(JsonObject o) {
			Point p = new Point();
			p.name = o.get("name").getAsString();
			p.world = o.get("world").getAsString();
			p.x = o.get("x").getAsDouble(); p.y = o.get("y").getAsDouble(); p.z = o.get("z").getAsDouble();
			p.color = 0xFF000000 | Integer.parseInt(o.get("color").getAsString().substring(1), 16);
			p.shown = !o.has("shown") || o.get("shown").getAsBoolean();
			p.death = o.has("death") && o.get("death").getAsBoolean();
			return p;
		}
	}

	private static @Nullable Points self;
	private static @Nullable JsonObject file;
	private static String place = "";
	private static final List<Point> LIST = new ArrayList<>();
	/** Places the server points at. They are never stored. */
	private static final Map<String, Point> GIVEN = new LinkedHashMap<>();
	public static Map<String, Point> given() { return GIVEN; }

	private final Bind add = bind("add", "Mark this place", "key.keyboard.b");
	private final Bool death = flag("death", "Remember where I died", true), beam = flag("beam", "Beam of light", true), far = flag("far", "Distance", true), names = flag("names", "Always show names", false, "Otherwise a name appears when you look towards it.");
	private final Num size = num("size", "Size", 1, 0.6f, 2, 0.1f, "%");
	private boolean dead;

	public Points() {
		super("points", "Waypoints", Cat.PLAY, "map-pin", true, "Mark places and find your way back, also to where you died.");
		self = this;
		Panels.MARKS.add(out -> {
			for (Point p : visible()) if (p.shown) out.add(new Panels.Mark(p.x, p.z, p.color, p.picture()));
		});
	}

	// ---------------------------------------------------------------- storage
	/** Every server and every world has its own list. */
	private static String where() {
		var mc = Mc.mc();
		if (mc.level == null) return "";
		var s = mc.getSingleplayerServer();
		if (s != null) return "world " + s.getWorldPath(LevelResource.ROOT).normalize().getFileName();
		var c = mc.getCurrentServer();
		return c == null ? "" : "server " + c.ip.toLowerCase(Locale.ROOT);
	}

	private static java.nio.file.Path path() { return Modules.dir().resolve("waypoints.json"); }

	private static void follow() {
		String now = where();
		if (now.equals(place)) return;
		place = now;
		LIST.clear();
		if (now.isEmpty()) return;
		if (file == null) file = Modules.read(path());
		if (file.has(now) && file.get(now).isJsonArray()) for (JsonElement e : file.getAsJsonArray(now)) {
			try {
				LIST.add(Point.load(e.getAsJsonObject()));
			} catch (RuntimeException bad) {
				// skip a damaged entry, keep the rest
			}
		}
	}

	public static void store() {
		if (file == null || place.isEmpty()) return;
		JsonArray a = new JsonArray();
		for (Point p : LIST) a.add(p.save());
		file.add(place, a);
		Modules.write(path(), file);
	}

	/** All points of this world or server. */
	public static List<Point> all() { follow(); return LIST; }
	public static List<Point> here() {
		var l = Mc.level();
		if (l == null) return List.of();
		String w = l.dimension().identifier().toString();
		List<Point> out = new ArrayList<>();
		for (Point p : all()) if (p.world.equals(w)) out.add(p);
		return out;
	}

	/** The player's own marks, if this feature is on, and always those of the server. */
	private static List<Point> visible() {
		var l = Mc.level();
		if (l == null) return List.of();
		List<Point> out = self != null && self.on() ? here() : new ArrayList<>();
		if (!GIVEN.isEmpty()) { String w = l.dimension().identifier().toString(); for (Point p : GIVEN.values()) if (p.world.equals(w)) out.add(p); }
		return out;
	}

	public static @Nullable Point mark(String name, int color, boolean death) {
		var p = Mc.player();
		if (p == null) return null;
		Point q = new Point();
		q.name = name; q.color = color; q.death = death;
		q.x = p.getX(); q.y = p.getY(); q.z = p.getZ();
		q.world = p.level().dimension().identifier().toString();
		all().add(q);
		store();
		return q;
	}

	// ---------------------------------------------------------------- in the world
	@Override public void tick() {
		follow();
		var p = Mc.player();
		if (p == null) return;
		boolean now = p.isDeadOrDying();
		if (now && !dead && death.on) {
			// only the last one is interesting
			all().removeIf(q -> q.death);
			mark("Where you died", 0xFFFF7A9C, true);
		}
		dead = now;
	}

	@Override public void key(String name) {
		if (name.equals(add.key) && Mc.screen() == null && !place.isEmpty()) Mc.open(new HScreen("New waypoint", new PointPage(), null));
	}

	static void beams() {
		if (self == null || !self.beam.on || Mc.level() == null || dev.hollow.cafe.Story.quiet()) return;
		Vec3 eye = Mc.camera().position();
		for (Point p : visible()) {
			if (!p.shown) continue;
			double d = Math.sqrt((p.x - eye.x) * (p.x - eye.x) + (p.z - eye.z) * (p.z - eye.z));
			if (d < 3 || d > 220) continue;
			float a = (float) Math.min(1, (d - 3) / 10) * 0.55f;
			Vec3 lo = new Vec3(p.x, p.y - 2, p.z), hi = new Vec3(p.x, p.y + 90, p.z);
			Gizmos.line(lo, hi, Pal.alpha(p.color, a * 0.35f), 12);
			Gizmos.line(lo, hi, Pal.alpha(0xFFFFFFFF, a), 2.5f);
		}
	}

	public static void labels(Gfx g, float sw, float sh) {
		if (self == null || Mc.level() == null) return;
		Vec3 eye = Mc.camera().position();
		float[] at = new float[2];
		for (Point p : visible()) {
			if (!p.shown) continue;
			Vec3 to = new Vec3(p.x, p.y + 1.6, p.z);
			double d = eye.distanceTo(to);
			if (d < 2.5 || Mc.player() != null && Mc.player().distanceToSqr(p.x, p.y, p.z) < 6) continue;
			// far away places are drawn closer, so the maths stays exact
			if (d > 400) to = eye.add(to.subtract(eye).scale(400 / d));
			if (!Mc.project(to, sw, sh, at) || at[0] < -40 || at[0] > sw + 40 || at[1] < -40 || at[1] > sh + 40) continue;
			float k = self.size.v, off = Math.max(Math.abs(at[0] - sw / 2), Math.abs(at[1] - sh / 2)), near = Math.max(0, Math.min(1, 1 - (off - 14) / 26)), a = (float) Math.min(1, (d - 2.5) / 3) * (0.72f + 0.28f * near);
			g.push();
			g.fade(a);
			g.move(at[0], at[1]);
			g.scale(k);
			g.orb(0, 0, 13, 2, Pal.alpha(p.color, 0.35f));
			g.turned(false, 0, 0, 10, 10, (float) Math.PI / 4, 1.5f, Gfx.ALL, 0xE6160C2B, 0xE6160C2B);
			g.iconC(p.picture(), 0, 0, 7.5f, p.color);
			float show = p.death || p.icon != null || self.names.on ? 1 : near, y = 8.5f;
			String dist = d >= 1000 ? String.format(Locale.ROOT, "%.1f km", d / 1000) : Math.round(d) + " m";
			if (show > 0.02f) {
				float w = g.width(Face.DISPLAY, 7.6f, p.name) + 9;
				g.push();
				g.fade(show);
				g.gem(-w / 2, y, w, 11, 3, 0xC8160C2B);
				g.textCM(Face.DISPLAY, 7.6f, p.name, 0, y + 5.5f, Pal.BRIGHT);
				g.pop();
				y += 12.5f * show;
			}
			if (self.far.on) {
				g.textC(Face.DISPLAY, 6.4f, dist, 0.4f, y + 0.8f, 0xB0100620);
				g.textC(Face.DISPLAY, 6.4f, dist, 0, y + 0.4f, p.color);
			}
			g.pop();
		}
	}

	/** The key for marking a place, the way it is printed on the keyboard. */
	public static String keyName() { return self == null ? "B" : com.mojang.blaze3d.platform.InputConstants.getKey(self.add.key).getDisplayName().getString().toUpperCase(Locale.ROOT); }

	public static void copy(Point p) {
		Mc.mc().keyboardHandler.setClipboard(p.name + ": " + Math.round(p.x) + " " + Math.round(p.y) + " " + Math.round(p.z));
		Toasts.say("copy", p.name, "Coordinates copied");
	}
}
