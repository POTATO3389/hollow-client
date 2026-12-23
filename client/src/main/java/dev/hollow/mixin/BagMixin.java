package dev.hollow.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.hollow.play.Shards;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After all slots of an inventory, before the item that hangs on the mouse. */
@Mixin(AbstractContainerScreen.class)
public class BagMixin {
	//#if MC >= 260300
	@Inject(method = "extractContents", at = @At("RETURN"))
	//#else
	@Inject(method = "renderContents", at = @At("RETURN"))
	//#endif
	private void hollow$shards(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor g) { Shards.ME.draw(g); }
}
