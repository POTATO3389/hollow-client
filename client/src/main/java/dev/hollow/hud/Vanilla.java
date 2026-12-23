package dev.hollow.hud;

import dev.hollow.Hollow;
import dev.hollow.cafe.Story;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.mixin.BossAccess;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/** Hollow's versions of things the game draws itself. The originals come back when these are switched off. */
public final class Vanilla {
	private Vanilla() {}

	public static final Cross CROSS = new Cross();
	private static final Board BOARD = new Board();
	private static final Boss BOSS = new Boss();
	public static final Tab TAB = new Tab();
	public static final Hotbar BAR = new Hotbar();
	public static final Ride RIDE = new Ride();
	public static final Meal MEAL = new Meal();

	public static List<Module> all() { return List.of(BOARD, BOSS, BAR, MEAL, RIDE, CROSS, TAB); }

	/** Puts a switch in front of the game's own elements. */
	public static void init() {
		Meal.init();
		hide(VanillaHudElements.SCOREBOARD, () -> BOARD.on() || Story.quiet());
		hide(VanillaHudElements.BOSS_BAR, () -> BOSS.on() || Story.quiet());
		hide(VanillaHudElements.CROSSHAIR, () -> CROSS.on() || Story.quiet());
		//#if MC >= 260300
		hide(VanillaHudElements.MOB_EFFECTS, () -> Panels.hidesEffects() || Story.quiet());
		hide(VanillaHudElements.INFO_BAR_FOREGROUND, Story::quiet);
		//#else
		hide(VanillaHudElements.STATUS_EFFECTS, () -> Panels.hidesEffects() || Story.quiet());
		//#endif
		// a scene of the story has the screen for itself
		for (Identifier id : List.of(VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.CHAT)) hide(id, Story::quiet);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, Hollow.id("crosshair"),
			//#if MC >= 260401
			raw -> CROSS.show(raw)
			//#else
			(raw, delta) -> CROSS.show(raw)
			//#endif
		);
	}

	private static void hide(Identifier id, BooleanSupplier when) {
		HudElementRegistry.replaceElement(id, old -> (HudElement)
			//#if MC >= 260401
			raw -> { if (!when.getAsBoolean()) old.extractRenderState(raw); }
			//#elif MC >= 260300
			(raw, delta) -> { if (!when.getAsBoolean()) old.extractRenderState(raw, delta); }
			//#else
			(raw, delta) -> { if (!when.getAsBoolean()) old.render(raw, delta); }
			//#endif
		);
	}

	// ---------------------------------------------------------------- scoreboard
	static final class Board extends HudModule {
		private record Row(FormattedCharSequence name, FormattedCharSequence score, int nw, int sw) {}
		private final Bool numbers = flag("numbers", "Numbers", true), shadow = flag("shadow", "Text shadow", false);
		private final List<Row> rows = new ArrayList<>();
		private FormattedCharSequence title = FormattedCharSequence.EMPTY;
		private int titleW;
		private static final Comparator<PlayerScoreEntry> ORDER = Comparator.comparing(PlayerScoreEntry::value).reversed().thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);
		Board() { super("board", "Scoreboard", Cat.HUD, "list", true, "The list a server shows at the side, in amethyst and wherever you want it.", 1, 0.5f, -6, 0); }
		@Override protected boolean styled() { return true; }
		@Override public boolean empty() { return rows.isEmpty() && titleW == 0; }

		private static Objective current() {
			var level = Mc.level();
			var p = Mc.player();
			if (level == null || p == null) return null;
			Scoreboard b = level.getScoreboard();
			//#if MC >= 260300
			var team = b.getPlayersTeam(p.getScoreboardName());
			Objective o = team == null || team.getColor().isEmpty() ? null : b.getDisplayObjective(team.getColor().get().displaySlot());
			//#else
			var team = b.getPlayersTeam(p.getScoreboardName());
			var slot = team == null ? null : DisplaySlot.teamColorToSlot(team.getColor());
			Objective o = slot == null ? null : b.getDisplayObjective(slot);
			//#endif
			return o != null ? o : b.getDisplayObjective(DisplaySlot.SIDEBAR);
		}

		@Override public void measure(Gfx g, boolean sample) {
			rows.clear();
			titleW = 0;
			var font = Mc.font();
			Objective o = current();
			float widest = 0;
			if (o != null) {
				Scoreboard b = o.getScoreboard();
				var format = o.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
				title = o.getDisplayName().getVisualOrderText();
				titleW = font.width(title);
				List<PlayerScoreEntry> all = new ArrayList<>(b.listPlayerScores(o));
				all.removeIf(PlayerScoreEntry::isHidden);
				all.sort(ORDER);
				for (int i = 0; i < Math.min(15, all.size()); i++) {
					PlayerScoreEntry e = all.get(i);
					Component n = dev.hollow.play.Streamer.clean(PlayerTeam.formatNameForTeam(b.getPlayersTeam(e.owner()), e.ownerName())), s = e.formatValue(format);
					add(font, n, s);
				}
			} else if (sample) {
				title = Component.literal("Scoreboard").getVisualOrderText();
				titleW = font.width(title);
				add(font, Component.literal("Alex"), Component.literal("12"));
				add(font, Component.literal("Steve"), Component.literal("7"));
				add(font, Component.literal("play.example.net"), Component.literal(""));
			}
			for (Row r : rows) widest = Math.max(widest, r.nw + (numbers.on && r.sw > 0 ? r.sw + 10 : 0));
			w = Math.max(widest, titleW) + 14;
			h = 17 + rows.size() * 10 + 5;
		}

		private void add(net.minecraft.client.gui.Font f, Component n, Component s) { rows.add(new Row(n.getVisualOrderText(), s.getVisualOrderText(), f.width(n), f.width(s))); }

		@Override public void paint(Gfx g, boolean sample) {
			panel(g, 0, 0, w, h);
			if (style.i != 2) {
				g.gem(1, 1, w - 2, 14, 3.5f, Gfx.TL, Pal.alpha(0xFF7A45E0, 0.32f), Pal.alpha(0xFF7A45E0, 0.10f), Pal.alpha(0xFF7A45E0, 0.04f), Pal.alpha(0xFF7A45E0, 0.18f));
				g.rectH(3, 15, w - 6, 0.6f, Pal.alpha(Pal.SOFT, 0.7f), Pal.alpha(Pal.SOFT, 0.05f));
			}
			g.mc(title, (w - titleW) / 2, 4, 1, ink.get(), shadow.on);
			for (int i = 0; i < rows.size(); i++) {
				Row r = rows.get(i);
				float y = 18.5f + i * 10;
				g.mc(r.name, 7, y, 1, ink.get(i * 0.05f), shadow.on);
				if (numbers.on && r.sw > 0) g.mc(r.score, w - 7 - r.sw, y, 1, label.get(i * 0.05f), shadow.on);
			}
		}
	}

	// ---------------------------------------------------------------- boss bars
	static final class Boss extends HudModule {
		private final Num wide = num("wide", "Width", 182, 100, 300, 2, "px");
		private final Bool own = flag("own", "Amethyst bars", true, "Off: every bar keeps the colour the server gave it.");
		private final List<LerpingBossEvent> list = new ArrayList<>();
		private boolean demo;
		private static final int[] COLORS = {0xFFFF8AD0, 0xFF6AA8FF, 0xFFFF6A6A, 0xFF7BE07B, 0xFFFFE07A, 0xFFA56BFF, 0xFFF6F1FF};
		Boss() { super("boss", "Boss bars", Cat.HUD, "crown", true, "Health bars of bosses and events, cut from amethyst.", 0.5f, 0, 0, 4); }
		@Override protected int queue() { return 1; }
		@Override public boolean empty() { return list.isEmpty(); }
		@Override public void measure(Gfx g, boolean sample) {
			list.clear();
			var mc = Mc.mc();
			//#if MC >= 260300
			var over = mc.gui.hud.getBossOverlay();
			//#else
			var over = mc.gui.getBossOverlay();
			//#endif
			if (mc.level != null) list.addAll(((BossAccess) over).hollow$events().values());
			demo = list.isEmpty() && sample;
			w = wide.v + 4;
			h = Math.max(1, list.size()) * 20;
			while (list.size() > 5) list.remove(list.size() - 1);
		}
		@Override public void paint(Gfx g, boolean sample) {
			if (demo) { bar(g, 0, "Ender Dragon", 0.62f, 0xFFA56BFF); return; }
			for (int i = 0; i < list.size(); i++) {
				LerpingBossEvent e = list.get(i);
				float y = i * 20;
				var name = e.getName().getVisualOrderText();
				int nw = Mc.font().width(name);
				bar(g, y, null, e.getProgress(), own.on ? 0xFFA56BFF : COLORS[Math.min(COLORS.length - 1, e.getColor().ordinal())]);
				g.mc(name, (w - nw) / 2, y + 1, 1, ink.get(), true);
			}
		}
		private void bar(Gfx g, float y, String name, float part, int c) {
			float bw = w - 4, by = y + 11;
			if (name != null) g.mc(name, (w - Mc.font().width(name)) / 2, y + 1, 1, ink.get(), true);
			if (style.i != 2) g.gem(1, by - 1, w - 2, 8, 2.4f, back.get());
			g.gemGlow(2, by, Math.max(4, bw * part), 6, 2, Gfx.GEM, 5, Pal.alpha(c, 0.35f));
			if (part > 0.004f) {
				g.push();
				g.clip(2, by, bw * part, 6);
				g.gemV(2, by, bw, 6, 2, Gfx.GEM, Pal.mix(c, 0xFFFFFFFF, 0.35f), Pal.mix(c, 0xFF1A0B3A, 0.25f));
				g.pop();
				g.rect(2 + bw * part - 0.8f, by, 0.8f, 6, Pal.alpha(0xFFFFFFFF, 0.8f));
			}
			for (int i = 1; i < 10; i++) g.rect(2 + bw * i / 10 - 0.25f, by + 1, 0.5f, 4, 0x40120A21);
			g.gemLine(1, by - 1, w - 2, 8, 2.4f, Gfx.GEM, 1, Pal.alpha(Pal.mix(c, Pal.SOFT, 0.4f), 0.8f));
		}
	}

	// ---------------------------------------------------------------- crosshair
	public static final class Cross extends Module {
		private final Pick shape = pick("shape", "Shape", 0, "Cross", "Dot", "Circle", "Gem", "Corners");
		private final Num size = num("size", "Length", 4, 1, 14, 0.5f, "px"), gap = this.<Num>add(new Num("gap", "Gap", 2, 0, 10, 0.5f, "px", null)).when(() -> shape.i == 0 || shape.i == 4), thick = this.<Num>add(new Num("thick", "Thickness", 1, 0.5f, 5, 0.25f, "px", null)).when(() -> shape.i != 1);
		private final Bool dot = this.<Bool>add(new Bool("dot", "Dot in the middle", false, null)).when(() -> shape.i != 1);
		private final Tint color = tint("color", "Colour", 0xFFF6F1FF), hit = tint("hit", "When you can hit something", 0xFFFF7A9C);
		private final Bool react = flag("react", "Change colour on a target", true), edge = flag("edge", "Dark edge", true), third = flag("third", "In third person too", false);
		private final Pick swing = pick("swing", "Attack timer", 1, "None", "Bar", "Ring");
		private final Bool calm = flag("calm", "Fade out when there is nothing to aim at", false);
		private float glow, seen = 1;
		private long last;
		Cross() {
			super("cross", "Crosshair", Cat.PVP, "crosshair", false, "Make your own crosshair.");
			yieldsTo("custom-crosshair-mod");
		}
		@Override public float previewHeight() { return 74; }
		@Override public void preview(Gfx g, float x, float y, float w, float h) {
			g.push();
			g.move(x + w / 2, y + h / 2);
			g.scale(2);
			paint(g, 0, 0.6f);
			g.pop();
		}

		void show(net.minecraft.client.gui.GuiGraphicsExtractor raw) {
			var mc = Mc.mc();
			if (!on() || Story.quiet() || mc.player == null || mc.gameMode == null || mc.gameMode.getPlayerMode() == GameType.SPECTATOR || Mc.hudHidden() || !third.on && !mc.options.getCameraType().isFirstPerson()) return;
			long now = System.nanoTime();
			float dt = Math.min(0.1f, (now - last) / 1e9f);
			last = now;
			boolean target = react.on && mc.crosshairPickEntity instanceof LivingEntity e && e.isAlive();
			glow += ((target ? 1 : 0) - glow) * (1 - (float) Math.exp(-24 * dt));
			seen += ((!calm.on || useful(mc.player) ? 1 : 0) - seen) * (1 - (float) Math.exp(-14 * dt));
			if (seen < 0.01f) return;
			Gfx g = Gfx.begin(raw);
			g.fade(seen);
			g.push();
			// exactly in the middle, on whole pixels
			g.move(g.snapX(raw.guiWidth() / 2f), g.snapY(raw.guiHeight() / 2f));
			paint(g, glow, mc.player.getAttackStrengthScale(0));
			g.pop();
			g.flush();
		}

		/** Something is in reach, or something in the hands needs aiming. */
		private static boolean useful(net.minecraft.client.player.LocalPlayer p) {
			var hit = Mc.mc().hitResult;
			if (hit != null && hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS || p.isUsingItem() || p.getAttackStrengthScale(0) < 1) return true;
			for (var s : new net.minecraft.world.item.ItemStack[] {p.getMainHandItem(), p.getOffhandItem()}) {
				var i = s.getItem();
				if (i instanceof net.minecraft.world.item.ProjectileWeaponItem || i instanceof net.minecraft.world.item.ProjectileItem || i instanceof net.minecraft.world.item.EnderpearlItem || i instanceof net.minecraft.world.item.FishingRodItem) return true;
			}
			return false;
		}

		private void paint(Gfx g, float t, float ready) {
			int c = Pal.mix(color.get(), hit.get(), t);
			if (edge.on) shape(g, 0xB0100620, 0.6f);
			shape(g, c, 0);
			if (ready >= 1 || swing.i == 0) return;
			if (swing.i == 1) {
				float w = 16, y = Math.max(8, size.v + gap.v + 4);
				g.gem(-w / 2 - 0.5f, y - 0.5f, w + 1, 3, 1, 0xB0100620);
				g.gem(-w / 2, y, w * ready, 2, 0.7f, c);
			} else {
				float r = Math.max(9, size.v + gap.v + 4);
				g.ring(0, 0, r, 1.4f, 0x50100620);
				g.arc(0, 0, r, 1.4f, 0, ready, c, Pal.mix(c, 0xFFFFFFFF, 0.4f));
			}
		}

		private void shape(Gfx g, int c, float e) {
			float s = size.v, a = gap.v, k = thick.v;
			switch (shape.i) {
				case 0 -> {
					g.rect(-k / 2 - e, -a - s - e, k + e * 2, s + e * 2, c);
					g.rect(-k / 2 - e, a - e, k + e * 2, s + e * 2, c);
					g.rect(-a - s - e, -k / 2 - e, s + e * 2, k + e * 2, c);
					g.rect(a - e, -k / 2 - e, s + e * 2, k + e * 2, c);
				}
				case 1 -> g.circle(0, 0, s / 2 + e, c);
				case 2 -> { if (e > 0) g.ring(0, 0, s + e, (k + e * 2) * g.px(), c); else g.ring(0, 0, s, k * g.px(), c); }
				case 3 -> {
					float r = s + e;
					for (int i = 0; i < 4; i++) {
						double q = Math.PI / 2 * i;
						g.line((float) Math.sin(q) * r, (float) -Math.cos(q) * r, (float) Math.sin(q + Math.PI / 2) * r, (float) -Math.cos(q + Math.PI / 2) * r, k + e * 2, c);
					}
				}
				default -> {
					for (int i = 0; i < 4; i++) {
						float sx = i % 2 == 0 ? -1 : 1, sy = i < 2 ? -1 : 1, px = sx * (a + s), py = sy * (a + s);
						g.rect(Math.min(px, px - sx * s) - e, py - k / 2 - e, s + e * 2, k + e * 2, c);
						g.rect(px - k / 2 - e, Math.min(py, py - sy * s) - e, k + e * 2, s + e * 2, c);
					}
				}
			}
			if (dot.on && shape.i != 1) g.rect(-k / 2 - e, -k / 2 - e, k + e * 2, k + e * 2, c);
		}
	}

	// ---------------------------------------------------------------- on a horse
	public static final class Ride extends Module {
		private final Bool food = flag("food", "Keep the hunger bar", true, "The hearts of what you ride move up a row."), exp = flag("exp", "Keep the experience bar", true, "The jump bar shows up while you hold jump.");
		Ride() {
			super("ride", "Riding", Cat.HUD, "heart", true, "Hunger and experience stay on the screen while you ride.");
			yieldsTo("bettermounthud");
		}
		public boolean food() { return on() && food.on; }
		public boolean exp() { return on() && exp.on; }
	}

	// ---------------------------------------------------------------- player list
	public static final class Tab extends Module {
		Tab() { super("tab", "Ping in numbers", Cat.HUD, "signal", true, "Shows everyone's real ping in the player list instead of bars."); }
		/** Draws the number where the bars would be. */
		public boolean ping(net.minecraft.client.gui.GuiGraphicsExtractor raw, int right, int y, int ms) {
			if (!on()) return false;
			String s = ms < 0 ? "?" : ms > 999 ? "999" : Integer.toString(ms);
			int c = ms < 0 ? Pal.MUTED : ms < 80 ? Pal.GOOD : ms < 160 ? Pal.WARN : Pal.BAD;
			Gfx g = Gfx.begin(raw);
			g.textR(Face.DISPLAY, 6.6f, s, right, y + 1.6f, c);
			g.flush();
			return true;
		}
	}
}
