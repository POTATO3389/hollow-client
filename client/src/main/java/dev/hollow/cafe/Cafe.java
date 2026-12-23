package dev.hollow.cafe;

import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import java.util.Locale;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.jspecify.annotations.Nullable;

/** Potato's Cafe: where it is, whether it is open, and the way in. */
public final class Cafe {
	private Cafe() {}

	public static final String NAME = "Potato's Cafe";
	/** Where it is, known from the start. The settings or the launcher can name another place, should it ever move. */
	public static final String ADDRESS = "play.potato-smp.net";
	public enum State { LOOKING, OPEN, CLOSED }

	private static final ServerStatusPinger PINGER = new ServerStatusPinger();
	private static volatile @Nullable ServerData data;
	private static volatile State state = State.LOOKING;
	private static volatile String asked = "";
	private static long next;

	public static String address() {
		if (!Theme.CAFE.text.isBlank()) return Theme.CAFE.text.trim();
		String given = System.getProperty("hollow.cafe", "").trim();
		return given.isEmpty() ? ADDRESS : given;
	}

	/** Whether this address leads to it. */
	public static boolean at(String ip) { return plain(ip).equals(plain(address())); }
	private static String plain(String ip) { return ip.trim().toLowerCase(Locale.ROOT).replaceFirst(":25565$", ""); }

	static boolean isCafe(String name) {
		String t = name.toLowerCase(Locale.ROOT).replaceAll("\u00a7.", "");
		return t.contains("potat") && (t.contains("caf") || t.contains("server") || t.contains("smp"));
	}

	public static State state() { return state; }
	public static int online() { ServerData d = data; return d == null || d.players == null ? 0 : d.players.online(); }
	public static int max() { ServerData d = data; return d == null || d.players == null ? 0 : d.players.max(); }
	public static long ping() { ServerData d = data; return d == null ? 0 : d.ping; }

	/** The Minecraft version it runs, if this one does not fit. */
	public static @Nullable String otherGame() {
		ServerData d = data;
		if (d == null || d.protocol == SharedConstants.getProtocolVersion()) return null;
		String v = d.version.getString().replaceFirst("^\\D+", "");
		return v.isEmpty() ? null : v;
	}

	/** Call every tick while it is on screen. */
	public static void tick() {
		PINGER.tick();
		long now = System.currentTimeMillis();
		String ip = address();
		if (!ip.equals(asked)) {
			// somebody is typing another address: wait until it is all there
			next = asked.isEmpty() ? now : now + 1200;
			asked = ip;
			data = null;
			state = State.LOOKING;
		}
		if (now < next) return;
		next = now + 20_000;
		ServerData d = new ServerData(NAME, ip, ServerData.Type.OTHER);
		Thread.ofVirtual().name("Hollow cafe ping").start(() -> {
			try {
				PINGER.pingServer(d, () -> {}, () -> tell(d, State.OPEN), EventLoopGroupHolder.remote(Mc.mc().options.useNativeTransport()));
				Thread.sleep(6000);
				if (data != d) tell(d, d.players == null ? State.CLOSED : State.OPEN);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} catch (Exception e) {
				tell(d, State.CLOSED);
			}
		});
	}

	private static void tell(ServerData d, State s) {
		if (!d.ip.equals(asked)) return;
		if (s == State.OPEN) data = d;
		state = s;
	}

	public static void join(Screen from) {
		String ip = address();
		ServerList l = new ServerList(Mc.mc());
		l.load();
		ServerData d = l.get(ip);
		if (d == null) d = new ServerData(NAME, ip, ServerData.Type.OTHER);
		ConnectScreen.startConnecting(from, Mc.mc(), ServerAddress.parseString(ip), d, false, null);
	}

	/** Whether the player is on it right now. */
	public static boolean here() {
		ServerData s = Mc.mc().getCurrentServer();
		return s != null && (at(s.ip) || Link.server() != null && isCafe(Link.server()));
	}
}
