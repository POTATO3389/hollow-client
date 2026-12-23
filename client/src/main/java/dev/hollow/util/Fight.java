package dev.hollow.util;

import dev.hollow.compat.Mc;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** Keeps score during fights, from what the game already tells every player. */
public final class Fight {
	private Fight() {}

	public interface Listener {
		default void swung(Entity target) {}
		default void landed(Entity target) {}
		default void popped(Entity who, int times) {}
	}
	public static final List<Listener> LISTENERS = new ArrayList<>();

	public static float reach;
	public static long reachAt, comboAt;
	public static int combo;
	private static int target = -1;
	private static final Int2IntOpenHashMap POPS = new Int2IntOpenHashMap();

	public static void init() {
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && player == Mc.player()) {
				var eye = player.getEyePosition();
				reach = (float) Math.sqrt(hit != null ? hit.getLocation().distanceToSqr(eye) : entity.getBoundingBox().distanceToSqr(eye));
				reachAt = System.currentTimeMillis();
				if (target != entity.getId()) { combo = 0; target = entity.getId(); }
				for (Listener l : LISTENERS) l.swung(entity);
			}
			return InteractionResult.PASS;
		});
	}

	public static void hurt(int victim, int cause) {
		var me = Mc.player();
		if (me == null) return;
		if (victim == me.getId()) { if (cause != me.getId() && cause >= 0) combo = 0; }
		else if (cause == me.getId() && victim == target) {
			combo++;
			comboAt = System.currentTimeMillis();
			Entity e = me.level().getEntity(victim);
			if (e != null) for (Listener l : LISTENERS) l.landed(e);
		}
	}

	public static void pop(Entity who) {
		int n = POPS.addTo(who.getId(), 1) + 1;
		for (Listener l : LISTENERS) l.popped(who, n);
	}

	public static void died(int id) {
		POPS.remove(id);
		if (id == target) { combo = 0; target = -1; }
	}

	public static int pops(@Nullable Entity e) { return e == null ? 0 : POPS.get(e.getId()); }
	public static int combo() { return System.currentTimeMillis() - comboAt > 3000 ? 0 : combo; }
	public static @Nullable Player target() { return target >= 0 && Mc.level() != null && Mc.level().getEntity(target) instanceof Player p ? p : null; }

	public static void clear() { POPS.clear(); combo = 0; target = -1; }
}
