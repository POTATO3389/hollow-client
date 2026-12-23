package dev.hollow.mixin;

import dev.hollow.compat.Mc;
import dev.hollow.play.ChatLines;
import dev.hollow.play.Talk;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public class ChatScreenMixin {
	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void hollow$copy(MouseButtonEvent e, boolean twice, CallbackInfoReturnable<Boolean> r) {
		if (e.button() != Mc.RIGHT || !Talk.copies()) return;
		//#if MC >= 260300
		var chat = Mc.mc().gui.hud.getChat();
		//#else
		var chat = Mc.mc().gui.getChat();
		//#endif
		var lines = ((ChatLines) chat).hollow$at(e.x(), e.y());
		if (lines.isEmpty()) return;
		Talk.copy(lines);
		r.setReturnValue(true);
	}
}
