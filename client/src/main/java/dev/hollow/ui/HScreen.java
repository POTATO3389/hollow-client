package dev.hollow.ui;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Gfx;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Puts a Hollow page on screen and passes the mouse and keyboard on to it. */
public class HScreen extends Screen {
	/** A page that knows about being a screen. */
	public interface Host extends Ui.Page {
		default boolean hidesHud() { return false; }
		default boolean pauses() { return false; }
		default void closed() {}
		/** What is behind the page. */
		default void backdrop(Gfx g, Ui ui) {}
		default boolean blur() { return true; }
	}

	private final Host page;
	private final @Nullable Screen parent;
	public final Ui ui = new Ui();

	public HScreen(String title, Host page, @Nullable Screen parent) {
		super(Component.literal(title));
		this.page = page;
		this.parent = parent;
	}

	public Host page() { return page; }

	//#if MC >= 260401
	@Override public void extractRenderState(GuiGraphicsExtractor g) { ui.frame(g, page); }
	@Override public void extractBackground(GuiGraphicsExtractor g) {
		if (Mc.level() == null) {
			Backdrop.draw(g);
		} else if (page.blur()) extractBlurredBackground(g);
	}
	//#elif MC >= 260300
	@Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { ui.frame(g, page); }
	@Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (Mc.level() == null) {
			Backdrop.draw(g);
		} else if (page.blur()) extractBlurredBackground(g);
	}
	//#else
	@Override public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { ui.frame(g, page); }
	@Override public void renderBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (Mc.level() == null) {
			Backdrop.draw(g);
		} else if (page.blur()) renderBlurredBackground(g);
	}
	//#endif

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) { return ui.mouseDown(e.x(), e.y(), e.button(), twice); }
	@Override public boolean mouseReleased(MouseButtonEvent e) { return ui.mouseUp(e.button()); }
	@Override public boolean mouseScrolled(double x, double y, double sx, double sy) { return ui.scroll(sy); }
	@Override public boolean charTyped(CharacterEvent e) { return ui.character(e); }

	@Override public boolean keyPressed(KeyEvent e) {
		if (ui.key(e, page)) return true;
		if (e.isEscape()) { onClose(); return true; }
		return false;
	}

	@Override public void onClose() { Mc.open(parent); }
	@Override public void removed() { ui.close(); page.closed(); }
	@Override public boolean isPauseScreen() { return page.pauses(); }
}
