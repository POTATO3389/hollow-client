package dev.hollow.mixin;

import dev.hollow.hud.Vanilla;
import dev.hollow.play.Peek;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public class PeekMixin {
	@Inject(method = "getTooltipImage", at = @At("HEAD"), cancellable = true)
	private void hollow$peek(CallbackInfoReturnable<Optional<TooltipComponent>> r) {
		ItemStack me = (ItemStack) (Object) this;
		if (Peek.handles(me)) Peek.look(me).ifPresent(t -> r.setReturnValue(Optional.of(t)));
		else if (me.has(DataComponents.FOOD)) Vanilla.MEAL.look(me).ifPresent(t -> r.setReturnValue(Optional.of(t)));
	}
}
