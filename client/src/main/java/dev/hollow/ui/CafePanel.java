package dev.hollow.ui;

import dev.hollow.Theme;
import dev.hollow.cafe.Cafe;
import dev.hollow.cafe.Link;
import dev.hollow.cafe.Story;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Crystals;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import java.util.List;

/** The Potato's Cafe page of the menu: who is in, the way there, and how far the story has come. The only warm place in the client. */
final class CafePanel {
	private CafePanel() {}

	private static final Ui.Scroll SCROLL = new Ui.Scroll();
	private static float height;

	static void draw(Gfx g, Ui ui, Controls controls, float x, float y, float w, float h) {
		Cafe.tick();
		float flick = 0.88f + 0.12f * (float) Math.sin(ui.time * 6.1f + Math.sin(ui.time * 2.7f) * 2), px = x + 26, pw = w - 52;
		g.push();
		g.clip(x, y, w, h);
		g.orb(px + 60, y + 60, 260, 150, 2, Pal.alpha(0xFFFF9A45, 0.20f * flick));
		ui.beginScroll(SCROLL, "cafepage", x, y, w, h);
		float top = y;
		g.text(Face.DISPLAY, 19, Cafe.NAME, px, y + 30, Pal.BRIGHT);
		String s = switch (Cafe.state()) {
			case OPEN -> "Open, " + Cafe.online() + " of " + Cafe.max() + " players, " + Cafe.ping() + " ms" + (Cafe.otherGame() == null ? "" : ", on Minecraft " + Cafe.otherGame());
			case CLOSED -> "Closed right now";
			case LOOKING -> "Knocking on the door";
		};
		g.circle(px + 4, y + 58, 3, Cafe.state() == Cafe.State.OPEN ? Pal.GOOD : Cafe.state() == Cafe.State.CLOSED ? Pal.BAD : Pal.MUTED);
		g.text(Face.BODY, 11, s, px + 13, y + 54, Pal.MUTED);
		boolean here = Cafe.here();
		// from inside of another world there is no way over without leaving it first
		if ((here || Mc.level() == null) && ui.button("cafejoin", here ? "check" : "arrow-right", here ? "You are here" : "Go in", px + pw - 132, y + 30, 132, 32, Pal.WARM) && !here) Cafe.join(Mc.screen());
		float cy = y + 84;
		cy += controls.draw(ui, "client.", List.of(Theme.CAFE, Theme.SCENES), px, cy, pw) + 14;
		cy = story(g, ui, px, cy, pw);
		height = cy - top + 20;
		ui.endScroll(SCROLL, "cafepage", x, y, w, h, height);
		g.pop();
	}

	private static float story(Gfx g, Ui ui, float x, float y, float w) {
		var c = Story.latest();
		var goal = Story.goal();
		var all = Story.friends();
		g.text(Face.DISPLAY, 13, "The story", x, y, Pal.BRIGHT);
		if (c == null && goal == null && all.isEmpty()) {
			String t = Link.server() == null ? "Chapters, candles and your goal show up here while you are on the Cafe." : "Nothing has happened yet.";
			g.text(Face.BODY, 11, t, x, y + 19, Pal.MUTED);
			return y + 40;
		}
		y += 22;
		if (c != null) {
			g.gemV(x, y, w, 62, 9, Gfx.GEM, 0xE0281A4C, 0xE0180F30);
			g.gemLineV(x, y, w, 62, 9, Gfx.GEM, 1, Pal.alpha(c.color(), 0.7f), Pal.alpha(Pal.EDGE, 0.6f));
			g.push();
			g.clip(x, y, w, 62);
			g.orb(x + w - 40, y + 60, 90, 60, 2, Pal.alpha(c.color(), 0.25f));
			Crystals.cluster(g, x + w - 44, y + 64, (float) -Math.PI / 2, 46, 8, 5, 1.1f, 1, 0.9f);
			g.pop();
			float ty = y + (c.number().isEmpty() ? 14 : 13);
			if (!c.number().isEmpty()) { g.text(Face.DISPLAY, 9, c.number(), x + 16, ty, c.color()); ty += 14; }
			g.text(Face.DISPLAY, 15, c.title(), x + 16, ty, Pal.BRIGHT);
			if (!c.text().isEmpty()) g.text(Face.BODY, 10, g.fit(Face.BODY, 10, c.text(), w - 120), x + 16, ty + 17, Pal.MUTED);
			y += 74;
		}
		if (!all.isEmpty()) {
			float cell = Math.min(74, w / all.size());
			for (int i = 0; i < all.size(); i++) {
				var f = all.get(i);
				float mid = x + cell * i + cell / 2;
				if (f.left > 0) g.orb(mid, y + 14, 34, 28, 2, Pal.alpha(f.color, 0.12f));
				for (int k = 0; k < f.total; k++) Story.candle(g, mid + (k - (f.total - 1) / 2f) * Math.min(12, (cell - 10) / f.total), y + 32, 1.9f, f.color, f.burn[k], i * 5 + k);
				g.textC(Face.DISPLAY, 9, g.fit(Face.DISPLAY, 9, f.name, cell - 4), mid, y + 38, f.left == 0 ? Pal.MUTED : Pal.BODY);
			}
			y += 62;
		}
		if (goal != null) {
			g.icon("scroll-text", x, y - 1, 13, goal.color());
			g.text(Face.DISPLAY, 12, goal.title(), x + 19, y + 1, Pal.BRIGHT);
			y += 18;
			if (!goal.text().isEmpty()) y = ui.paragraph(Face.BODY, 10.5f, goal.text(), x + 19, y, w - 30, 15, Pal.MUTED) + 2;
			for (var t : goal.steps()) {
				if (t.done()) g.icon("check", x + 19, y - 1, 10, Pal.GOOD); else g.turned(false, x + 24, y + 4, 5, 5, (float) Math.PI / 4, 0.8f, Gfx.ALL, goal.color(), Pal.alpha(goal.color(), 0.6f));
				g.text(Face.BODY, 10.5f, t.text(), x + 35, y, t.done() ? Pal.MUTED : Pal.BODY);
				y += 16;
			}
		}
		return y;
	}
}
