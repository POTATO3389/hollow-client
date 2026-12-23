package dev.hollow.mixin;

import dev.hollow.play.Find;
import java.util.List;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The search box above the list of keys. */
@Mixin(KeyBindsScreen.class)
public abstract class KeysMixin extends OptionsSubScreen {
	@Shadow private KeyBindsList keyBindsList;
	@Unique private @Nullable EditBox hollow$box;
	@Unique private @Nullable List<KeyBindsList.Entry> hollow$all;
	@Unique private @Nullable StringWidget hollow$none;
	@Unique private int hollow$show;

	private KeysMixin(Screen last, Options options, Component title) { super(last, options, title); }

	@Override protected void addTitle() {
		if (!Find.ME.on()) { super.addTitle(); return; }
		layout.setHeaderHeight(54);
		LinearLayout rows = layout.addToHeader(LinearLayout.vertical().spacing(7));
		rows.defaultCellSetting().alignHorizontallyCenter();
		rows.addChild(new StringWidget(title, font));
		LinearLayout row = rows.addChild(LinearLayout.horizontal().spacing(6));
		hollow$box = row.addChild(new EditBox(font, 0, 0, 220, 20, hollow$box, Component.literal("Search")));
		hollow$box.setHint(Component.literal("Search a key or what it does"));
		hollow$box.setResponder(s -> hollow$filter());
		row.addChild(Button.builder(Component.literal(Find.SHOW[hollow$show]), b -> {
			hollow$show = (hollow$show + 1) % Find.SHOW.length;
			b.setMessage(Component.literal(Find.SHOW[hollow$show]));
			hollow$filter();
			// typing goes on in the box
			minecraft.schedule(() -> setFocused(hollow$box));
		}).width(90).build());
	}

	@Inject(method = "addContents", at = @At("RETURN"))
	private void hollow$empty(CallbackInfo ci) {
		if (!Find.ME.on()) return;
		hollow$none = layout.addToContents(new StringWidget(Component.empty(), font));
	}

	@Unique private void hollow$filter() {
		if (keyBindsList == null || hollow$box == null) return;
		if (hollow$all == null) hollow$all = List.copyOf(keyBindsList.children());
		keyBindsList.replaceEntries(hollow$all);
		keyBindsList.refreshEntries();
		keyBindsList.replaceEntries(Find.pick(hollow$all, hollow$box.getValue(), hollow$show));
		keyBindsList.setScrollAmount(0);
		if (hollow$none == null) return;
		Component say = !keyBindsList.children().isEmpty() ? Component.empty() : Component.literal(!hollow$box.getValue().isBlank() ? "Nothing found" : hollow$show == 1 ? "No key is used twice" : "Every key is set");
		hollow$none.setMessage(say);
		hollow$none.setWidth(font.width(say));
		hollow$none.setX((width - hollow$none.getWidth()) / 2);
	}

	@Override protected void setInitialFocus() { if (hollow$box != null) setInitialFocus(hollow$box); else super.setInitialFocus(); }
}
