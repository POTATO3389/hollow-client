package dev.hollow.util;

import dev.hollow.compat.Mc;
import dev.hollow.ui.HScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

final class DevWorld {
	private DevWorld() {}

	static void open() {
		var mc = Mc.mc();
		var flows = mc.createWorldOpenFlows();
		if (mc.getLevelSource().levelExists("hollowtest")) { flows.openWorld("hollowtest", () -> {}); return; }
		var data = net.minecraft.world.level.WorldDataConfiguration.DEFAULT;
		var mode = net.minecraft.world.level.GameType.CREATIVE;
		//#if MC >= 260300
		var set = new net.minecraft.world.level.LevelSettings("Hollow test", mode, new net.minecraft.world.level.LevelSettings.DifficultySettings(net.minecraft.world.Difficulty.NORMAL, false, false), true, data);
		//#else
		var set = new net.minecraft.world.level.LevelSettings("Hollow test", mode, false, net.minecraft.world.Difficulty.NORMAL, true, new net.minecraft.world.level.gamerules.GameRules(data.enabledFeatures()), data);
		//#endif
		flows.createFreshLevel("hollowtest", set, new net.minecraft.world.level.levelgen.WorldOptions(20260322L, true, false), net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions, Mc.screen());
	}

	static void screen(String name) {
		switch (name) {
			case "none" -> Mc.open(null);
			case "kit" -> Mc.open(new HScreen("Kit", new KitPage(), Mc.screen()));
			case "menu" -> dev.hollow.ui.Screens.menu();
			case "edit" -> dev.hollow.ui.Screens.editor();
			case "inv" -> { Mc.mc().gameMode.setLocalMode(net.minecraft.world.level.GameType.SURVIVAL); Mc.open(new net.minecraft.client.gui.screens.inventory.InventoryScreen(Mc.player())); }
			case "create" -> net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(Mc.mc(), () -> {});
			case "video" -> Mc.open(new net.minecraft.client.gui.screens.options.VideoSettingsScreen(Mc.screen(), Mc.mc(), Mc.mc().options));
			case "creative" -> { Mc.mc().gameMode.setLocalMode(net.minecraft.world.level.GameType.CREATIVE); Mc.open(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(Mc.player(), Mc.player().connection.enabledFeatures(), true)); }
			case "adv" -> Mc.open(new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(Mc.player().connection.getAdvancements(), null));
			case "home" -> Mc.open(new dev.hollow.ui.HomeScreen());
			case "keys" -> Mc.open(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(Mc.screen(), Mc.mc().options));
			case "chest" -> { var c = net.minecraft.world.inventory.ChestMenu.threeRows(0, Mc.player().getInventory()); Mc.player().containerMenu = c; Mc.open(new net.minecraft.client.gui.screens.inventory.ContainerScreen(c, Mc.player().getInventory(), net.minecraft.network.chat.Component.literal("Chest"))); }
			case "options" -> Mc.open(new net.minecraft.client.gui.screens.options.OptionsScreen(Mc.screen(), Mc.mc().options));
			case "worlds" -> Mc.open(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(Mc.screen()));
			case "servers" -> Mc.open(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(Mc.screen()));
			case "pause" -> Mc.open(new net.minecraft.client.gui.screens.PauseScreen(true));
			default -> dev.hollow.Hollow.LOG.warn("no screen {}", name);
		}
	}

	static net.minecraft.client.input.CharacterEvent letter(int c) {
		//#if MC >= 260300
		return new net.minecraft.client.input.CharacterEvent(c);
		//#else
		return new net.minecraft.client.input.CharacterEvent(c, 0);
		//#endif
	}

	/** Position in design units of a 1280x720 window. */
	static MouseButtonEvent mouse(float px, float py, int button) {
		float gs = Mc.guiScale();
		return new MouseButtonEvent(px / gs, py / gs, new MouseButtonInfo(button, 0));
	}
}
