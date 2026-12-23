package dev.hollow.mixin;

import dev.hollow.compat.Mc;
import dev.hollow.play.Look;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The moment in each frame at which lines can be added to the world. */
//#if MC >= 260300
@Mixin(net.minecraft.client.renderer.extract.LevelExtractor.class)
//#else
@Mixin(net.minecraft.client.renderer.LevelRenderer.class)
//#endif
public class OutlineMixin {
	@Inject(method = "extractBlockOutline", at = @At("RETURN"))
	private void hollow$world(Camera camera, LevelRenderState state, CallbackInfo ci) {
		Look.world(Mc.partial());
		var s = state.blockOutlineRenderState;
		if (s != null && Look.OUTLINE.on()) {
			Look.OUTLINE.draw(s);
			state.blockOutlineRenderState = null;
		}
	}
}
