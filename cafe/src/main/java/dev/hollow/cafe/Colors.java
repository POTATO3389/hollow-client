package dev.hollow.cafe;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.format.TextColor;

/** Candle colours by their Minecraft names, tuned so they look good on purple. */
final class Colors {
	private Colors() {}

	static final Map<String, String> NAMES = new LinkedHashMap<>();
	static {
		String[] all = {"white", "#F6F1FF", "yellow", "#FFE37D", "purple", "#B06BFF", "lime", "#8CF07A", "red", "#FF6B6B", "orange", "#FFA24D", "light_blue", "#7AD7FF", "pink", "#FF9FD0", "magenta", "#E070F0", "blue", "#6E7BFF", "cyan", "#4FD6D6", "green", "#4FB86A", "brown", "#B07A55", "gray", "#8A7FA6", "light_gray", "#C4BAD8", "black", "#5A4C78"};
		for (int i = 0; i < all.length; i += 2) NAMES.put(all[i], all[i + 1]);
	}

	/** A name or #RRGGBB; anything else gives {@code def}. */
	static String of(String s, String def) {
		if (s == null) return def;
		String t = s.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
		return t.matches("#[0-9a-f]{6}") ? t : NAMES.getOrDefault(t, def);
	}

	static TextColor text(String hex) { return TextColor.fromHexString(hex); }
}
