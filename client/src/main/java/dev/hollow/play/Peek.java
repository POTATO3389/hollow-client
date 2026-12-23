package dev.hollow.play;

import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ShulkerBoxBlock;
//#if MC >= 260300
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
//#else
import net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback;
//#endif

/** What is inside a shulker box, without putting it down. */
public final class Peek extends Module {
	public static final Peek ME = new Peek();
	private final Bool tinted = flag("tinted", "In the colour of the box", true);

	private Peek() {
		super("peek", "Shulker preview", Cat.PLAY, "package-open", true, "Hover over a shulker box to see what is inside.");
		yieldsTo("shulkerboxtooltip");
	}

	public static void init() {
		//#if MC >= 260300
		ClientTooltipComponentCallback.EVENT.register(c -> c instanceof Box b ? new Grid(b) : null);
		//#else
		TooltipComponentCallback.EVENT.register(c -> c instanceof Box b ? new Grid(b) : null);
		//#endif
	}

	private static final int[] DYES = {0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52, 0x9D9D97, 0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21};
	public record Box(NonNullList<ItemStack> items, int color) implements TooltipComponent {}

	public static boolean handles(ItemStack s) { return ME.on() && s.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock && s.has(DataComponents.CONTAINER); }

	public static Optional<TooltipComponent> look(ItemStack s) {
		NonNullList<ItemStack> in = NonNullList.withSize(27, ItemStack.EMPTY);
		s.get(DataComponents.CONTAINER).copyInto(in);
		if (in.stream().allMatch(ItemStack::isEmpty)) return Optional.empty();
		var dye = ((ShulkerBoxBlock) ((BlockItem) s.getItem()).getBlock()).getColor();
		return Optional.of(new Box(in, dye == null || !ME.tinted.on ? 0xFF7A45E0 : 0xFF000000 | DYES[dye.getId() & 15]));
	}

	private record Grid(Box box) implements ClientTooltipComponent {
		@Override public int getHeight(Font f) { return 3 * 18 + 8; }
		@Override public int getWidth(Font f) { return 9 * 18 + 6; }
		//#if MC >= 260300
		@Override public void extractImage(Font f, int x, int y, int w, int h, GuiGraphicsExtractor raw) {
		//#else
		@Override public void renderImage(Font f, int x, int y, int w, int h, GuiGraphicsExtractor raw) {
		//#endif
			Gfx g = Gfx.begin(raw);
			g.gemV(x, y, 168, 60, 5, Gfx.GEM, Pal.mix(0xFF1D1138, box.color, 0.30f), Pal.mix(0xFF130A25, box.color, 0.16f));
			g.gemLineV(x, y, 168, 60, 5, Gfx.GEM, 1, Pal.mix(box.color, 0xFFFFFFFF, 0.25f), Pal.mix(box.color, 0xFF130A25, 0.4f));
			for (int i = 0; i < 27; i++) g.gem(x + 3.5f + i % 9 * 18, y + 3.5f + i / 9 * 18, 17, 17, 3, 0x48000000);
			for (int i = 0; i < 27; i++) {
				ItemStack s = box.items.get(i);
				if (!s.isEmpty()) g.itemWithCount(s, x + 4 + i % 9 * 18, y + 4 + i / 9 * 18, 16);
			}
			g.flush();
		}
	}
}
