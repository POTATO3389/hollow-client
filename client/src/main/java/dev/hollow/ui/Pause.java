package dev.hollow.ui;

import dev.hollow.Theme;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Mark;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** What Hollow adds to the game's own screens: its buttons in the pause menu, and notes that stay readable on top. */
public final class Pause {
	private Pause() {}

	private static long opened;

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
			boolean pause = s instanceof PauseScreen p && p.showsPauseMenu();
			if (pause) {
				//#if MC >= 260300
				var list = Screens.getWidgets(s);
				//#else
				var list = Screens.getButtons(s);
				//#endif
				int y = 0;
				for (var b : list) if (b.getWidth() > 60) y = Math.max(y, b.getY() + b.getHeight());
				y = Math.min(h - 24, y + 12);
				list.add(Button.builder(Component.literal("Hollow"), b -> dev.hollow.ui.Screens.menu()).bounds(w / 2 - 102, y, 98, 20).build());
				list.add(Button.builder(Component.literal("Edit HUD"), b -> dev.hollow.ui.Screens.editor()).bounds(w / 2 + 4, y, 98, 20).build());
				opened = System.nanoTime();
			}
			//#if MC >= 260401
			ScreenEvents.afterExtract(s).register((x, g) -> over(x, g, pause));
			//#elif MC >= 260300
			ScreenEvents.afterExtract(s).register((x, g, mx, my, d) -> over(x, g, pause));
			//#else
			ScreenEvents.afterRender(s).register((x, g, mx, my, d) -> over(x, g, pause));
			//#endif
		});
	}

	private static void over(Screen s, GuiGraphicsExtractor raw, boolean pause) {
		raw.nextStratum();
		Gfx g = Gfx.begin(raw);
		if (pause && Theme.SKIN.on) {
			float t = (System.nanoTime() - opened) / 1e9f, h = 17;
			Mark.word(g, (s.width - h * Mark.RATIO) / 2, 15, h, System.nanoTime() / 1_000_000L % 3_600_000L / 1000f, Math.min(1, t * 2.4f));
		}
		Toasts.draw(g, s.width);
		g.flush();
	}
}
