package dev.hollow.mixin;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.hollow.ui.Skin;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The one place all interface pictures and letters pass through. */
@Mixin(GuiGraphicsExtractor.class)
public class SkinMixin {
	@Inject(method = "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", at = @At("HEAD"), cancellable = true)
	private void hollow$sprite(RenderPipeline pipe, Identifier id, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (Skin.sprite((GuiGraphicsExtractor) (Object) this, id, x, y, w, h, color)) ci.cancel();
	}

	@Inject(method = "blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIIII)V", at = @At("HEAD"), cancellable = true)
	private void hollow$part(RenderPipeline pipe, Identifier id, int sw, int sh, int u, int v, int x, int y, int w, int h, int color, CallbackInfo ci) {
		if (dev.hollow.hud.Vanilla.BAR.part((GuiGraphicsExtractor) (Object) this, id, sw, sh, x, y, w, h)) ci.cancel();
	}

	@Inject(method = "innerBlit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIFFFFI)V", at = @At("HEAD"), cancellable = true)
	private void hollow$texture(RenderPipeline pipe, Identifier id, int x0, int x1, int y0, int y1, float u0, float u1, float v0, float v1, int color, CallbackInfo ci) {
		if (Skin.texture((GuiGraphicsExtractor) (Object) this, id, x0, x1, y0, y1)) ci.cancel();
	}

	//#if MC >= 260300
	@ModifyVariable(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
	//#else
	@ModifyVariable(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V", at = @At("HEAD"), argsOnly = true, ordinal = 2)
	//#endif
	private int hollow$ink(int color) { return Skin.ink(color); }
}
