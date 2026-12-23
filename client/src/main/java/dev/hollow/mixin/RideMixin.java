package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.hud.Vanilla;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PlayerRideableJumping;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** On a horse the game swaps hunger and experience for the horse's hearts and jump bar. With this there is room for everything. */
//#if MC >= 260300
@Mixin(net.minecraft.client.gui.Hud.class)
//#else
@Mixin(net.minecraft.client.gui.Gui.class)
//#endif
public abstract class RideMixin {
	@Shadow @Final private Minecraft minecraft;
	@Shadow protected abstract @Nullable LivingEntity getPlayerVehicleWithHealth();
	@Shadow protected abstract int getVehicleMaxHearts(@Nullable LivingEntity e);
	@Shadow protected abstract int getVisibleVehicleHeartRows(int hearts);
	@Shadow protected abstract boolean willPrioritizeJumpInfo();

	/** The game leaves hunger out when the mount has hearts. */
	//#if MC >= 260300
	@ModifyExpressionValue(method = "extractPlayerHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;getVehicleMaxHearts(Lnet/minecraft/world/entity/LivingEntity;)I"))
	//#else
	@ModifyExpressionValue(method = "renderPlayerHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;getVehicleMaxHearts(Lnet/minecraft/world/entity/LivingEntity;)I"))
	//#endif
	private int hollow$food(int hearts) { return Vanilla.RIDE.food() ? 0 : hearts; }

	//#if MC >= 260300
	@ModifyExpressionValue(method = "extractVehicleHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;guiHeight()I"))
	//#else
	@ModifyExpressionValue(method = "renderVehicleHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;guiHeight()I"))
	//#endif
	private int hollow$hearts(int height) { return Vanilla.RIDE.food() && minecraft.gameMode.canHurtPlayer() ? height - 10 : height; }

	@ModifyReturnValue(method = "getAirBubbleYLine", at = @At("RETURN"))
	private int hollow$air(int y) { return Vanilla.RIDE.food() ? y - 10 * getVisibleVehicleHeartRows(getVehicleMaxHearts(getPlayerVehicleWithHealth())) : y; }

	@ModifyExpressionValue(method = "nextContextualInfoState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;jumpableVehicle()Lnet/minecraft/world/entity/PlayerRideableJumping;"))
	private @Nullable PlayerRideableJumping hollow$experience(@Nullable PlayerRideableJumping mount) { return mount != null && Vanilla.RIDE.exp() && minecraft.gameMode.hasExperience() && !willPrioritizeJumpInfo() ? null : mount; }
}
