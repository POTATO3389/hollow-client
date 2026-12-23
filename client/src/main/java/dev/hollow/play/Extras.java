package dev.hollow.play;

import dev.hollow.Hollow;
import dev.hollow.compat.Mc;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Small helpers outside of the world. */
public final class Extras {
	private Extras() {}

	public static final Back BACK = new Back();
	public static final Quiet QUIET = new Quiet();
	public static final Cursor CURSOR = new Cursor();

	public static List<Module> all() { return List.of(BACK, CURSOR, QUIET); }

	public static final class Back extends Module {
		private final Bool auto = flag("auto", "Try again by itself", false);
		private final Num wait = this.<Num>add(new Num("wait", "After", 5, 3, 60, 1, "s", null)).when(() -> auto.on);
		private @Nullable ServerData last;
		private @Nullable Button button;
		private long at;
		Back() {
			super("back", "Reconnect button", Cat.PLAY, "refresh-cw", true, "Go straight back to the server after losing the connection.");
			ClientPlayConnectionEvents.INIT.register((h, mc) -> { if (mc.getCurrentServer() != null) last = mc.getCurrentServer(); });
			ScreenEvents.AFTER_INIT.register((mc, s, w, h) -> {
				if (!(s instanceof DisconnectedScreen)) return;
				// the launcher listens for this, and gets a new sign-in for the next start
				if (s.getNarrationMessage().getString().contains(Component.translatable("disconnect.loginFailedInfo.invalidSession").getString())) Hollow.LOG.info("[Hollow] the sign-in has run out");
				if (!on() || last == null) return;
				//#if MC >= 260300
				var list = Screens.getWidgets(s);
				//#else
				var list = Screens.getButtons(s);
				//#endif
				int y = 0;
				for (var b : list) y = Math.max(y, b.getY() + b.getHeight());
				if (at == 0) at = System.currentTimeMillis();
				button = Button.builder(Component.literal("Join again"), b -> go()).bounds(w / 2 - 100, Math.min(h - 24, y + 6), 200, 20).build();
				list.add(button);
				ScreenEvents.remove(s).register(x -> { button = null; at = 0; });
			});
		}
		private void go() {
			ServerData s = last;
			if (s != null) ConnectScreen.startConnecting(new TitleScreen(), Mc.mc(), ServerAddress.parseString(s.ip), s, false, null);
		}
		@Override public void tick() {
			if (button == null || !auto.on || at == 0 || !(Mc.screen() instanceof DisconnectedScreen)) return;
			long left = at + wait.i() * 1000L - System.currentTimeMillis();
			button.setMessage(Component.literal(left > 0 ? "Join again (" + (left / 1000 + 1) + ")" : "Joining"));
			if (left <= 0) { at = 0; go(); }
		}
	}

	public static final class Cursor extends Module {
		private final Bind free = bind("free", "Key", "key.keyboard.left.alt");
		Cursor() {
			super("cursor", "Free mouse", Cat.PLAY, "mouse-pointer-2", false, "One press lets go of the mouse without opening a menu, for a second screen or your music. Click into the game to go on.");
			yieldsTo("freecursor");
		}
		@Override public void key(String name) {
			if (!name.equals(free.key)) return;
			var m = Mc.mc().mouseHandler;
			if (m.isMouseGrabbed()) m.releaseMouse();
			else m.grabMouse();
		}
	}

	public static final class Quiet extends Module {
		Quiet() { super("quiet", "No telemetry", Cat.PLAY, "shield-check", true, "Minecraft does not report how you play to Microsoft. Counts from the next start."); }
	}
}
