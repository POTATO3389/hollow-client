package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.play.Look;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Another sky, for the picture only. */
@Mixin(Level.class)
public abstract class SkyMixin {
	@Shadow public abstract boolean isClientSide();

	@ModifyReturnValue(method = "getRainLevel", at = @At("RETURN"))
	private float hollow$rain(float v) { return isClientSide() ? Look.SKY.rain(v) : v; }

	@ModifyReturnValue(method = "getThunderLevel", at = @At("RETURN"))
	private float hollow$thunder(float v) { return isClientSide() ? Look.SKY.thunder(v) : v; }

	//#if MC < 260300
	@ModifyReturnValue(method = "getDayTime", at = @At("RETURN"))
	private long hollow$time(long v) { return isClientSide() ? Look.SKY.time(v) : v; }
	//#endif
}
