package dev.hollow;

import dev.hollow.cafe.Story;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pipes;
import dev.hollow.hud.HudModule;
import dev.hollow.module.Module;
import dev.hollow.module.Modules;
import dev.hollow.ui.Toasts;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Where Hollow starts. */
public final class Hollow implements ClientModInitializer {
	public static final String ID = "hollowclient";
	public static final Logger LOG = LoggerFactory.getLogger("Hollow");
	public static final String VERSION = FabricLoader.getInstance().getModContainer(ID).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");
	/** Pictures drawn since the start. */
	public static long frames;
	public static final boolean DEV = Boolean.getBoolean("hollow.dev");

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(ID, path); }

	@Override public void onInitializeClient() {
		Pipes.init();
		Features.register();
		Modules.load();
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, id("hud"),
			//#if MC >= 260401
			g -> hud(g)
			//#else
			(g, delta) -> hud(g)
			//#endif
		);
		ClientTickEvents.START_CLIENT_TICK.register(mc -> { Story.hold(); dev.hollow.cafe.Link.tick(); });
		ClientTickEvents.END_CLIENT_TICK.register(mc -> Modules.tick());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> Modules.save());
		dev.hollow.ui.Pause.init();
		// what a server switched off comes back when you leave it
		ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> Modules.ALL.forEach(m -> m.block(null))));
		if (DEV) dev.hollow.util.Dev.start();
	}

	/** Draws every switched-on display. All of them together are normally one or two draw calls. */
	private static void hud(GuiGraphicsExtractor raw) {
		if (Mc.hudHidden() || Mc.screen() instanceof dev.hollow.ui.HScreen s && s.page().hidesHud()) return;
		Gfx g = Gfx.begin(raw);
		float sw = raw.guiWidth(), sh = raw.guiHeight();
		if (!Story.quiet()) {
			dev.hollow.play.Points.labels(g, sw, sh);
			dev.hollow.play.Fights.labels(g, sw, sh);
			// the player list needs the room at the top
			boolean list = Mc.mc().options.keyPlayerList.isDown();
			HudModule.queue(Modules.HUD, g, false);
			for (int i = 0; i < Modules.HUD.size(); i++) {
				HudModule h = Modules.HUD.get(i);
				if (h.on() && !(list && h.top())) draw(g, h, sw, sh, false);
			}
		}
		Story.draw(g, sw, sh);
		if (Mc.screen() == null) Toasts.draw(g, sw);
		g.flush();
	}

	public static void draw(Gfx g, HudModule h, float sw, float sh, boolean sample) {
		try {
			h.measure(g, sample);
			if (!sample && h.empty()) return;
			g.push();
			g.move(g.snapX(h.left(sw)), g.snapY(h.top(sh)));
			g.scale(h.scale.v);
			h.paint(g, sample);
			g.pop();
		} catch (RuntimeException e) {
			// one broken display must never take the game down
			LOG.error("{} stopped working and was switched off", h.name, e);
			h.set(false);
		}
	}

	private static boolean ready;

	/** Called for every frame. The first one that can be used is written to the log, where the launcher looks for it. */
	public static void frame() {
		frames++;
		Story.frame();
		dev.hollow.play.Look.BLUR.frame();
		if (DEV) dev.hollow.util.Dev.frame();
		if (ready || Mc.loading() || Mc.screen() == null && Mc.player() == null) return;
		ready = true;
		long begun = ProcessHandle.current().info().startInstant().map(java.time.Instant::toEpochMilli).orElse(0L);
		LOG.info("[Hollow] ready after {} ms", begun == 0 ? 0 : System.currentTimeMillis() - begun);
		Warm.later();
	}
}
