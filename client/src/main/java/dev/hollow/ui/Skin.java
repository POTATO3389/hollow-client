package dev.hollow.ui;

import com.mojang.blaze3d.platform.NativeImage;
import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Pal;
import dev.hollow.hud.Vanilla;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Minecraft's own menus in amethyst. Every button, slider and text box of the game goes through a handful of pictures;
 * Hollow draws those itself, so the screens of other mods match as well.
 */
public final class Skin {
	private Skin() {}

	@FunctionalInterface private interface Paint { void at(Gfx g, float x, float y, float w, float h, float hot); }
	/** {@code hot} is how lit up it should be, {@code family} keeps the glow going when the picture changes. */
	private record Look(Paint paint, int family, float hot) {}

	private static final Map<Identifier, Look> SPRITES = new HashMap<>(), TEXTURES = new HashMap<>();
	private static final int GEM = Gfx.GEM;

	static {
		add(1, Skin::button, "widget/button", "widget/button_highlighted", "widget/realms_button", "widget/realms_button_highlighted");
		add(2, Skin::disabled, "widget/button_disabled", null, "widget/realms_button_disabled", null);
		add(3, Skin::track, "widget/slider", "widget/slider_highlighted");
		add(4, Skin::handle, "widget/slider_handle", "widget/slider_handle_highlighted");
		add(5, Skin::field, "widget/text_field", "widget/text_field_highlighted");
		add(6, (g, x, y, w, h, hot) -> box(g, x, y, w, h, hot, false), "widget/checkbox", "widget/checkbox_highlighted");
		add(7, (g, x, y, w, h, hot) -> box(g, x, y, w, h, hot, true), "widget/checkbox_selected", "widget/checkbox_selected_highlighted");
		add(8, (g, x, y, w, h, hot) -> tab(g, x, y, w, h, hot, false), "widget/tab", "widget/tab_highlighted");
		add(9, (g, x, y, w, h, hot) -> tab(g, x, y, w, h, hot, true), "widget/tab_selected", "widget/tab_selected_highlighted");
		add(10, (g, x, y, w, h, hot) -> g.gem(x + w / 2 - 1, y, 2, h, 0.6f, Gfx.ALL, 0x66543A8A), "widget/scroller_background", null);
		add(11, (g, x, y, w, h, hot) -> g.gemV(x + w / 2 - 1.5f, y, 3, h, 1.2f, Gfx.ALL, 0xFFB98CFF, 0xFF7E4FE0), "widget/scroller", null);
		add(12, Skin::tooltip, "tooltip/background", null);
		add(13, (g, x, y, w, h, hot) -> {}, "tooltip/frame", null);
		add(14, Skin::toast, "toast/advancement", null, "toast/system", null, "toast/now_playing", null);
		add(15, Skin::note, "toast/recipe", null, "toast/tutorial", null);
		add(16, (g, x, y, w, h, hot) -> panel(g, x, y, w, h, 7), "popup/background", null);

		Paint line = (g, x, y, w, h, hot) -> { g.rectH(x, y + h / 2 - 0.35f, w / 2, 0.7f, 0x005C4396, 0xFF6B4DB0); g.rectH(x + w / 2, y + h / 2 - 0.35f, w / 2, 0.7f, 0xFF6B4DB0, 0x005C4396); };
		for (String s : new String[] {"header_separator", "footer_separator", "inworld_header_separator", "inworld_footer_separator"}) texture(s, line);
		for (String s : new String[] {"menu_list_background", "inworld_menu_list_background"}) texture(s, (g, x, y, w, h, hot) -> g.rect(x, y, w, h, 0x59090412));
		texture("menu_background", (g, x, y, w, h, hot) -> {});
		texture("inworld_menu_background", (g, x, y, w, h, hot) -> g.rectV(x, y, w, h, 0x8C1C1038, 0xB30B0616));
		texture("tab_header_background", (g, x, y, w, h, hot) -> g.rect(x, y, w, h, 0x8C0B0616));
	}

	private static void add(int family, Paint p, String... names) {
		for (int i = 0; i < names.length; i++) if (names[i] != null) SPRITES.put(Identifier.withDefaultNamespace(names[i]), new Look(p, family, i & 1));
	}
	private static void texture(String name, Paint p) { TEXTURES.put(Identifier.withDefaultNamespace("textures/gui/" + name + ".png"), new Look(p, 0, 0)); }

	// --- where the game asks for a picture ---

	/** True when Hollow drew it. */
	public static boolean sprite(GuiGraphicsExtractor raw, Identifier id, int x, int y, int w, int h, int color) {
		if (Vanilla.BAR.sprite(raw, id, x, y, w, h, color)) return true;
		if (!Theme.SKIN.on) return false;
		Look l = SPRITES.get(id);
		if (l == null) return false;
		Gfx g = Gfx.begin(raw);
		g.fade((color >>> 24) / 255f);
		l.paint.at(g, x, y, w, h, l.family == 0 ? l.hot : warm(l.family, x, y, l.hot));
		g.flush();
		return true;
	}

	public static boolean texture(GuiGraphicsExtractor raw, Identifier id, int x0, int x1, int y0, int y1) {
		if (!Theme.SKIN.on) return false;
		Look l = TEXTURES.get(id);
		if (l == null) {
			if (x1 - x0 >= 100 && DARKENED.containsKey(id)) dark = true;
			return false;
		}
		Gfx g = Gfx.begin(raw);
		l.paint.at(g, x0, y0, x1 - x0, y1 - y0, 0);
		g.flush();
		return true;
	}

	// --- glow that comes and goes softly ---

	private static final Long2ObjectOpenHashMap<float[]> WARM = new Long2ObjectOpenHashMap<>();
	private static long now, before;
	/** A darkened inventory was drawn this frame, so dark letters on it have to become light. */
	private static boolean dark;

	public static void nextFrame() {
		before = now;
		now = System.nanoTime();
		dark = false;
		if (WARM.size() > 400) WARM.clear();
	}

	private static float warm(int family, int x, int y, float target) {
		// a slider's handle moves sideways, so only its height tells it apart
		float[] v = WARM.computeIfAbsent((long) family << 48 | (long) (family == 4 ? 0 : x & 0xFFFFFF) << 24 | y & 0xFFFFFF, k -> new float[] {target});
		float dt = Math.min(0.1f, (now - before) / 1e9f) * Theme.speed();
		return v[0] += (target - v[0]) * (1 - (float) Math.exp(-(target > v[0] ? 26 : 12) * dt));
	}

	public static int ink(int color) {
		if (color == 0xFF404040 && dark && Theme.SKIN.on) return 0xFFDCCFF6;
		return color == 0xFF80FF20 && (Theme.SKIN.on || Vanilla.BAR.on()) ? 0xFFD0A8FF : color;
	}

	// --- the pictures ---

	private static void button(Gfx g, float x, float y, float w, float h, float hot) {
		float cut = Math.min(5, h * 0.25f);
		if (hot > 0.01f) g.gemGlow(x, y, w, h, cut, GEM, 8, Pal.alpha(Pal.GLOW, 0.50f * hot));
		g.gemV(x, y, w, h, cut, GEM, Pal.mix(0xF22A1B4E, 0xFF5B37B4, hot), Pal.mix(0xF21A1033, 0xFF35206F, hot));
		// the upper left side is where the light falls on a cut stone
		g.gemLine(x, y, w, h, cut, GEM, 0.67f, Pal.mix(0xFF4B3680, 0xFFB98CFF, hot));
		g.rectH(x + cut, y, w * 0.55f - cut, 0.67f, Pal.mix(0xFF9A7BDC, 0xFFF3E4FF, hot), Pal.mix(0x004B3680, 0x00B98CFF, hot));
	}

	private static void disabled(Gfx g, float x, float y, float w, float h, float hot) {
		float cut = Math.min(5, h * 0.25f);
		g.gem(x, y, w, h, cut, GEM, 0xA6130B25);
		g.gemLine(x, y, w, h, cut, GEM, 0.67f, 0x993A2A62);
	}

	private static float trackX, trackY;

	private static void track(Gfx g, float x, float y, float w, float h, float hot) {
		trackX = x;
		trackY = y;
		g.gemV(x, y, w, h, 5, GEM, 0xF2110925, 0xF21A1034);
		g.gemLine(x, y, w, h, 5, GEM, 0.67f, Pal.mix(0xFF43307A, 0xFFA97BFF, hot));
	}

	private static void handle(Gfx g, float x, float y, float w, float h, float hot) {
		if (trackY == y && x > trackX) g.gem(trackX + 1, y + 1, x - trackX + w / 2 - 1, h - 2, 4.2f, Gfx.TL, 0x8C3A1F80, 0x8C6E3FD8, 0x8C5A30BE, 0x8C2E1868);
		if (hot > 0.01f) g.gemGlow(x + 1, y + 1, w - 2, h - 2, 3, GEM, 8, Pal.alpha(Pal.GLOW, 0.6f * hot));
		g.gemV(x + 1, y + 1, w - 2, h - 2, 3, GEM, Pal.mix(0xFFB387FF, 0xFFE9D4FF, hot), Pal.mix(0xFF7440DC, 0xFF9B62FF, hot));
	}

	private static void field(Gfx g, float x, float y, float w, float h, float hot) {
		if (hot > 0.01f) g.gemGlow(x, y, w, h, 4, GEM, 7, Pal.alpha(Pal.GLOW, 0.35f * hot));
		g.gemV(x, y, w, h, 4, GEM, 0xF20D0719, 0xF2150C2A);
		g.gemLine(x, y, w, h, 4, GEM, 0.67f, Pal.mix(0xFF43307A, 0xFFB387FF, hot));
	}

	private static void box(Gfx g, float x, float y, float w, float h, float hot, boolean on) {
		if (on) g.gemGlow(x, y, w, h, 4, GEM, 7, Pal.alpha(Pal.GLOW, 0.35f + 0.25f * hot));
		g.gemV(x, y, w, h, 4, GEM, on ? 0xFFA873FF : 0xF20D0719, on ? 0xFF6B38D6 : 0xF2150C2A);
		g.gemLine(x, y, w, h, 4, GEM, 0.67f, on ? 0xFFE0C4FF : Pal.mix(0xFF54398A, 0xFFB387FF, hot));
		if (on) g.iconC("check", x + w / 2, y + h / 2, w * 0.72f, 0xFFFFFFFF);
	}

	private static void tab(Gfx g, float x, float y, float w, float h, float hot, boolean on) {
		float up = on ? 0 : 3;
		g.gemV(x + 1, y + up, w - 2, h - up, 5, Gfx.TL, on ? 0xF24A2D8F : Pal.mix(0xD9201439, 0xF2362268, hot), on ? 0x40291851 : 0xD9130B25);
		g.rectH(x + 6, y + up, w - 7, 0.67f, on ? 0xFFF0DEFF : Pal.mix(0xFF54398A, 0xFFB387FF, hot), on ? 0xFF8A5BF0 : 0xFF3A2863);
	}

	private static void panel(Gfx g, float x, float y, float w, float h, float cut) {
		g.gemShadow(x, y, w, h, cut, GEM, 8, 0x99000000);
		g.gemV(x, y, w, h, cut, GEM, 0xFA21143F, 0xFA120A22);
		g.gemLineV(x, y, w, h, cut, GEM, 0.67f, 0xFF9A72E8, 0xFF46307A);
	}

	/** The picture has room for a soft edge around the text, the box itself starts nine in. */
	private static void tooltip(Gfx g, float x, float y, float w, float h, float hot) { panel(g, x + 8.5f, y + 8.5f, w - 17, h - 17, 4); }

	private static void toast(Gfx g, float x, float y, float w, float h, float hot) {
		panel(g, x + 1, y + 1, w - 2, h - 2, 6);
		g.gemV(x + 1, y + 7, 1.5f, h - 14, 0, GEM, 0xFFE0C4FF, 0xFF7E4FE0);
	}

	/** Lighter, because the game writes on these in dark letters. */
	private static void note(Gfx g, float x, float y, float w, float h, float hot) {
		g.gemShadow(x + 1, y + 1, w - 2, h - 2, 6, GEM, 8, 0x80000000);
		g.gemV(x + 1, y + 1, w - 2, h - 2, 6, GEM, 0xFFE6D8FF, 0xFFBFA2F2);
		g.gemLine(x + 1, y + 1, w - 2, h - 2, 6, GEM, 0.67f, 0xFFF8F0FF);
	}

	public static void selection(GuiGraphicsExtractor raw, float x, float y, float w, float h, boolean focused) {
		Gfx g = Gfx.begin(raw);
		g.gemGlow(x, y, w, h, 6, GEM, 6, Pal.alpha(Pal.GLOW, 0.3f));
		g.gemV(x, y, w, h, 6, GEM, 0xD93A2372, 0xD91F1240);
		g.gemLine(x, y, w, h, 6, GEM, 0.67f, focused ? 0xFFE0C4FF : 0xFF8A62DC);
		g.flush();
	}

	/** Behind inventories: the world stays visible, just calmer. */
	public static void shade(GuiGraphicsExtractor raw, int w, int h, float part) { raw.fillGradient(0, 0, w, h, Pal.fade(0x8C140A2A, part), Pal.fade(0xB80A0514, part)); }

	// --- inventories: the game's own pictures, turned purple while they load ---

	private static final Map<Identifier, Boolean> DARKENED = new java.util.concurrent.ConcurrentHashMap<>();
	private static final int[] AT = {0, 40, 85, 139, 170, 198, 225, 255}, TO = {0x342062, 0x0E081E, 0x0D071B, 0x170E2C, 0x1D1237, 0x261847, 0x3C2770, 0x6B47BC};
	private static final int[] TINT_AT = {0, 90, 170, 255}, TINT_TO = {0x0C0718, 0x2E1D57, 0x8A66D8, 0xF1E6FF};

	private static int ramp(int l, int[] at, int[] to) {
		for (int i = 1; i < at.length; i++) if (l <= at[i]) return Pal.mix(to[i - 1], to[i], (float) (l - at[i - 1]) / (at[i] - at[i - 1])) & 0xFFFFFF;
		return to[to.length - 1];
	}

	/** Greys become amethyst, anything with a colour of its own stays as it is. */
	private static void recolour(NativeImage img, int[] at, int[] to) {
		int[] table = new int[256];
		for (int i = 0; i < 256; i++) table[i] = ramp(i, at, to);
		for (int y = 0; y < img.getHeight(); y++) {
			for (int x = 0; x < img.getWidth(); x++) {
				int c = img.getPixel(x, y), a = c >>> 24, r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
				if (a == 0) continue;
				int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
				float own = max == 0 ? 0 : Math.max(0, Math.min(1, ((float) (max - min) / max - 0.12f) / 0.18f));
				if (own < 1) img.setPixel(x, y, a << 24 | Pal.mix(table[(r * 77 + g * 150 + b * 29) >> 8], c & 0xFFFFFF, own) & 0xFFFFFF);
			}
		}
	}

	private static boolean plain(Identifier file) {
		// a resource pack's own pictures are left alone
		return Mc.mc().getResourceManager().getResource(file).map(r -> "vanilla".equals(r.sourcePackId())).orElse(false);
	}

	/** A whole picture, for example the inventory. */
	public static void loaded(Identifier file, NativeImage img) {
		if (!file.getNamespace().equals("minecraft") || !file.getPath().startsWith("textures/gui/")) return;
		DARKENED.remove(file);
		String p = file.getPath().substring(13);
		if (!Theme.SKIN.on || !(p.startsWith("container/") || p.equals("recipe_book.png") || p.equals("advancements/window.png") || p.equals("demo_background.png")) || !plain(file)) return;
		recolour(img, AT, TO);
		DARKENED.put(file, true);
	}

	private static boolean painted;
	/** Inventories are painted while they load, so after switching the purple menus they are loaded once more. */
	public static void sync() { if (painted != Theme.SKIN.on && Mc.mc().getResourceManager() != null) { painted = Theme.SKIN.on; Mc.mc().reloadResourcePacks(); } }

	/** A small picture out of the shared sheet, for example a creative tab. */
	public static void loadedSprite(Identifier id, NativeImage img) {
		painted = Theme.SKIN.on;
		if (!Theme.SKIN.on || !id.getNamespace().equals("minecraft")) return;
		String p = id.getPath();
		boolean inventory = p.startsWith("container/") && !p.contains("slot_highlight") || p.startsWith("recipe_book/") || p.startsWith("advancements/tab") || p.startsWith("statistics/") || p.startsWith("social_interactions/") || p.startsWith("advancements/") && p.contains("unobtained");
		boolean tint = p.startsWith("widget/locked") || p.startsWith("widget/unlocked") || p.startsWith("widget/cross_button") || p.startsWith("widget/slot_frame") || p.startsWith("hud/effect_background") || p.startsWith("gamemode_switcher/");
		if (!inventory && !tint || !plain(id.withPath("textures/gui/sprites/" + p + ".png"))) return;
		recolour(img, inventory ? AT : TINT_AT, inventory ? TO : TINT_TO);
	}
}
