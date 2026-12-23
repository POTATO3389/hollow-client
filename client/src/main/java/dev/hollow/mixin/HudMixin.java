package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hollow.hud.Vanilla;
import dev.hollow.play.Fresh;
import dev.hollow.play.Look;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves out things that cover the whole screen, if the player asked for that, and adds small things to the hunger bar and the hotbar. */
//#if MC >= 260300
@Mixin(net.minecraft.client.gui.Hud.class)
//#else
@Mixin(net.minecraft.client.gui.Gui.class)
//#endif
public class HudMixin {
	//#if MC >= 260300
	@Inject(method = "extractTextureOverlay", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderTextureOverlay", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$overlay(GuiGraphicsExtractor g, Identifier texture, float alpha, CallbackInfo ci) { if (Look.CLEAR.hides(texture.getPath())) ci.cancel(); }

	//#if MC >= 260300
	@Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$vignette(GuiGraphicsExtractor g, Entity e, CallbackInfo ci) { if (Look.CLEAR.noVignette()) ci.cancel(); }

	//#if MC >= 260300
	@Inject(method = "extractPortalOverlay", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$portal(GuiGraphicsExtractor g, float alpha, CallbackInfo ci) { if (Look.CLEAR.noPortal()) ci.cancel(); }

	//#if MC >= 260300
	@Inject(method = "extractFood", at = @At("RETURN"))
	//#else
	@Inject(method = "renderFood", at = @At("RETURN"))
	//#endif
	private void hollow$meal(GuiGraphicsExtractor g, Player p, int y, int right, CallbackInfo ci) { Vanilla.MEAL.draw(g, p, y, right); }

	//#if MC >= 260300
	@ModifyExpressionValue(method = "extractSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getPopTime()I"))
	//#else
	@ModifyExpressionValue(method = "renderSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getPopTime()I"))
	//#endif
	private int hollow$calm(int v) { return Vanilla.BAR.calm() ? 0 : v; }

	//#if MC >= 260300
	@Inject(method = "extractSlot", at = @At("RETURN"))
	//#else
	@Inject(method = "renderSlot", at = @At("RETURN"))
	//#endif
	private void hollow$fresh(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor g, @Local(argsOnly = true, ordinal = 0) int x, @Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true) ItemStack item) { Fresh.ME.bar(g, item, x, y); }
}
