package dev.hollow.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** The handful of things that are spelled differently between Minecraft versions, in one place. */
public final class Mc {
	private Mc() {}

	public static final boolean SDL =
		//#if MC >= 260300
		true;
		//#else
		false;
		//#endif

	/** Mouse buttons as this version counts them. */
	public static final int LEFT = SDL ? 1 : 0, RIGHT = SDL ? 3 : 1, MIDDLE = 2;

	public static Minecraft mc() { return Minecraft.getInstance(); }
	public static Font font() { return Minecraft.getInstance().font; }
	public static int guiScale() { return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale()); }
	public static @Nullable LocalPlayer player() { return Minecraft.getInstance().player; }
	public static @Nullable ClientLevel level() { return Minecraft.getInstance().level; }

	public static @Nullable Screen screen() {
		//#if MC >= 260300
		return Minecraft.getInstance().gui.screen();
		//#else
		return Minecraft.getInstance().screen;
		//#endif
	}

	public static void open(@Nullable Screen s) {
		//#if MC >= 260300
		Minecraft.getInstance().gui.setScreen(s);
		//#else
		Minecraft.getInstance().setScreen(s);
		//#endif
	}

	public static boolean loading() {
		//#if MC >= 260300
		return Minecraft.getInstance().gui.overlay() != null;
		//#else
		return Minecraft.getInstance().getOverlay() != null;
		//#endif
	}

	/** F1 is on. */
	public static boolean hudHidden() {
		//#if MC >= 260300
		return Minecraft.getInstance().gui.hud.isHidden();
		//#else
		return Minecraft.getInstance().options.hideGui;
		//#endif
	}

	public static float partial() { return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false); }

	/** Mouse position in GUI units, with fractions. */
	public static double fakeX = -1, fakeY;
	public static InputConstants.@org.jspecify.annotations.Nullable Key fakeKey;
	public static double mouseX() { return fakeX >= 0 ? fakeX : mc().mouseHandler.getScaledXPos(mc().getWindow()); }
	public static double mouseY() { return fakeX >= 0 ? fakeY : mc().mouseHandler.getScaledYPos(mc().getWindow()); }

	// ---- keys. Settings store names, because the numbers behind them changed in 26.x
	public static InputConstants.Key key(String name) {
		try {
			return InputConstants.getKey(name);
		} catch (RuntimeException e) {
			return InputConstants.UNKNOWN;
		}
	}

	public static boolean isMouse(InputConstants.Key k) { return k.getType() == InputConstants.Type.MOUSE; }

	/** Whether a key or mouse button is physically held right now. */
	public static boolean held(InputConstants.Key k) {
		if (k == InputConstants.UNKNOWN) return false;
		if (k == fakeKey) return true;
		if (isMouse(k)) {
			int b = k.getValue();
			//#if MC >= 260401
			return (org.lwjgl.sdl.SDLMouse.nSDL_GetMouseState(0L, 0L) & 1 << b - 1) != 0;
			//#else
			var m = mc().mouseHandler;
			return b == LEFT ? m.isLeftPressed() : b == RIGHT ? m.isRightPressed() : b == MIDDLE && m.isMiddlePressed();
			//#endif
		}
		//#if MC >= 260300
		return InputConstants.isKeyDown(k.getValue());
		//#else
		return InputConstants.isKeyDown(mc().getWindow(), k.getValue());
		//#endif
	}

	/** Ticks since the world began, as the sun counts them. */
	public static long dayTime() {
		if (level() == null) return 0;
		//#if MC >= 260300
		return level().getOverworldClockTime();
		//#else
		return level().getDayTime();
		//#endif
	}

	public static net.minecraft.client.Camera camera() {
		//#if MC >= 260300
		return mc().gameRenderer.mainCamera();
		//#else
		return mc().gameRenderer.getMainCamera();
		//#endif
	}

	/** Where a point in the world is on the screen. False when it is behind you. */
	public static boolean project(net.minecraft.world.phys.Vec3 p, float sw, float sh, float[] out) {
		var c = camera();
		var look = net.minecraft.world.phys.Vec3.directionFromRotation(c.xRot(), c.yRot());
		if (p.subtract(c.position()).dot(look) <= 0.05) return false;
		var v = mc().gameRenderer.projectPointToScreen(p);
		out[0] = (float) (v.x * 0.5 + 0.5) * sw;
		out[1] = (float) (0.5 - v.y * 0.5) * sh;
		return true;
	}

	public static void actionBar(String text) {
		if (player() == null) return;
		//#if MC >= 260300
		mc().gui.hud.setOverlayMessage(Component.literal(text), false);
		//#else
		mc().gui.setOverlayMessage(Component.literal(text), false);
		//#endif
	}
}
