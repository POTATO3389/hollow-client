package dev.hollow.play;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Small crystals jump out of a slot when something is put into it. */
public final class Shards extends Module {
	public static final Shards ME = new Shards();

	private final Num many = num("many", "How many", 7, 2, 16, 1, "");
	private final Tint color = tint("color", "Colour", 0xFFB98BFF);

	private static final class Bit { float x, y, vx, vy, turn, spin, size, age, life, shine; }
	private final List<Bit> bits = new ArrayList<>();
	/** Slots that were filled since the last frame, as x and y. */
	private final List<float[]> filled = new ArrayList<>();
	private Item[] was = new Item[0];
	private int[] count = new int[0];
	private @Nullable Object screen;
	private long opened, last;

	private Shards() {
		super("shards", "Inventory shards", Cat.LOOK, "diamond", true, "Little crystals jump out when you put something into a slot.");
		yieldsTo("inventory_particles");
	}

	/** An item in a slot was drawn. */
	public void slot(int i, ItemStack s, float x, float y) {
		if (!on() || i < 0 || Mc.player() == null) return;
		Object m = Mc.screen();
		if (m != screen) {
			screen = m;
			opened = System.nanoTime();
			Arrays.fill(was, null);
			bits.clear();
		}
		if (i >= was.length) {
			was = Arrays.copyOf(was, i + 32);
			count = Arrays.copyOf(count, i + 32);
		}
		Item now = s.isEmpty() ? null : s.getItem();
		int n = s.getCount();
		// a chest gets its contents a moment after it has opened
		if (now != null && (now != was[i] || n > count[i]) && System.nanoTime() - opened > 350_000_000L) filled.add(new float[] {x + 8, y + 8});
		was[i] = now;
		count[i] = n;
	}

	/** After everything else in the inventory. */
	public void draw(GuiGraphicsExtractor raw) {
		long t = System.nanoTime();
		float dt = Math.min(0.05f, (t - last) / 1e9f);
		last = t;
		// many at once is scrolling or sorting
		if (filled.size() <= 6) for (float[] at : filled) burst(at[0], at[1]);
		filled.clear();
		if (bits.isEmpty()) return;
		Gfx g = Gfx.begin(raw);
		int base = color.get();
		for (int i = bits.size() - 1; i >= 0; i--) {
			Bit b = bits.get(i);
			b.age += dt;
			if (b.age >= b.life) { bits.remove(i); continue; }
			b.vy += 230 * dt;
			b.x += b.vx * dt;
			b.y += b.vy * dt;
			b.turn += b.spin * dt;
			float k = Math.min(1, (1 - b.age / b.life) * 2.2f), s = b.size * (0.55f + 0.45f * k);
			int c = Pal.mix(base, 0xFFFFFFFF, b.shine);
			g.orb(b.x, b.y, s * 1.7f, 2, Pal.fade(base, 0.35f * k));
			g.turned(false, b.x, b.y, s, s * 1.9f, b.turn, s * 0.45f, Gfx.ALL, Pal.fade(Pal.mix(c, 0xFFFFFFFF, 0.55f), k), Pal.fade(c, k));
		}
		g.flush();
	}

	private void burst(float x, float y) {
		var r = ThreadLocalRandom.current();
		if (bits.size() > 220) return;
		for (int i = 0; i < many.i(); i++) {
			Bit b = new Bit();
			float a = (float) (-Math.PI / 2 + (r.nextFloat() - 0.5f) * 3.6f), v = 26 + 46 * r.nextFloat();
			b.x = x + (float) Math.cos(a) * 5;
			b.y = y + (float) Math.sin(a) * 5;
			b.vx = (float) Math.cos(a) * v;
			b.vy = (float) Math.sin(a) * v - 14;
			b.turn = r.nextFloat() * 6.3f;
			b.spin = (r.nextFloat() - 0.5f) * 16;
			b.size = 1.3f + 1.5f * r.nextFloat();
			b.life = 0.38f + 0.32f * r.nextFloat();
			b.shine = 0.45f * r.nextFloat();
			bits.add(b);
		}
	}
}
