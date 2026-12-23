package dev.hollow.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import dev.hollow.hud.Meal;
import dev.hollow.ui.Skin;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpriteContents.class)
public class SpriteMixin {
	@Inject(method = "<init>(Lnet/minecraft/resources/Identifier;Lnet/minecraft/client/resources/metadata/animation/FrameSize;Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/Optional;Ljava/util/List;Ljava/util/Optional;)V", at = @At("RETURN"))
	private void hollow$loaded(Identifier id, FrameSize size, NativeImage img, Optional<?> animation, List<?> more, Optional<?> info, CallbackInfo ci) {
		Meal.loaded(id, img);
		Skin.loadedSprite(id, img);
	}
}
