package dev.hollow.mixin;

import dev.hollow.Hollow;
import dev.hollow.gfx.Gfx;
import dev.hollow.play.Look;
import dev.hollow.ui.Skin;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Once per frame, before anything is drawn. */
@Mixin(GameRenderer.class)
public class FrameMixin {
	//#if MC >= 260300
	@Inject(method = "extract", at = @At("HEAD"))
	//#else
	@Inject(method = "render", at = @At("HEAD"))
	//#endif
	private void hollow$frame(CallbackInfo ci) {
		Gfx.nextFrame();
		Skin.nextFrame();
		Hollow.frame();
		Look.drawing = true;
	}

	//#if MC >= 260300
	@Inject(method = "extract", at = @At("RETURN"))
	//#else
	@Inject(method = "render", at = @At("RETURN"))
	//#endif
	private void hollow$done(CallbackInfo ci) { Look.drawing = false; }
}
