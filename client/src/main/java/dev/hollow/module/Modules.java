package dev.hollow.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hollow.Hollow;
import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import dev.hollow.hud.HudModule;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** All features, and saving them. */
public final class Modules {
	private Modules() {}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	public static final List<Module> ALL = new ArrayList<>();
	public static final List<HudModule> HUD = new ArrayList<>();
	private static final Map<String, Module> BY_ID = new LinkedHashMap<>();
	private static Path dir;
	private static String profile = "Default";
	private static long dirtyAt;
	private static boolean loading;

	public static <M extends Module> M add(M m) {
		ALL.add(m);
		BY_ID.put(m.id, m);
		if (m instanceof HudModule h) HUD.add(h);
		return m;
	}

	public static Module byId(String id) { return BY_ID.get(id); }

	public static void tick() {
		for (int i = 0; i < ALL.size(); i++) {
			Module m = ALL.get(i);
			if (m.on()) m.tick();
		}
		if (dirtyAt != 0 && System.nanoTime() - dirtyAt > 1_500_000_000L) save();
	}

	public static void dirty() { if (!loading) dirtyAt = System.nanoTime(); }

	// ---------------------------------------------------------------- files
	/** The launcher points every version at one shared folder, so the setup follows the player around. */
	public static Path dir() {
		if (dir == null) {
			String home = System.getProperty("hollow.home", "");
			dir = home.isBlank() ? FabricLoader.getInstance().getConfigDir().resolve("hollow") : Path.of(home);
		}
		return dir;
	}

	public static String profile() { return profile; }

	public static List<String> profiles() {
		List<String> out = new ArrayList<>();
		try (var s = Files.list(dir().resolve("profiles"))) {
			s.filter(p -> p.toString().endsWith(".json")).forEach(p -> { String n = p.getFileName().toString(); out.add(n.substring(0, n.length() - 5)); });
		} catch (IOException ignored) {
			// nothing saved yet
		}
		if (!out.contains(profile)) out.add(profile);
		out.sort(String.CASE_INSENSITIVE_ORDER);
		return out;
	}

	/** Reads a settings file; an unreadable one is set aside, not deleted. */
	public static JsonObject read(Path p) {
		if (!Files.exists(p)) return new JsonObject();
		try {
			return JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			Hollow.LOG.warn("{} could not be read and was set aside", p, e);
			try {
				Files.move(p, p.resolveSibling(p.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				// keep going with defaults
			}
			return new JsonObject();
		}
	}

	public static void write(Path p, JsonObject o) {
		try {
			Files.createDirectories(p.getParent());
			Path t = p.resolveSibling(p.getFileName() + ".new");
			Files.writeString(t, GSON.toJson(o), StandardCharsets.UTF_8);
			Files.move(t, p, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			Hollow.LOG.error("Could not save {}", p, e);
		}
	}

	public static void load() {
		loading = true;
		JsonObject s = read(dir().resolve("settings.json"));
		if (s.has("theme")) {
			JsonObject t = s.getAsJsonObject("theme");
			for (Setting x : Theme.ALL) {
				try {
					if (t.has(x.id)) x.load(t.get(x.id));
				} catch (RuntimeException e) {
					x.reset();
				}
			}
		}
		if (s.has("profile")) profile = s.get("profile").getAsString();
		apply(read(file(profile)));
		loading = false;
	}

	private static Path file(String name) { return dir().resolve("profiles").resolve(name.replaceAll("[^\\p{L}\\p{N} _.-]", "_") + ".json"); }

	private static void apply(JsonObject p) {
		loading = true;
		JsonObject ms = p.has("modules") ? p.getAsJsonObject("modules") : new JsonObject();
		for (Module m : ALL) m.load(ms.has(m.id) && ms.get(m.id).isJsonObject() ? ms.getAsJsonObject(m.id) : new JsonObject());
		loading = false;
	}

	public static void save() {
		dirtyAt = 0;
		JsonObject s = new JsonObject(), t = new JsonObject();
		for (Setting x : Theme.ALL) if (!x.isDefault()) t.add(x.id, x.save());
		s.addProperty("version", Hollow.VERSION);
		s.addProperty("profile", profile);
		s.add("theme", t);
		write(dir().resolve("settings.json"), s);
		write(file(profile), snapshot());
	}

	private static JsonObject snapshot() {
		JsonObject p = new JsonObject(), ms = new JsonObject();
		for (Module m : ALL) ms.add(m.id, m.save());
		p.add("modules", ms);
		return p;
	}

	public static void use(String name) {
		save();
		profile = name;
		apply(read(file(name)));
		save();
	}

	/** A copy of the current setup under a new name. */
	public static void create(String name) {
		save();
		profile = name;
		save();
	}

	public static void delete(String name) {
		if (name.equals(profile)) return;
		try {
			Files.deleteIfExists(file(name));
		} catch (IOException e) {
			Hollow.LOG.warn("Could not delete the profile {}", name, e);
		}
	}

	public static void resetAll() {
		apply(new JsonObject());
		dirty();
	}

	// ---------------------------------------------------------------- keys
	/** A key went down while playing (no menu open). */
	public static void keyDown(String key) {
		if (Mc.screen() != null) return;
		for (Module m : ALL) {
			if (m.key != null && m.key.key.equals(key)) m.pressed();
			if (m.on()) m.key(key);
		}
	}
}
