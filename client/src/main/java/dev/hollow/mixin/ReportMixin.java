package dev.hollow.mixin;

import dev.hollow.Warm;
import net.minecraft.CrashReport;
import net.minecraft.util.MemoryReserve;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game looks at every part of the computer before it starts, just in case it crashes later. That can wait until it is open. */
@Mixin(CrashReport.class)
public class ReportMixin {
	@Inject(method = "preload", at = @At("HEAD"), cancellable = true)
	private static void hollow$later(CallbackInfo ci) {
		if (Warm.open) return;
		MemoryReserve.allocate();
		ci.cancel();
	}
}
