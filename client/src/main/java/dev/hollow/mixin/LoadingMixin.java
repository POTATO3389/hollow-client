package dev.hollow.mixin;

import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import dev.hollow.ui.Loading;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hollow's loading screen. It also leaves as soon as everything is ready; the game normally waits two more seconds. */
@Mixin(LoadingOverlay.class)
public class LoadingMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow @Final private ReloadInstance reload;
	@Shadow @Final private boolean fadeIn;
	@Shadow private long fadeOutStart, fadeInStart;

	//#if MC >= 260300
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "render", at = @At("HEAD"), cancellable = true)
	//#endif
	//#if MC >= 260401
	private void hollow$draw(GuiGraphicsExtractor g, CallbackInfo ci) {
	//#else
	private void hollow$draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
	//#endif
		if (!Theme.LOADER.on) return;
		ci.cancel();
		long now = Util.getMillis();
		if (fadeIn && fadeInStart == -1L) fadeInStart = now;
		float out = fadeOutStart > -1L ? (now - fadeOutStart) / 320f : -1, in = fadeIn ? (now - fadeInStart) / 180f : 1, a = out >= 0 ? 1 - out : Math.min(1, in);
		if (a < 1 && Mc.screen() != null) {
			//#if MC >= 260401
			Mc.screen().extractRenderStateWithTooltipAndSubtitles(g);
			//#elif MC >= 260300
			Mc.screen().extractRenderStateWithTooltipAndSubtitles(g, 0, 0, delta);
			//#else
			Mc.screen().renderWithTooltipAndSubtitles(g, 0, 0, delta);
			//#endif
			g.nextStratum();
		}
		if (a > 0) Loading.draw(g, out >= 0 ? 1 : reload.getActualProgress(), a * a * (3 - 2 * a), !fadeIn);
		if (out >= 1) {
			//#if MC >= 260300
			minecraft.gui.setOverlay(null);
			//#else
			minecraft.setOverlay(null);
			//#endif
		}
	}

	@ModifyConstant(method = "isReadyToFadeOut", constant = @Constant(longValue = 1000L))
	private long hollow$wait(long v) { return Theme.LOADER.on ? 200L : v; }
}
