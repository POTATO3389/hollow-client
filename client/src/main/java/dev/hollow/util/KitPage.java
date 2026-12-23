package dev.hollow.util;

import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.ui.HScreen;
import dev.hollow.ui.Ui;

/** Every widget on one page, for checking the look. */
final class KitPage implements HScreen.Host {
	private boolean on = true, off;
	private float v = 0.4f;
	private int tab;
	private String text = "Amethyst";
	private String key = "key.keyboard.c";

	@Override public void draw(Gfx g, Ui ui) {
		g.text(Face.HEAVY, 40, "Hollow Client", 40, 34, Pal.BRIGHT);
		g.text(Face.DISPLAY, 18, "Play any version", 40, 78, Pal.SOFT);
		g.text(Face.BODY, 12, "Body text: quick brown fox 0123456789, It's Potato's Cafe — fine & sharp?", 40, 106, Pal.BODY);
		g.text(Face.STRONG, 12, "Strong text: quick brown fox 0123456789", 40, 124, Pal.BODY);
		g.text(Face.BODY, 9, "Small text at 9: Shows WASD and mouse clicks on screen", 40, 142, Pal.MUTED);
		ui.primary("a", "play", "Singleplayer", 40, 166, 220, 40);
		ui.button("b", "users", "Multiplayer", 40, 214, 220, 34);
		ui.button("c", null, "No icon", 40, 256, 106, 28);
		ui.button("c2", "settings", "Options", 154, 256, 106, 28);
		if (ui.toggle("d", 40, 300, on)) on = !on;
		if (ui.toggle("e", 80, 300, off)) off = !off;
		float n = ui.slider("f", 130, 300, 130, v);
		if (n == n) v = n;
		int t = ui.tabs("g", new String[] {"All", "HUD", "PvP", "Visuals"}, tab, 40, 330, 22, 11);
		if (t >= 0) tab = t;
		text = ui.field("h", "search", "Search", text, 40, 364, 220, 26);
		String k = ui.keybind("k", key, 40, 398, 90, 22);
		if (k != null) key = k;
		String[] icons = "gem house play users coffee settings search x check gauge keyboard mouse crosshair shield swords eye sun flame timer clock palette camera sparkles heart zap compass map-pin rocket target skull".split(" ");
		for (int i = 0; i < icons.length; i++) ui.icon("i" + i, icons[i], 300 + i % 10 * 30, 170 + i / 10 * 30, 26, icons[i]);
		g.gemGlow(620, 60, 260, 150, 14, Gfx.GEM, 26, Pal.alpha(Pal.GLOW, 0.35f));
		g.gemV(620, 60, 260, 150, 14, Gfx.GEM, Pal.RAISED, Pal.PANEL);
		g.gemLineV(620, 60, 260, 150, 14, Gfx.GEM, 1, Pal.SOFT, Pal.EDGE);
		g.poly(false, new float[] {700, 250, 730, 280, 722, 350, 690, 350, 678, 284}, new int[] {Pal.SHINE, Pal.SOFT, Pal.GLOW, Pal.ACCENT, Pal.FACET});
		g.arc(800, 300, 30, 6, 0, 0.7f, Pal.GLOW, Pal.SHINE);
		g.line(620, 400, 880, 430, 2, Pal.ACCENT);
		g.circle(860, 300, 12, Pal.WARM);
		g.ring(890, 340, 14, 2, Pal.GOOD);
	}
}
