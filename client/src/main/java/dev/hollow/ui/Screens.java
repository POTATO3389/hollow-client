package dev.hollow.ui;

import dev.hollow.Hollow;
import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import java.util.function.Function;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.jspecify.annotations.Nullable;

/** Opens Hollow's screens. */
public final class Screens {
	private Screens() {}

	/** The home screen instead of the title screen; the demo keeps the normal one, it has its own buttons. */
	public static @Nullable Screen swap(@Nullable Screen s) {
		return s != null && s.getClass() == TitleScreen.class && Theme.HOME.on && !Mc.mc().isDemo() ? new HomeScreen() : s;
	}

	public static void menu() { Mc.open(new HScreen("Hollow", new MenuPage(), Mc.screen())); }
	public static void editor() { Mc.open(new HScreen("Edit HUD", new EditorPage(), Mc.screen())); }

	private static @Nullable Function<Screen, Screen> modMenu;
	private static boolean looked;

	/** Mod Menu's list when that is installed. */
	public static @Nullable Screen mods(Screen from) {
		if (!looked) {
			looked = true;
			if (FabricLoader.getInstance().isModLoaded("modmenu")) {
				try {
					var m = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi").getMethod("createModsScreen", Screen.class);
					modMenu = p -> {
						try {
							return (Screen) m.invoke(null, p);
						} catch (ReflectiveOperationException e) {
							return null;
						}
					};
				} catch (ReflectiveOperationException e) {
					Hollow.LOG.warn("Mod Menu is installed but its list could not be found", e);
				}
			}
		}
		return modMenu == null ? null : modMenu.apply(from);
	}
}
