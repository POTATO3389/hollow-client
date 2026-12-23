package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.hollow.cafe.Story;
import dev.hollow.play.Look;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseMixin {
	@Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
	private void hollow$scroll(long window, double x, double y, CallbackInfo ci) { if (Look.ZOOM.scrolled(y)) ci.cancel(); }

	@WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void hollow$turn(LocalPlayer p, double dx, double dy, Operation<Void> go) {
		if (Story.away()) return;
		Look.FREE.frame();
		double k = Look.ZOOM.mouse();
		if (!Look.FREE.turn(dx * k, dy * k)) go.call(p, dx * k, dy * k);
	}
}
