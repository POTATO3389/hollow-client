package dev.hollow.mixin;

import dev.hollow.play.Peek;
import net.minecraft.world.item.component.ItemContainerContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The picture says it all, so the written list of the first five things is not needed. */
@Mixin(ItemContainerContents.class)
public class ContentsMixin {
	@Inject(method = "addToTooltip", at = @At("HEAD"), cancellable = true)
	private void hollow$list(CallbackInfo ci) { if (Peek.ME.on()) ci.cancel(); }
}
