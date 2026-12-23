package dev.hollow.ui;

import dev.hollow.Hollow;
import dev.hollow.Theme;
import dev.hollow.cafe.Cafe;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Face;
import dev.hollow.gfx.Gfx;
import dev.hollow.gfx.Mark;
import dev.hollow.gfx.Pal;
import dev.hollow.mixin.SplashText;
import dev.hollow.util.Recent;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.AccessibilityOptionsScreen;
import net.minecraft.client.gui.screens.options.LanguageSelectScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import com.mojang.realmsclient.RealmsMainScreen;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
//#if MC >= 260300
import net.minecraft.client.gui.screens.friends.FriendsOverlayScreen;
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen;
//#endif

/** Hollow's own title screen. Still a TitleScreen, so that the game and other mods recognise it. */
public final class HomeScreen extends TitleScreen {
	private static float opened;
	private static @Nullable String splash;
	private static final int MODS = (int) FabricLoader.getInstance().getAllMods().stream().filter(m -> m.getContainingMod().isEmpty() && !m.getMetadata().getType().equals("builtin")).count();

	private final Ui ui = new Ui();
	private @Nullable Supplier<PlayerSkin> skin;

	@Override protected void init() {
		if (skin == null) {
			Recent.refresh();
			//#if MC >= 260300
			var s = minecraft.gui.splashManager().getSplash();
			//#else
			var s = minecraft.getSplashManager().getSplash();
			//#endif
			if (splash == null && s != null) splash = ((SplashText) s).hollow$text().getString();
			skin = minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), false);
		}
	}

	@Override public void tick() { Cafe.tick(); }

	//#if MC >= 260401
	private Screen friendsScreen() { return new FriendsOverlayScreen(minecraft, this); }
	//#elif MC >= 260300
	private Screen friendsScreen() { return new FriendsOverlayScreen(this); }
	//#endif

	//#if MC >= 260401
	@Override public void extractRenderState(GuiGraphicsExtractor g) { ui.frame(g, this::page); }
	@Override public void extractBackground(GuiGraphicsExtractor g) {}
	//#elif MC >= 260300
	@Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { ui.frame(g, this::page); }
	@Override public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}
	//#else
	@Override public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) { ui.frame(g, this::page); }
	@Override public void renderBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}
	//#endif

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean twice) { return ui.mouseDown(e.x(), e.y(), e.button(), twice); }
	@Override public boolean mouseReleased(MouseButtonEvent e) { return ui.mouseUp(e.button()); }
	@Override public boolean mouseScrolled(double x, double y, double sx, double sy) { return ui.scroll(sy); }
	@Override public boolean charTyped(CharacterEvent e) { return ui.character(e); }
	@Override public boolean keyPressed(KeyEvent e) { return ui.key(e, this::page); }
	@Override public void removed() { super.removed(); ui.close(); }

	private void go(Screen s) { Mc.open(s); }

	private @Nullable String whyNoMultiplayer() {
		if (minecraft.allowsMultiplayer()) return null;
		if (minecraft.isNameBanned()) return I18n.get("title.multiplayer.disabled.banned.name");
		var ban = minecraft.multiplayerBan();
		if (ban == null) return I18n.get("title.multiplayer.disabled");
		return I18n.get(ban.expires() != null ? "title.multiplayer.disabled.banned.temporary" : "title.multiplayer.disabled.banned.permanent");
	}

	private void page(Gfx g, Ui ui) {
		float w = ui.w, h = ui.h;
		opened = Math.min(1.6f, opened + ui.dt * 1.15f * Theme.speed());
		Backdrop.scene(g, w, h, 1);
		// a calm, dark side for the menu
		g.rectH(0, 0, w * 0.52f, h, 0xD60F081D, 0x000F081D);
		g.rectV(0, h - 90, w, 90, 0x000A0516, 0xB00A0516);

		float left = Math.max(44, w * 0.058f), wide = 256, y = h * 0.5f - 178;
		float mark = wide / Mark.RATIO;
		g.shade(left + wide / 2, y + mark / 2, wide * 0.9f, mark * 2.4f, 1.6f, 0x780C0716);
		Mark.word(g, left, y, mark, ui.time, Math.min(1, opened));
		y += mark + 17;
		if (splash != null && !minecraft.options.hideSplashTexts().get()) {
			g.push();
			g.fade(in(0.55f));
			g.text(Face.BODY, 11, g.fit(Face.BODY, 11, splash, wide + 60), left, y, Pal.SHINE);
			g.pop();
		}
		y += 33;

		String no = whyNoMultiplayer();
		if (step(g, 0.10f)) { if (ui.primary("single", "play", I18n.get("menu.singleplayer"), left, y, wide, 46)) go(new SelectWorldScreen(this)); g.pop(); }
		y += 54;
		if (step(g, 0.17f)) {
			if (no != null) g.fade(0.45f);
			if (ui.button("multi", "users", I18n.get("menu.multiplayer"), left, y, wide, 40) && no == null) go(minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this));
			if (no != null && ui.over(left, y, wide, 40)) ui.tip(no);
			g.pop();
		}
		y += 48;
		float half = (wide - 8) / 2;
		if (step(g, 0.24f)) {
			if (ui.button("menu", "gem", "Hollow", left, y, half, 34)) { MenuPage.jumpTo("modules"); Screens.menu(); }
			if (ui.button("mods", "package", "Mods  " + MODS, left + half + 8, y, half, 34)) {
				Screen m = Screens.mods(this);
				if (m != null) go(m);
				else { MenuPage.jumpTo("mods"); Screens.menu(); }
			}
			g.pop();
		}
		y += 42;
		if (step(g, 0.31f)) {
			if (ui.button("options", "settings", plain(I18n.get("menu.options")), left, y, half, 34)) go(new OptionsScreen(this, minecraft.options));
			if (no != null) g.fade(0.45f);
			if (ui.button("realms", "cloud", "Realms", left + half + 8, y, half, 34) && no == null) go(new RealmsMainScreen(this));
			g.pop();
		}

		corner(g, ui, w);
		cards(g, ui, w, h, no);

		g.push();
		g.fade(in(0.7f));
		String v = "Minecraft " + SharedConstants.getCurrentVersion().name();
		float tw = g.text(Face.BODY, 9.5f, v, left, h - 27, Pal.MUTED);
		g.text(Face.BODY, 9.5f, "Hollow Client " + Hollow.VERSION, left + tw + 14, h - 27, Pal.MUTED);
		String c = I18n.get("title.credits");
		float cw = g.width(Face.BODY, 9.5f, c), cx = w - left - cw;
		boolean over = ui.over(cx, h - 32, cw, 17);
		g.text(Face.BODY, 9.5f, c, cx, h - 27, over ? Pal.BODY : Pal.MUTED);
		if (ui.press("credits", cx, h - 32, cw, 17)) go(new CreditsAndAttributionScreen(this));
		g.pop();
	}

	private static String plain(String s) { return s.replace("...", "").replace("\u2026", ""); }

	/** How far something that starts at {@code from} has come in. */
	private static float in(float from) { float t = Math.max(0, Math.min(1, (opened - from) * 2.6f)); return 1 - (1 - t) * (1 - t) * (1 - t); }

	private static boolean step(Gfx g, float from) {
		float t = in(from);
		if (t <= 0) return false;
		g.push();
		g.move(-26 * (1 - t), 0);
		g.fade(t);
		return true;
	}

	private void corner(Gfx g, Ui ui, float w) {
		float right = w - Math.max(44, w * 0.058f), y = 26;
		g.push();
		g.fade(in(0.5f));
		if (ui.icon("quit", "power", right - 26, y, 26, I18n.get("menu.quit"))) minecraft.stop();
		if (ui.icon("access", "accessibility", right - 56, y, 26, I18n.get("options.accessibility.title"))) go(new AccessibilityOptionsScreen(this, minecraft.options));
		if (ui.icon("lang", "languages", right - 86, y, 26, plain(I18n.get("options.language")))) go(new LanguageSelectScreen(this, minecraft.options, minecraft.getLanguageManager()));
		float x = right - 96;
		//#if MC >= 260300
		x -= 20;
		if (ui.icon("friends", "heart", right - 116, y, 26, "Friends")) OnlineOptionsScreen.confirmFriendsListEnabled(minecraft, () -> Mc.open(friendsScreen()), this);
		x -= 10;
		//#endif
		String n = minecraft.getUser().getName();
		float tw = g.width(Face.DISPLAY, 12, n), cw = tw + 44;
		x -= cw;
		g.gem(x, y - 3, cw, 32, 7, 0x99170D2B);
		g.gemLine(x, y - 3, cw, 32, 7, Gfx.GEM, 1, Pal.alpha(Pal.EDGE, 0.6f));
		if (skin != null) g.head(skin.get().body().texturePath(), x + 6, y + 2, 22, 5);
		g.textM(Face.DISPLAY, 12, n, x + 35, y + 13, Pal.BRIGHT);
		g.pop();
	}

	// ---------------------------------------------------------------- jump back in
	private void cards(Gfx g, Ui ui, float w, float h, @Nullable String no) {
		float cw = 280, x = w - Math.max(44, w * 0.058f) - cw, y = h - 50;
		// the cafe sits lowest, closest to its door in the picture
		y -= 60;
		if (come(g, 0.62f)) { cafe(g, ui, x, y, cw, no); g.pop(); }
		if (Recent.server != null && no == null && !Cafe.at(Recent.server.ip)) {
			y -= 66;
			if (come(g, 0.54f)) {
				if (card(g, ui, "server", Recent.serverIcon, "server", Recent.server.name, "Rejoin " + Recent.server.ip, x, y, cw, 58, Pal.SOFT, 0)) ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(Recent.server.ip), Recent.server, false, null);
				g.pop();
			}
		}
		if (Recent.world != null) {
			y -= 66;
			if (come(g, 0.46f)) {
				String mode = Recent.world.isHardcore() ? I18n.get("gameMode.hardcore") : Recent.world.getGameMode().getShortDisplayName().getString();
				if (card(g, ui, "world", Recent.worldIcon, "globe", Recent.world.getLevelName(), mode + ", " + Recent.ago(Recent.world.getLastPlayed()), x, y, cw, 58, Pal.SOFT, 0)) minecraft.createWorldOpenFlows().openWorld(Recent.world.getLevelId(), () -> Mc.open(new HomeScreen()));
				g.pop();
			}
		}
	}

	private static boolean come(Gfx g, float from) {
		float t = in(from);
		if (t <= 0) return false;
		g.push();
		g.move(26 * (1 - t), 0);
		g.fade(t);
		return true;
	}

	private boolean card(Gfx g, Ui ui, String id, @Nullable FaviconTexture pic, String icon, String title, String sub, float x, float y, float w, float h, int light, float warm) {
		float a = ui.hover(id, x, y, w, h);
		boolean hit = ui.press(id, x, y, w, h);
		g.gemShadow(x, y, w, h, 11, Gfx.GEM, 14, 0x66050210);
		if (a > 0) g.gemGlow(x, y, w, h, 11, Gfx.GEM, 14, Pal.alpha(light, 0.16f * a));
		int top = Pal.mix(0xEB24163F, 0xF5331F5C, a), low = Pal.mix(0xEB150C28, 0xF51F1339, a);
		g.gemV(x, y, w, h, 11, Gfx.GEM, warm > 0 ? Pal.mix(top, 0xF0402534, warm * 0.55f) : top, low);
		g.gemLineV(x, y, w, h, 11, Gfx.GEM, 1, Pal.mix(Pal.alpha(light, 0.55f), light, a), Pal.mix(Pal.EDGE, light, 0.3f * a));
		float p = h - 14;
		if (pic != null) g.image(pic.textureLocation(), false, x + 7, y + 7, p, p, 0, 0, 1, 1, 7, Gfx.GEM, 0xFFFFFFFF);
		else {
			g.gem(x + 7, y + 7, p, p, 7, Pal.alpha(Pal.VOID, 0.55f));
			g.iconC(icon, x + 7 + p / 2, y + 7 + p / 2, p * 0.5f, light);
		}
		float tx = x + p + 19, room = w - p - 56;
		g.text(Face.DISPLAY, 13.5f, g.fit(Face.DISPLAY, 13.5f, title, room), tx, y + h / 2 - 13.5f, Pal.BRIGHT);
		g.text(Face.BODY, 10, g.fit(Face.BODY, 10, sub, room + 14), tx, y + h / 2 + 5, Pal.MUTED);
		g.iconC("arrow-right", x + w - 21 + 3 * a, y + h / 2, 14, Pal.mix(Pal.alpha(Pal.MUTED, 0.6f), light, a));
		if (hit) ui.sound(1.05f);
		return hit;
	}

	private void cafe(Gfx g, Ui ui, float x, float y, float w, @Nullable String no) {
		float flick = Theme.MIST.on ? 0.86f + 0.14f * (float) Math.sin(ui.time * 7.3f + Math.sin(ui.time * 3.1f) * 2) : 1;
		g.orb(x + 32, y + 28, 90, 60, 2, Pal.alpha(0xFFFF9A45, 0.16f * flick));
		String sub = switch (Cafe.state()) {
			case OPEN -> Cafe.otherGame() != null ? "Open, on Minecraft " + Cafe.otherGame() : Cafe.online() == 0 ? "Open, nobody is in yet" : Cafe.online() == 1 ? "1 player is in" : Cafe.online() + " players are in";
			case CLOSED -> "Closed right now";
			case LOOKING -> "Knocking on the door";
		};
		boolean hit = card(g, ui, "cafe", null, "coffee", Cafe.NAME, sub, x, y, w, 60, Pal.WARM, flick);
		if (Cafe.state() == Cafe.State.OPEN) {
			String ms = Cafe.ping() + " ms";
			g.textR(Face.BODY, 9.5f, ms, x + w - 34, y + 35, Cafe.ping() < 80 ? Pal.GOOD : Cafe.ping() < 180 ? Pal.WARN : Pal.BAD);
		}
		// steam over the cup
		if (Theme.MIST.on) for (int i = 0; i < 3; i++) {
			float t = (ui.time * 0.35f + i / 3f) % 1f;
			g.orb(x + 27 + i * 4 + (float) Math.sin(ui.time * 1.6f + i * 2) * 1.6f, y + 21 - t * 15, 3.4f + t * 3, 1.6f, Pal.alpha(Pal.WARM, 0.28f * (1 - t) * Math.min(1, t * 5)));
		}
		if (hit && no == null) Cafe.join(this);
	}
}
