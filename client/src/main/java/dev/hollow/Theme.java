package dev.hollow;

import dev.hollow.cafe.Cafe;
import dev.hollow.module.Setting;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.List;

/** Settings of the client itself rather than of one feature. */
public final class Theme {
	private Theme() {}

	public static final List<Setting> ALL = new ArrayList<>();
	public static final Num MENU = add(new Num("menuScale", "Menu size", 1f, 0.8f, 1.25f, 0.05f, "%", "How big Hollow's own menus are. The game's GUI scale does not matter for them."));
	public static final Num SPEED = add(new Num("speed", "Animation speed", 1f, 0.5f, 3f, 0.25f, "x", null));
	public static final Bool HOME = add(new Bool("home", "Hollow home screen", true, "Turn off to get the normal Minecraft title screen back."));
	public static final Bool SKIN = add(new Bool("skin", "Purple game menus", true, "Options, world and server lists, the pause menu and inventories in amethyst."));
	public static final Bool LOADER = add(new Bool("loader", "Hollow loading screen", true, "It also goes away as soon as the game is ready, which saves about two seconds at every start."));
	public static final Bool MIST = add(new Bool("mist", "Moving light", true, "Mist, dust and light in menus. Turn off on a slow laptop."));
	public static final Bool PARALLAX = add(new Bool("parallax", "Background follows the mouse", true, null));
	public static final Bool SOUND = add(new Bool("sound", "Amethyst sounds", true, "Little chimes when you click things."));
	public static final Num VOLUME = add(new Num("volume", "Chime volume", 0.6f, 0.1f, 1f, 0.05f, "%", null)).when(() -> SOUND.on);
	public static final Pick FONT = add(new Pick("hudFont", "HUD lettering", 0, "Hollow's own font, or Minecraft's.", "Hollow", "Minecraft"));
	public static final Words CAFE = add(new Words("cafeAddress", "Potato's Cafe address", "", Cafe.ADDRESS, "Only needed if the server moves. Leave it empty for the usual address."));
	public static final Bool SCENES = add(new Bool("scenes", "Story scenes", true, "On Potato's Cafe the story can move the camera, like in a film. Without this you only get the words."));
	public static final Bind OPEN = add(new Bind("open", "Open this menu", "key.keyboard.right.shift", null));

	private static <S extends Setting> S add(S s) { s.changed = dev.hollow.module.Modules::dirty; ALL.add(s); return s; }

	public static float menuScale() { return MENU.v; }
	public static float speed() { return SPEED.v; }
	public static boolean sounds() { return SOUND.on; }
	public static float volume() { return VOLUME.v; }
	public static boolean gameFont() { return FONT.i == 1; }
}
