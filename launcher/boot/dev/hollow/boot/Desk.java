package dev.hollow.boot;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * The meeting point of a waiting game and the start that wants it. Only reachable from this computer, and only for who can
 * read the file with the password in it: the player.
 */
final class Desk {
	private Desk() {}

	private static final int PATIENCE = 20 * 60 * 1000;

	/** The waiting game puts its address and a password into the file. */
	static void open(final File desk, final Thread main) throws IOException {
		byte[] b = new byte[24];
		new SecureRandom().nextBytes(b);
		StringBuilder s = new StringBuilder();
		for (byte x : b) s.append(String.format("%02x", x));
		final String word = s.toString();
		final ServerSocket server = new ServerSocket();
		server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 4);
		server.setSoTimeout(PATIENCE);
		desk.delete();
		desk.createNewFile();
		desk.setReadable(false, false);
		desk.setReadable(true, true);
		desk.setWritable(false, false);
		desk.setWritable(true, true);
		write(desk, server.getLocalPort() + "\n" + word + "\n");
		desk.deleteOnExit();
		Thread t = new Thread("Hollow waits for Play") {
			@Override public void run() {
				try {
					while (true) {
						final Socket c = server.accept();
						try {
							c.setSoTimeout(5000);
							BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
							if (!same(word, r.readLine())) { c.close(); continue; }
							String[] args = Boot.read(r);
							if (args.length == 0) { c.close(); continue; }
							c.getOutputStream().write('\n');
							c.getOutputStream().flush();
							desk.delete();
							server.close();
							// the line stays open until this game ends: the other side waits for that
							HELD = c;
							Boot.order(args, main);
							return;
						} catch (IOException e) {
							c.close();
						}
					}
				} catch (IOException e) {
					desk.delete();
					Boot.order(new String[0], main);
				}
			}
		};
		t.setDaemon(true);
		t.start();
	}

	private static volatile Socket HELD;

	/** Gives the arguments to a waiting game and stays until it ends. False when there is none. */
	static boolean hand(File desk, String[] args) {
		if (!desk.isFile()) return false;
		try {
			BufferedReader f = new BufferedReader(new InputStreamReader(new FileInputStream(desk), StandardCharsets.UTF_8));
			int port;
			String word;
			try {
				port = Integer.parseInt(f.readLine());
				word = f.readLine();
			} finally {
				f.close();
			}
			Socket c = new Socket();
			c.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 700);
			c.setSoTimeout(3000);
			Writer w = new OutputStreamWriter(c.getOutputStream(), StandardCharsets.UTF_8);
			w.write(word + "\n");
			for (String a : args) w.write(Boot.escape(a) + "\n");
			w.write("\n");
			w.flush();
			if (c.getInputStream().read() != '\n') { c.close(); return false; }
			System.out.println("[Hollow] A prepared game takes over");
			c.setSoTimeout(0);
			try {
				while (c.getInputStream().read() >= 0) { /* until it is closed */ }
			} catch (IOException e) {
				// closed the hard way
			}
			return true;
		} catch (IOException e) {
			return false;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	private static void write(File f, String s) throws IOException {
		Writer w = new OutputStreamWriter(new FileOutputStream(f), StandardCharsets.UTF_8);
		try {
			w.write(s);
		} finally {
			w.close();
		}
	}

	private static boolean same(String a, String b) {
		return b != null && MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
	}
}
