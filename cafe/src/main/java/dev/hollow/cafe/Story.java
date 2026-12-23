package dev.hollow.cafe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/** Where the story is right now: the chapter, the goal, everybody's candles and the places on the map. Kept in story.yml. */
final class Story {
	static final String PURPLE = "#C79BFF";

	record Chapter(String number, String title, String text, String color) {}
	record Step(String text, boolean done) {}
	record Goal(String title, String text, String color, List<Step> steps, String point) {}
	record Friend(UUID id, String name, String color, int left, int total) {}
	record Point(String name, String world, double x, double y, double z, String color, String icon) {}

	private final CafeLink link;
	private final File file;
	private Chapter chapter;
	private Goal goal;
	private final Map<UUID, Friend> friends = new LinkedHashMap<>();
	private final Map<String, Point> points = new LinkedHashMap<>();
	private final Map<UUID, BossBar> bars = new HashMap<>();

	Story(CafeLink link) {
		this.link = link;
		file = new File(link.getDataFolder(), "story.yml");
		load();
	}

	// ---------------------------------------------------------------- keeping it
	private void load() {
		var y = YamlConfiguration.loadConfiguration(file);
		if (y.isConfigurationSection("chapter")) chapter = new Chapter(y.getString("chapter.number", ""), y.getString("chapter.title", ""), y.getString("chapter.text", ""), Colors.of(y.getString("chapter.color"), PURPLE));
		if (y.isConfigurationSection("goal")) {
			List<Step> steps = new ArrayList<>();
			for (Map<?, ?> m : y.getMapList("goal.steps")) steps.add(new Step(String.valueOf(m.get("text")), Boolean.TRUE.equals(m.get("done"))));
			goal = new Goal(y.getString("goal.title", ""), y.getString("goal.text", ""), Colors.of(y.getString("goal.color"), PURPLE), steps, y.getString("goal.point", ""));
		}
		ConfigurationSection f = y.getConfigurationSection("candles");
		if (f != null) for (String k : f.getKeys(false)) {
			try {
				UUID id = UUID.fromString(k);
				friends.put(id, new Friend(id, f.getString(k + ".name", "?"), Colors.of(f.getString(k + ".color"), PURPLE), f.getInt(k + ".left"), f.getInt(k + ".total", 3)));
			} catch (IllegalArgumentException e) {
				link.getLogger().warning("story.yml: " + k + " is not a player id, skipped");
			}
		}
		for (Map<?, ?> m : y.getMapList("points")) {
			try {
				Point p = new Point(m.get("name").toString(), m.get("world").toString(), ((Number) m.get("x")).doubleValue(), ((Number) m.get("y")).doubleValue(), ((Number) m.get("z")).doubleValue(), Colors.of(String.valueOf(m.get("color")), PURPLE), String.valueOf(m.get("icon")));
				points.put(p.name, p);
			} catch (RuntimeException e) {
				link.getLogger().warning("story.yml: a point could not be read, skipped");
			}
		}
	}

	void save() {
		var y = new YamlConfiguration();
		y.options().setHeader(List.of("Where the story is right now. CafeLink writes this file itself; use /cafe to change it."));
		if (chapter != null) { y.set("chapter.number", chapter.number); y.set("chapter.title", chapter.title); y.set("chapter.text", chapter.text); y.set("chapter.color", chapter.color); }
		if (goal != null) {
			y.set("goal.title", goal.title); y.set("goal.text", goal.text); y.set("goal.color", goal.color); y.set("goal.point", goal.point);
			y.set("goal.steps", goal.steps.stream().map(s -> Map.of("text", s.text, "done", s.done)).toList());
		}
		for (Friend f : friends.values()) { String k = "candles." + f.id; y.set(k + ".name", f.name); y.set(k + ".color", f.color); y.set(k + ".left", f.left); y.set(k + ".total", f.total); }
		y.set("points", points.values().stream().map(p -> { Map<String, Object> m = new LinkedHashMap<>(); m.put("name", p.name); m.put("world", p.world); m.put("x", p.x); m.put("y", p.y); m.put("z", p.z); m.put("color", p.color); m.put("icon", p.icon); return m; }).toList());
		try {
			y.save(file);
		} catch (IOException e) {
			link.getLogger().severe("Could not write story.yml: " + e.getMessage());
		}
	}

	// ---------------------------------------------------------------- telling it
	/** Everything a player has to know when they come in. */
	void tell(Player p) {
		if (!link.audience().contains(p)) return;
		if (chapter != null) { JsonObject o = json(chapter); o.addProperty("quiet", true); link.send(p, o); }
		for (Point q : points.values()) link.send(p, json(q));
		if (goal != null) link.send(p, json(goal));
		if (!friends.isEmpty()) link.send(p, candles(true));
		bar(p);
	}

	private static JsonObject json(Chapter c) {
		JsonObject o = CafeLink.note("chapter");
		o.addProperty("number", c.number); o.addProperty("title", c.title); o.addProperty("text", c.text); o.addProperty("color", c.color);
		return o;
	}

	private static JsonObject json(Goal g) {
		JsonObject o = CafeLink.note("goal");
		o.addProperty("title", g.title); o.addProperty("text", g.text); o.addProperty("color", g.color); o.addProperty("point", g.point);
		JsonArray a = new JsonArray();
		for (Step s : g.steps) { JsonObject t = new JsonObject(); t.addProperty("text", s.text); t.addProperty("done", s.done); a.add(t); }
		o.add("steps", a);
		return o;
	}

	private static JsonObject json(Point p) {
		JsonObject o = CafeLink.note("point");
		o.addProperty("id", p.name); o.addProperty("name", p.name); o.addProperty("world", p.world); o.addProperty("x", p.x); o.addProperty("y", p.y); o.addProperty("z", p.z); o.addProperty("color", p.color); o.addProperty("icon", p.icon);
		return o;
	}

	private JsonObject candles(boolean quiet) {
		JsonObject o = CafeLink.note("candles");
		JsonArray a = new JsonArray();
		for (Friend f : friends.values()) { JsonObject t = new JsonObject(); t.addProperty("name", f.name); t.addProperty("id", f.id.toString()); t.addProperty("color", f.color); t.addProperty("left", f.left); t.addProperty("total", f.total); a.add(t); }
		o.add("people", a);
		o.addProperty("quiet", quiet);
		return o;
	}

	private boolean others() { return link.getConfig().getBoolean("others", true); }

	/** A chapter card. {@code keep}: this is where the story is from now on. */
	void chapter(Chapter c, List<Player> to, boolean keep) {
		if (keep) { chapter = c; save(); }
		for (Player p : to) {
			if (link.hollow(p)) link.send(p, json(c));
			else if (others()) {
				p.showTitle(Title.title(Component.text(c.title, Colors.text("#F6F1FF"), TextDecoration.BOLD), Component.text(c.number, Colors.text(c.color)), Title.Times.times(Duration.ofMillis(600), Duration.ofMillis(3800), Duration.ofMillis(900))));
				p.playSound(Sound.sound(Key.key("block.amethyst_block.chime"), Sound.Source.MASTER, 1, 0.6f));
				if (!c.text.isEmpty()) p.sendMessage(Component.text(c.text, Colors.text("#D9CDF2"), TextDecoration.ITALIC));
			}
		}
	}

	/** Somebody speaks. If they have candles, their colour and face come along. */
	void say(String who, String text, String color, List<Player> to) {
		Friend f = friends.values().stream().filter(x -> x.name.equalsIgnoreCase(who)).findFirst().orElse(null);
		Player on = Bukkit.getPlayerExact(who);
		String c = color != null ? color : f != null ? f.color : PURPLE;
		JsonObject o = CafeLink.note("say");
		o.addProperty("who", who); o.addProperty("text", text); o.addProperty("color", c);
		if (f != null || on != null) o.addProperty("face", (f != null ? f.id : on.getUniqueId()).toString());
		for (Player p : to) {
			if (link.hollow(p)) link.send(p, o);
			else if (others()) p.sendMessage((who.isEmpty() ? Component.empty() : Component.text(who + ": ", Colors.text(c), TextDecoration.BOLD)).append(Component.text(text, Colors.text("#F6F1FF")).decoration(TextDecoration.BOLD, false)));
		}
	}

	void toast(String title, String text, String color, String icon, List<Player> to) {
		JsonObject o = CafeLink.note("toast");
		o.addProperty("id", title); o.addProperty("title", title); o.addProperty("text", text); o.addProperty("color", color); o.addProperty("icon", icon);
		for (Player p : to) {
			if (link.hollow(p)) link.send(p, o);
			else if (others()) p.sendActionBar(Component.text(text.isEmpty() ? title : title + " · " + text, Colors.text(color)));
		}
	}

	// ---------------------------------------------------------------- goal
	Goal goal() { return goal; }

	void goal(Goal g) {
		goal = g;
		save();
		JsonObject o = g == null ? CafeLink.note("goal") : json(g);
		for (Player p : link.audience()) { link.send(p, o); bar(p); }
	}

	/** Ticks off a step (counted from 1). */
	boolean done(int n) {
		if (goal == null || n < 1 || n > goal.steps.size()) return false;
		List<Step> s = new ArrayList<>(goal.steps);
		s.set(n - 1, new Step(s.get(n - 1).text, !s.get(n - 1).done));
		goal(new Goal(goal.title, goal.text, goal.color, s, goal.point));
		return true;
	}

	/** The goal for players without Hollow. */
	private void bar(Player p) {
		BossBar old = bars.remove(p.getUniqueId());
		if (old != null) p.hideBossBar(old);
		if (goal == null || link.hollow(p) || !others()) return;
		long done = goal.steps.stream().filter(Step::done).count();
		String next = goal.steps.stream().filter(s -> !s.done).map(Step::text).findFirst().orElse("");
		BossBar b = BossBar.bossBar(Component.text(goal.title, Colors.text("#F6F1FF"), TextDecoration.BOLD).append(Component.text(next.isEmpty() ? "" : "  " + next, Colors.text(goal.color)).decoration(TextDecoration.BOLD, false)), goal.steps.isEmpty() ? 1 : (float) done / goal.steps.size(), BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
		bars.put(p.getUniqueId(), b);
		p.showBossBar(b);
	}

	void hideBars() { bars.forEach((id, b) -> { Player p = Bukkit.getPlayer(id); if (p != null) p.hideBossBar(b); }); bars.clear(); }
	void leave(Player p) { bars.remove(p.getUniqueId()); }

	// ---------------------------------------------------------------- places
	Map<String, Point> points() { return points; }

	void point(String name, Location at, String color, String icon) {
		Point p = new Point(name, at.getWorld().getKey().toString(), Math.round(at.getX() * 10) / 10.0, Math.round(at.getY() * 10) / 10.0, Math.round(at.getZ() * 10) / 10.0, color, icon);
		points.put(name, p);
		save();
		for (Player q : link.audience()) link.send(q, json(p));
	}

	boolean unpoint(String name) {
		if (points.remove(name) == null) return false;
		save();
		JsonObject o = CafeLink.note("point");
		o.addProperty("id", name); o.addProperty("clear", true);
		for (Player q : link.audience()) link.send(q, o);
		return true;
	}

	static World world(String key) { return Bukkit.getWorlds().stream().filter(w -> w.getKey().toString().equals(key)).findFirst().orElse(null); }

	// ---------------------------------------------------------------- candles
	Friend friend(UUID id) { return friends.get(id); }
	Map<UUID, Friend> friends() { return friends; }

	void add(UUID id, String name, String color) {
		int n = Math.max(1, Math.min(10, link.getConfig().getInt("candles.start", 3)));
		Friend was = friends.get(id);
		friends.put(id, new Friend(id, name, color, was == null ? n : was.left, was == null ? n : was.total));
		share(true);
		Player p = Bukkit.getPlayer(id);
		if (p != null) tell(p);
	}

	void remove(UUID id) {
		// someone who leaves the story should not keep it on their screen
		Player p = Bukkit.getPlayer(id);
		friends.remove(id);
		share(true);
		if (p == null || link.audience().contains(p)) return;
		for (String t : List.of("goal", "candles", "chapter")) link.send(p, CafeLink.note(t));
		JsonObject o = CafeLink.note("point");
		o.addProperty("clear", true);
		link.send(p, o);
	}

	/** Lights or puts out candles. Everyone who follows the story sees it happen. */
	void candle(UUID id, int by) { Friend f = friends.get(id); if (f != null) set(id, f.left + by); }

	void set(UUID id, int left) {
		Friend f = friends.get(id);
		if (f == null) return;
		int n = Math.max(0, Math.min(f.total, left));
		if (n == f.left) return;
		friends.put(id, new Friend(id, f.name, f.color, n, f.total));
		share(false);
		String head = n > f.left ? f.name + "'s candle burns again" : n == 0 ? f.name + "'s last candle went out" : f.name + " lost a candle";
		if (others()) for (Player p : link.audience()) if (!link.hollow(p)) {
			p.showTitle(Title.title(Component.empty(), Component.text(head, Colors.text(f.color)), Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2600), Duration.ofMillis(600))));
			p.playSound(Sound.sound(Key.key(n > f.left ? "item.flintandsteel.use" : "block.candle.extinguish"), Sound.Source.MASTER, 1, 0.8f));
			p.sendMessage(Component.text(head + ". ", Colors.text(f.color)).append(Component.text(n == 0 ? "None left." : n + " left.", NamedTextColor.GRAY)));
		}
	}

	private void share(boolean quiet) {
		save();
		JsonObject o = candles(quiet);
		for (Player p : link.audience()) link.send(p, o);
	}

	/** Everybody's candles as text. */
	void list(Audience to) {
		if (friends.isEmpty()) { to.sendMessage(Component.text("Nobody has candles yet. /cafe candles add <player> <colour>", Colors.text("#9C8BC4"))); return; }
		for (Friend f : friends.values()) {
			Component c = Component.text(" ");
			for (int i = 0; i < f.total; i++) c = c.append(Component.text(i < f.left ? "\u25cf " : "\u25cb ", i < f.left ? Colors.text(f.color) : Colors.text("#54398A")));
			to.sendMessage(c.append(Component.text(f.name, Colors.text(f.left == 0 ? "#9C8BC4" : "#F6F1FF"))));
		}
	}
}
