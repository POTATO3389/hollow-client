package dev.hollow.hud;

import com.mojang.blaze3d.platform.NativeImage;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
//#if MC >= 260300
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
//#else
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
//#endif

/** What the hunger bar does not tell: the reserve behind it, and what a bite would add. */
public final class Meal extends Module {
	private final Bool reserve = flag("reserve", "Saturation around the hunger bar", true, "The hidden reserve that is used up before you get hungry.");
	private final Bool hand = flag("hand", "Show what the food in your hand gives", true), tips = flag("tips", "In item descriptions too", true);
	private final Tint color = tint("color", "Colour", 0xFFD0A0FF);
	private float beat;

	Meal() {
		super("meal", "Hunger details", Cat.HUD, "apple", true, "Shows your hidden saturation, and what food gives you before you eat it.");
		yieldsTo("appleskin");
	}

	static void init() {
		//#if MC >= 260300
		ClientTooltipComponentCallback.EVENT.register(c -> c instanceof Bite b ? new Row(b) : null);
		//#else
		TooltipComponentCallback.EVENT.register(c -> c instanceof Bite b ? new Row(b) : null);
		//#endif
	}

	private static final Identifier FULL = Identifier.withDefaultNamespace("hud/food_full"), HALF = Identifier.withDefaultNamespace("hud/food_half"), EMPTY = Identifier.withDefaultNamespace("hud/food_empty");
	/** The dark edge of the game's hunger icon as {x, y, width} in units, so it also fits the icons of resource packs. */
	private static volatile List<float[]> edge = List.of();
	private static volatile float dot = 1;

	public static void loaded(Identifier id, NativeImage img) {
		if (!id.equals(EMPTY)) return;
		int n = img.getWidth();
		if (n != img.getHeight() || n > 72) { edge = List.of(); return; }
		List<float[]> out = new ArrayList<>();
		float k = 9f / n;
		// a thick edge in detailed packs, the exact pixels in the game's own
		int reach = Math.max(1, Math.round(n / 9f * 0.75f));
		for (int y = 0; y < n; y++) {
			for (int x = 0; x < n; x++) {
				if (img.getPixel(x, y) >>> 24 < 128) continue;
				boolean rim = false;
				for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
					int u = x + d[0] * reach, v = y + d[1] * reach;
					if (u < 0 || v < 0 || u >= n || v >= n || img.getPixel(u, v) >>> 24 < 128) rim = true;
				}
				if (rim) out.add(new float[] {x * k, y * k});
			}
		}
		dot = k;
		edge = List.copyOf(out);
	}

	/** Right after the game has drawn its hunger bar. */
	public void draw(GuiGraphicsExtractor raw, Player p, int y, int right) {
		if (!on()) return;
		float saved = saturation(p);
		int food = p.getFoodData().getFoodLevel();
		beat = (float) Math.sin(System.nanoTime() / 1_000_000L % 1_400L / 1400f * Math.PI * 2) * 0.5f + 0.5f;
		FoodProperties f = null;
		if (hand.on && p == Mc.player()) {
			f = p.getMainHandItem().get(DataComponents.FOOD);
			if (f == null) f = p.getOffhandItem().get(DataComponents.FOOD);
			if (f != null && food >= 20 && !f.canAlwaysEat()) f = null;
		}
		int then = f == null ? food : Math.min(20, food + f.nutrition());
		if (then > food) {
			int c = Math.round((0.18f + 0.50f * beat) * 255) << 24 | 0xFFFFFF;
			for (int i = food / 2; i < 10 && i * 2 < then; i++) raw.blitSprite(RenderPipelines.GUI_TEXTURED, i * 2 + 1 < then ? FULL : HALF, right - i * 8 - 9, y, 9, 9, c);
		}
		if (!reserve.on) return;
		Gfx g = Gfx.begin(raw);
		if (f != null) rim(g, right, y, Math.min(then, saved + f.saturation()), Pal.alpha(color.get(), 0.15f + 0.45f * beat));
		rim(g, right, y, saved, color.get());
		g.flush();
	}

	private static void rim(Gfx g, int right, int y, float amount, int c) {
		float d = dot;
		for (int i = 0; i < 10 && amount > i * 2; i++) {
			float part = Math.min(1, amount / 2 - i), x = right - i * 8 - 9;
			// like the icons themselves, it fills up from the right
			for (float[] q : edge) if (q[0] + d > 9 * (1 - part)) g.rect(x + q[0], y + q[1], d, d, c);
		}
	}

	/** Servers only say it now and then; in your own world the real number is right here. */
	private static float saturation(Player p) {
		float v = p.getFoodData().getSaturationLevel();
		var own = Mc.mc().getSingleplayerServer();
		if (own != null) {
			var me = own.getPlayerList().getPlayer(p.getUUID());
			if (me != null) v = me.getFoodData().getSaturationLevel();
		}
		return Math.max(0, Math.min(20, v));
	}

	// --- in descriptions ---

	public record Bite(int food, float saturation) implements TooltipComponent {}

	public Optional<TooltipComponent> look(ItemStack s) {
		if (!on() || !tips.on) return Optional.empty();
		FoodProperties f = s.get(DataComponents.FOOD);
		return f == null || f.nutrition() <= 0 ? Optional.empty() : Optional.of(new Bite(f.nutrition(), f.saturation()));
	}

	private record Row(Bite b) implements ClientTooltipComponent {
		private int icons() { return b.food > 20 ? 1 : (b.food + 1) / 2; }
		private String more() { return b.food > 20 ? "x" + b.food / 2 : ""; }
		private String reserve() { return String.format(Locale.ROOT, b.saturation % 1 == 0 ? "%.0f" : "%.1f", b.saturation); }
		@Override public int getHeight(Font f) { return 13; }
		@Override public int getWidth(Font f) { return icons() * 8 + 1 + (more().isEmpty() ? 0 : f.width(more()) + 4) + 30; }
		//#if MC >= 260300
		@Override public void extractImage(Font f, int x, int y, int w, int h, GuiGraphicsExtractor raw) {
		//#else
		@Override public void renderImage(Font f, int x, int y, int w, int h, GuiGraphicsExtractor raw) {
		//#endif
			int n = icons();
			for (int i = 0; i < n; i++) {
				raw.blitSprite(RenderPipelines.GUI_TEXTURED, EMPTY, x + i * 8, y + 1, 9, 9);
				raw.blitSprite(RenderPipelines.GUI_TEXTURED, b.food % 2 == 1 && i == n - 1 && n > 1 || b.food == 1 ? HALF : FULL, x + i * 8, y + 1, 9, 9);
			}
			Gfx g = Gfx.begin(raw);
			float at = x + n * 8 + 4;
			if (!more().isEmpty()) at += g.textM(Face.DISPLAY, 8, more(), at, y + 5.8f, Pal.BRIGHT) + 4;
			g.iconC("sparkle", at + 4, y + 5.6f, 7.5f, Pal.SOFT);
			g.textM(Face.DISPLAY, 8, reserve(), at + 10, y + 5.8f, Pal.SOFT);
			g.flush();
		}
	}
}
