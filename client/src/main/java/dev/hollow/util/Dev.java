package dev.hollow.util;

import dev.hollow.Hollow;
import dev.hollow.compat.Mc;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Screenshot;

/** Test helper, only active in the development set-up: follows a list of commands from a file. */
public final class Dev {
	private Dev() {}

	private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
	private static long wait, seen;

	public static void start() {
		Path file = Path.of("dev.txt");
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			try {
				if (Files.exists(file)) {
					long m = Files.getLastModifiedTime(file).toMillis();
					if (m != seen) { seen = m; QUEUE.addAll(Files.readAllLines(file)); }
				}
				if (System.currentTimeMillis() < wait || Mc.loading()) return;
				while (!QUEUE.isEmpty() && System.currentTimeMillis() >= wait) run(QUEUE.poll().trim());
			} catch (Exception e) {
				Hollow.LOG.error("dev command failed", e);
			}
		});
	}

	/** Turns the player, in degrees per second. */
	private static float spin;
	private static long turned;
	public static void frame() {
		long t = System.nanoTime();
		if (spin != 0 && Mc.player() != null) Mc.player().turn(spin * Math.min(0.2, (t - turned) / 1e9) / 0.15, 0);
		turned = t;
	}

	/** The game's own screens ask the real mouse. */
	private static void real(String field, String v) {
		try {
			var f = net.minecraft.client.MouseHandler.class.getDeclaredField(field);
			f.setAccessible(true);
			f.setDouble(Mc.mc().mouseHandler, Double.parseDouble(v));
		} catch (ReflectiveOperationException e) {
			Hollow.LOG.warn("no {}", field);
		}
	}

	private static void run(String line) {
		if (line.isEmpty() || line.startsWith("#")) return;
		List<String> a = List.of(line.split(" "));
		if (!line.equals("inworld")) Hollow.LOG.info("dev> {}", line);
		switch (a.get(0)) {
			case "wait" -> wait = System.currentTimeMillis() + Long.parseLong(a.get(1));
			case "shot" -> Screenshot.grab(Mc.mc().gameDirectory, a.get(1) + ".png",
				//#if MC >= 260300
				Mc.mc().gameRenderer.mainRenderTarget(),
				//#else
				Mc.mc().getMainRenderTarget(),
				//#endif
				1, c -> Hollow.LOG.info("dev shot {}", c.getString()));
			case "note" -> {
				// {x:5} is five blocks from the player
				var p = Mc.player();
				String t = java.util.regex.Pattern.compile("\\{([xyz]):(-?\\d+)}").matcher(line.substring(5)).replaceAll(m -> String.valueOf((p == null ? 0 : m.group(1).equals("x") ? p.getX() : m.group(1).equals("y") ? p.getY() : p.getZ()) + Integer.parseInt(m.group(2))));
				dev.hollow.cafe.Link.take(t);
			}
			case "down" -> net.minecraft.client.KeyMapping.set(Mc.key(a.get(1)), a.get(2).equals("on"));
			case "hold" -> Mc.fakeKey = a.size() > 1 ? Mc.key(a.get(1)) : null;
			case "quit" -> Mc.mc().stop();
			case "spin" -> spin = Float.parseFloat(a.get(1));
			case "type" -> { var s = Mc.screen(); if (s != null) line.substring(5).codePoints().forEach(c -> s.charTyped(DevWorld.letter(c))); }
			case "chat" -> { if (Mc.player() != null) { String t = line.substring(5); if (t.startsWith("/")) Mc.player().connection.sendCommand(t.substring(1)); else Mc.player().connection.sendChat(t); } }
			case "world" -> DevWorld.open();
			case "inworld" -> { if (Mc.player() != null && Mc.screen() instanceof net.minecraft.client.gui.screens.DeathScreen) Mc.player().respawn(); if (Mc.player() == null || Mc.screen() != null) { QUEUE.addFirst(line); wait = System.currentTimeMillis() + 400; } }
			case "mouse" -> { Mc.fakeX = Float.parseFloat(a.get(1)) / Mc.guiScale(); Mc.fakeY = Float.parseFloat(a.get(2)) / Mc.guiScale(); real("xpos", a.get(1)); real("ypos", a.get(2)); }
			case "press" -> { Mc.fakeX = Float.parseFloat(a.get(1)) / Mc.guiScale(); Mc.fakeY = Float.parseFloat(a.get(2)) / Mc.guiScale(); var s = Mc.screen(); if (s != null) s.mouseClicked(DevWorld.mouse(Float.parseFloat(a.get(1)), Float.parseFloat(a.get(2)), Mc.LEFT), false); }
			case "release" -> { var s = Mc.screen(); if (s != null) s.mouseReleased(DevWorld.mouse(0, 0, Mc.LEFT)); }
			case "point" -> dev.hollow.play.Points.mark(a.get(1), 0xFFFECBE6, false);
			case "page" -> dev.hollow.ui.MenuPage.jumpTo(a.get(1));
			case "mod" -> dev.hollow.ui.MenuPage.show(dev.hollow.module.Modules.byId(a.get(1)));
			case "open" -> DevWorld.screen(a.get(1));
			case "click" -> { var s = Mc.screen(); if (s != null) { var e = DevWorld.mouse(Float.parseFloat(a.get(1)), Float.parseFloat(a.get(2)), a.size() > 3 ? Integer.parseInt(a.get(3)) : Mc.LEFT); Mc.fakeX = Float.parseFloat(a.get(1)) / Mc.guiScale(); Mc.fakeY = Float.parseFloat(a.get(2)) / Mc.guiScale(); s.mouseClicked(e, false); s.mouseReleased(e); } }
			case "opt" -> { var m = dev.hollow.module.Modules.byId(a.get(1)); if (m != null) for (var o : m.settings) if (o.id.equals(a.get(2))) o.load(com.google.gson.JsonParser.parseString(a.get(3))); }
			case "view" -> Mc.mc().options.setCameraType(net.minecraft.client.CameraType.values()[Integer.parseInt(a.get(1))]);
			case "put" -> { var c = Mc.player().containerMenu; c.getSlot(Integer.parseInt(a.get(1))).set(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD, Integer.parseInt(a.get(2)))); }
			case "set" -> { var m = dev.hollow.module.Modules.byId(a.get(1)); if (m != null) m.set(a.get(2).equals("on")); }
			default -> Hollow.LOG.warn("unknown dev command {}", line);
		}
	}
}
