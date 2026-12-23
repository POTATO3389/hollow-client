package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.play.Look;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

//#if MC >= 260300
@Mixin(net.minecraft.client.ClientClockManager.ClientClockInstance.class)
//#else
@Mixin(net.minecraft.client.renderer.WeatherEffectRenderer.class)
//#endif
public class ClockMixin {
	//#if MC >= 260300
	@ModifyReturnValue(method = "totalTicks", at = @At("RETURN"))
	private long hollow$time(long v) { return Look.SKY.time(v); }
	//#else
	@org.spongepowered.asm.mixin.injection.Inject(method = "tickRainParticles", at = @At("HEAD"), cancellable = true)
	private void hollow$dry(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) { if (Look.SKY.silent()) ci.cancel(); }
	//#endif
}
