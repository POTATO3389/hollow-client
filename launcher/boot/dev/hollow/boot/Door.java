package dev.hollow.boot;

import java.io.BufferedReader;
import java.io.File;
import java.lang.reflect.InvocationTargetException;

/**
 * Where the official Minecraft Launcher comes in for a version without Fabric: hands over to Hollow, or starts the game as
 * usual when Hollow is closed. It is started in the folder of the profile, and what it needs to know lies in there.
 */
public final class Door {
	private Door() {}

	public static void main(String[] args) throws Throwable {
		File here = new File(".hollow");
		args = Words.join(args, new File(here, "join"));
		if (Desk.hand(new File(here, "desk"), args)) return;
		String game;
		BufferedReader r = Words.open(new File(here, "main"));
		try {
			game = r.readLine();
		} finally {
			r.close();
		}
		try {
			Class.forName(game).getMethod("main", String[].class).invoke(null, (Object) args);
		} catch (InvocationTargetException e) {
			throw e.getCause();
		}
	}
}
