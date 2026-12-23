package dev.hollow.mixin;

import net.minecraft.client.gui.components.FocusableTextWidget;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyBindsList.CategoryEntry.class)
public interface KeyGroupAccess {
	@Accessor("categoryName") FocusableTextWidget hollow$title();
}
