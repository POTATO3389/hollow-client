package dev.hollow.hud;

import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** The hotbar and the bars above it. The game still decides where they go, so other mods keep working with them. */
public final class Hotbar extends Module {
	private final Bool slide = flag("slide", "Selection slides", true), exp = flag("exp", "Amethyst experience bar", true), calm = flag("calm", "Items don't jump when you pick them up", false);
	private final Num glass = num("glass", "See-through", 0.30f, 0, 0.9f, 0.05f, "%");
	private final Tint light = tint("light", "Selection", 0xFFB98CFF);
	private float at = Float.NaN;
	private long last;

	private static final Identifier BAR = id("hotbar"), PICK = id("hotbar_selection"), LEFT = id("hotbar_offhand_left"), RIGHT = id("hotbar_offhand_right");
	private static final Identifier XP = id("experience_bar_background"), XP_ON = id("experience_bar_progress"), JUMP = id("jump_bar_background"), JUMP_ON = id("jump_bar_progress"), JUMP_OFF = id("jump_bar_cooldown"), WAY = id("locator_bar_background");
	private static Identifier id(String s) { return Identifier.withDefaultNamespace("hud/" + s); }

	Hotbar() { super("hotbar", "Amethyst hotbar", Cat.HUD, "panel-top", true, "Hotbar and experience bar cut from amethyst, with a selection that glides."); }

	public boolean calm() { return on() && calm.on; }

	/** True when it was drawn here. */
	public boolean sprite(GuiGraphicsExtractor raw, Identifier id, int x, int y, int w, int h, int color) {
		if (!on() || !id.getPath().startsWith("hud/")) return false;
		boolean bar = id.equals(BAR), pick = id.equals(PICK), left = id.equals(LEFT), right = id.equals(RIGHT), strip = exp.on && (id.equals(XP) || id.equals(JUMP) || id.equals(JUMP_OFF) || id.equals(WAY));
		if (!bar && !pick && !left && !right && !strip) return false;
		Gfx g = Gfx.begin(raw);
		g.fade((color >>> 24) / 255f);
		float a = 1 - glass.v;
		if (bar) {
			plate(g, x, y + 0.5f, w, h - 1, a);
			for (int i = 1; i < 9; i++) {
				g.rectV(x + 0.75f + i * 20, y + 4, 0.5f, 7, 0x008A62DC, 0x668A62DC);
				g.rectV(x + 0.75f + i * 20, y + 11, 0.5f, 7, 0x668A62DC, 0x008A62DC);
			}
		} else if (left || right) plate(g, left ? x + 0.5f : x + 7.5f, y + 1.5f, 21, 21, a);
		else if (pick) {
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			at = Float.isNaN(at) || !slide.on || Math.abs(at - x) > 170 && dt >= 0.1f ? x : at + (x - at) * (1 - (float) Math.exp(-30 * dt));
			float px = at + 1, s = 22;
			int c = light.get();
			g.gemGlow(px, y + 0.5f, s, s, 5, Gfx.GEM, 7, Pal.alpha(c, 0.42f));
			g.gemV(px, y + 0.5f, s, s, 5, Gfx.GEM, Pal.alpha(c, 0.34f), Pal.alpha(c, 0.10f));
			g.gemLineV(px, y + 0.5f, s, s, 5, Gfx.GEM, 1, Pal.mix(c, 0xFFFFFFFF, 0.55f), c);
		} else if (id.equals(JUMP_OFF)) strip(g, x, y, w, h, 1, 0xFF6A5A8C);
		else strip(g, x, y, w, h, 0, 0);
		g.flush();
		return true;
	}

	/** The filled part of a bar; the game asks for as much of it as is full. */
	public boolean part(GuiGraphicsExtractor raw, Identifier id, int full, int fullH, int x, int y, int w, int h) {
		if (!on() || !exp.on || !id.equals(XP_ON) && !id.equals(JUMP_ON)) return false;
		if (w <= 0) return true;
		Gfx g = Gfx.begin(raw);
		strip(g, x, y, full, fullH, (float) w / full, id.equals(XP_ON) ? 0xFFA56BFF : 0xFFFF9AD8);
		g.flush();
		return true;
	}

	private static void plate(Gfx g, float x, float y, float w, float h, float a) {
		g.gemShadow(x, y, w, h, 5, Gfx.GEM, 5, Pal.alpha(0xFF000000, 0.35f * a));
		g.gemV(x, y, w, h, 5, Gfx.GEM, Pal.alpha(0xFF291A4D, a), Pal.alpha(0xFF150C2A, a));
		g.gemLineV(x, y, w, h, 5, Gfx.GEM, 0.67f, 0xFF8A62DC, 0xFF46307A);
	}

	private static void strip(Gfx g, float x, float y, float w, float h, float part, int c) {
		if (part <= 0) {
			g.gem(x, y, w, h, 1.6f, Gfx.GEM, 0xD9130B25);
			g.gemLine(x, y, w, h, 1.6f, Gfx.GEM, 0.5f, 0xFF4B3680);
			return;
		}
		g.gemGlow(x + 0.5f, y + 0.5f, Math.max(3, (w - 1) * part), h - 1, 1.4f, Gfx.GEM, 4, Pal.alpha(c, 0.35f));
		g.push();
		g.clip(x + 0.5f, y, (w - 1) * part, h);
		g.gemV(x + 0.5f, y + 0.5f, w - 1, h - 1, 1.4f, Gfx.GEM, Pal.mix(c, 0xFFFFFFFF, 0.40f), Pal.mix(c, 0xFF3A1A8C, 0.45f));
		g.pop();
		if (part < 1) g.rect(x + w * part - 0.7f, y + 0.5f, 0.7f, h - 1, 0xE6FFFFFF);
	}
}
