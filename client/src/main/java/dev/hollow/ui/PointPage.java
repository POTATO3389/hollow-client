package dev.hollow.ui;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.play.Points;
import dev.hollow.play.Streamer;

/** The small window for naming a new waypoint. */
public final class PointPage implements HScreen.Host {
	private String name = "";
	private int color = Points.COLORS[0];
	private float age;
	private boolean started;

	@Override public void draw(Gfx g, Ui ui) {
		age += ui.dt;
		if (!started) { ui.startTyping("pointname", ""); started = true; }
		float in = 1 - (float) Math.pow(1 - Math.min(1, age * 5), 3), w = 320, h = 164, x = (ui.w - w) / 2, y = (ui.h - h) / 2 - 20;
		g.push();
		g.fade(in);
		g.scaleAt(0.95f + 0.05f * in, ui.w / 2, y + h / 2);
		g.gemShadow(x, y, w, h, 16, Gfx.GEM, 30, 0x99050210);
		g.gem(x, y, w, h, 16, Gfx.GEM, 0xF81E1239, 0xF81E1239, 0xF8130A25, 0xF8130A25);
		g.gemLineV(x, y, w, h, 16, Gfx.GEM, 1, 0xFF8262BE, Pal.EDGE);
		g.orb(x + 40, y + 20, 140, 80, 2, Pal.alpha(color, 0.20f));
		g.iconC("map-pin", x + 30, y + 28, 17, color);
		g.textM(Face.DISPLAY, 15, "Mark this place", x + 48, y + 28, Pal.BRIGHT);
		var p = Mc.player();
		if (p != null && !Streamer.hideCoords()) g.textRM(Face.BODY, 10.5f, Math.round(p.getX()) + ", " + Math.round(p.getY()) + ", " + Math.round(p.getZ()), x + w - 20, y + 28, Pal.MUTED);
		name = ui.field("pointname", null, "Name", name, x + 20, y + 52, w - 40, 30);
		float s = (w - 40 - 7 * 6) / 8;
		for (int i = 0; i < 8; i++) {
			int c = Points.COLORS[i];
			float sx = x + 20 + i * (s + 6), a = ui.hover("c" + i, sx, y + 92, s, 20), t = ui.ease("c" + i + "~t", c == color ? 1 : 0, 16);
			g.gem(sx, y + 92, s, 20, 5, Pal.mix(Pal.mix(c, 0xFF150C27, 0.45f), c, Math.max(t, a)));
			if (t > 0) g.gemLine(sx - 2, y + 90, s + 4, 24, 6, Gfx.GEM, 1.5f, Pal.alpha(Pal.SHINE, t));
			if (ui.press("c" + i, sx, y + 92, s, 20)) { color = c; ui.sound(1 + i * 0.08f); }
		}
		boolean go = ui.primary("pointsave", null, "Save", x + w - 20 - 96, y + 124, 96, 28), back = ui.button("pointno", null, "Cancel", x + w - 20 - 96 - 90, y + 124, 82, 28);
		if (go || ui.submitted()) {
			Points.mark(name.isBlank() ? "Waypoint " + (Points.all().size() + 1) : name.trim(), color, false);
			Mc.screen().onClose();
		} else if (back) Mc.screen().onClose();
		g.pop();
	}
}
