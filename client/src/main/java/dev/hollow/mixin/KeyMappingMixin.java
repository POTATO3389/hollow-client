package dev.hollow.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hollow.module.Input;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
	/** Called by the game once per key or mouse press while playing. */
	@Inject(method = "click", at = @At("HEAD"))
	private static void hollow$click(InputConstants.Key key, CallbackInfo ci) { Input.down(key); }
}
