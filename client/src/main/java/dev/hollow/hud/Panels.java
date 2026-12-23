package dev.hollow.hud;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Input;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
//#if MC >= 260300
import net.minecraft.client.gui.Hud;
//#else
import net.minecraft.client.gui.Gui;
//#endif

/** The displays that are more than a line of text. */
public final class Panels {
	private Panels() {}

	public static List<HudModule> all() { return List.of(new Keys(), new Armour(), new Effects(), new Compass(), new Bag(), new Counters(), new Cooldowns(), new Looking()); }

	// ---------------------------------------------------------------- keys
	static final class Keys extends HudModule {
		private final Bool mouse = flag("mouse", "Mouse buttons", true), cps = flag("cps", "Clicks per second on them", true), space = flag("space", "Space bar", true), sneak = flag("sneak", "Sneak and sprint", false);
		private final Tint lit = tint("lit", "Pressed colour", 0xE6A56BFF);
		private final Num gap = num("gap", "Gap", 2, 0, 6, 1, "px");
		private final float[] glow = new float[9];
		private long last;
		Keys() { super("keys", "Keystrokes", Cat.HUD, "keyboard", true, "Shows WASD, the mouse buttons and the space bar as you press them.", 0, 0.5f, 6, 8); }

		@Override public void measure(Gfx g, boolean sample) {
			float k = 20, d = gap.v;
			w = k * 3 + d * 2;
			h = k * 2 + d + (mouse.on ? k + d : 0) + (space.on ? 10 + d : 0) + (sneak.on ? 14 + d : 0);
		}

		@Override public void paint(Gfx g, boolean sample) {
			long now = System.nanoTime();
			float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f), k = 20, d = gap.v, y = 0, half = (w - d) / 2;
			last = now;
			var o = Mc.mc().options;
			key(g, 0, o.keyUp, k + d, y, k, k, dt, false); y += k + d;
			key(g, 1, o.keyLeft, 0, y, k, k, dt, false);
			key(g, 2, o.keyDown, k + d, y, k, k, dt, sample);
			key(g, 3, o.keyRight, (k + d) * 2, y, k, k, dt, false); y += k + d;
			if (mouse.on) {
				button(g, 4, o.keyAttack, "LMB", sample ? 9 : Input.leftCps(), 0, y, half, k, dt, sample);
				button(g, 5, o.keyUse, "RMB", sample ? 0 : Input.rightCps(), half + d, y, half, k, dt, false);
				y += k + d;
			}
			if (space.on) {
				float t = cap(g, 6, o.keyJump.isDown(), 0, y, w, 10, dt);
				g.gem(w / 2 - 11, y + 4.2f, 22, 1.6f, 0.7f, Pal.mix(label.get(), 0xFFFFFFFF, t));
				y += 10 + d;
			}
			if (sneak.on) {
				small(g, 7, o.keyShift, "Sneak", 0, y, half, dt);
				small(g, 8, o.keySprint, "Sprint", half + d, y, half, dt);
			}
		}

		private float cap(Gfx g, int i, boolean down, float x, float y, float kw, float kh, float dt) {
			glow[i] += ((down ? 1 : 0) - glow[i]) * (1 - (float) Math.exp(-(down ? 40 : 14) * dt));
			float t = glow[i];
			panel(g, x, y, kw, kh);
			if (t > 0.01f) {
				float cut = style.i == 0 ? Math.min(4.5f, kh * 0.3f) : 0;
				g.gem(x, y, kw, kh, cut, Pal.fade(lit.get(i * 0.1f), t));
				if (style.i == 0) g.gemLine(x, y, kw, kh, cut, Gfx.GEM, 1, Pal.alpha(Pal.SHINE, 0.8f * t));
			}
			return t;
		}

		private void key(Gfx g, int i, KeyMapping k, float x, float y, float kw, float kh, float dt, boolean demo) {
			float t = cap(g, i, demo || k.isDown(), x, y, kw, kh, dt);
			String n = k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
			if (n.length() > 2) n = n.substring(0, 1);
			float s = 10.5f;
			put(g, Face.DISPLAY, s, n, x + (kw - wide(g, Face.DISPLAY, s, n)) / 2, y + kh / 2 - Face.DISPLAY.cap * s / 2, Pal.mix(ink.get(i * 0.08f), 0xFFFFFFFF, t));
		}

		private void small(Gfx g, int i, KeyMapping k, String n, float x, float y, float kw, float dt) {
			float t = cap(g, i, k.isDown(), x, y, kw, 14, dt), s = 6.8f;
			put(g, Face.DISPLAY, s, n, x + (kw - wide(g, Face.DISPLAY, s, n)) / 2, y + 7 - Face.DISPLAY.cap * s / 2, Pal.mix(label.get(), 0xFFFFFFFF, t));
		}

		private void button(Gfx g, int i, KeyMapping k, String n, int clicks, float x, float y, float kw, float kh, float dt, boolean demo) {
			float t = cap(g, i, demo || k.isDown(), x, y, kw, kh, dt), s = 8f;
			int c = Pal.mix(ink.get(i * 0.08f), 0xFFFFFFFF, t);
			if (!cps.on) { put(g, Face.DISPLAY, s, n, x + (kw - wide(g, Face.DISPLAY, s, n)) / 2, y + kh / 2 - Face.DISPLAY.cap * s / 2, c); return; }
			put(g, Face.DISPLAY, s, n, x + (kw - wide(g, Face.DISPLAY, s, n)) / 2, y + 4.2f, c);
			String v = clicks + " CPS";
			put(g, Face.DISPLAY, 5.6f, v, x + (kw - wide(g, Face.DISPLAY, 5.6f, v)) / 2, y + 12.2f, Pal.mix(label.get(), 0xFFFFFFFF, t));
		}
	}

	// ---------------------------------------------------------------- armour
	private static int health(float left) { return left > 0.6f ? Pal.GOOD : left > 0.3f ? Pal.mix(Pal.WARN, Pal.GOOD, (left - 0.3f) / 0.3f) : Pal.mix(Pal.BAD, Pal.WARN, left / 0.3f); }

	static final class Armour extends HudModule {
		private final Pick way = pick("way", "Direction", 0, "Down", "Across"), show = pick("show", "Durability", 0, "Number", "Percent", "None");
		private final Bool hand = flag("hand", "What you hold", true), bar = flag("bar", "Wear bar", false), warn = flag("warn", "Blink when nearly broken", true);
		private final List<ItemStack> list = new ArrayList<>();
		private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
		private static final Item[] DEMO = {Items.NETHERITE_HELMET, Items.ELYTRA, Items.DIAMOND_LEGGINGS, Items.NETHERITE_BOOTS, Items.NETHERITE_SWORD, Items.TOTEM_OF_UNDYING};
		Armour() { super("armour", "Armour", Cat.HUD, "shield", true, "Your armour and how much longer it will last.", 1, 1, -6, -30); }

		@Override public boolean empty() { return list.isEmpty(); }
		@Override public void measure(Gfx g, boolean sample) {
			list.clear();
			var p = Mc.player();
			for (int i = 0; i < SLOTS.length; i++) {
				if (i > 3 && !hand.on) break;
				ItemStack s = p == null ? ItemStack.EMPTY : p.getItemBySlot(SLOTS[i]);
				if (s.isEmpty() && sample && (p == null || i < 4)) { s = new ItemStack(DEMO[i]); if (s.isDamageableItem()) s.setDamageValue(s.getMaxDamage() * (i + 1) * 13 / 100); }
				if (!s.isEmpty()) list.add(s);
			}
			float tw = show.i == 2 ? 0 : show.i == 1 ? 26 : 25;
			if (way.i == 0) { w = 16 + tw + 8; h = list.size() * 17 + 5; }
			else { w = list.size() * (18 + tw) + 5; h = 21; }
		}

		private String text(ItemStack s) {
			if (!s.isDamageableItem()) return s.getCount() > 1 || !s.is(Items.TOTEM_OF_UNDYING) && s.getMaxStackSize() > 1 ? Integer.toString(count(s)) : "";
			int left = s.getMaxDamage() - s.getDamageValue();
			return show.i == 1 ? left * 100 / s.getMaxDamage() + "%" : Integer.toString(left);
		}
		private static int count(ItemStack s) { var p = Mc.player(); return p == null ? s.getCount() : Math.max(s.getCount(), p.getInventory().countItem(s.getItem())); }

		@Override public void paint(Gfx g, boolean sample) {
			panel(g, 0, 0, w, h);
			float step = way.i == 0 ? 17 : (w - 5) / Math.max(1, list.size());
			boolean flip = way.i == 0 && ax > 0.75f;
			for (int i = 0; i < list.size(); i++) {
				ItemStack s = list.get(i);
				float x = way.i == 0 ? 4 : 4 + i * step, y = way.i == 0 ? 3 + i * step : 2.5f, ix = flip ? w - 20 : x;
				g.item(s, ix, y, 16);
				float left = s.isDamageableItem() ? 1 - (float) s.getDamageValue() / s.getMaxDamage() : 1;
				if (bar.on && s.isDamageableItem()) {
					g.rect(ix + 1, y + 14, 14, 1.4f, 0xCC120A21);
					g.rect(ix + 1, y + 14, 14 * left, 1.4f, health(left));
				}
				if (show.i == 2) continue;
				String t = text(s);
				int c = s.isDamageableItem() ? Pal.mix(ink.get(i * 0.08f), health(left), left > 0.6f ? 0.35f : 1) : label.get(i * 0.08f);
				if (warn.on && s.isDamageableItem() && left < 0.1f && System.currentTimeMillis() / 350 % 2 == 0) c = Pal.fade(c, 0.35f);
				float ty = y + 8 - Face.DISPLAY.cap * 4.4f;
				if (flip) put(g, Face.DISPLAY, 8.8f, t, w - 24 - wide(g, Face.DISPLAY, 8.8f, t), ty, c);
				else put(g, Face.DISPLAY, 8.8f, t, x + 20, ty, c);
			}
		}
	}

	// ---------------------------------------------------------------- potions
	static final class Effects extends HudModule {
		private final Pick look = pick("look", "Layout", 0, "List", "Rings");
		private final Bool blink = flag("blink", "Blink when it runs out", true);
		public final Bool hide = flag("hide", "Hide the normal icons", true);
		private final List<MobEffectInstance> list = new ArrayList<>();
		private final Map<Holder<MobEffect>, Integer> longest = new HashMap<>();
		static Effects self;
		Effects() { super("effects", "Potion effects", Cat.HUD, "flask-round", true, "What is working on you and for how long.", 1, 0, -6, 6); self = this; }

		@Override public boolean empty() { return list.isEmpty(); }
		@Override public void measure(Gfx g, boolean sample) {
			list.clear();
			var p = Mc.player();
			if (p != null) for (MobEffectInstance e : p.getActiveEffects()) if (e.showIcon()) list.add(e);
			if (list.isEmpty() && sample) { list.add(new MobEffectInstance(MobEffects.SPEED, 1900, 1)); list.add(new MobEffectInstance(MobEffects.REGENERATION, 420, 0)); list.add(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 5200, 0)); }
			list.sort((a, b) -> Integer.compare(b.isInfiniteDuration() ? Integer.MAX_VALUE : b.getDuration(), a.isInfiniteDuration() ? Integer.MAX_VALUE : a.getDuration()));
			longest.keySet().removeIf(k -> list.stream().noneMatch(e -> e.getEffect().equals(k)));
			for (MobEffectInstance e : list) longest.merge(e.getEffect(), e.getDuration(), Math::max);
			if (look.i == 0) {
				float tw = 40;
				for (MobEffectInstance e : list) tw = Math.max(tw, wide(g, Face.DISPLAY, 8.6f, name(e)));
				w = tw + 31; h = list.size() * 22 + 4;
			} else { w = list.size() * 26 + 4; h = 37; }
		}

		private static String name(MobEffectInstance e) {
			String n = I18n.get(e.getDescriptionId());
			int a = e.getAmplifier();
			return a > 0 && a < 10 ? n + " " + I18n.get("enchantment.level." + (a + 1)) : a >= 10 ? n + " " + (a + 1) : n;
		}
		private static String time(MobEffectInstance e) {
			if (e.isInfiniteDuration()) return "Forever";
			int s = e.getDuration() / 20;
			return s >= 3600 ? s / 3600 + ":" + String.format(Locale.ROOT, "%02d:%02d", s / 60 % 60, s % 60) : s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60);
		}
		private static net.minecraft.resources.Identifier sprite(MobEffectInstance e) {
			//#if MC >= 260300
			return Hud.getMobEffectSprite(e.getEffect());
			//#else
			return Gui.getMobEffectSprite(e.getEffect());
			//#endif
		}

		@Override public void paint(Gfx g, boolean sample) {
			panel(g, 0, 0, w, h);
			boolean flip = look.i == 0 && ax > 0.75f;
			for (int i = 0; i < list.size(); i++) {
				MobEffectInstance e = list.get(i);
				int own = 0xFF000000 | e.getEffect().value().getColor();
				float part = e.isInfiniteDuration() ? 1 : (float) e.getDuration() / Math.max(1, longest.getOrDefault(e.getEffect(), 1));
				boolean low = !e.isInfiniteDuration() && e.getDuration() < 200;
				float a = blink.on && low && System.currentTimeMillis() / 300 % 2 == 0 ? 0.35f : 1;
				float cx = look.i == 0 ? flip ? w - 14 : 14 : 15 + i * 26, cy = look.i == 0 ? 13 + i * 22 : 15;
				g.ring(cx, cy, 10, 1.6f, Pal.alpha(own, 0.22f));
				if (part > 0.01f) g.arc(cx, cy, 10, 1.6f, 0, -part, own, Pal.mix(own, 0xFFFFFFFF, 0.35f));
				g.push();
				g.fade(a);
				var id = sprite(e);
				g.vanilla(cx - 7, cy - 7, 14 / 18f, () -> g.raw.blitSprite(RenderPipelines.GUI_TEXTURED, id, 0, 0, 18, 18));
				String t = time(e);
				int tc = low ? Pal.WARN : label.get(i * 0.08f);
				if (look.i == 0) {
					String n = name(e);
					float y = 7.2f + i * 22;
					put(g, Face.DISPLAY, 8.6f, n, flip ? w - 28 - wide(g, Face.DISPLAY, 8.6f, n) : 28, y, ink.get(i * 0.08f));
					put(g, Face.DISPLAY, 7.4f, t, flip ? w - 28 - wide(g, Face.DISPLAY, 7.4f, t) : 28, y + 9.6f, tc);
				} else put(g, Face.DISPLAY, 6.8f, t, cx - wide(g, Face.DISPLAY, 6.8f, t) / 2, 28.4f, tc);
				g.pop();
			}
		}
	}

	/** Whether the game's own effect icons in the corner should be left out. */
	public static boolean hidesEffects() { return Effects.self != null && Effects.self.on() && Effects.self.hide.on; }

	// ---------------------------------------------------------------- compass
	/** Something to point at on the compass. */
	public record Mark(double x, double z, int color, String icon) {}
	public static final List<java.util.function.Consumer<List<Mark>>> MARKS = new ArrayList<>();

	static final class Compass extends HudModule {
		private final Num wide = num("wide", "Width", 190, 90, 340, 10, "px");
		private final Bool degrees = flag("degrees", "Degrees", true);
		private final Tint north = tint("north", "North colour", 0xFFFECBE6);
		private final List<Mark> marks = new ArrayList<>();
		private static final String[] NAMES = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
		Compass() { super("compass", "Compass", Cat.HUD, "compass", false, "A strip with directions, your waypoints and where you died.", 0.5f, 0, 0, 4); }
		@Override protected int queue() { return 2; }
		@Override public void measure(Gfx g, boolean sample) { w = wide.v; h = degrees.on ? 27 : 18; }

		@Override public void paint(Gfx g, boolean sample) {
			var p = Mc.player();
			float yaw = p == null ? 168 : p.getViewYRot(Mc.partial()), span = 170;
			panel(g, 0, 0, w, 18);
			g.push();
			g.clip(2, 0, w - 4, 18);
			for (int i = 0; i < 24; i++) {
				float d = wrap(i * 15 - yaw), x = w / 2 + d / span * w, a = 1 - Math.min(1, Math.abs(d) / (span / 2));
				if (a <= 0) continue;
				a = Math.min(1, a * 1.8f);
				if (i % 3 != 0) { g.rect(x - 0.35f, 7, 0.7f, 4, Pal.fade(label.get(), 0.7f * a)); continue; }
				String n = NAMES[i / 3];
				float s = n.length() == 1 ? 9.5f : 6.8f;
				put(g, Face.DISPLAY, s, n, x - wide(g, Face.DISPLAY, s, n) / 2, 9 - Face.DISPLAY.cap * s / 2, Pal.fade(i == 12 ? north.get() : n.length() == 1 ? ink.get() : label.get(), a));
			}
			marks.clear();
			for (var m : MARKS) m.accept(marks);
			if (p != null) for (Mark m : marks) {
				double dx = m.x - p.getX(), dz = m.z - p.getZ();
				float d = wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw), x = w / 2 + Math.max(-w / 2 + 6, Math.min(w / 2 - 6, d / span * w));
				g.orb(x, 9, 9, 2, Pal.alpha(m.color, 0.5f));
				g.iconC(m.icon, x, 9, 8.5f, m.color);
			}
			g.pop();
			g.poly(false, new float[] {w / 2 - 3, 0, w / 2 + 3, 0, w / 2, 3.6f}, new int[] {Pal.SHINE});
			if (degrees.on) {
				String t = Math.floorMod(Math.round(yaw + 180), 360) + "\u00b0";
				put(g, Face.DISPLAY, 7.4f, t, w / 2 - wide(g, Face.DISPLAY, 7.4f, t) / 2, 20.6f, label.get());
			}
		}
		private static float wrap(float d) { d = d % 360; return d > 180 ? d - 360 : d < -180 ? d + 360 : d; }
	}

	// ---------------------------------------------------------------- inventory
	static final class Bag extends HudModule {
		private final Bool empty = flag("whenempty", "Even when it is empty", false);
		private boolean any;
		Bag() { super("bag", "Inventory", Cat.HUD, "grid-3x3", false, "Your backpack without opening it.", 0.5f, 1, 0, -70); }
		@Override public boolean empty() { return !any && !empty.on; }
		@Override public void measure(Gfx g, boolean sample) {
			w = 9 * 17 + 7; h = 3 * 17 + 7;
			any = sample;
			var p = Mc.player();
			if (p != null) for (int i = 9; i < 36 && !any; i++) any = !p.getInventory().getItem(i).isEmpty();
		}
		@Override public void paint(Gfx g, boolean sample) {
			panel(g, 0, 0, w, h);
			var p = Mc.player();
			for (int i = 0; i < 27; i++) {
				float x = 4 + i % 9 * 17, y = 4 + i / 9 * 17;
				if (style.i != 2) g.gem(x - 0.2f, y - 0.2f, 16.4f, 16.4f, 3, 0x38000000);
			}
			for (int i = 0; i < 27; i++) {
				float x = 4 + i % 9 * 17, y = 4 + i / 9 * 17;
				ItemStack s = p == null ? sample && i % 7 == 2 ? new ItemStack(Items.AMETHYST_SHARD, i + 5) : ItemStack.EMPTY : p.getInventory().getItem(i + 9);
				if (!s.isEmpty()) g.itemWithCount(s, x, y, 16);
			}
		}
	}

	// ---------------------------------------------------------------- counting items
	static final class Counters extends HudModule {
		private record One(Bool on, Item item) {}
		private final Pick way = pick("way", "Direction", 1, "Down", "Across");
		private final List<One> all = new ArrayList<>();
		private final List<ItemStack> now = new ArrayList<>();
		private final List<Integer> counts = new ArrayList<>();
		Counters() {
			super("counters", "Item counter", Cat.PVP, "hash", false, "How many totems, crystals, arrows and other things you still have.", 0.5f, 1, 130, -4);
			add("totem", "Totems", true, Items.TOTEM_OF_UNDYING);
			add("crystal", "End crystals", true, Items.END_CRYSTAL);
			add("obsidian", "Obsidian", false, Items.OBSIDIAN);
			add("anchor", "Respawn anchors", false, Items.RESPAWN_ANCHOR);
			add("glowstone", "Glowstone", false, Items.GLOWSTONE);
			add("gapple", "Golden apples", true, Items.GOLDEN_APPLE);
			add("pearl", "Ender pearls", true, Items.ENDER_PEARL);
			add("arrow", "Arrows", true, Items.ARROW);
			add("wind", "Wind charges", false, Items.WIND_CHARGE);
			add("xp", "Experience bottles", false, Items.EXPERIENCE_BOTTLE);
			add("rocket", "Rockets", false, Items.FIREWORK_ROCKET);
			add("torch", "Torches", false, Items.TORCH);
		}
		private void add(String id, String name, boolean on, Item i) { all.add(new One(flag(id, name, on), i)); }
		@Override public boolean empty() { return now.isEmpty(); }
		@Override public void measure(Gfx g, boolean sample) {
			now.clear(); counts.clear();
			var p = Mc.player();
			for (One o : all) {
				if (!o.on.on) continue;
				int n = p == null ? 0 : p.getInventory().countItem(o.item);
				if (n == 0 && p != null && p.getOffhandItem().is(o.item)) n = p.getOffhandItem().getCount();
				if (n == 0 && sample) n = 3;
				if (n > 0) { now.add(new ItemStack(o.item)); counts.add(n); }
			}
			if (way.i == 0) { w = 42; h = now.size() * 17 + 5; } else { w = now.size() * 36 + 4; h = 21; }
		}
		@Override public void paint(Gfx g, boolean sample) {
			panel(g, 0, 0, w, h);
			for (int i = 0; i < now.size(); i++) {
				float x = way.i == 0 ? 4 : 4 + i * 36, y = way.i == 0 ? 3 + i * 17 : 2.5f;
				g.item(now.get(i), x, y, 16);
				put(g, Face.DISPLAY, 8.8f, Integer.toString(counts.get(i)), x + 19, y + 8 - Face.DISPLAY.cap * 4.4f, ink.get(i * 0.08f));
			}
		}
	}

	// ---------------------------------------------------------------- cooldowns
	static final class Cooldowns extends HudModule {
		private final List<ItemStack> now = new ArrayList<>();
		private final List<Float> left = new ArrayList<>();
		private final Tint ring = tint("ring", "Ring colour", 0xFFC79BFF);
		Cooldowns() { super("cooldowns", "Cooldown rings", Cat.PVP, "timer", false, "Ender pearls, shields, chorus fruit and everything else that needs a moment.", 0.5f, 0.5f, 0, 26); }
		@Override public boolean empty() { return now.isEmpty(); }
		@Override public void measure(Gfx g, boolean sample) {
			now.clear(); left.clear();
			var p = Mc.player();
			if (p != null) for (int i = -1; i < 9; i++) {
				ItemStack s = i < 0 ? p.getOffhandItem() : p.getInventory().getItem(i);
				if (s.isEmpty() || now.stream().anyMatch(o -> ItemStack.isSameItem(o, s))) continue;
				float v = p.getCooldowns().getCooldownPercent(s, Mc.partial());
				if (v > 0) { now.add(s); left.add(v); }
			}
			if (now.isEmpty() && sample) { now.add(new ItemStack(Items.ENDER_PEARL)); left.add(0.65f); now.add(new ItemStack(Items.SHIELD)); left.add(0.3f); }
			w = Math.max(1, now.size()) * 25; h = 24;
		}
		@Override public void paint(Gfx g, boolean sample) {
			for (int i = 0; i < now.size(); i++) {
				float cx = 12.5f + i * 25, v = left.get(i);
				if (style.i != 2) g.circle(cx, 12, 11.4f, back.get());
				g.ring(cx, 12, 11.4f, 1.6f, Pal.fade(ring.get(), 0.22f));
				g.arc(cx, 12, 11.4f, 1.6f, 0, -v, ring.get(), Pal.SHINE);
				g.item(now.get(i), cx - 6.5f, 5.5f, 13);
			}
		}
	}

	// ---------------------------------------------------------------- what you look at
	static final class Looking extends HudModule {
		private final Bool tool = flag("tool", "The right tool", true), beings = flag("beings", "Animals and players too", true);
		private ItemStack pic = ItemStack.EMPTY;
		private String name = "", sub = "";
		private int subColor;
		private float show;
		private long last;
		Looking() { super("looking", "Looked-at block", Cat.HUD, "scan", false, "Says what you are looking at and which tool it needs.", 0.5f, 0, 0, 4); }
		@Override protected int queue() { return 4; }
		@Override public boolean empty() { return show < 0.02f; }
		@Override public void measure(Gfx g, boolean sample) {
			var mc = Mc.mc();
			boolean got = false;
			HitResult hit = mc.hitResult;
			if (mc.level != null && mc.player != null && hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
				var st = mc.level.getBlockState(b.getBlockPos());
				if (!st.isAir()) {
					name = st.getBlock().getName().getString();
					pic = new ItemStack(st.getBlock());
					String t = st.is(BlockTags.MINEABLE_WITH_PICKAXE) ? "Pickaxe" : st.is(BlockTags.MINEABLE_WITH_AXE) ? "Axe" : st.is(BlockTags.MINEABLE_WITH_SHOVEL) ? "Shovel" : st.is(BlockTags.MINEABLE_WITH_HOE) ? "Hoe" : "";
					boolean ok = mc.player.hasCorrectToolForDrops(st);
					sub = !tool.on ? "" : t.isEmpty() ? "" : st.requiresCorrectToolForDrops() && !ok ? t + " needed" : t;
					subColor = ok ? Pal.GOOD : Pal.WARN;
					got = true;
				}
			} else if (beings.on && hit instanceof EntityHitResult e) {
				name = e.getEntity().getName().getString();
				pic = e.getEntity().getPickResult() == null ? ItemStack.EMPTY : e.getEntity().getPickResult();
				sub = "";
				got = true;
			}
			if (sample && !got) { name = "Amethyst Cluster"; sub = "Pickaxe"; subColor = Pal.GOOD; pic = new ItemStack(Items.AMETHYST_CLUSTER); got = true; }
			long now = System.nanoTime();
			float dt = last == 0 ? 0.016f : Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			show += ((got ? 1 : 0) - show) * (1 - (float) Math.exp(-18 * dt));
			w = (pic.isEmpty() ? 12 : 29) + Math.max(wide(g, Face.DISPLAY, 9.6f, name), wide(g, Face.BODY, 7.4f, sub));
			h = sub.isEmpty() ? 21 : 24;
		}
		@Override public void paint(Gfx g, boolean sample) {
			g.push();
			g.fade(show);
			panel(g, 0, 0, w, h);
			float x = 6;
			if (!pic.isEmpty()) { g.item(pic, 5, h / 2 - 8, 16); x = 24; }
			put(g, Face.DISPLAY, 9.6f, name, x, sub.isEmpty() ? h / 2 - 3.4f : 5, ink.get());
			if (!sub.isEmpty()) put(g, Face.BODY, 7.4f, sub, x, 15, subColor);
			g.pop();
		}
	}
}
