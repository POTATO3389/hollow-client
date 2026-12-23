package dev.hollow.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.hollow.Hollow;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.hud.HudModule;
import dev.hollow.module.Modules;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;

/** Drag everything on screen where you want it. */
public final class EditorPage implements HScreen.Host {
	private static boolean snap = true;

	private final Controls controls = new Controls();
	private final Ui.Scroll panel = new Ui.Scroll(), adding = new Ui.Scroll();
	private @Nullable HudModule picked, shown;
	private boolean settings, add;
	private float grabX, grabY, grabScale, grabW, age;
	/** Lines the dragged thing is stuck to, in GUI units. */
	private float lineX = Float.NaN, lineY = Float.NaN;

	public EditorPage() {}
	public EditorPage(HudModule m) { picked = m; }

	@Override public boolean hidesHud() { return true; }
	@Override public boolean blur() { return false; }
	@Override public void closed() { Modules.save(); }

	@Override public boolean key(Ui ui, KeyEvent e) {
		if (e.isEscape() && (settings || add)) { settings = add = false; return true; }
		if (picked == null) return false;
		String k = InputConstants.getKey(e).getName();
		float step = e.hasShiftDown() ? 5 : 1, dx = k.equals("key.keyboard.left") ? -step : k.equals("key.keyboard.right") ? step : 0, dy = k.equals("key.keyboard.up") ? -step : k.equals("key.keyboard.down") ? step : 0;
		if (dx != 0 || dy != 0) { picked.x += dx; picked.y += dy; Modules.dirty(); return true; }
		if (k.equals("key.keyboard.delete") || k.equals("key.keyboard.backspace")) { picked.set(false); picked = null; settings = false; return true; }
		return false;
	}

	@Override public void draw(Gfx g, Ui ui) {
		age += ui.dt;
		float in = Math.min(1, age * 5), u = ui.unit(), sw = ui.w * u, sh = ui.h * u;
		g.rect(0, 0, ui.w, ui.h, Pal.alpha(0xFF0A0516, 0.45f * in));
		// everything below is in the game's own GUI units, exactly like while playing
		g.push();
		g.scale(1 / u);
		grid(g, sw, sh, in);
		HudModule over = null;
		HudModule.queue(Modules.HUD, g, true);
		for (HudModule m : Modules.HUD) if (m.wanted()) Hollow.draw(g, m, sw, sh, true);
		for (int i = Modules.HUD.size() - 1; i >= 0; i--) {
			HudModule m = Modules.HUD.get(i);
			if (!m.wanted()) continue;
			float x = m.left(sw), y = m.top(sh), w = m.w * m.scale.v, h = m.h * m.scale.v;
			if (over == null && (ui.held() == null || ui.dragging("hud:" + m.id)) && ui.over(x - 2, y - 2, w + 4, h + 4)) over = m;
		}
		if (picked != null && !picked.wanted()) { picked = null; settings = false; }
		if (picked != null) handle(g, ui, picked, sw, sh);
		if (over != null) {
			float x = over.left(sw), y = over.top(sh), w = over.w * over.scale.v, h = over.h * over.scale.v;
			ui.cursor(CursorTypes.RESIZE_ALL);
			if (ui.clicked(x - 2, y - 2, w + 4, h + 4, 1)) { picked = over; settings = true; add = false; ui.sound(1.2f); }
			float wheel = ui.wheel(x - 2, y - 2, w + 4, h + 4);
			if (wheel != 0) over.scale.set(over.scale.v + Math.signum(wheel) * 0.05f);
		}
		lineX = lineY = Float.NaN;
		for (int i = Modules.HUD.size() - 1; i >= 0; i--) {
			HudModule m = Modules.HUD.get(i);
			if (m.wanted()) move(g, ui, m, sw, sh);
		}
		outlines(g, ui, over, sw, sh);
		if (!Float.isNaN(lineX)) g.rect(lineX - 0.25f, 0, 0.5f, sh, Pal.alpha(Pal.SHINE, 0.85f));
		if (!Float.isNaN(lineY)) g.rect(0, lineY - 0.25f, sw, 0.5f, Pal.alpha(Pal.SHINE, 0.85f));
		g.pop();
		inspector(g, ui);
		bar(g, ui, in);
		if (ui.clickedAnywhere()) { picked = null; settings = add = false; }
	}

	private static void grid(Gfx g, float sw, float sh, float in) {
		int c = Pal.alpha(Pal.SOFT, 0.10f * in);
		g.rect(sw / 2 - 0.25f, 0, 0.5f, sh, Pal.alpha(Pal.SOFT, 0.20f * in));
		g.rect(0, sh / 2 - 0.25f, sw, 0.5f, Pal.alpha(Pal.SOFT, 0.20f * in));
		for (int i = 1; i < 3; i++) {
			g.rect(sw * i / 3 - 0.25f, 0, 0.5f, sh, c);
			g.rect(0, sh * i / 3 - 0.25f, sw, 0.5f, c);
		}
	}

	private void move(Gfx g, Ui ui, HudModule m, float sw, float sh) {
		float w = m.w * m.scale.v, h = m.h * m.scale.v, x = m.left(sw), y = m.top(sh);
		String id = "hud:" + m.id;
		boolean was = ui.dragging(id);
		if (!ui.drag(id, x - 2, y - 2, w + 4, h + 4)) return;
		if (!was) {
			picked = m;
			grabX = ui.localX() - x;
			grabY = ui.localY() - y;
			ui.sound(1.1f);
			return;
		}
		float nx = ui.localX() - grabX, ny = ui.localY() - grabY;
		if (snap) {
			float[] xs = new float[Modules.HUD.size() * 3 + 5], ys = new float[xs.length];
			int nxs = 0, nys = 0;
			for (float v : new float[] {4, sw / 2, sw - 4}) xs[nxs++] = v;
			for (float v : new float[] {4, sh / 2, sh - 4}) ys[nys++] = v;
			for (HudModule o : Modules.HUD) {
				if (o == m || !o.wanted()) continue;
				float ox = o.left(sw), oy = o.top(sh), ow = o.w * o.scale.v, oh = o.h * o.scale.v;
				xs[nxs++] = ox; xs[nxs++] = ox + ow / 2; xs[nxs++] = ox + ow;
				ys[nys++] = oy; ys[nys++] = oy + oh / 2; ys[nys++] = oy + oh;
			}
			float[] sx = stick(nx, w, xs, nxs), sy = stick(ny, h, ys, nys);
			nx = sx[0]; lineX = sx[1];
			ny = sy[0]; lineY = sy[1];
		}
		m.place(Math.max(0, Math.min(sw - w, nx)), Math.max(0, Math.min(sh - h, ny)), sw, sh);
		Modules.dirty();
	}

	/** Finds the closest line for the start, middle or end of something. Returns the new position and the line. */
	private static float[] stick(float p, float size, float[] to, int n) {
		float best = 3.2f, out = p, line = Float.NaN;
		for (int i = 0; i < n; i++) for (int k = 0; k < 3; k++) {
			float d = to[i] - (p + size * k / 2);
			if (Math.abs(d) < best) { best = Math.abs(d); out = p + d; line = to[i]; }
		}
		return new float[] {out, line};
	}

	/** The square at the corner that changes the size. */
	private void handle(Gfx g, Ui ui, HudModule m, float sw, float sh) {
		float w = m.w * m.scale.v, h = m.h * m.scale.v, x = m.left(sw), y = m.top(sh);
		boolean right = m.ax < 0.75f, low = m.ay < 0.75f;
		float hx = right ? x + w + 2 : x - 2, hy = low ? y + h + 2 : y - 2;
		boolean was = ui.dragging("size");
		if (ui.over(hx - 4, hy - 4, 8, 8) || was) ui.cursor(CursorTypes.RESIZE_EW);
		if (!ui.drag("size", hx - 4, hy - 4, 8, 8)) return;
		if (!was) { grabScale = m.scale.v; grabW = Math.max(4, Math.abs(ui.localX() - (right ? x : x + w))); return; }
		m.scale.set(grabScale * Math.max(0.1f, right ? ui.localX() - x : x + w - ui.localX()) / grabW);
	}

	private void outlines(Gfx g, Ui ui, @Nullable HudModule over, float sw, float sh) {
		for (HudModule m : Modules.HUD) {
			if (!m.wanted()) continue;
			float a = ui.ease("o:" + m.id, m == over || m == picked ? 1 : 0, 18), t = ui.ease("s:" + m.id, m == picked ? 1 : 0, 18);
			float x = m.left(sw) - 2, y = m.top(sh) - 2, w = m.w * m.scale.v + 4, h = m.h * m.scale.v + 4;
			g.gemLine(x, y, w, h, 4, Gfx.GEM, 1 + 0.5f * t, Pal.mix(Pal.alpha(Pal.SOFT, 0.28f + 0.5f * a), Pal.SHINE, t));
			if (t > 0.05f) {
				float hx = m.ax < 0.75f ? x + w : x, hy = m.ay < 0.75f ? y + h : y;
				g.gem(hx - 2.5f * t, hy - 2.5f * t, 5 * t, 5 * t, 1.4f, Pal.SHINE);
			}
			if (a > 0.05f) {
				float tw = g.width(Face.DISPLAY, 6.5f, m.name), ty = y > 13 ? y - 10.5f : y + h + 2;
				float tx = Math.max(1, Math.min(sw - tw - 9, x));
				g.push();
				g.fade(a);
				g.gem(tx, ty, tw + 8, 9, 2.5f, 0xE6120A21);
				g.textM(Face.DISPLAY, 6.5f, m.name, tx + 4, ty + 4.5f, Pal.BRIGHT);
				g.pop();
			}
		}
	}

	/** Settings of the picked element, on the side where it is not in the way. */
	private void inspector(Gfx g, Ui ui) {
		if (picked != null) shown = picked;
		float t = ui.ease("insp", settings && picked != null ? 1 : 0, 15);
		if (t < 0.01f || shown == null) return;
		HudModule m = shown;
		float w = 276, h = Math.min(430, ui.h - 90), y = (ui.h - h) / 2 - 14;
		boolean left = m.left(ui.w * ui.unit()) + m.w * m.scale.v / 2 > ui.w * ui.unit() * 0.55f;
		float x = left ? 18 - (1 - t) * 40 : ui.w - w - 18 + (1 - t) * 40;
		g.push();
		g.fade(t);
		if (settings) ui.cover(x, y, w, h);
		g.gemShadow(x, y, w, h, 14, Gfx.GEM, 26, 0x99050210);
		g.gem(x, y, w, h, 14, Gfx.GEM, 0xF81E1239, 0xF81E1239, 0xF8130A25, 0xF8130A25);
		g.gemLineV(x, y, w, h, 14, Gfx.GEM, 1, 0xFF8262BE, Pal.EDGE);
		g.iconC(m.icon, x + 28, y + 27, 16, Pal.SOFT);
		g.textM(Face.DISPLAY, 14, g.fit(Face.DISPLAY, 14, m.name, w - 90), x + 44, y + 27, Pal.BRIGHT);
		if (ui.icon("inspx", "x", x + w - 36, y + 16, 22, "Close")) settings = false;
		float ly = y + 48, lh = h - 48 - 46;
		ui.beginScroll(panel, "inspscroll", x + 8, ly, w - 12, lh);
		float used = controls.draw(ui, m.id + ".", m.ordered(), x + 18, ly + 2, w - 40);
		ui.endScroll(panel, "inspscroll", x + 8, ly, w - 14, lh, used + 8);
		float half = (w - 40) / 2;
		if (ui.button("insphide", "eye-off", "Hide", x + 16, y + h - 39, half, 27)) { m.set(false); settings = false; }
		if (ui.button("inspreset", "rotate-ccw", "Reset", x + 24 + half, y + h - 39, half, 27)) m.reset();
		if (ui.over(x, y, w, h)) ui.eat();
		ui.uncover();
		g.pop();
	}

	private void bar(Gfx g, Ui ui, float in) {
		float w = 424, h = 46, x = (ui.w - w) / 2, y = ui.h - h - 16 + (1 - in) * 30;
		g.push();
		g.fade(in);
		if (add) list(g, ui, x, y);
		g.gemShadow(x, y, w, h, 12, Gfx.GEM, 22, 0x99050210);
		g.gemV(x, y, w, h, 12, Gfx.GEM, 0xF8241643, 0xF8150C29);
		g.gemLineV(x, y, w, h, 12, Gfx.GEM, 1, 0xFF8262BE, Pal.EDGE);
		if (ui.button("add", add ? "x" : "plus", add ? "Close" : "Add", x + 9, y + 8, 88, 30)) { add = !add; settings = false; }
		if (ui.button("snap", "magnet", snap ? "Snap on" : "Snap off", x + 103, y + 8, 106, 30, snap ? Pal.SOFT : Pal.MUTED)) snap = !snap;
		if (ui.button("home", "rotate-ccw", "Reset places", x + 215, y + 8, 118, 30)) { for (HudModule m : Modules.HUD) m.home(); Modules.dirty(); }
		if (ui.primary("done", null, "Done", x + 339, y + 8, 76, 30)) { ui.eat(); g.pop(); Mc.screen().onClose(); return; }
		if (ui.over(x, y, w, h)) ui.eat();
		g.pop();
		if (picked == null && !add) g.textCM(Face.BODY, 10.5f, "Drag to move, scroll to resize, right click for settings", ui.w / 2, y - 14, Pal.alpha(Pal.BODY, 0.75f * in));
	}

	private void list(Gfx g, Ui ui, float bx, float by) {
		List<HudModule> off = new ArrayList<>();
		for (HudModule m : Modules.HUD) if (!m.wanted()) off.add(m);
		float w = 424, rows = (float) Math.ceil(off.size() / 2f), h = Math.min(250, Math.max(46, rows * 34 + 18)), x = bx, y = by - h - 8;
		ui.cover(x, y, w, h);
		g.gemShadow(x, y, w, h, 12, Gfx.GEM, 22, 0x99050210);
		g.gemV(x, y, w, h, 12, Gfx.GEM, 0xF8241643, 0xF8150C29);
		g.gemLineV(x, y, w, h, 12, Gfx.GEM, 1, 0xFF8262BE, Pal.EDGE);
		if (off.isEmpty()) g.textCM(Face.BODY, 11, "Everything is already on your screen", x + w / 2, y + h / 2, Pal.MUTED);
		ui.beginScroll(adding, "adding", x + 6, y + 6, w - 12, h - 12);
		for (int i = 0; i < off.size(); i++) {
			HudModule m = off.get(i);
			float cx = x + 10 + (i % 2) * ((w - 26) / 2 + 3), cy = y + 10 + (i / 2) * 34, cw = (w - 26) / 2;
			if (ui.button("add:" + m.id, m.icon, m.name, cx, cy, cw, 29)) { m.set(true); picked = m; }
		}
		ui.endScroll(adding, "adding", x + 6, y + 6, w - 12, h - 12, rows * 34 + 6);
		if (ui.over(x, y, w, h)) ui.eat();
		ui.uncover();
	}
}
