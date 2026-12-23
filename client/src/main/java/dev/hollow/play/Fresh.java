package dev.hollow.play;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import java.util.Arrays;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** Whatever landed in the inventory sparkles until it has been looked at. */
public final class Fresh extends Module {
	public static final Fresh ME = new Fresh();
	private static final int SLOTS = 41;

	private final Bool bar = flag("bar", "In the hotbar too", true), grown = flag("grown", "When a stack gets bigger too", false);
	private final Tint color = tint("color", "Colour", 0xFFE3BEFF);

	private final Item[] was = new Item[SLOTS];
	private final int[] many = new int[SLOTS];
	/** When it came in, 0 for things that are not new. */
	private final long[] since = new long[SLOTS];
	private Reference2IntOpenHashMap<Item> total = new Reference2IntOpenHashMap<>(), next = new Reference2IntOpenHashMap<>();
	private @Nullable LocalPlayer who;
	private int wait, marks;

	private Fresh() {
		super("fresh", "New items", Cat.PLAY, "sparkle", true, "Things you just picked up sparkle in your inventory until you look at them.");
		yieldsTo("highlighter");
	}

	@Override protected void switched(boolean on) { who = null; clear(); }
	private void clear() { Arrays.fill(since, 0); marks = 0; }

	@Override public void tick() {
		LocalPlayer p = Mc.player();
		if (p == null) { who = null; clear(); return; }
		// after joining, dying or changing the world the server sends everything again
		if (p != who) { who = p; wait = 40; clear(); }
		// things that are moved around by hand are not new, and the server may answer a little later
		if (Mc.screen() instanceof AbstractContainerScreen<?>) wait = Math.max(wait, 10);
		var inv = p.getInventory();
		next.clear();
		for (int i = 0; i < SLOTS; i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty()) next.addTo(s.getItem(), s.getCount());
		}
		marks = 0;
		for (int i = 0; i < SLOTS; i++) {
			ItemStack s = inv.getItem(i);
			Item now = s.isEmpty() ? Items.AIR : s.getItem();
			boolean other = now != was[i];
			if (other) since[i] = 0;
			if (wait == 0 && now != Items.AIR && (other || grown.on && s.getCount() > many[i]) && next.getInt(now) > total.getInt(now)) since[i] = System.nanoTime();
			// holding it counts as looking at it
			if (since[i] != 0 && i == inv.getSelectedSlot()) since[i] = 0;
			if (since[i] != 0) marks++;
			was[i] = now;
			many[i] = s.getCount();
		}
		var t = total;
		total = next;
		next = t;
		if (wait > 0) wait--;
	}

	public void bar(GuiGraphicsExtractor raw, ItemStack s, int x, int y) { if (bar.on) draw(raw, s, x, y, false); }

	/** On top of an item in a slot. {@code seen} when the mouse is on it. */
	public void draw(GuiGraphicsExtractor raw, ItemStack s, int x, int y, boolean seen) {
		if (marks == 0 || !on() || s.isEmpty() || who == null) return;
		var inv = who.getInventory();
		int at = -1;
		for (int i = 0; i < SLOTS && at < 0; i++) if (since[i] != 0 && inv.getItem(i) == s) at = i;
		if (at < 0) return;
		if (seen) { since[at] = 0; return; }
		float t = (System.nanoTime() - since[at]) / 1e9f, in = Math.min(1, t * 4);
		sparkle(raw, x, y, t, in, color.get());
	}

	private static void sparkle(GuiGraphicsExtractor raw, float x, float y, float t, float in, int c) {
		Gfx g = Gfx.begin(raw);
		g.fade(in);
		float beat = 0.5f + 0.5f * (float) Math.sin(t * 3.4f);
		g.gemLineV(x - 0.5f, y - 0.5f, 17, 17, 3, Gfx.GEM, 1, Pal.alpha(c, 0.55f + 0.25f * beat), Pal.alpha(c, 0.12f));
		// lands large and settles
		float size = 3.1f + 0.7f * beat + 5 * (1 - in) * (1 - in);
		star(g, x + 2.2f, y + 2.2f, size, c);
		float b = 0.5f + 0.5f * (float) Math.sin(t * 2.3f + 2);
		star(g, x + 6.8f, y + 0.6f, 1.1f + 0.9f * b, Pal.alpha(c, 0.35f + 0.6f * b));
		g.flush();
	}

	/** Four points, like light on a facet. */
	public static void star(Gfx g, float x, float y, float r, int c) {
		float w = r * 0.24f;
		g.orb(x, y, r * 1.5f, 2.4f, Pal.fade(c, 0.5f));
		int[] tips = {Pal.fade(c, 0.25f), 0xFFFFFFFF & Pal.mix(c, 0xFFFFFFFF, 0.75f), Pal.fade(c, 0.25f), Pal.mix(c, 0xFFFFFFFF, 0.75f)};
		g.poly(false, new float[] {x, y - r, x + w, y, x, y + r, x - w, y}, tips);
		g.poly(false, new float[] {x - r, y, x, y - w, x + r, y, x, y + w}, tips);
	}
}
