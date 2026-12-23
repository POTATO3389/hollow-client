package dev.hollow.mixin;

import dev.hollow.Theme;
import dev.hollow.play.Look;
import dev.hollow.ui.Backdrop;
import dev.hollow.ui.Skin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The amethyst cavern behind the game's own menus. */
@Mixin(Screen.class)
public class BackdropMixin {
	@Shadow public int width, height;
	@Shadow @Final protected Minecraft minecraft;

	//#if MC >= 260300
	@Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
	//#endif
	//#if MC >= 260401
	private void hollow$cavern(GuiGraphicsExtractor g, CallbackInfo ci) {
	//#else
	private void hollow$cavern(GuiGraphicsExtractor g, float delta, CallbackInfo ci) {
	//#endif
		if (!Theme.SKIN.on) return;
		Backdrop.draw(g);
		ci.cancel();
	}

	/** The picture is already out of focus, so there is nothing left to blur. */
	//#if MC >= 260300
	@Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$blur(GuiGraphicsExtractor g, CallbackInfo ci) { if (Theme.SKIN.on && minecraft.level == null) ci.cancel(); }

	//#if MC >= 260300
	@Inject(method = "extractTransparentBackground", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderTransparentBackground", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$shade(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (Look.BLUR.bags()) {
			//#if MC >= 260300
			extractBlurredBackground(g);
			//#else
			renderBlurredBackground(g);
			//#endif
		}
		if (!Theme.SKIN.on) return;
		Skin.shade(g, width, height, Look.BLUR.part());
		ci.cancel();
	}

	//#if MC >= 260300
	@Shadow protected void extractBlurredBackground(GuiGraphicsExtractor g) {}
	//#else
	@Shadow protected void renderBlurredBackground(GuiGraphicsExtractor g) {}
	//#endif
}
