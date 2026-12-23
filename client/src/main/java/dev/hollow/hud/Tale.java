package dev.hollow.hud;

import dev.hollow.cafe.Story;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Displays that a story server fills: everybody's candles and what to do next. They stay away everywhere else. */
public final class Tale {
	private Tale() {}

	public static List<HudModule> all() { return List.of(new Candles(), new Goal()); }

	// ---------------------------------------------------------------- candles
	static final class Candles extends HudModule {
		private final Pick way = pick("way", "Direction", 0, "Across", "Down"), who = pick("who", "Show", 0, "Everyone", "Only mine");
		private final Bool names = flag("names", "Names", false);
		private final List<Story.Friend> list = new ArrayList<>();
		private List<Story.Friend> demo = List.of();
		private float cell;
		private long last;
		Candles() { super("candles", "Candles", Cat.HUD, "flame", true, "How many lives everyone has left, on servers that tell a story with them.", 0.5f, 0, 0, 4); }

		@Override protected int queue() { return 4; }
		@Override public boolean empty() { return list.isEmpty(); }

		@Override public void measure(Gfx g, boolean sample) {
			list.clear();
			var p = Mc.player();
			for (Story.Friend f : Story.friends()) if (who.i == 0 || p != null && p.getUUID().equals(f.id)) list.add(f);
			if (list.isEmpty() && sample) {
				if (demo.isEmpty()) {
					demo = new ArrayList<>();
					String[] n = {"Potato", "Ivy", "Noah", "Mia"};
					int[] c = {0xFFB06BFF, 0xFFFFE37D, 0xFF8CF07A, 0xFFFF6B6B};
					for (int i = 0; i < 4; i++) { Story.Friend f = new Story.Friend(); f.name = n[i]; f.color = c[i]; f.total = 3; f.left = 3 - i % 3; for (int k = 0; k < 3; k++) f.burn[k] = k < f.left ? 1 : 0; demo.add(f); }
				}
				list.addAll(who.i == 1 ? demo.subList(0, 1) : demo);
			}
			int most = 3;
			cell = 0;
			for (Story.Friend f : list) { most = Math.max(most, f.total); if (names.on) cell = Math.max(cell, wide(g, Face.DISPLAY, 6.6f, f.name)); }
			if (way.i == 0) { cell = Math.max(cell + 6, Math.max(26, most * 6.2f + 8)); w = list.size() * cell + 4; h = names.on ? 34 : 27; }
			else { w = 6 + 11 + most * 6.2f + 5 + (names.on ? cell + 4 : 0); h = list.size() * 15 + 5; }
		}

		@Override public void paint(Gfx g, boolean sample) {
			long now = System.nanoTime();
			float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			panel(g, 0, 0, w, h);
			for (int n = 0; n < list.size(); n++) {
				Story.Friend f = list.get(n);
				boolean gone = f.left == 0;
				float x = way.i == 0 ? 2 + n * cell + cell / 2 : 17 + f.total * 3.1f, y = way.i == 0 ? 14.5f : 3 + n * 15 + 13;
				for (int i = 0; i < f.total; i++) {
					f.burn[i] += ((i < f.left ? 1 : 0) - f.burn[i]) * (1 - (float) Math.exp(-2.6f * dt));
					Story.candle(g, x + (i - (f.total - 1) / 2f) * 6.2f, y, 1, f.color, f.burn[i], n * 5 + i);
				}
				float fx = way.i == 0 ? x - 4.5f : 5, fy = way.i == 0 ? 16.5f : y - 9.5f;
				face(g, f, fx, fy, 9, gone);
				if (names.on) {
					int c = gone ? Pal.MUTED : ink.get(n * 0.1f);
					if (way.i == 0) put(g, Face.DISPLAY, 6.6f, f.name, x - wide(g, Face.DISPLAY, 6.6f, f.name) / 2, 27.4f, c);
					else put(g, Face.DISPLAY, 6.6f, f.name, 17 + f.total * 6.2f + 4, y - 7.4f, c);
				}
			}
		}

		private void face(Gfx g, Story.Friend f, float x, float y, float s, boolean gone) {
			var skin = Story.skin(f.id);
			g.push();
			if (gone) g.fade(0.45f);
			if (skin != null) g.head(skin, x, y, s, 1.5f);
			else {
				g.gem(x, y, s, s, 2, Pal.mix(f.color, 0xFF1A1030, 0.55f));
				String l = f.name.isEmpty() ? "?" : f.name.substring(0, 1).toUpperCase(Locale.ROOT);
				g.textCM(Face.DISPLAY, 6, l, x + s / 2, y + s / 2, Pal.BRIGHT);
			}
			g.pop();
		}
	}

	// ---------------------------------------------------------------- goal
	static final class Goal extends HudModule {
		private final Bool far = flag("far", "Distance", true), about = flag("about", "Description", true);
		private static final Story.Goal DEMO = new Story.Goal("Light the campfire", "The others are cold and hungry.", Pal.SOFT, List.of(new Story.Step("Collect some wood", true), new Story.Step("Bring it to the camp", false)), "");
		private Story.Goal goal;
		private List<String> text = List.of();
		private final List<List<String>> rows = new ArrayList<>();
		private String dist = "";
		private static final float MAX = 150;
		Goal() { super("goal", "Story goal", Cat.HUD, "scroll-text", true, "What to do next, on servers that tell a story.", 1, 0, -6, 6); }

		@Override public boolean empty() { return goal == null; }
		@Override public void measure(Gfx g, boolean sample) {
			goal = Story.goal() != null ? Story.goal() : sample ? DEMO : null;
			if (goal == null) return;
			dist = "";
			var p = Story.place();
			if (far.on && (p != null || sample)) {
				double d = p == null ? 128 : Math.sqrt(Mc.player().distanceToSqr(p.x, p.y, p.z));
				dist = d >= 1000 ? String.format(Locale.ROOT, "%.1f km", d / 1000) : Math.round(d) + " m";
			}
			text = about.on && !goal.text().isEmpty() ? wrap(g, goal.text(), MAX) : List.of();
			rows.clear();
			w = wide(g, Face.DISPLAY, 9, goal.title()) + 14 + (dist.isEmpty() ? 0 : wide(g, Face.DISPLAY, 7, dist) + 10);
			for (String s : text) w = Math.max(w, wide(g, Face.BODY, 7.6f, s));
			h = 17 + text.size() * 10;
			for (Story.Step s : goal.steps()) {
				List<String> l = wrap(g, s.text(), MAX - 12);
				rows.add(l);
				for (String q : l) w = Math.max(w, wide(g, Face.BODY, 7.6f, q) + 12);
				h += l.size() * 10 + 1;
			}
			w += PAD * 2 + 1; h += rows.isEmpty() ? text.isEmpty() ? 0 : 2 : 4;
		}

		private List<String> wrap(Gfx g, String s, float max) {
			List<String> out = new ArrayList<>();
			String now = "";
			for (String word : s.split(" ")) {
				String t = now.isEmpty() ? word : now + " " + word;
				if (!now.isEmpty() && wide(g, Face.BODY, 7.6f, t) > max) { out.add(now); now = word; } else now = t;
			}
			if (!now.isEmpty()) out.add(now);
			return out;
		}

		@Override public void paint(Gfx g, boolean sample) {
			float age = (System.nanoTime() - Story.goalFrom()) / 1e9f, fresh = sample ? 0 : Math.max(0, 1 - age / 3);
			panel(g, 0, 0, w, h);
			if (fresh > 0 && style.i == 0) g.gemLine(0, 0, w, h, 4.5f, Gfx.GEM, 1, Pal.alpha(goal.color(), fresh));
			g.iconC("scroll-text", PAD + 4, 8.8f, 8.5f, goal.color());
			put(g, Face.DISPLAY, 9, goal.title(), PAD + 12.5f, 5.8f, ink.get());
			if (!dist.isEmpty()) put(g, Face.DISPLAY, 7, dist, w - PAD - wide(g, Face.DISPLAY, 7, dist), 6.6f, goal.color());
			float y = 18;
			for (String s : text) { put(g, Face.BODY, 7.6f, s, PAD, y, label.get()); y += 10; }
			if (!rows.isEmpty()) y += 1;
			for (int i = 0; i < rows.size(); i++) {
				boolean done = goal.steps().get(i).done();
				if (done) g.iconC("check", PAD + 3.4f, y + 2.8f, 7.5f, Pal.GOOD);
				else g.turned(false, PAD + 3.4f, y + 2.8f, 4.2f, 4.2f, (float) Math.PI / 4, 0.6f, Gfx.ALL, Pal.alpha(goal.color(), 0.9f), Pal.alpha(goal.color(), 0.55f));
				for (String s : rows.get(i)) { put(g, Face.BODY, 7.6f, s, PAD + 12, y, done ? Pal.MUTED : ink.get()); y += 10; }
				y += 1;
			}
		}
	}
}
