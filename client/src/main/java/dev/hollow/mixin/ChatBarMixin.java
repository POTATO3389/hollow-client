package dev.hollow.mixin;

import dev.hollow.play.Talk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The coloured bar at the left of every message. */
@Mixin(targets = {"net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess", "net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess"})
public class ChatBarMixin {
	@Inject(method = "handleTag", at = @At("HEAD"), cancellable = true)
	private void hollow$bar(CallbackInfo ci) { if (Talk.noBar()) ci.cancel(); }
}
