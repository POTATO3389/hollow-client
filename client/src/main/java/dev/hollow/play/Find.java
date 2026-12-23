package dev.hollow.play;

import dev.hollow.mixin.KeyEntryAccess;
import dev.hollow.mixin.KeyGroupAccess;
import dev.hollow.module.Module;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.options.controls.KeyBindsList;
import org.jspecify.annotations.Nullable;

/** Finds a key in the long list of controls. */
public final class Find extends Module {
	public static final Find ME = new Find();
	public static final String[] SHOW = {"All keys", "Used twice", "Not set"};

	private Find() {
		super("find", "Key search", Cat.PLAY, "search", true, "A search box in the controls. Type what it does or the key it is on, or list the keys that are used twice.");
		yieldsTo("controlling");
	}

	/** What is left of the list. Headings stay while something below them does. */
	public static List<KeyBindsList.Entry> pick(List<KeyBindsList.Entry> all, String words, int show) {
		List<KeyBindsList.Entry> out = new ArrayList<>();
		String[] want = words.toLowerCase(Locale.ROOT).trim().split("\\s+");
		KeyBindsList.@Nullable Entry group = null;
		String title = "";
		for (KeyBindsList.Entry e : all) {
			if (e instanceof KeyEntryAccess k) {
				KeyMapping key = k.hollow$key();
				if (show == 1 && !k.hollow$twice() || show == 2 && !key.isUnbound()) continue;
				String text = (k.hollow$name().getString() + " " + (key.isUnbound() ? "" : key.getTranslatedKeyMessage().getString()) + " " + title).toLowerCase(Locale.ROOT);
				boolean fits = true;
				for (String w : want) fits &= text.contains(w);
				if (!fits) continue;
				if (group != null) out.add(group);
				group = null;
				out.add(e);
			} else {
				group = e;
				title = e instanceof KeyGroupAccess g ? g.hollow$title().getMessage().getString() : "";
			}
		}
		return out;
	}
}
