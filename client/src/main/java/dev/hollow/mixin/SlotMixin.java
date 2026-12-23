package dev.hollow.mixin;

import dev.hollow.play.Fresh;
import dev.hollow.play.Shards;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Right after an item in an inventory has been drawn. */
//#if MC >= 260401
@Mixin(net.minecraft.client.gui.components.inventory.SlotWidget.class)
public abstract class SlotMixin extends net.minecraft.client.gui.components.AbstractWidget {
	@Shadow @org.spongepowered.asm.mixin.Final private Slot slot;
	private SlotMixin() { super(0, 0, 0, 0, null); }

	@Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
	private void hollow$fresh(GuiGraphicsExtractor g, CallbackInfo ci) {
		if (!slot.isActive()) return;
		Fresh.ME.draw(g, slot.getItem(), getX() + 1, getY() + 1, isHovered());
		Shards.ME.slot(slot.index, slot.getItem(), getX() + 1, getY() + 1);
	}
}
//#else
@Mixin(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class)
public class SlotMixin {
	@Shadow protected @org.jspecify.annotations.Nullable Slot hoveredSlot;
	@Shadow protected int leftPos;
	@Shadow protected int topPos;

	//#if MC >= 260300
	@Inject(method = "extractSlot", at = @At("RETURN"))
	//#else
	@Inject(method = "renderSlot", at = @At("RETURN"))
	//#endif
	private void hollow$fresh(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		Fresh.ME.draw(g, slot.getItem(), slot.x, slot.y, slot == hoveredSlot);
		Shards.ME.slot(slot.index, slot.getItem(), leftPos + slot.x, topPos + slot.y);
	}
}
//#endif
