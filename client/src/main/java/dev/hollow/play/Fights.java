package dev.hollow.play;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.mixin.EntityAccess;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import dev.hollow.ui.Sfx;
import dev.hollow.util.Fight;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Makes fights feel right on a slow connection. The game waits for the server before it shows the result of
 * some actions; these show it at once and put things back if the server disagrees. Nothing is sent to the
 * server that the game would not send, and a server can switch all of it off.
 */
public final class Fights {
	private Fights() {}

	public static final Crystals CRYSTALS = new Crystals();
	public static final Anchors ANCHORS = new Anchors();
	public static final Wings WINGS = new Wings();
	public static final Hits HITS = new Hits();
	public static final Tnt TNT = new Tnt();

	public static List<Module> all() { return List.of(CRYSTALS, ANCHORS, WINGS, HITS, TNT); }
	public static List<Module> predictions() { return List.of(CRYSTALS, ANCHORS, WINGS); }

	// ---------------------------------------------------------------- crystals
	public static final class Crystals extends Module {
		private record Gone(EndCrystal e, long at) {}
		private final List<Gone> gone = new ArrayList<>();
		Crystals() {
			super("crystals", "Smooth crystals", Cat.PVP, "gem", false, "A crystal you hit disappears at once instead of after your ping. It comes back if the server says no.");
			yieldsTo("marlowcrystal", "clientsidecrystals_bundle", "clientsidecrystals");
		}

		public void attacked(LocalPlayer p, Entity e) {
			if (!on() || !(e instanceof EndCrystal c) || c.isRemoved() || damage(p) <= 0) return;
			c.setRemoved(Entity.RemovalReason.KILLED);
			gone.add(new Gone(c, System.currentTimeMillis()));
		}

		/** What a hit would do; weakness can make it nothing. */
		private static double damage(LocalPlayer p) {
			double[] d = {1};
			p.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (a, m) -> { if (a.equals(Attributes.ATTACK_DAMAGE) && m.operation() == AttributeModifier.Operation.ADD_VALUE) d[0] += m.amount(); });
			var s = p.getEffect(MobEffects.STRENGTH);
			var w = p.getEffect(MobEffects.WEAKNESS);
			return d[0] + (s == null ? 0 : 3 * (s.getAmplifier() + 1)) - (w == null ? 0 : 4 * (w.getAmplifier() + 1));
		}

		/** The server confirmed it. */
		public void removed(int id) { gone.removeIf(g -> g.e.getId() == id); }

		@Override public void tick() {
			if (gone.isEmpty()) return;
			var level = Mc.level();
			if (level == null) { gone.clear(); return; }
			var c = Mc.mc().getConnection();
			var i = c == null || Mc.player() == null ? null : c.getPlayerInfo(Mc.player().getUUID());
			long wait = 500 + 2L * (i == null ? 0 : Math.min(1000, i.getLatency())), now = System.currentTimeMillis();
			for (Iterator<Gone> it = gone.iterator(); it.hasNext(); ) {
				Gone g = it.next();
				if (now - g.at < wait) continue;
				it.remove();
				if (g.e.level() == level && level.getEntity(g.e.getId()) == null) {
					((EntityAccess) g.e).hollow$unsetRemoved();
					level.addEntity(g.e);
				}
			}
		}
	}

	// ---------------------------------------------------------------- anchors
	public static final class Anchors extends Module {
		Anchors() {
			super("anchors", "Smooth anchors", Cat.PVP, "anchor", false, "A respawn anchor you blow up disappears at once instead of after your ping.");
			yieldsTo("herosanchoroptimizer", "anchoroptimizer", "client_side_anchors");
		}
		/** Runs inside the game's own block prediction, so the server's answer always wins. */
		public void used(BlockState s, Level level, BlockPos pos) {
			if (!on() || !level.isClientSide() || level.dimension() == Level.NETHER || s.getValue(RespawnAnchorBlock.CHARGE) == 0) return;
			level.removeBlock(pos, false);
		}
	}

	// ---------------------------------------------------------------- wings
	public static final class Wings extends Module {
		Wings() {
			super("wings", "Smooth elytra", Cat.PVP, "feather", false, "Stop gliding the moment you take your wings off, not after your ping.");
			yieldsTo("heroselytraoptimizer");
		}
		@Override public void tick() {
			var p = Mc.player();
			if (p == null || !p.isFallFlying()) return;
			for (EquipmentSlot s : EquipmentSlot.VALUES) if (LivingEntity.canGlideUsing(p.getItemBySlot(s), s)) return;
			p.stopFallFlying();
		}
	}

	// ---------------------------------------------------------------- hits
	public static final class Hits extends Module implements Fight.Listener {
		private final Pick sound = pick("sound", "Sound", 1, "None", "Chime", "Click"), spark = pick("spark", "Sparks", 2, "None", "Critical", "Amethyst");
		private final Num many = this.<Num>add(new Num("many", "How many", 1, 0.5f, 3, 0.5f, "x", null)).when(() -> spark.i > 0);
		private final Bool rise = flag("rise", "Higher with every hit of a combo", true);
		Hits() { super("hits", "Hit effects", Cat.PVP, "sparkles", false, "A chime and a burst of amethyst when you land a hit."); Fight.LISTENERS.add(this); }
		@Override public void landed(Entity e) {
			if (!on() || Mc.level() == null) return;
			if (sound.i > 0) Sfx.hit(sound.i == 1, rise.on ? Math.min(2, 0.9f + Fight.combo * 0.09f) : 1.1f);
			if (spark.i == 1) for (int i = 0; i < Math.round(many.v); i++) Mc.mc().particleEngine.createTrackingEmitter(e, ParticleTypes.CRIT);
			if (spark.i == 2) {
				var r = Mc.level().getRandom();
				for (int i = 0; i < 14 * many.v; i++) {
					double a = r.nextDouble() * Math.PI * 2, k = e.getBbWidth() * (0.4 + r.nextDouble() * 0.5);
					Mc.level().addParticle(new DustParticleOptions(Pal.wave(r.nextFloat()) & 0xFFFFFF, 0.7f + r.nextFloat() * 0.6f), e.getX() + Math.cos(a) * k, e.getY() + e.getBbHeight() * (0.3 + r.nextDouble() * 0.6), e.getZ() + Math.sin(a) * k, 0, 0.05, 0);
				}
			}
		}
	}

	// ---------------------------------------------------------------- tnt
	public static final class Tnt extends Module {
		private final Num size = num("size", "Size", 1, 0.6f, 2, 0.1f, "%");
		private final Bool carts = flag("carts", "Minecarts with TNT too", true);
		Tnt() { super("tnt", "TNT timer", Cat.PVP, "bomb", false, "Shows how long until TNT goes off."); }

		/** Ticks left, or -1 when it is not burning. */
		private int fuse(Entity e) {
			if (e instanceof PrimedTnt t) return t.getFuse();
			return carts.on && e instanceof MinecartTNT c && c.isPrimed() ? c.getFuse() : -1;
		}
	}

	public static void labels(Gfx g, float sw, float sh) {
		if (!TNT.on() || Mc.level() == null || Mc.player() == null) return;
		float[] at = new float[2];
		float part = Mc.partial();
		for (Entity e : Mc.level().entitiesForRendering()) {
			int fuse = TNT.fuse(e);
			if (fuse < 0 || e.distanceToSqr(Mc.player()) > 48 * 48 || !Mc.player().hasLineOfSight(e)) continue;
			if (!Mc.project(e.getPosition(part).add(0, e instanceof PrimedTnt ? 1.35 : 1.55, 0), sw, sh, at)) continue;
			float left = Math.max(0, (fuse - part) / 20f), d = (float) Math.sqrt(e.distanceToSqr(Mc.player())), k = TNT.size.v * Math.max(0.6f, Math.min(1.3f, 9 / Math.max(1, d)));
			int c = left > 2 ? Pal.mix(Pal.WARN, Pal.GOOD, Math.min(1, (left - 2) / 2)) : Pal.mix(Pal.BAD, Pal.WARN, left / 2);
			String s = String.format(Locale.ROOT, "%.1f", left);
			float w = g.width(Face.HEAVY, 10, s) + 10;
			g.push();
			g.move(at[0], at[1]);
			g.scale(k);
			g.gem(-w / 2, -7, w, 14, 4, 0xC8160C2B);
			g.gemLine(-w / 2, -7, w, 14, 4, Gfx.GEM, 1, Pal.alpha(c, 0.8f));
			g.textCM(Face.HEAVY, 10, s, 0, 0, c);
			g.pop();
		}
	}
}
