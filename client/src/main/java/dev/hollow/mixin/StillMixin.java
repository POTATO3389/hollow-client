package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.play.Look;
import net.minecraft.client.renderer.entity.EndCrystalRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EndCrystalRenderer.class)
public class StillMixin {
	@ModifyReturnValue(method = "getY", at = @At("RETURN"))
	private static float hollow$still(float v) { return Look.STILL.y(v); }
}
