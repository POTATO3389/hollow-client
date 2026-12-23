package dev.hollow.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.hollow.cafe.Story;
import dev.hollow.compat.Mc;
import dev.hollow.play.Look;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//#if MC >= 260300
@Mixin(net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer.class)
//#else
@Mixin(net.minecraft.client.renderer.ItemInHandRenderer.class)
//#endif
public class HandMixin {
	//#if MC >= 260300
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$hide(CallbackInfo ci) { if (Look.ZOOM.noHand() || Story.flying()) ci.cancel(); }

	//#if MC >= 260300
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
	//#else
	@Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
	//#endif
	private void hollow$hold(CallbackInfo ci, @Local(argsOnly = true) InteractionHand hand, @Local(argsOnly = true) ItemStack item, @Local(argsOnly = true) PoseStack pose) {
		if (item.is(Items.SHIELD)) pose.translate(0, -Look.CLEAR.shield(), 0);
		if (item.is(Items.TOTEM_OF_UNDYING)) pose.translate(0, -Look.CLEAR.totem(), 0);
		if (!Look.HAND.on() || item.isEmpty()) return;
		boolean main = hand == InteractionHand.MAIN_HAND;
		var p = Mc.player();
		float k = p != null && (p.getMainArm() == HumanoidArm.RIGHT) != main ? -1 : 1, size = Look.HAND.get(main, 0);
		// move first, then turn and resize around the place where the item is held
		pose.translate(k * Look.HAND.get(main, 1), Look.HAND.get(main, 2), Look.HAND.get(main, 3));
		pose.translate(k * 0.56f, -0.52f, -0.72f);
		//#if MC >= 260300
		pose.rotateDegrees(Axis.XP, Look.HAND.get(main, 4));
		pose.rotateDegrees(Axis.YP, k * Look.HAND.get(main, 5));
		pose.rotateDegrees(Axis.ZP, k * Look.HAND.get(main, 6));
		//#else
		pose.mulPose(Axis.XP.rotationDegrees(Look.HAND.get(main, 4)));
		pose.mulPose(Axis.YP.rotationDegrees(k * Look.HAND.get(main, 5)));
		pose.mulPose(Axis.ZP.rotationDegrees(k * Look.HAND.get(main, 6)));
		//#endif
		pose.scale(size, size, size);
		pose.translate(k * -0.56f, 0.52f, 0.72f);
	}
}
