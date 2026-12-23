package dev.hollow.boot;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;
import net.fabricmc.loader.impl.launch.knot.KnotClient;

/**
 * Starts Minecraft with Fabric, and can do most of the work before anybody has pressed Play.
 *
 * <ul>
 * <li>Without further settings it is the same as Fabric's own start.
 * <li>With -Dhollow.warm it loads the game up to the point where a window would open, says so, and waits. The launcher
 *     then sends the real arguments (name, account, server to join) and the game goes on from there.
 * <li>With -Dhollow.desk=file it was the official Minecraft Launcher that started this. It looks whether Hollow is open and
 *     hands the arguments over, so that Hollow starts the game.
 * <li>-Dhollow.join=file names a note with more arguments: the server or world the player has clicked on in Hollow.
 * </ul>
 */
public final class Boot {
	private Boot() {}

	/** The real arguments, as soon as somebody has pressed Play. That may be while the game is still loading, so nothing here may interrupt a thread: Java would close the mods that are being read. */
	private static final CompletableFuture<String[]> ORDER = new CompletableFuture<String[]>();

	public static void main(String[] args) throws Throwable {
		if (System.getProperty("hollow.warm") == null) {
			String desk = System.getProperty("hollow.desk"), note = System.getProperty("hollow.join");
			if (note != null) args = Words.join(args, new File(note));
			if (desk == null || !Desk.hand(new File(desk), args)) KnotClient.main(args);
			return;
		}
		PrintStream out = System.out;
		listen(System.in);
		long begun = System.nanoTime();
		ClassLoader game;
		Knot knot;
		int count = 0;
		try {
			knot = new Knot(EnvType.CLIENT);
			game = knot.init(args);
			try {
				game.loadClass("dev.hollow.Warm").getMethod("prepare").invoke(null);
			} catch (ClassNotFoundException e) {
				// a version without Hollow inside: only the classes then
			}
			count = classes(game, System.getProperty("hollow.classes"));
		} catch (Throwable t) {
			// whatever is wrong is shown properly by the normal start that follows
			out.println("[Hollow] cannot wait: " + t);
			t.printStackTrace(out);
			System.exit(70);
			return;
		}
		if (!ORDER.isDone()) {
			System.gc();
			out.println("[Hollow] warm after " + (System.nanoTime() - begun) / 1000000 + " ms, " + count + " classes");
		}
		String[] real = ORDER.get();
		if (real.length == 0) System.exit(0);
		out.println("[Hollow] go");
		Thread.currentThread().setContextClassLoader(game);
		MethodHandle start = MethodHandles.lookup().findStatic(game.loadClass(knot.getEntrypoint()), "main", MethodType.methodType(void.class, String[].class));
		start.invokeExact(real);
	}

	/** Loads what the last start has needed, until somebody presses Play. */
	private static int classes(ClassLoader game, String list) throws IOException {
		int n = 0;
		if (list == null || !new File(list).isFile()) return n;
		BufferedReader r = Words.open(new File(list));
		try {
			for (String name; !ORDER.isDone() && (name = r.readLine()) != null;) {
				try {
					// asking for the methods makes Java check and link the class as well
					Class.forName(name, false, game).getDeclaredMethods();
					n++;
				} catch (Throwable t) {
					// gone, or not meant for this computer
				}
			}
		} finally {
			r.close();
		}
		return n;
	}

	/** The launcher sends the arguments. None at all means: not needed any more. */
	private static void listen(final InputStream in) {
		Thread t = new Thread("Hollow waits for Play") {
			@Override public void run() {
				String[] args = {};
				try {
					args = Words.read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
				} catch (IOException e) {
					// the launcher is gone
				}
				ORDER.complete(args);
			}
		};
		t.setDaemon(true);
		t.start();
	}
}
