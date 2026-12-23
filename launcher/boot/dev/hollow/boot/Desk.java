package dev.hollow.boot;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Optional;
import java.util.concurrent.Future;

/**
 * The way from the official Minecraft Launcher to Hollow. While Hollow is open, a file in the folder of each profile says
 * where it listens, with a password. Only reachable from this computer, and only for who can read that file: the player.
 */
final class Desk {
	private Desk() {}

	/** Gives the arguments to Hollow, which starts the game, and stays until it ends. False when Hollow is not there. */
	static boolean hand(File desk, String[] args) {
		if (!desk.isFile()) return false;
		Socket c = new Socket();
		boolean taken = false;
		try {
			String port, word, profile;
			BufferedReader f = Words.open(desk);
			try {
				port = f.readLine();
				word = f.readLine();
				profile = f.readLine();
			} finally {
				f.close();
			}
			if (profile == null) return false;
			c.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), Integer.parseInt(port)), 700);
			c.setSoTimeout(3000);
			Writer w = new OutputStreamWriter(c.getOutputStream(), StandardCharsets.UTF_8);
			BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
			// The file can be left from yesterday, with another program at that address. So the other side goes first and
			// shows that it knows the password.
			byte[] b = new byte[24];
			new SecureRandom().nextBytes(b);
			String ask = hex(b);
			w.write(ask + "\n");
			w.flush();
			String answer = r.readLine();
			if (answer == null || !MessageDigest.isEqual(answer.getBytes(StandardCharsets.UTF_8), proof(word, ask).getBytes(StandardCharsets.UTF_8))) return false;
			w.write(word + "\n" + profile + "\n");
			for (String a : args) w.write(Words.escape(a) + "\n");
			w.write("\n");
			w.flush();
			if (!"".equals(r.readLine())) return false;
			taken = true;
			System.out.println("[Hollow] Hollow starts the game");
			// The official launcher takes this program for the game, so it stays as long as the game does.
			c.setSoTimeout(0);
			String game = null;
			try {
				for (String l; (l = r.readLine()) != null;) game = l;
			} catch (IOException e) {
				// closed the hard way
			}
			if (game != null) await(Long.parseLong(game));
			return true;
		} catch (Exception e) {
			return taken;
		} finally {
			try {
				c.close();
			} catch (IOException e) {
				// it is closed, then
			}
		}
	}

	/** Hollow may be closed while the game goes on. Java 8 cannot look at other programs, so it does not wait. */
	private static void await(long game) throws Exception {
		Class<?> handle = Class.forName("java.lang.ProcessHandle");
		Optional<?> found = (Optional<?>) handle.getMethod("of", long.class).invoke(null, game);
		if (found.isPresent()) ((Future<?>) handle.getMethod("onExit").invoke(found.get())).get();
	}

	private static String proof(String word, String ask) throws Exception {
		return hex(MessageDigest.getInstance("SHA-256").digest((word + ask).getBytes(StandardCharsets.UTF_8)));
	}

	private static String hex(byte[] b) {
		StringBuilder s = new StringBuilder();
		for (byte x : b) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16));
		return s.toString();
	}
}
