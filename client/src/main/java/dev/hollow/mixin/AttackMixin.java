package dev.hollow.mixin;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.hollow.hud.Cart;
import dev.hollow.play.Fights;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public class AttackMixin {
	/** After the attack was sent. */
	@Inject(method = "attack", at = @At("RETURN"))
	private void hollow$attack(Player p, Entity e, CallbackInfo ci) { if (p instanceof LocalPlayer me) Fights.CRYSTALS.attacked(me, e); }

	@Inject(method = "useItemOn", at = @At("HEAD"))
	private void hollow$held(LocalPlayer p, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> r, @Share("held") LocalRef<ItemStack> held) { held.set(p.getItemInHand(hand).copy()); }

	@Inject(method = "useItemOn", at = @At("RETURN"))
	private void hollow$placed(LocalPlayer p, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> r, @Share("held") LocalRef<ItemStack> held) {
		if (held.get() != null && r.getReturnValue().consumesAction()) Cart.placed(held.get());
	}

	@Inject(method = "useItem", at = @At("HEAD"))
	private void hollow$crossbow(Player p, InteractionHand hand, CallbackInfoReturnable<InteractionResult> r) { if (CrossbowItem.isCharged(p.getItemInHand(hand))) Cart.shot(); }

	@Inject(method = "releaseUsingItem", at = @At("HEAD"))
	private void hollow$bow(Player p, CallbackInfo ci) { if (p.getUseItem().getItem() instanceof BowItem && p.getTicksUsingItem() > 2) Cart.shot(); }
}
