package dev.hollow.play;

import dev.hollow.compat.Mc;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.jspecify.annotations.Nullable;

/** Keeps private things off the screen while recording or streaming. */
public final class Streamer extends Module {
	private static @Nullable Streamer self;

	private final Bool coords = flag("coords", "Hide coordinates", true), server = flag("server", "Hide the server address", true);
	public final Words name = add(new Words("name", "Show my name as", "You", "You", "What stands in chat, the tab list and above your head, only on your own screen. Leave it empty to keep your real name."));

	public Streamer() {
		super("streamer", "Streamer mode", Cat.PLAY, "radio", false, "Hides your coordinates, the server address and your own name on your screen.");
		key = new Bind("key", "Shortcut", "", null);
		self = this;
	}

	public static boolean hideCoords() { return self != null && self.on() && self.coords.on; }
	public static boolean hideServer() { return self != null && self.on() && self.server.on; }
	/** The same text with the real name swapped for the chosen one. */
	public static Component clean(Component c) {
		String to = alias();
		if (to == null) return c;
		String me = Mc.mc().getUser().getName();
		if (!c.getString().contains(me)) return c;
		MutableComponent out = Component.empty();
		//#if MC >= 260401
		c.visitUnbounded((style, s) -> {
		//#else
		c.visit((style, s) -> {
		//#endif
			out.append(Component.literal(s.replace(me, to)).withStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	/** The name to show instead of the real one, or null. */
	public static @Nullable String alias() { return self != null && self.on() && !self.name.text.isBlank() ? self.name.text : null; }
}
