package dev.hollow.mixin;

import dev.hollow.Theme;
import dev.hollow.ui.Skin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.layouts.LayoutElement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The chosen world, server or pack in a list. */
@Mixin(AbstractSelectionList.class)
public class ListMixin {
	//#if MC >= 260300
	@Inject(method = "extractSelection", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderSelection", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$selection(GuiGraphicsExtractor g, @Coerce LayoutElement e, int outline, CallbackInfo ci) {
		if (!Theme.SKIN.on) return;
		Skin.selection(g, e.getX(), e.getY(), e.getWidth(), e.getHeight(), outline == -1);
		ci.cancel();
	}
}
