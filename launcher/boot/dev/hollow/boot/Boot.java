package dev.hollow.boot;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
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
 * <li>With -Dhollow.desk=file it first looks whether a game is waiting, and hands its own arguments over. That is how the
 *     official Minecraft Launcher gets the quick start as well.
 * <li>-Dhollow.join=file names a note with more arguments: the server or world the player has clicked on in Hollow. It
 *     counts once, and only for a few minutes.
 * </ul>
 */
public final class Boot {
	private Boot() {}

	static final AtomicReference<String[]> ORDER = new AtomicReference<String[]>();

	public static void main(String[] args) throws Throwable {
		String warm = System.getProperty("hollow.warm"), desk = System.getProperty("hollow.desk");
		if (warm == null) {
			args = join(args, System.getProperty("hollow.join"));
			if (desk == null || !Desk.hand(new File(desk), args)) KnotClient.main(args);
			return;
		}
		PrintStream out = System.out;
		final Thread main = Thread.currentThread();
		if (desk != null) Desk.open(new File(desk), main);
		else listen(System.in, main);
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
		if (ORDER.get() == null) {
			System.gc();
			out.println("[Hollow] warm after " + (System.nanoTime() - begun) / 1000000 + " ms, " + count + " classes");
		}
		String[] real;
		while ((real = ORDER.get()) == null) {
			try {
				Thread.sleep(3600000L);
			} catch (InterruptedException e) {
				// that is the signal
			}
		}
		Thread.interrupted();
		if (real.length == 0) System.exit(0);
		out.println("[Hollow] go");
		main.setContextClassLoader(game);
		MethodHandle start = MethodHandles.lookup().findStatic(game.loadClass(knot.getEntrypoint()), "main", MethodType.methodType(void.class, String[].class));
		start.invokeExact(real);
	}

	private static String[] join(String[] args, String note) {
		if (note == null || !new File(note).isFile()) return args;
		File f = new File(note);
		boolean fresh = Math.abs(System.currentTimeMillis() - f.lastModified()) < 15 * 60000L;
		try {
			BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8));
			String[] more;
			try {
				more = read(r);
			} finally {
				r.close();
			}
			f.delete();
			if (!fresh || more.length == 0) return args;
			String[] all = java.util.Arrays.copyOf(args, args.length + more.length);
			System.arraycopy(more, 0, all, args.length, more.length);
			return all;
		} catch (IOException e) {
			return args;
		}
	}

	/** Loads what the last start has needed, until somebody presses Play. */
	private static int classes(ClassLoader game, String list) throws IOException {
		int n = 0;
		if (list == null || !new File(list).isFile()) return n;
		BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(list), StandardCharsets.UTF_8));
		try {
			for (String name; ORDER.get() == null && (name = r.readLine()) != null;) {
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

	/** One argument per line, an empty line at the end. Nothing at all means: not needed any more. */
	private static void listen(final InputStream in, final Thread main) {
		Thread t = new Thread("Hollow waits for Play") {
			@Override public void run() {
				String[] args = {};
				try {
					args = read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
				} catch (IOException e) {
					// the launcher is gone
				}
				order(args, main);
			}
		};
		t.setDaemon(true);
		t.start();
	}

	static String[] read(BufferedReader r) throws IOException {
		java.util.List<String> out = new java.util.ArrayList<String>();
		for (String l; (l = r.readLine()) != null;) {
			if (l.isEmpty()) return out.toArray(new String[0]);
			out.add(unescape(l));
		}
		return new String[0];
	}

	/** Every line starts with a dot, so that empty arguments survive; line breaks are written as \n. */
	private static String unescape(String l) {
		return l.substring(1).replace("\\n", "\n").replace("\\\\", "\\");
	}

	static String escape(String a) {
		return "." + a.replace("\\", "\\\\").replace("\n", "\\n");
	}

	static void order(String[] args, Thread main) {
		if (ORDER.compareAndSet(null, args)) main.interrupt();
	}
}
