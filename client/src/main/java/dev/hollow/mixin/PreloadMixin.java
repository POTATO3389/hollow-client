package dev.hollow.mixin;

import dev.hollow.gfx.Pipes;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 260300
import org.spongepowered.asm.mixin.injection.ModifyArg;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
//#else
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#endif

/** Hollow's drawing programs are needed for the loading screen, so before anything has been loaded. */
@Mixin(GameRenderer.class)
public class PreloadMixin {
	//#if MC >= 260300
	@ModifyArg(method = "preloadUiShader", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/PipelineCache;<init>(Lcom/mojang/renderpearl/api/device/GpuDevice;Lcom/mojang/renderpearl/api/pipeline/ShaderSource;)V"))
	private static ShaderSource hollow$early(ShaderSource s) { return Pipes.early(s); }
	//#else
	@Inject(method = "preloadUiShader", at = @At("TAIL"))
	private void hollow$early(CallbackInfo ci) { Pipes.early(); }
	//#endif
}
