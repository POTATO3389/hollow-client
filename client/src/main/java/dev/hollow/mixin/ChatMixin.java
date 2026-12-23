package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.hollow.compat.Mc;
import dev.hollow.play.ChatLines;
import dev.hollow.play.Talk;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.util.FormattedCharSequence;
//#if MC >= 260300
import net.minecraft.client.multiplayer.chat.GuiMessage;
//#else
import net.minecraft.client.GuiMessage;
//#endif
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public abstract class ChatMixin implements ChatLines {
	@Shadow @Final private List<GuiMessage> allMessages;
	@Shadow @Final private List<GuiMessage.Line> trimmedMessages;
	@Shadow private int chatScrollbarPos;
	@Shadow public abstract double getScale();
	@Shadow public abstract int getLinesPerPage();

	//#if MC >= 260300
	@WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
	//#else
	@WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
	//#endif
	private List<FormattedCharSequence> hollow$dress(GuiMessage m, Font font, int width, Operation<List<FormattedCharSequence>> go) {
		var c = Talk.dress(m, m.content());
		return c == m.content() ? go.call(m, font, width) : ComponentRenderUtils.wrapComponents(c, width, font);
	}

	/** Takes the last message back out when the same thing is said again. */
	//#if MC >= 260300
	@WrapOperation(method = "addMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V"))
	//#else
	@WrapOperation(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/GuiMessage;)V"))
	//#endif
	private void hollow$again(ChatComponent me, GuiMessage m, Operation<Void> go) {
		String text = m.content().getString();
		if (Talk.stacks() && !text.isBlank() && !allMessages.isEmpty() && allMessages.getFirst().content().getString().equals(text)) {
			GuiMessage old = allMessages.removeFirst();
			Talk.again(m, m.content(), Talk.times(old) + 1);
			Talk.forget(old);
			if (!trimmedMessages.isEmpty()) {
				trimmedMessages.removeFirst();
				while (!trimmedMessages.isEmpty() && !trimmedMessages.getFirst().endOfEntry()) trimmedMessages.removeFirst();
			}
			go.call(me, m);
			return;
		}
		int before = trimmedMessages.size();
		go.call(me, m);
		Talk.arrived(Math.max(1, trimmedMessages.size() - before));
	}

	@ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100))
	private int hollow$history(int v) { return Talk.history(v); }

	//#if MC >= 260401
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;ILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;pushMatrix()Lorg/joml/Matrix3x2fStack;", shift = At.Shift.AFTER, remap = false))
	//#elif MC >= 260300
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;pushMatrix()Lorg/joml/Matrix3x2fStack;", shift = At.Shift.AFTER, remap = false))
	//#else
	@Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;IIIZZ)V", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix3x2fStack;pushMatrix()Lorg/joml/Matrix3x2fStack;", shift = At.Shift.AFTER, remap = false))
	//#endif
	private void hollow$slide(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor g) { if (chatScrollbarPos == 0) g.pose().translate(0, Talk.offset()); }

	@Inject(method = "clearMessages", at = @At("HEAD"), cancellable = true)
	private void hollow$keep(boolean history, CallbackInfo ci) { if (history && Talk.keeps()) ci.cancel(); }

	/** All lines of the message under the mouse. */
	@Override public List<FormattedCharSequence> hollow$at(double mx, double my) {
		double scale = getScale(), line = 9 * (Mc.mc().options.chatLineSpacing().get() + 1);
		int row = (int) Math.floor((Mc.mc().getWindow().getGuiScaledHeight() - 40 - my) / scale / (int) line), i = row + chatScrollbarPos;
		List<FormattedCharSequence> out = new ArrayList<>();
		if (row < 0 || row >= getLinesPerPage() || i >= trimmedMessages.size() || mx > (Mc.mc().options.chatWidth().get() * 280 + 40) * scale + 8) return out;
		while (i > 0 && !trimmedMessages.get(i).endOfEntry()) i--;
		do out.addFirst(trimmedMessages.get(i++).content()); while (i < trimmedMessages.size() && !trimmedMessages.get(i).endOfEntry());
		return out;
	}
}
