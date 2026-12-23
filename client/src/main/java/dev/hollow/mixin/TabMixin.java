package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.cafe.Link;
import dev.hollow.hud.Vanilla;
import dev.hollow.play.Streamer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public class TabMixin {
	@ModifyReturnValue(method = "getNameForDisplay", at = @At("RETURN"))
	private Component hollow$name(Component c, PlayerInfo who) { return Link.badge(Streamer.clean(c), who.getProfile().id()); }

	//#if MC >= 260300
	@Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
	//#else
	@Inject(method = "renderPingIcon", at = @At("HEAD"), cancellable = true)
	//#endif
	private void hollow$ping(GuiGraphicsExtractor g, int width, int x, int y, PlayerInfo who, CallbackInfo ci) { if (Vanilla.TAB.ping(g, x + width - 1, y, who.getLatency())) ci.cancel(); }
}
