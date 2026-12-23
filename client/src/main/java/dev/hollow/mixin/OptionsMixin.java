package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.play.Look;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** How far out of focus the world is behind a menu. */
@Mixin(Options.class)
public class OptionsMixin {
	@ModifyReturnValue(method = "getMenuBackgroundBlurriness", at = @At("RETURN"))
	private int hollow$blur(int v) { return Look.BLUR.radius(v); }
}
