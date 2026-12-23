package dev.hollow.cafe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

/** Notices who plays with Hollow Client and passes the story on to them. Everyone else gets it the normal way. */
public final class CafeLink extends JavaPlugin implements Listener, PluginMessageListener {
	static final String CHANNEL = "hollow:link";

	/** Players with Hollow: what their client has said about itself. */
	record Guest(String version, String minecraft, boolean scenes) {}
	private final Map<UUID, Guest> guests = new HashMap<>();
	private final Map<UUID, Long> heard = new HashMap<>();
	Story story;
	Scenes scenes;

	@Override public void onEnable() {
		saveDefaultConfig();
		if (!getDataFolder().toPath().resolve("scenes").toFile().exists()) saveResource("scenes/example.yml", false);
		story = new Story(this);
		scenes = new Scenes(this);
		getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
		getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, this);
		getServer().getPluginManager().registerEvents(this, this);
		getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, e -> new Orders(this).register(e.registrar()));
	}

	@Override public void onDisable() {
		if (scenes != null) scenes.stop();
		if (story != null) { story.save(); story.hideBars(); }
	}

	boolean hollow(Player p) { return guests.containsKey(p.getUniqueId()); }
	Map<UUID, Guest> guests() { return guests; }

	/** One note to one player; nothing happens when they do not have Hollow. */
	void send(Player p, JsonObject o) {
		if (hollow(p)) p.sendPluginMessage(this, CHANNEL, o.toString().getBytes(StandardCharsets.UTF_8));
	}

	static JsonObject note(String type) { JsonObject o = new JsonObject(); o.addProperty("type", type); return o; }

	// ---------------------------------------------------------------- hello and goodbye
	@EventHandler public void channel(PlayerRegisterChannelEvent e) {
		if (!e.getChannel().equals(CHANNEL) || hollow(e.getPlayer())) return;
		guests.put(e.getPlayer().getUniqueId(), new Guest("", "", true));
		JsonObject o = note("hello");
		o.addProperty("name", getConfig().getString("name", ""));
		o.addProperty("text", getConfig().getString("greeting", ""));
		send(e.getPlayer(), o);
		rules(e.getPlayer());
		friends();
		story.tell(e.getPlayer());
	}

	/** Tells one client which features have to rest here. */
	void rules(Player p) {
		JsonObject o = note("rules");
		JsonArray off = new JsonArray();
		getConfig().getStringList("not-allowed").forEach(off::add);
		o.add("off", off);
		send(p, o);
	}

	/** Everybody with Hollow learns who else has it, for the little gem in the player list. */
	private void friends() {
		JsonObject o = note("friends");
		JsonArray ids = new JsonArray();
		guests.keySet().forEach(id -> ids.add(id.toString()));
		o.add("ids", ids);
		for (Player p : Bukkit.getOnlinePlayers()) send(p, o);
	}

	@EventHandler public void join(PlayerJoinEvent e) {
		// the client says at once whether it knows the channel; whoever has not by then gets the normal version
		Bukkit.getScheduler().runTaskLater(this, () -> { if (e.getPlayer().isOnline() && !hollow(e.getPlayer())) story.tell(e.getPlayer()); }, 40);
	}

	@EventHandler public void quit(PlayerQuitEvent e) {
		heard.remove(e.getPlayer().getUniqueId());
		scenes.leave(e.getPlayer());
		story.leave(e.getPlayer());
		if (guests.remove(e.getPlayer().getUniqueId()) != null) friends();
	}

	/** Only two things ever come back: hello and skip. */
	@Override public void onPluginMessageReceived(String channel, Player p, byte[] data) {
		if (!channel.equals(CHANNEL) || data.length > 2000 || !hollow(p)) return;
		long now = System.currentTimeMillis();
		if (now - heard.getOrDefault(p.getUniqueId(), 0L) < 50) return;
		heard.put(p.getUniqueId(), now);
		try {
			JsonObject o = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
			switch (o.get("type").getAsString()) {
				case "hello" -> {
					boolean first = guests.get(p.getUniqueId()).version.isEmpty();
					Guest g = new Guest(plain(o, "version"), plain(o, "minecraft"), !o.has("scenes") || o.get("scenes").getAsBoolean());
					guests.put(p.getUniqueId(), g);
					if (first) getLogger().info(p.getName() + " plays with Hollow " + g.version + " on Minecraft " + g.minecraft);
				}
				case "skip" -> scenes.skip(p);
				default -> {}
			}
		} catch (RuntimeException e) {
			getLogger().fine("Strange note from " + p.getName());
		}
	}

	private static String plain(JsonObject o, String key) { return o.has(key) ? o.get(key).getAsString().replaceAll("[^A-Za-z0-9 .+_-]", "").transform(s -> s.substring(0, Math.min(24, s.length()))) : "?"; }

	// ---------------------------------------------------------------- the world around it
	@EventHandler(ignoreCancelled = true, priority = EventPriority.LOW) public void hurt(EntityDamageEvent e) { if (e.getEntity() instanceof Player p && scenes.safe(p)) e.setCancelled(true); }
	@EventHandler(ignoreCancelled = true) public void target(EntityTargetLivingEntityEvent e) { if (e.getTarget() instanceof Player p && scenes.safe(p)) e.setCancelled(true); }
	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void death(PlayerDeathEvent e) { if (getConfig().getBoolean("candles.lose-on-death")) story.candle(e.getPlayer().getUniqueId(), -1); }

	/** The players who follow the story. */
	List<Player> audience() {
		List<Player> out = new ArrayList<>();
		boolean all = !"friends".equalsIgnoreCase(getConfig().getString("story"));
		for (Player p : Bukkit.getOnlinePlayers()) if (all || story.friend(p.getUniqueId()) != null) out.add(p);
		return out;
	}
}
