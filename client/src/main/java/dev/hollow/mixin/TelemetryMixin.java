package dev.hollow.mixin;

import dev.hollow.play.Extras;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import net.minecraft.client.telemetry.TelemetryEventSender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientTelemetryManager.class)
public class TelemetryMixin {
	@Inject(method = "createEventSender", at = @At("HEAD"), cancellable = true)
	private void hollow$quiet(CallbackInfoReturnable<TelemetryEventSender> r) { if (Extras.QUIET.on()) r.setReturnValue(TelemetryEventSender.DISABLED); }
}
