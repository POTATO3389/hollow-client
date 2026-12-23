package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.hollow.ui.Screens;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
//#if MC >= 260300
import net.minecraft.client.gui.Gui;
//#else
import net.minecraft.client.Minecraft;
//#endif

/** Hollow's home screen takes the place of the title screen. */
//#if MC >= 260300
@Mixin(Gui.class)
//#else
@Mixin(Minecraft.class)
//#endif
public class ScreenMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private Screen hollow$swap(Screen s) { return Screens.swap(s); }

	@ModifyExpressionValue(method = "setScreen", at = @At(value = "NEW", target = "()Lnet/minecraft/client/gui/screens/TitleScreen;"))
	private TitleScreen hollow$home(TitleScreen s) { return (TitleScreen) Screens.swap(s); }
}
