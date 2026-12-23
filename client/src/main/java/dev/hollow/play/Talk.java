package dev.hollow.play;

import dev.hollow.compat.Mc;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import dev.hollow.ui.Toasts;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jspecify.annotations.Nullable;

/** The chat, with the small things everyone installs a mod for. */
public final class Talk extends Module {
	public static final Talk ME = new Talk();
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);

	private final Bool heads = flag("heads", "Heads next to messages", true), time = flag("time", "Time next to messages", false), stack = flag("stack", "Repeated messages on one line", true), slide = flag("slide", "New messages slide in", true), bar = flag("bar", "Hide the grey bar on the left", true);
	private final Bool keep = flag("keep", "Keep old messages when you change server", false);
	private final Num history = num("history", "Messages to keep", 2000, 100, 10000, 100, "");
	private final Bool copy = flag("copy", "Right click copies a message", true);

	private static final class Extra { int times = 1; String time; @Nullable Component head; }
	/** What belongs to each message but is not part of it. */
	private final Map<Object, Extra> extra = new IdentityHashMap<>();
	/** Other mods that already do a part of this. */
	private static final boolean FACES = FabricLoader.getInstance().isModLoaded("chat_heads"), SLIDER = FabricLoader.getInstance().isModLoaded("chatanimation");
	private boolean faces() { return heads.on && !FACES; }
	private long slideAt;
	private float slideFrom;

	private Talk() {
		super("chat", "Better chat", Cat.CHAT, "message-circle", true, "Heads, times, a longer history, no repeated lines, and right click to copy.");
	}

	public static Component dress(Object message, Component raw) {
		Component c = Streamer.clean(raw);
		if (!ME.on()) return c;
		Extra e = ME.extra.computeIfAbsent(message, k -> ME.fresh(raw));
		if (!ME.faces() && !ME.time.on && e.times == 1) return c;
		MutableComponent m = Component.empty();
		if (ME.time.on) m.append(Component.literal(e.time + " ").withColor(0xFF9B86C9));
		if (ME.faces() && e.head != null) m.append(e.head).append(" ");
		m.append(c);
		if (e.times > 1) m.append(Component.literal(" x" + e.times).withColor(0xFFC79BFF));
		return m;
	}

	private Extra fresh(Component c) {
		if (extra.size() > 12000) extra.clear();
		Extra e = new Extra();
		e.time = LocalTime.now().format(TIME);
		PlayerInfo who = who(c.getString());
		if (who != null) e.head = Component.object(new PlayerSprite(ResolvableProfile.createResolved(who.getProfile()), true));
		return e;
	}

	/** The first word that is the name of someone online, near the start of the line. Works with any server's chat format. */
	private static @Nullable PlayerInfo who(String s) {
		var c = Mc.mc().getConnection();
		if (c == null) return null;
		int n = Math.min(s.length(), 64);
		for (int i = 0; i < n; ) {
			while (i < n && !word(s.charAt(i))) i++;
			int from = i;
			while (i < s.length() && word(s.charAt(i))) i++;
			if (i - from >= 3 && i - from <= 16) {
				PlayerInfo p = c.getPlayerInfo(s.substring(from, i));
				if (p != null && speaks(s, from, i)) return p;
			}
		}
		return null;
	}
	/** Someone is speaking or doing something, not just being mentioned. */
	private static boolean speaks(String s, int from, int to) {
		if (to < s.length() && s.charAt(to) == '\'') return false;
		boolean first = true;
		for (int i = 0; i < from; i++) if (Character.isLetterOrDigit(s.charAt(i))) first = false;
		if (first) return true;
		for (int i = to; i < Math.min(s.length(), to + 20); i++) if (":>\u00bb\u203a\u279c\u2192\u27a4".indexOf(s.charAt(i)) >= 0) return true;
		return false;
	}
	private static boolean word(char c) { return c == '_' || c >= '0' && c <= '9' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z'; }

	/** The same thing again: counts up instead of adding a line. */
	public static boolean stacks() { return ME.on() && ME.stack.on; }
	public static int times(Object message) { Extra e = ME.extra.get(message); return e == null ? 1 : e.times; }
	public static void again(Object fresh, Component c, int times) {
		Extra e = ME.fresh(c);
		e.times = times;
		ME.extra.put(fresh, e);
	}
	public static void forget(Object message) { ME.extra.remove(message); }

	public static int history(int normal) { return ME.on() ? Math.max(normal, ME.history.i()) : normal; }
	public static boolean noBar() { return ME.on() && ME.bar.on; }
	public static boolean keeps() { return ME.on() && ME.keep.on; }

	public static void arrived(int lines) {
		if (!ME.on() || !ME.slide.on || SLIDER) return;
		ME.slideFrom = Math.min(27, offset() + lines * 9);
		ME.slideAt = System.nanoTime();
	}
	/** How far down the chat still is on its way up. */
	public static float offset() {
		float t = (System.nanoTime() - ME.slideAt) / 160_000_000f;
		return t >= 1 || !ME.on() || !ME.slide.on ? 0 : ME.slideFrom * (1 - t) * (1 - t) * (1 - t);
	}

	public static boolean copies() { return ME.on() && ME.copy.on; }
	public static void copy(List<FormattedCharSequence> lines) {
		StringBuilder b = new StringBuilder();
		for (FormattedCharSequence l : lines) l.accept((i, style, cp) -> { b.appendCodePoint(cp); return true; });
		String s = b.toString().replace("\ufffc", "").strip();
		if (s.isEmpty()) return;
		Mc.mc().keyboardHandler.setClipboard(s);
		Toasts.say("copy", "Copied", s.length() > 46 ? s.substring(0, 45) + "\u2026" : s);
	}
}
