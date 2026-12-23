package dev.hollow.ui;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.play.Points;
import dev.hollow.play.Points.Point;
import dev.hollow.play.Streamer;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** The list of waypoints inside Hollow's menu. */
final class PlacesPage {
	private final Ui.Scroll scroll = new Ui.Scroll();
	private @Nullable Point renaming, sure;
	private String text = "";

	private static String world(String id) {
		String s = id.substring(id.indexOf(':') + 1).replace('_', ' ').replace("the ", "");
		return s.isEmpty() ? id : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	/** Below the title of the page. */
	void draw(Gfx g, Ui ui, float x, float y, float w, float h) {
		float px = x + 26, pw = w - 52;
		List<Point> all = Points.all();
		var me = Mc.player();
		if (me != null && ui.button("newpoint", "plus", "Mark this place", px + pw - 136, y - 54, 136, 28)) Mc.open(new HScreen("New waypoint", new PointPage(), Mc.screen()));
		if (all.isEmpty()) {
			g.iconC("map-pin", x + w / 2, y + h / 2 - 50, 30, Pal.EDGE);
			g.textCM(Face.DISPLAY, 14, me == null ? "Join a world or a server first" : "No places marked yet", x + w / 2, y + h / 2 - 16, Pal.MUTED);
			g.textCM(Face.BODY, 10.5f, me == null ? "Every world and every server keeps its own list." : "Press " + Points.keyName() + " while playing to mark where you stand.", x + w / 2, y + h / 2 + 4, 0xFF7C6BA6);
			return;
		}
		String here = me == null ? "" : me.level().dimension().identifier().toString();
		float lh = h - 20, ry = y + 2;
		boolean change = false;
		Point gone = null;
		ui.beginScroll(scroll, "places", px - 6, y, pw + 12, lh);
		for (int i = 0; i < all.size(); i++, ry += 54) {
			Point p = all.get(i);
			if (!g.visible(px, ry, pw, 48)) continue;
			String id = "w" + i;
			float a = ui.ease(id + "~a", ui.over(px, ry, pw, 48) ? 1 : 0, 16), k = p.shown ? 1 : 0.5f, mid = ry + 24;
			g.gem(px, ry, pw, 48, 9, Gfx.GEM, Pal.mix(Pal.mix(0xFF1B1131, 0xFF251843, a), p.color, 0.13f * k), Pal.mix(0xFF1B1131, 0xFF251843, a), 0xFF150C27, Pal.mix(0xFF150C27, p.color, 0.07f * k));
			g.gemLine(px, ry, pw, 48, 9, Gfx.GEM, 1, Pal.mix(Pal.LINE, Pal.EDGE, a));
			if (p.shown) g.orb(px + 26, mid, 24, 2, Pal.alpha(p.color, 0.30f));
			if (ui.icon(id + "c", p.death ? "skull" : "map-pin", px + 14, mid - 12, 24, "Next colour")) {
				int n = 0;
				for (int c = 0; c < Points.COLORS.length; c++) if (Points.COLORS[c] == p.color) n = c + 1;
				p.color = Points.COLORS[n % Points.COLORS.length];
				change = true;
			}
			g.iconC(p.death ? "skull" : "map-pin", px + 26, mid, 16, Pal.fade(p.color, k));
			float tx = px + 50, bx = px + pw - 32;
			if (renaming == p) {
				text = ui.field("rename", null, "Name", text, tx - 6, ry + 10, 220, 28);
				if (ui.submitted() || ui.icon(id + "ok", "check", tx + 222, mid - 12, 24, "Save")) {
					if (!text.isBlank()) p.name = text.trim();
					renaming = null;
					change = true;
					ui.stopTyping();
				}
			} else {
				g.textM(Face.DISPLAY, 13, g.fit(Face.DISPLAY, 13, p.name, pw - 260), tx, ry + 17, Pal.fade(Pal.BRIGHT, 0.5f + 0.5f * k));
				double d = me == null ? 0 : Math.sqrt(me.distanceToSqr(p.x, p.y, p.z));
				String away = !p.world.equals(here) ? "" : d >= 1000 ? String.format(Locale.ROOT, ", %.1f km away", d / 1000) : ", " + Math.round(d) + " m away";
				g.textM(Face.BODY, 10, (Streamer.hideCoords() ? world(p.world) : Math.round(p.x) + ", " + Math.round(p.y) + ", " + Math.round(p.z) + " in the " + world(p.world)) + away, tx, ry + 33, Pal.MUTED);
			}
			if (sure == p) {
				g.textRM(Face.BODY, 10.5f, "Remove it?", px + pw - 134, mid, Pal.WARN);
				if (ui.button(id + "y", null, "Remove", px + pw - 126, mid - 13, 62, 26, Pal.BAD)) gone = p;
				if (ui.button(id + "n", null, "Keep", px + pw - 58, mid - 13, 48, 26)) sure = null;
				continue;
			}
			g.push();
			g.fade(0.4f + 0.6f * a);
			if (ui.icon(id + "x", "trash-2", bx, mid - 11, 22, "Remove")) sure = p;
			if (ui.icon(id + "r", "pencil", bx - 26, mid - 11, 22, "Rename")) { renaming = p; text = p.name; ui.startTyping("rename", text); }
			if (ui.icon(id + "p", "copy", bx - 52, mid - 11, 22, "Copy coordinates")) Points.copy(p);
			if (ui.icon(id + "s", p.shown ? "eye" : "eye-off", bx - 78, mid - 11, 22, p.shown ? "Hide" : "Show")) { p.shown = !p.shown; change = true; }
			g.pop();
		}
		ui.endScroll(scroll, "places", px - 6, y, pw + 16, lh, ry - y);
		if (gone != null) { all.remove(gone); sure = null; change = true; }
		if (change) Points.store();
	}
}
