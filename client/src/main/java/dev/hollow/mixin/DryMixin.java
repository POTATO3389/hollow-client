package dev.hollow.mixin;

import dev.hollow.play.Look;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No splashes and no rain sound while the picture shows a clear sky. */
@Mixin(ClientLevel.class)
public class DryMixin {
	//#if MC >= 260300
	@Inject(method = "tickWeatherEffects", at = @At("HEAD"), cancellable = true)
	private void hollow$dry(CallbackInfo ci) { if (Look.SKY.silent()) ci.cancel(); }
	//#endif
}
