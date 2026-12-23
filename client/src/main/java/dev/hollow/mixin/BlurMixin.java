package dev.hollow.mixin;

import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** There is room for one blur in a frame. The game stops with an error at the second one; leaving it out is enough. */
@Mixin(GuiRenderState.class)
public class BlurMixin {
	@Shadow private int firstStratumAfterBlur;

	@Inject(method = "blurBeforeThisStratum", at = @At("HEAD"), cancellable = true)
	private void hollow$once(CallbackInfo ci) { if (firstStratumAfterBlur != Integer.MAX_VALUE) ci.cancel(); }
}
