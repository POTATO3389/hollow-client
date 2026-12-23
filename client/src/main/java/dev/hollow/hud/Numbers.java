package dev.hollow.hud;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Input;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import dev.hollow.util.Fight;
import dev.hollow.util.Tps;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/** All the small displays that are a number or two. */
public final class Numbers {
	private Numbers() {}

	private static String f1(float v) { return String.format(Locale.ROOT, "%.1f", v); }
	private static String f2(float v) { return String.format(Locale.ROOT, "%.2f", v); }

	public static List<HudModule> all() {
		return List.of(new Fps(), new Cps(), new Ping(), new Coords(), new Reach(), new Combo(), new Pops(), new Cart(), new ServerIp(), new TpsHud(), new Clock(), new Day(), new Session(), new Memory(), new Speed(), new Elytra(), new Food(), new Light(), new Pack());
	}

	static final class Fps extends LineHud {
		private final Bool low = flag("low", "Show the worst second half", false, "Also shows the lowest number of the last ten seconds, which tells you more about stutter.");
		private final int[] seen = new int[10];
		private long next;
		private int n;
		Fps() { super("fps", "FPS", "gauge", true, "How many frames per second the game is drawing.", 0, 0, 6, 6); }
		@Override protected void lines(boolean sample) {
			int f = Mc.mc().getFps();
			row().val(Integer.toString(f)).lab("FPS");
			if (!low.on) return;
			long now = System.currentTimeMillis();
			if (now > next) { seen[n++ % seen.length] = f; next = now + 1000; }
			int min = f;
			for (int i = 0; i < Math.min(n, seen.length); i++) min = Math.min(min, seen[i]);
			val(Integer.toString(min)).lab("low");
		}
	}

	static final class Cps extends LineHud {
		private final Pick side = pick("side", "Show", 0, "Left", "Right", "Both");
		Cps() { super("cps", "CPS", "mouse-pointer-click", true, "How many times per second you click.", 0, 0, 6, 24); }
		@Override protected void lines(boolean sample) {
			String l = Integer.toString(sample ? 9 : Input.leftCps()), r = Integer.toString(sample ? 4 : Input.rightCps());
			row();
			if (side.i != 1) val(l);
			if (side.i == 2) lab("|");
			if (side.i != 0) val(r);
			lab("CPS");
		}
	}

	static final class Ping extends LineHud {
		Ping() { super("ping", "Ping", "wifi", true, "Delay between you and the server.", 0, 0, 58, 6); }
		private int ms() {
			var c = Mc.mc().getConnection();
			var i = c == null || Mc.player() == null ? null : c.getPlayerInfo(Mc.player().getUUID());
			return i == null ? -1 : i.getLatency();
		}
		@Override protected void lines(boolean sample) {
			int p = sample ? 34 : ms();
			if (p > 0) row().val(Integer.toString(p)).lab("ms");
			else if (sample || !Mc.mc().hasSingleplayerServer()) row().val("0").lab("ms");
		}
	}

	static final class Coords extends LineHud {
		private final Pick layout = pick("layout", "Layout", 0, "One line", "Stacked");
		private final Bool other = flag("other", "Nether and Overworld", false, "Also shows where you would be on the other side of a portal.");
		private final Bool facing = flag("facing", "Direction", true), biome = flag("biome", "Biome", true);
		Coords() { super("coords", "Coordinates", "map-pin", true, "Where you are, which way you look and in what biome.", 0, 0, 6, 42); }

		@Override protected void lines(boolean sample) {
			var p = Mc.player();
			if (p == null && !sample) return;
			if (dev.hollow.play.Streamer.hideCoords()) { row().lab("Coordinates hidden"); return; }
			double x = p == null ? 128 : p.getX(), y = p == null ? 71 : p.getY(), z = p == null ? -342 : p.getZ();
			String sx = Integer.toString((int) Math.floor(x)), sy = Integer.toString((int) Math.floor(y)), sz = Integer.toString((int) Math.floor(z));
			if (layout.i == 0) row().lab("XYZ").val(sx).val(sy).val(sz);
			else {
				row().lab("X").val(sx);
				row().lab("Y").val(sy);
				row().lab("Z").val(sz);
			}
			if (other.on) {
				boolean nether = p != null && p.level().dimension() == Level.NETHER, end = p != null && p.level().dimension() == Level.END;
				double k = nether ? 8 : 0.125;
				if (!end) row().lab(nether ? "Overworld" : "Nether").val(Integer.toString((int) Math.floor(x * k))).val(Integer.toString((int) Math.floor(z * k)));
			}
			if (facing.on) {
				Direction d = p == null ? Direction.NORTH : p.getDirection();
				String to = switch (d) { case NORTH -> "Z-"; case SOUTH -> "Z+"; case EAST -> "X+"; case WEST -> "X-"; default -> ""; };
				row().val(cap(d.getName())).lab(to);
			}
			if (biome.on) {
				String b = "Dark Forest";
				if (p != null) {
					var key = p.level().getBiome(p.blockPosition()).unwrapKey();
					b = key.map(k -> I18n.get(k.identifier().toLanguageKey("biome"))).orElse("");
				}
				if (!b.isEmpty()) row().val(b);
			}
		}
		private static String cap(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }
	}

	static final class Reach extends LineHud {
		private final Num stay = num("stay", "Stays for", 2, 1, 10, 1, "s");
		Reach() { super("reach", "Reach display", Cat.PVP, "ruler", false, "How far away your last hit was. It only measures, it never changes anything.", 0.5f, 0.5f, 40, 26); }
		@Override protected void lines(boolean sample) {
			if (sample || System.currentTimeMillis() - Fight.reachAt < stay.v * 1000) row().val(f2(sample ? 2.87f : Fight.reach)).lab("blocks");
		}
	}

	static final class Combo extends LineHud {
		Combo() { super("combo", "Combo", Cat.PVP, "swords", false, "Hits in a row without being hit back.", 0.5f, 0.5f, 40, 42); }
		@Override protected void lines(boolean sample) {
			int c = sample ? 5 : Fight.combo();
			if (c > 1) row().val(Integer.toString(c)).lab("hit combo");
		}
	}

	static final class Pops extends LineHud {
		private final Bool say = flag("say", "Say it above the hotbar", true, "\"Alex popped their 2nd totem\"");
		Pops() {
			super("pops", "Totem pops", Cat.PVP, "heart-pulse", false, "Counts totems used up by you and by whoever you fight.", 0.5f, 0.5f, 40, 58);
			Fight.LISTENERS.add(new Fight.Listener() {
				@Override public void popped(net.minecraft.world.entity.Entity who, int times) {
					if (on() && say.on && who != Mc.player() && who instanceof net.minecraft.world.entity.player.Player) Mc.actionBar(who.getName().getString() + " used " + (times == 1 ? "a totem" : times + " totems"));
				}
			});
		}
		@Override protected void lines(boolean sample) {
			int me = sample ? 1 : Fight.pops(Mc.player());
			var t = Fight.target();
			if (me > 0) row().lab("You").val(Integer.toString(me));
			if (sample) row().lab("Alex").val("3");
			else if (t != null && Fight.pops(t) > 0) row().lab(t.getName().getString()).val(Integer.toString(Fight.pops(t)));
		}
	}

	static final class ServerIp extends LineHud {
		ServerIp() { super("server", "Server address", "server", false, "The address of the server you are on.", 0.5f, 0, 0, 4); }
		@Override protected int queue() { return 3; }
		@Override protected void lines(boolean sample) {
			var s = Mc.mc().getCurrentServer();
			if (s != null) row().val(dev.hollow.play.Streamer.hideServer() ? "Hidden" : s.ip);
			else if (sample) row().val(dev.hollow.cafe.Cafe.address());
		}
	}

	static final class TpsHud extends LineHud {
		TpsHud() { super("tps", "Server TPS", "activity", false, "How well the server keeps up. 20 is perfect.", 0, 0, 110, 6); }
		@Override protected void lines(boolean sample) {
			float t = sample ? 20 : Tps.now();
			if (t >= 0) row().val(f1(t)).lab("TPS");
		}
	}

	static final class Clock extends LineHud {
		private static final DateTimeFormatter H24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT), H12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ROOT);
		private final Pick kind = pick("kind", "Format", 0, "24 hours", "12 hours");
		Clock() { super("clock", "Clock", "clock", false, "The real time, so you notice when it is 3 in the morning.", 1, 0, -6, 6); }
		@Override protected void lines(boolean sample) { row().val(LocalTime.now().format(kind.i == 0 ? H24 : H12)); }
	}

	static final class Day extends LineHud {
		private final Bool time = flag("time", "Time in the world", true);
		Day() { super("day", "Day counter", "calendar", false, "Which day it is in this world.", 1, 0, -6, 24); }
		@Override protected void lines(boolean sample) {
			var l = Mc.level();
			if (l == null && !sample) return;
			long t = l == null ? 1_007_000 : Mc.dayTime();
			row().lab("Day").val(Long.toString(t / 24000 + 1));
			if (time.on) { long m = (t % 24000 * 60 / 1000 + 360) % 1440; val(String.format(Locale.ROOT, "%02d:%02d", m / 60, m % 60)); }
		}
	}

	static final class Session extends LineHud {
		private static final long START = System.currentTimeMillis();
		Session() { super("session", "Play time", "hourglass", false, "How long you have been playing since the game started.", 1, 0, -6, 42); }
		@Override protected void lines(boolean sample) {
			long m = (System.currentTimeMillis() - START) / 60000;
			row();
			if (m >= 60) val(m / 60 + "").lab("h");
			val(m % 60 + "").lab("min");
		}
	}

	static final class Memory extends LineHud {
		private final Pick kind = pick("kind", "Show", 0, "Percent", "Gigabytes");
		Memory() { super("memory", "Memory", "memory-stick", false, "How much of its memory the game is using.", 1, 0, -6, 60); }
		@Override protected void lines(boolean sample) {
			Runtime r = Runtime.getRuntime();
			long used = r.totalMemory() - r.freeMemory(), max = r.maxMemory();
			if (kind.i == 0) row().val(used * 100 / max + "%").lab("memory");
			else row().val(f1(used / 1073741824f)).lab("of").val(f1(max / 1073741824f)).lab("GB");
		}
	}

	static final class Speed extends LineHud {
		private final Pick unit = pick("unit", "Unit", 0, "Blocks per second", "km/h");
		private final Bool up = flag("up", "Count up and down too", false);
		private float smooth;
		Speed() { super("speed", "Speed", "footprints", false, "How fast you are moving.", 0, 1, 6, -6); }
		@Override public void tick() {
			var p = Mc.player();
			if (p == null) return;
			var e = p.getRootVehicle();
			double dx = e.getX() - e.xo, dz = e.getZ() - e.zo, dy = up.on ? e.getY() - e.yo : 0;
			smooth += ((float) Math.sqrt(dx * dx + dy * dy + dz * dz) * 20 - smooth) * 0.35f;
			if (smooth < 0.02f) smooth = 0;
		}
		@Override protected void lines(boolean sample) {
			float v = sample ? 5.61f : smooth;
			if (unit.i == 0) row().val(f1(v)).lab("blocks/s"); else row().val(f1(v * 3.6f)).lab("km/h");
		}
	}

	static final class Elytra extends LineHud {
		private final Bool rockets = flag("rockets", "Rockets left", true), wear = flag("wear", "Time until it breaks", true), always = flag("always", "Also while on the ground", false);
		Elytra() { super("elytra", "Elytra panel", "feather", false, "Speed, pitch, height and how long your wings will last. Only shows, never steers.", 0.5f, 1, 0, -64); }
		@Override protected void lines(boolean sample) {
			var p = Mc.player();
			boolean fly = p != null && p.isFallFlying();
			if (!sample && (p == null || !fly && !(always.on && p.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)))) return;
			double v = p == null || sample && !fly ? 1.62 : Math.sqrt(p.distanceToSqr(p.xo, p.yo, p.zo));
			row().val(f1((float) v * 20)).lab("blocks/s").val(Math.round(p == null ? -12 : -p.getXRot()) + "\u00b0").lab("pitch");
			ItemStack w = p == null ? ItemStack.EMPTY : p.getItemBySlot(EquipmentSlot.CHEST);
			if (wear.on && (sample || w.isDamageableItem())) {
				int left = w.isDamageableItem() ? w.getMaxDamage() - w.getDamageValue() : 412;
				row().val(left / 60 + ":" + String.format(Locale.ROOT, "%02d", left % 60)).lab("of wings left");
			}
			if (rockets.on) {
				int n = p == null ? 128 : p.getInventory().countItem(Items.FIREWORK_ROCKET);
				if (n > 0 || sample) row().val(Integer.toString(n)).lab("rockets");
			}
		}
	}

	static final class Food extends LineHud {
		Food() { super("food", "Saturation", "drumstick", false, "The hidden part of your hunger bar that heals you.", 0.5f, 1, 124, -30); }
		@Override protected void lines(boolean sample) {
			var p = Mc.player();
			if (p != null || sample) row().val(f1(p == null ? 12.8f : p.getFoodData().getSaturationLevel())).lab("saturation");
		}
	}

	static final class Light extends LineHud {
		private final Bool sky = flag("sky", "Light from the sky", false);
		Light() { super("light", "Light level", "lightbulb", false, "Block light where you stand. Monsters can only spawn at 0.", 0, 0, 58, 24); }
		@Override protected void lines(boolean sample) {
			var p = Mc.player();
			if (p == null && !sample) return;
			BlockPos at = p == null ? BlockPos.ZERO : BlockPos.containing(p.getX(), p.getY() + 0.1, p.getZ());
			row().val(Integer.toString(p == null ? 14 : p.level().getBrightness(LightLayer.BLOCK, at))).lab("light");
			if (sky.on) val(Integer.toString(p == null ? 15 : p.level().getBrightness(LightLayer.SKY, at))).lab("sky");
		}
	}

	static final class Pack extends LineHud {
		private String name = "";
		private long next;
		Pack() { super("pack", "Resource pack", "palette", false, "The name of the resource pack on top.", 1, 1, -6, -6); }
		@Override protected void lines(boolean sample) {
			if (System.currentTimeMillis() > next) {
				next = System.currentTimeMillis() + 2000;
				name = "";
				for (var p : Mc.mc().getResourcePackRepository().getSelectedPacks()) if (p.getId().startsWith("file/")) name = p.getTitle().getString().replaceAll("\u00a7.", "").replaceAll("\\.zip$", "");
			}
			if (!name.isEmpty()) row().val(name);
			else if (sample) row().val("Your resource pack");
		}
	}
}
