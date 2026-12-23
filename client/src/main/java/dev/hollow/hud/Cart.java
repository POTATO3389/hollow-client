package dev.hollow.hud;

import dev.hollow.module.Input;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BaseRailBlock;

/** How fast a minecart with TNT was set up and shot, in whatever order that was done. */
public final class Cart extends LineHud {
	private final Pick unit = pick("unit", "Count in", 0, "Milliseconds", "Ticks", "Frames");
	private final Bool steps = flag("steps", "Every step", true, "Also shows when the rail, the cart and the shot came."), best = flag("best", "Best time since you joined", true), stay = flag("stay", "Always on the screen", false);
	private final Num hold = this.<Num>add(new Num("hold", "Stays for", 6, 2, 30, 1, "s", null)).when(() -> !stay.on);

	private static final int RAIL = 0, CART = 1, SHOT = 2;
	private static final String[] NAMES = {"rail", "cart", "shot"};
	/** Longer ago than this and it belongs to another try. */
	private static final long TRY = 4_000_000_000L;

	private record Step(int what, long time, long frame) {}
	private static List<Step> now = new ArrayList<>(), done = List.of(), record = List.of();

	Cart() {
		super("cart", "Cart timer", Cat.PVP, "hourglass", false, "How fast you place a rail and a TNT cart and shoot it.", 0.5f, 0.5f, 40, 74);
		ClientPlayConnectionEvents.INIT.register((h, mc) -> joined());
		yieldsTo("tntcarttimer");
	}

	/** The hand did something: placed what it held, or shot. */
	public static void placed(ItemStack held) {
		if (held.is(Items.TNT_MINECART)) step(CART);
		else if (held.getItem() instanceof BlockItem b && b.getBlock() instanceof BaseRailBlock) step(RAIL);
	}
	public static void shot() { step(SHOT); }
	private static void joined() { record = done = List.of(); now.clear(); }

	private static void step(int what) {
		// the click itself is more exact than the game tick in which it is handled
		long click = Input.rightAt(), n = System.nanoTime(), at = n - click > 70_000_000L ? n : click;
		now.removeIf(s -> s.what == what || at - s.time > TRY);
		now.add(new Step(what, at, dev.hollow.Hollow.frames));
		if (now.size() < 3) return;
		done = now;
		now = new ArrayList<>();
		if (record.isEmpty() || length(done) < length(record)) record = done;
	}

	private static long length(List<Step> l) { return l.getLast().time - l.getFirst().time; }

	private String text(Step a, Step b) {
		return switch (unit.i) {
			case 1 -> String.format(Locale.ROOT, "%.1f", (b.time - a.time) / 5e7);
			case 2 -> Long.toString(b.frame - a.frame);
			default -> Long.toString(Math.round((b.time - a.time) / 1e6));
		};
	}
	private String unit() { return unit.i == 1 ? "ticks" : unit.i == 2 ? "frames" : "ms"; }

	private static final List<Step> SAMPLE = List.of(new Step(RAIL, 0, 0), new Step(CART, 148_000_000L, 21), new Step(SHOT, 296_000_000L, 42));

	@Override protected void lines(boolean sample) {
		List<Step> l = sample && done.isEmpty() ? SAMPLE : done;
		if (l.isEmpty()) { if (stay.on) row().lab("No cart yet"); return; }
		if (!sample && !stay.on && System.nanoTime() - l.getLast().time > hold.v * 1e9) return;
		row().val(text(l.getFirst(), l.getLast())).lab(unit());
		if (steps.on) {
			row();
			for (int i = 0; i < l.size(); i++) { lab(NAMES[l.get(i).what]); if (i < l.size() - 1) val("+" + text(l.get(i), l.get(i + 1))); }
		}
		List<Step> r = record.isEmpty() ? l : record;
		if (best.on) row().lab("best").val(text(r.getFirst(), r.getLast())).lab(unit());
	}
}
