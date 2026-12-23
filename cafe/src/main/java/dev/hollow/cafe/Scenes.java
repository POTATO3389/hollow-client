package dev.hollow.cafe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Little films from the files in plugins/CafeLink/scenes. The camera flies on the player's side, so nobody is teleported and no anti-cheat minds. */
final class Scenes {
	private final CafeLink link;
	private final List<Show> shows = new ArrayList<>();
	private BukkitTask clock;

	private static final class Show {
		String name;
		boolean skip, protect;
		List<Map<?, ?>> steps;
		int at;
		long due, end;
		/** Those who still watch, and those among them whose camera is away. */
		final Set<UUID> viewers = new HashSet<>(), film = new HashSet<>();
	}

	Scenes(CafeLink link) { this.link = link; }

	private File dir() { return new File(link.getDataFolder(), "scenes"); }

	List<String> names() {
		String[] f = dir().list((d, n) -> n.endsWith(".yml"));
		return f == null ? List.of() : Arrays.stream(f).map(n -> n.substring(0, n.length() - 4)).sorted().toList();
	}

	/** Starts a scene; returns what went wrong, or null. */
	String play(String name, List<Player> to) {
		if (!names().contains(name)) return "There is no scene called " + name;
		var y = new YamlConfiguration();
		try {
			y.load(new File(dir(), name + ".yml"));
		} catch (Exception e) {
			return name + ".yml: " + String.valueOf(e.getMessage()).lines().limit(2).reduce("", (a, b) -> a + b + " ").trim();
		}
		Show s = new Show();
		s.name = name;
		s.steps = y.getMapList("steps");
		if (s.steps.isEmpty()) return name + ".yml has no steps";
		s.skip = y.getBoolean("skip", true);
		s.protect = y.getBoolean("protect", true);
		s.due = Bukkit.getCurrentTick() + wait(s.steps.getFirst());
		for (Player p : to) {
			// a new scene takes over from the one that is still running
			shows.forEach(o -> { o.viewers.remove(p.getUniqueId()); o.film.remove(p.getUniqueId()); });
			s.viewers.add(p.getUniqueId());
		}
		shows.add(s);
		if (clock == null) clock = Bukkit.getScheduler().runTaskTimer(link, this::tick, 0, 1);
		return null;
	}

	private static long wait(Map<?, ?> step) { return step.get("wait") instanceof Number n ? Math.max(0, Math.round(n.doubleValue() * 20)) : 0; }

	private void tick() {
		for (Show s : List.copyOf(shows)) {
			long now = Bukkit.getCurrentTick();
			while (s.at < s.steps.size() && (now >= s.due || s.viewers.isEmpty())) {
				Map<?, ?> step = s.steps.get(s.at++);
				try {
					run(s, step, now);
				} catch (RuntimeException e) {
					link.getLogger().warning("Scene " + s.name + ", step " + s.at + ": " + e.getMessage());
				}
				if (s.at < s.steps.size()) s.due = now + wait(s.steps.get(s.at));
			}
			if (s.at >= s.steps.size() && (now >= s.end || s.viewers.isEmpty())) close(s);
		}
		if (shows.isEmpty() && clock != null) { clock.cancel(); clock = null; }
	}

	private void close(Show s) {
		JsonObject o = CafeLink.note("scene");
		o.addProperty("on", false);
		for (UUID id : s.film) { Player p = Bukkit.getPlayer(id); if (p != null) link.send(p, o); }
		shows.remove(s);
	}

	private static String text(Map<?, ?> m, String key) { Object v = m.get(key); return v == null ? "" : v.toString(); }

	/** What stays behind (goals, candles, markers, commands) also happens when everybody has skipped. */
	private void run(Show s, Map<?, ?> step, long now) {
		List<Player> to = new ArrayList<>();
		for (UUID id : s.viewers) { Player p = Bukkit.getPlayer(id); if (p != null) to.add(p); }
		if (step.get("camera") instanceof Map<?, ?> m) {
			double seconds = m.get("seconds") instanceof Number n ? n.doubleValue() : 5;
			for (Player p : to) {
				CafeLink.Guest g = link.guests().get(p.getUniqueId());
				if (g == null || !g.scenes()) continue;
				JsonArray path = path(m.get("path"), p.getLocation());
				if (path == null) throw new IllegalArgumentException("the camera needs a path like [x, y, z, turn, tilt]");
				JsonObject o = CafeLink.note("camera");
				o.add("path", path);
				o.addProperty("seconds", seconds);
				o.addProperty("skip", s.skip);
				o.addProperty("world", p.getWorld().getKey().toString());
				link.send(p, o);
				s.film.add(p.getUniqueId());
			}
			s.end = Math.max(s.end, now + Math.round(seconds * 20));
		}
		if (step.get("bars") instanceof Boolean b) {
			JsonObject o = CafeLink.note("scene");
			o.addProperty("on", b);
			o.addProperty("skip", s.skip);
			for (Player p : to) { link.send(p, o); if (link.hollow(p)) s.film.add(p.getUniqueId()); }
		}
		if (step.get("say") instanceof Map<?, ?> m) { link.story.say(text(m, "who"), text(m, "text"), Colors.of(text(m, "color"), null), to); s.end = Math.max(s.end, now + 50); }
		if (step.get("chapter") instanceof Map<?, ?> m) { link.story.chapter(new Story.Chapter(text(m, "number"), text(m, "title"), text(m, "text"), Colors.of(text(m, "color"), Story.PURPLE)), to, true); s.end = Math.max(s.end, now + 110); }
		if (step.get("toast") instanceof Map<?, ?> m) link.story.toast(text(m, "title"), text(m, "text"), Colors.of(text(m, "color"), Story.PURPLE), text(m, "icon"), to);
		if (step.get("goal") instanceof Map<?, ?> m) {
			List<Story.Step> steps = new ArrayList<>();
			if (m.get("steps") instanceof List<?> l) for (Object o : l) steps.add(new Story.Step(String.valueOf(o), false));
			link.story.goal(new Story.Goal(text(m, "title"), text(m, "text"), Colors.of(text(m, "color"), Story.PURPLE), steps, text(m, "point")));
		}
		if (step.get("done") instanceof Number n) link.story.done(n.intValue());
		if (step.get("candle") instanceof Map<?, ?> m) for (Story.Friend f : List.copyOf(link.story.friends().values())) if (f.name().equalsIgnoreCase(text(m, "who"))) link.story.candle(f.id(), m.get("change") instanceof Number n ? n.intValue() : -1);
		if (step.get("command") instanceof String c) {
			String cmd = c.startsWith("/") ? c.substring(1) : c;
			if (!cmd.contains("%player%")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
			else for (Player p : to) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
		}
	}

	private static JsonArray path(Object v, Location from) {
		if (!(v instanceof List<?> l) || l.isEmpty() || l.size() > 100) return null;
		JsonArray out = new JsonArray();
		double[] base = {from.getX(), from.getY(), from.getZ(), 0, 0};
		for (Object stop : l) {
			if (!(stop instanceof List<?> n) || n.size() < 3) return null;
			JsonArray a = new JsonArray();
			for (int i = 0; i < 5; i++) {
				Object x = i < n.size() ? n.get(i) : 0;
				if (x instanceof Number d) a.add(d.doubleValue());
				else {
					String t = String.valueOf(x).trim();
					if (!t.matches("~?-?\\d*(\\.\\d+)?") || t.isEmpty()) return null;
					boolean near = t.startsWith("~");
					String num = near ? t.substring(1) : t;
					a.add((near ? base[i] : 0) + (num.isEmpty() ? 0 : Double.parseDouble(num)));
				}
			}
			out.add(a);
		}
		return out;
	}

	/** Watching a film should not cost a life. */
	boolean safe(Player p) {
		for (Show s : shows) if (s.protect && s.film.contains(p.getUniqueId())) return true;
		return false;
	}

	void skip(Player p) { for (Show s : shows) if (s.skip) { s.viewers.remove(p.getUniqueId()); s.film.remove(p.getUniqueId()); } }
	void leave(Player p) { for (Show s : shows) { s.viewers.remove(p.getUniqueId()); s.film.remove(p.getUniqueId()); } }

	/** Ends everything that is running. */
	int stop() {
		int n = shows.size();
		for (Show s : List.copyOf(shows)) close(s);
		if (clock != null) { clock.cancel(); clock = null; }
		return n;
	}
}
