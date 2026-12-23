package dev.hollow.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hollow.Hollow;
import dev.hollow.Theme;
import dev.hollow.cafe.Cafe;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Crystals;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Mark;
import dev.hollow.gfx.Pal;
import dev.hollow.hud.HudModule;
import dev.hollow.module.Module;
import dev.hollow.module.Modules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;

/** Hollow's main window: a slab of rock, cut open. */
public final class MenuPage implements HScreen.Host {
	private enum Nav {
		MODULES("Modules", "layout-grid"), PROFILES("Profiles", "layers"), PLACES("Waypoints", "map-pin"), CAFE("Potato's Cafe", "coffee"), MODS("Installed mods", "package"), CLIENT("Client", "settings-2");
		final String title, icon;
		Nav(String title, String icon) { this.title = title; this.icon = icon; }
	}

	private static Nav nav = Nav.MODULES;
	private static int tab;
	private static String search = "";
	private static final String[] TABS = {"All", "HUD", "PvP", "Visuals", "Chat", "Utility"};
	private static final Ui.Scroll GRID = new Ui.Scroll();

	private final Ui.Scroll panelScroll = new Ui.Scroll(), pageScroll = new Ui.Scroll();
	private final Controls controls = new Controls();
	private final PlacesPage places = new PlacesPage();
	private @Nullable Module open, shown;
	private String newProfile = "";
	private @Nullable String sure;
	private float age;

	public MenuPage() {}
	private static @Nullable Module ask;
	/** Opens with the settings of one feature. */
	public static void show(Module m) { nav = Nav.MODULES; ask = m; }
	public static void jumpTo(String page) { for (Nav n : Nav.values()) if (n.name().equalsIgnoreCase(page)) nav = n; }

	@Override public boolean key(Ui ui, KeyEvent e) {
		if (e.isEscape() && open != null) { open = null; return true; }
		if (InputConstants.getKey(e).getName().equals(Theme.OPEN.key)) { Mc.screen().onClose(); return true; }
		return false;
	}

	@Override public void closed() { Modules.save(); Skin.sync(); }

	@Override public void draw(Gfx g, Ui ui) {
		age += ui.dt * Theme.speed();
		float in = 1 - (float) Math.pow(1 - Math.min(1, age * 4.2f), 3), W = Math.min(920, ui.w - 70), H = Math.min(512, ui.h - 56), x = (ui.w - W) / 2, y = (ui.h - H) / 2;
		if (Mc.level() != null) g.rect(0, 0, ui.w, ui.h, Pal.alpha(0xFF0A0516, 0.42f * in));
		if (ask != null) { open = ask; ask = null; panelScroll.to = panelScroll.pos = 0; }
		ui.typeInto = nav == Nav.MODULES && open == null ? "search" : null;
		g.push();
		g.fade(in);
		g.scaleAt(0.965f + 0.035f * in, ui.w / 2, ui.h / 2);
		frame(g, ui, x, y, W, H);
		side(g, ui, x, y, 172, H);
		float cx = x + 172, cw = W - 172;
		switch (nav) {
			case MODULES -> modules(g, ui, cx, y, cw, H);
			case PROFILES -> profiles(g, ui, cx, y, cw, H);
			case PLACES -> places.draw(g, ui, cx, title(g, "Waypoints", "Places worth finding again. Every world and server has its own.", cx, y), cw, H - 80);
			case CAFE -> cafe(g, ui, cx, y, cw, H);
			case MODS -> mods(g, ui, cx, y, cw, H);
			case CLIENT -> client(g, ui, cx, y, cw, H);
		}
		g.pop();
	}

	/** The slab: crystals growing out of both cut corners, and thin bands along the edge like the rim of a geode. */
	private void frame(Gfx g, Ui ui, float x, float y, float w, float h) {
		float cut = 26, grow = Math.min(1, age * 1.5f), sway = (float) Math.sin(ui.time * 0.7f) * 0.5f + 0.5f;
		g.orb(x + 14, y + 14, 120, 2, Pal.alpha(Pal.GLOW, 0.26f + 0.06f * sway));
		g.orb(x + w - 14, y + h - 14, 150, 2, Pal.alpha(Pal.GLOW, 0.30f + 0.06f * sway));
		Crystals.cluster(g, x + 15, y + 15, (float) Math.toRadians(-135), 52, 9, 21, 0.62f, grow, 1);
		Crystals.cluster(g, x + w - 15, y + h - 15, (float) Math.toRadians(45), 64, 11, 5, 0.62f, grow, 1);
		g.gemShadow(x, y, w, h, cut, Gfx.GEM, 44, 0x99050210);
		g.gem(x, y, w, h, cut, Gfx.GEM, 0xFA1D1136, 0xFA150C29, 0xFA0F081E, 0xFA130A25);
		g.orb(x + w * 0.62f, y - 30, w * 0.55f, 190, 1.6f, Pal.alpha(Pal.GLOW, 0.10f));
		g.gemLineV(x, y, w, h, cut, Gfx.GEM, 1.5f, 0xFF9474CE, 0xFF5B3E96);
		g.gemLine(x + 3, y + 3, w - 6, h - 6, cut - 1.2f, Gfx.GEM, 1, 0x4DCFA0F3);
		g.gemLine(x + 6, y + 6, w - 12, h - 12, cut - 2.4f, Gfx.GEM, 1, 0x667A3DFF);
		g.gemLine(x + 8.5f, y + 8.5f, w - 17, h - 17, cut - 3.4f, Gfx.GEM, 1, 0x33CFA0F3);
	}

	private void side(Gfx g, Ui ui, float x, float y, float w, float h) {
		Mark.word(g, x + 26, y + 30, 118 / Mark.RATIO, ui.time, Math.min(1, age * 1.3f));
		g.rectV(x + w, y + 22, 1, h - 44, 0x003A2863, Pal.LINE);
		float by = y + 76;
		for (Nav n : Nav.values()) {
			float a = ui.hover("nav" + n, x + 16, by, w - 28, 34), t = ui.ease("nav" + n + "~t", n == nav ? 1 : 0, 16);
			if (ui.press("nav" + n, x + 16, by, w - 28, 34) && nav != n) { nav = n; open = null; pageScroll.to = pageScroll.pos = 0; sure = null; ui.sound(1.05f + n.ordinal() * 0.07f); }
			boolean warm = n == Nav.CAFE;
			int light = warm ? Pal.WARM : Pal.SOFT;
			if (a > 0 || t > 0) g.gem(x + 16, by, w - 28, 34, 8, Gfx.GEM, Pal.alpha(warm ? 0xFFB06A3A : 0xFF7A45E0, 0.34f * t + 0.10f * a), Pal.alpha(0xFF7A45E0, 0.10f * t + 0.05f * a), Pal.alpha(0xFF7A45E0, 0.05f * t), Pal.alpha(warm ? 0xFFB06A3A : 0xFF7A45E0, 0.22f * t + 0.07f * a));
			if (t > 0) {
				g.gemLine(x + 16, by, w - 28, 34, 8, Gfx.GEM, 1, Pal.alpha(light, 0.38f * t));
				g.gem(x + 13, by + 17 - 9 * t, 3, 18 * t, 1.5f, light);
			}
			g.iconC(n.icon, x + 34, by + 17, 15, Pal.mix(Pal.mix(Pal.MUTED, Pal.BODY, a), light, t));
			g.textM(Face.DISPLAY, 12, n.title, x + 50, by + 17, Pal.mix(Pal.mix(0xFFB9A8DE, Pal.BRIGHT, a), 0xFFFFFFFF, t));
			by += 38;
		}
		if (ui.primary("edithud", "move", "Edit HUD", x + 16, y + h - 62, w - 28, 36)) Mc.open(new HScreen("Edit HUD", new EditorPage(), Mc.screen()));
	}

	// ---------------------------------------------------------------- modules
	private static boolean matches(Module m) {
		if (tab > 0 && m.cat != Module.Cat.values()[tab - 1]) return false;
		if (search.isBlank()) return true;
		String all = (m.name + " " + m.about + " " + m.cat.title).toLowerCase(Locale.ROOT);
		for (String s : search.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!all.contains(s)) return false;
		return true;
	}

	private void modules(Gfx g, Ui ui, float x, float y, float w, float h) {
		float px = x + 20, top = y + 24;
		int t = ui.tabs("tab", TABS, tab, px, top, 26, 11);
		if (t >= 0) { tab = t; GRID.to = 0; }
		String s = ui.field("search", "search", "Search", search, x + w - 24 - 168, top, 168, 26);
		if (!s.equals(search)) { search = s; GRID.to = 0; if (!s.isBlank()) tab = 0; }

		float gy = y + 64, gh = h - 64 - 18, gw = w - 20 - 18;
		List<Module> list = new ArrayList<>();
		for (Module m : Modules.ALL) if (matches(m)) list.add(m);
		int cols = Math.max(2, Math.round((gw - 8) / 232));
		float cw = (gw - 8 - (cols - 1) * 8) / cols, ch = 74;
		ui.beginScroll(GRID, "grid", px - 4, gy, gw + 8, gh);
		for (int i = 0; i < list.size(); i++) {
			float bx = px + (i % cols) * (cw + 8), by = gy + 5 + (i / cols) * (ch + 8);
			if (!g.visible(bx - 12, by - 12, cw + 24, ch + 24)) continue;
			card(g, ui, list.get(i), bx, by, cw, ch);
		}
		float content = 10 + ((list.size() + cols - 1) / cols) * (ch + 8);
		ui.endScroll(GRID, "grid", px - 4, gy, gw + 14, gh, content);
		if (list.isEmpty()) {
			g.iconC("search", x + w / 2, y + h / 2 - 16, 26, Pal.EDGE);
			g.textCM(Face.DISPLAY, 14, "Nothing called \"" + g.fit(Face.DISPLAY, 14, search, 200) + "\"", x + w / 2, y + h / 2 + 14, Pal.MUTED);
		}
		// lists fade out at the edges instead of being chopped off
		if (GRID.pos > 1) g.rectV(px - 4, gy, gw + 4, 14, 0xF0170D2C, 0x00170D2C);
		if (GRID.pos < GRID.max - 1) g.rectV(px - 4, gy + gh - 18, gw + 4, 18, 0x00110922, 0xF0110922);
		settings(g, ui, x, y, w, h);
	}

	private void card(Gfx g, Ui ui, Module m, float x, float y, float w, float h) {
		String id = "m:" + m.id;
		boolean barred = m.blockedBy != null || m.handledBy != null;
		float tx = x + w - 42, ty = y + 12;
		boolean gear = ui.over(x + w - 30, y + h - 28, 24, 24), sw = ui.over(tx, ty, 30, 16);
		float a = ui.hover(id, x, y, w, h), on = ui.ease(id + "~on", m.wanted() && !barred ? 1 : 0, 11), chosen = ui.ease(id + "~o", open == m ? 1 : 0, 14);
		if (on > 0.01f) g.gemGlow(x, y, w, h, 10, Gfx.GEM, 10, Pal.alpha(Pal.GLOW, 0.17f * on));
		// off: plain rock. on: lit from the inside, brightest at the lower left
		int dark = Pal.mix(0xFF1B1131, 0xFF22163E, a), low = Pal.mix(0xFF150C27, 0xFF1A1031, a);
		g.gem(x, y, w, h, 10, Gfx.GEM, Pal.mix(dark, 0xFF35206A, on), Pal.mix(dark, 0xFF27174B, on), Pal.mix(low, 0xFF1D1138, on), Pal.mix(low, 0xFF4A2A93, on));
		if (on > 0.01f) {
			g.push();
			g.clip(x, y, w, h);
			g.orb(x + 26, y + h - 4, w * 0.44f, h * 0.9f, 1.8f, Pal.alpha(0xFF9A5CFF, 0.30f * on));
			g.pop();
		}
		int edge = Pal.mix(Pal.mix(Pal.LINE, Pal.EDGE, a), Pal.ACCENT, on);
		g.gemLineV(x, y, w, h, 10, Gfx.GEM, 1, Pal.mix(edge, Pal.SHINE, 0.35f * on), edge);
		if (chosen > 0) g.gemLine(x - 2, y - 2, w + 4, h + 4, 11, Gfx.GEM, 1.5f, Pal.alpha(Pal.SHINE, chosen));
		g.gem(x + 11, y + 11, 28, 28, 7, Pal.mix(0xFF241742, 0xFF8650F0, on));
		g.gemLine(x + 11, y + 11, 28, 28, 7, Gfx.GEM, 1, Pal.mix(Pal.LINE, 0xFFC79BFF, on));
		g.iconC(m.icon, x + 25, y + 25, 15, Pal.mix(Pal.mix(Pal.MUTED, Pal.BODY, a), 0xFFFFFFFF, on));
		g.text(Face.DISPLAY, 12.5f, g.fit(Face.DISPLAY, 12.5f, m.name, w - 48 - 48), x + 48, y + 14, barred ? Pal.MUTED : Pal.BRIGHT);
		String about = m.blockedBy != null ? "Not allowed on " + m.blockedBy : m.handledBy != null ? m.handledBy + " does this already" : m.about;
		List<String> lines = ui.wrap(Face.BODY, 9.5f, about, w - 48 - 34);
		for (int i = 0; i < Math.min(2, lines.size()); i++) g.text(Face.BODY, 9.5f, i == 1 && lines.size() > 2 ? g.fit(Face.BODY, 9.5f, lines.get(1) + " " + lines.get(2), w - 48 - 34) : lines.get(i), x + 48, y + 33 + i * 13, barred ? Pal.fade(Pal.WARN, 0.8f) : Pal.mix(Pal.MUTED, 0xFFC9B8EC, on * 0.7f));
		if (lines.size() > 2 && a > 0.9f && !gear && !sw) ui.tip(about);
		if (!m.settings.isEmpty() || m.key != null) {
			g.push();
			g.fade(0.45f + 0.55f * a);
			if (ui.icon(id + "gear", "sliders-horizontal", x + w - 30, y + h - 28, 22, null)) { open = open == m ? null : m; panelScroll.to = panelScroll.pos = 0; }
			g.pop();
		}
		if (barred) g.iconC("lock", x + w - 26, y + 20, 13, Pal.MUTED);
		else if (ui.toggle(id + "sw", tx, ty, m.wanted(), m.name)) m.set(!m.wanted());
		if (ui.clicked(x, y, w, h, 1)) { open = open == m ? null : m; panelScroll.to = panelScroll.pos = 0; ui.sound(1.2f); }
		else if (!barred && ui.press(id, x, y, w, h)) { m.set(!m.wanted()); ui.sound(m.wanted() ? 1.5f : 0.8f); }
	}

	/** Slides in from the right with everything there is to change about one module. */
	private void settings(Gfx g, Ui ui, float x, float y, float w, float h) {
		if (open != null) shown = open;
		float t = ui.ease("panel", open != null ? 1 : 0, 15);
		if (t < 0.01f || shown == null) return;
		Module m = shown;
		float pw = 292, px = x + w - 10 - pw * t, py = y + 10, ph = h - 20;
		g.push();
		g.clip(x, y, w - 9.5f, h);
		g.rectH(px - 40, py, 40, ph, 0x00080412, Pal.alpha(0xFF080412, 0.55f * t));
		if (open != null) ui.cover(px, py, pw, ph);
		g.gem(px, py, pw, ph, 22, Gfx.BR, 0xFF1E1239, 0xFF1E1239, 0xFF130A25, 0xFF130A25);
		g.rectV(px, py, 1, ph, Pal.EDGE, Pal.LINE);
		g.orb(px + 40, py + 20, 150, 90, 2, Pal.alpha(Pal.GLOW, 0.22f));
		g.gem(px + 16, py + 16, 32, 32, 8, 0xFF8650F0);
		g.gemLine(px + 16, py + 16, 32, 32, 8, Gfx.GEM, 1, 0xFFC79BFF);
		g.iconC(m.icon, px + 32, py + 32, 17, 0xFFFFFFFF);
		g.textM(Face.DISPLAY, 15, g.fit(Face.DISPLAY, 15, m.name, pw - 58 - 74), px + 58, py + 32, Pal.BRIGHT);
		if (m.blockedBy == null && m.handledBy == null && ui.toggle("panelsw", px + pw - 72, py + 24, m.wanted(), m.name)) m.set(!m.wanted());
		if (ui.icon("panelx", "x", px + pw - 36, py + 21, 22, "Close")) open = null;
		float ty = ui.paragraph(Face.BODY, 10.5f, m.about, px + 18, py + 60, pw - 36, 14.5f, Pal.MUTED) + 6;
		g.rectH(px + 18, ty, pw - 36, 1, Pal.LINE, 0x003A2863);
		float show = m.previewHeight();
		if (show > 0) {
			g.gem(px + 18, ty + 9, pw - 36, show, 8, 0xFF2E2350, 0xFF3B2A60, 0xFF1D1436, 0xFF241A42);
			g.gemLine(px + 18, ty + 9, pw - 36, show, 8, Gfx.GEM, 1, Pal.LINE);
			g.push();
			g.clip(px + 18, ty + 9, pw - 36, show);
			m.preview(g, px + 18, ty + 9, pw - 36, show);
			g.pop();
			ty += show + 14;
		}
		float ly = ty + 5, lh = py + ph - ly - 42;
		ui.beginScroll(panelScroll, "panelscroll", px + 8, ly, pw - 12, lh);
		float cy = ly + 3;
		if (m.key != null) cy += controls.draw(ui, m.id + ".", List.of(m.key), px + 18, cy, pw - 40);
		cy += controls.draw(ui, m.id + ".", m.ordered(), px + 18, cy, pw - 40);
		ui.endScroll(panelScroll, "panelscroll", px + 8, ly, pw - 14, lh, cy - ly + 6);
		if (m instanceof HudModule hud) {
			if (ui.button("panelmove", "move", "Move it", px + 16, py + ph - 38, (pw - 40) / 2, 27)) { m.set(true); Mc.open(new HScreen("Edit HUD", new EditorPage(hud), Mc.screen())); }
			if (ui.button("panelreset", "rotate-ccw", "Reset", px + 24 + (pw - 40) / 2, py + ph - 38, (pw - 40) / 2, 27)) m.reset();
		} else if (ui.button("panelreset", "rotate-ccw", "Reset", px + 16, py + ph - 38, pw - 32 - 16, 27)) m.reset();
		ui.uncover();
		g.pop();
	}

	// ---------------------------------------------------------------- the other pages
	private float title(Gfx g, String s, String sub, float x, float y) {
		g.text(Face.DISPLAY, 19, s, x + 26, y + 30, Pal.BRIGHT);
		g.text(Face.BODY, 11, sub, x + 26, y + 54, Pal.MUTED);
		return y + 80;
	}

	private void profiles(Gfx g, Ui ui, float x, float y, float w, float h) {
		float cy = title(g, "Profiles", "Different set-ups for different games. Everything you change is saved in the one that is lit.", x, y), px = x + 26, pw = w - 52;
		newProfile = ui.field("newprofile", "plus", "Name for a copy of this set-up", newProfile, px, cy, pw - 88, 30);
		if ((ui.button("addprofile", null, "Create", px + pw - 80, cy, 80, 30) || ui.submitted() && ui.typing("newprofile")) && !newProfile.isBlank()) {
			Modules.create(newProfile.trim());
			newProfile = "";
			ui.stopTyping();
		}
		cy += 42;
		List<String> all = Modules.profiles();
		float lh = y + h - 20 - cy;
		ui.beginScroll(pageScroll, "profiles", px - 6, cy, pw + 12, lh);
		float ry = cy + 4;
		for (String p : all) {
			boolean now = p.equals(Modules.profile());
			String id = "p:" + p;
			float a = ui.hover(id, px, ry, pw, 44), t = ui.ease(id + "~t", now ? 1 : 0, 14);
			g.gem(px, ry, pw, 44, 9, Gfx.GEM, Pal.mix(Pal.mix(0xFF1B1131, 0xFF22163E, a), 0xFF35206A, t), Pal.mix(0xFF1A1030, 0xFF24154A, t), Pal.mix(0xFF150C27, 0xFF1D1138, t), Pal.mix(0xFF150C27, 0xFF4A2A93, t));
			g.gemLine(px, ry, pw, 44, 9, Gfx.GEM, 1, Pal.mix(Pal.mix(Pal.LINE, Pal.EDGE, a), Pal.ACCENT, t));
			g.iconC(now ? "circle-check" : "layers", px + 24, ry + 22, 16, Pal.mix(Pal.MUTED, Pal.SHINE, t));
			g.textM(Face.DISPLAY, 13, g.fit(Face.DISPLAY, 13, p, pw - 200), px + 44, ry + 22, Pal.BRIGHT);
			if (now) g.textRM(Face.BODY, 10.5f, "In use", px + pw - 18, ry + 22, Pal.SOFT);
			else if (p.equals(sure)) {
				g.textRM(Face.BODY, 10.5f, "Delete for good?", px + pw - 134, ry + 22, Pal.WARN);
				if (ui.button("yes" + p, null, "Delete", px + pw - 126, ry + 9, 58, 26, Pal.BAD)) { Modules.delete(p); sure = null; }
				if (ui.button("no" + p, null, "Keep", px + pw - 62, ry + 9, 50, 26)) sure = null;
			} else if (ui.icon("del" + p, "trash-2", px + pw - 36, ry + 11, 22, "Delete")) sure = p;
			if (ui.press(id, px, ry, pw, 44) && !now) { Modules.use(p); sure = null; ui.sound(1.4f); }
			ry += 52;
		}
		ui.endScroll(pageScroll, "profiles", px - 6, cy, pw + 16, lh, ry - cy);
	}

	private void client(Gfx g, Ui ui, float x, float y, float w, float h) {
		float cy = title(g, "Client", "How Hollow itself looks, sounds and moves.", x, y), px = x + 26, pw = Math.min(420, w - 52), lh = y + h - 20 - cy;
		ui.beginScroll(pageScroll, "client", px - 6, cy, w - 40, lh);
		float used = controls.draw(ui, "client.", Theme.ALL, px, cy, pw);
		ui.endScroll(pageScroll, "client", px - 6, cy, w - 36, lh, used + 10);
	}

	private void cafe(Gfx g, Ui ui, float x, float y, float w, float h) {
		CafePanel.draw(g, ui, controls, x, y, w, h);
	}

	private static @Nullable List<ModContainer> installed;
	private static String modSearch = "";

	private void mods(Gfx g, Ui ui, float x, float y, float w, float h) {
		if (installed == null) {
			installed = new ArrayList<>(FabricLoader.getInstance().getAllMods().stream().filter(m -> m.getContainingMod().isEmpty() && !m.getMetadata().getType().equals("builtin")).toList());
			installed.sort((a, b) -> a.getMetadata().getName().compareToIgnoreCase(b.getMetadata().getName()));
		}
		float cy = title(g, "Installed mods", "Add, update or remove them in the Hollow launcher.", x, y), px = x + 26, pw = w - 52;
		modSearch = ui.field("modsearch", "search", "Search", modSearch, x + w - 26 - 168, y + 26, 168, 26);
		float lh = y + h - 20 - cy;
		ui.beginScroll(pageScroll, "mods", px - 6, cy, pw + 12, lh);
		float ry = cy;
		String q = modSearch.toLowerCase(Locale.ROOT).trim();
		for (ModContainer m : installed) {
			var d = m.getMetadata();
			if (!q.isEmpty() && !d.getName().toLowerCase(Locale.ROOT).contains(q) && !d.getId().contains(q)) continue;
			if (g.visible(px, ry, pw, 42)) {
				float a = ui.ease("i:" + d.getId(), ui.over(px, ry, pw, 40) ? 1 : 0, 16);
				g.gem(px, ry, pw, 40, 8, Pal.mix(0xFF1B1131, 0xFF251843, a));
				g.gemLine(px, ry, pw, 40, 8, Gfx.GEM, 1, Pal.mix(Pal.LINE, Pal.EDGE, a));
				boolean own = d.getId().equals(Hollow.ID);
				g.iconC(own ? "gem" : "package", px + 21, ry + 20, 15, own ? Pal.SHINE : Pal.ACCENT);
				float tw = g.textM(Face.DISPLAY, 12, g.fit(Face.DISPLAY, 12, d.getName(), 190), px + 40, ry + 13.5f, Pal.BRIGHT);
				g.textM(Face.BODY, 9.5f, g.fit(Face.BODY, 9.5f, d.getVersion().getFriendlyString(), 130), px + 48 + tw, ry + 14, Pal.SOFT);
				g.textM(Face.BODY, 9.5f, g.fit(Face.BODY, 9.5f, d.getDescription().replaceAll("\\s+", " "), pw - 56), px + 40, ry + 28, Pal.MUTED);
			}
			ry += 46;
		}
		ui.endScroll(pageScroll, "mods", px - 6, cy, pw + 16, lh, ry - cy);
	}
}
