package dev.hollow.mixin;

import dev.hollow.play.Look;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//#if MC >= 260300
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#else
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
//#endif

/** Pushes the flames in front of your eyes down. */
@Mixin(ScreenEffectRenderer.class)
public class FireMixin {
	//#if MC >= 260300
	@Inject(method = "buildFireQuad", at = @At("HEAD"))
	private static void hollow$low(TextureAtlasSprite sprite, VertexConsumer to, Matrix4f pose, CallbackInfo ci) { pose.translate(0, -Look.CLEAR.fire(), 0); }
	//#else
	@WrapOperation(method = "renderFire", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"))
	private static void hollow$low(PoseStack pose, float x, float y, float z, Operation<Void> go) { go.call(pose, x, y - Look.CLEAR.fire(), z); }
	//#endif
}
