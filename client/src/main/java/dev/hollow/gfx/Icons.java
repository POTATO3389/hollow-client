package dev.hollow.gfx;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Icon names to letters of the icon font (Lucide, ISC licence). */
public final class Icons {
	private static final Object2IntOpenHashMap<String> CODE = new Object2IntOpenHashMap<>();

	static {
		try (BufferedReader r = new BufferedReader(new InputStreamReader(Icons.class.getResourceAsStream("/assets/hollowclient/fonts/icons.txt"), StandardCharsets.UTF_8))) {
			for (String l; (l = r.readLine()) != null; ) {
				int s = l.indexOf(' ');
				if (s > 0) CODE.put(l.substring(0, s), Integer.parseInt(l.substring(s + 1)));
			}
		} catch (Exception e) {
			dev.hollow.Hollow.LOG.error("Could not read the icon list", e);
		}
	}

	private Icons() {}

	public static int code(String name) { return CODE.getInt(name); }
}
