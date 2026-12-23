package dev.hollow.cafe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.hollow.Hollow;
import dev.hollow.Theme;
import dev.hollow.compat.Mc;
import dev.hollow.gfx.Icons;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Modules;
import dev.hollow.play.Fights;
import dev.hollow.play.Points;
import dev.hollow.ui.Toasts;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * The wire between Hollow and a server that knows it: small JSON notes on the channel {@code hollow:link}. Notes and
 * fields one side does not know are skipped, so the mod and the plugin can be updated separately.
 */
public final class Link {
	private Link() {}

	public record Note(String json) implements CustomPacketPayload {
		static final CustomPacketPayload.Type<Note> TYPE = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("hollow", "link"));
		static final StreamCodec<FriendlyByteBuf, Note> CODEC = CustomPacketPayload.codec((n, b) -> b.writeBytes(n.json.getBytes(StandardCharsets.UTF_8)), b -> {
			byte[] a = new byte[b.readableBytes()];
			b.readBytes(a);
			return new Note(new String(a, StandardCharsets.UTF_8));
		});
		@Override public CustomPacketPayload.Type<Note> type() { return TYPE; }
	}

	private static @Nullable String server;
	private static final Set<UUID> FRIENDS = new HashSet<>();
	private static final FontDescription GEM = new FontDescription.Resource(Hollow.id("badge"));

	public static void init() {
		//#if MC >= 260300
		PayloadTypeRegistry.clientboundPlay().register(Note.TYPE, Note.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Note.TYPE, Note.CODEC);
		//#else
		PayloadTypeRegistry.playS2C().register(Note.TYPE, Note.CODEC);
		PayloadTypeRegistry.playC2S().register(Note.TYPE, Note.CODEC);
		//#endif
		ClientPlayNetworking.registerGlobalReceiver(Note.TYPE, (n, c) -> take(n.json));
		optOut();
		ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(Link::over));
	}

	/** The name of the server that speaks Hollow, or null. */
	public static @Nullable String server() { return server; }
	public static int friends() { return FRIENDS.size(); }

	/** An empty note some servers send to say "no crystal helpers here". It is an agreement among mods, and Hollow keeps to it. */
	private record Plain(CustomPacketPayload.Type<Plain> type) implements CustomPacketPayload {
		static CustomPacketPayload.Type<Plain> named(String name) { return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("marlowcrystal", name)); }
		static StreamCodec<FriendlyByteBuf, Plain> codec(CustomPacketPayload.Type<Plain> t) { return CustomPacketPayload.codec((n, b) -> {}, b -> { b.skipBytes(b.readableBytes()); return new Plain(t); }); }
	}

	private static boolean noCrystals;
	private static void optOut() {
		if (FabricLoader.getInstance().isModLoaded("marlowcrystal")) return;
		var ask = Plain.named("opt_out");
		var answer = Plain.named("opt_out_ack");
		try {
			//#if MC >= 260300
			PayloadTypeRegistry.clientboundPlay().register(ask, Plain.codec(ask));
			PayloadTypeRegistry.serverboundPlay().register(answer, Plain.codec(answer));
			//#else
			PayloadTypeRegistry.playS2C().register(ask, Plain.codec(ask));
			PayloadTypeRegistry.playC2S().register(answer, Plain.codec(answer));
			//#endif
			ClientPlayNetworking.registerGlobalReceiver(ask, (n, c) -> {
				var s = Mc.mc().getCurrentServer();
				noCrystals = true;
				off(helpers(), server != null ? server : s == null || s.name.equals("Minecraft Server") ? "this server" : s.name, false);
				if (ClientPlayNetworking.canSend(answer)) ClientPlayNetworking.send(new Plain(answer));
			});
		} catch (IllegalArgumentException e) {
			Hollow.LOG.info("Another mod already listens to crystal rules");
		}
	}

	private static void over() {
		noCrystals = false;
		server = null;
		FRIENDS.clear();
		Story.clear();
		Points.given().clear();
	}

	static void send(String type, JsonObject o) {
		o.addProperty("type", type);
		if (ClientPlayNetworking.canSend(Note.TYPE)) ClientPlayNetworking.send(new Note(o.toString()));
	}

	/** A small gem in the player list for everyone who plays with Hollow too. */
	public static Component badge(Component name, UUID who) {
		return FRIENDS.contains(who) ? Component.empty().append(Component.literal("\ue000 ").withStyle(s -> s.withFont(GEM).withColor(0xFFFFFF))).append(name) : name;
	}

	// ---------------------------------------------------------------- reading
	static String text(JsonObject o, String key, int max) {
		JsonElement e = o.get(key);
		if (e == null || !e.isJsonPrimitive()) return "";
		String s = e.getAsString().replaceAll("\u00a7.", "").replaceAll("\\p{Cntrl}", " ").trim();
		return s.length() > max ? s.substring(0, max) : s;
	}

	static float num(JsonObject o, String key, float def, float min, float max) {
		JsonElement e = o.get(key);
		float v = e == null || !e.isJsonPrimitive() ? def : e.getAsFloat();
		return Float.isFinite(v) ? Math.max(min, Math.min(max, v)) : def;
	}

	static boolean flag(JsonObject o, String key, boolean def) {
		JsonElement e = o.get(key);
		return e == null || !e.isJsonPrimitive() ? def : e.getAsBoolean();
	}

	static int color(JsonObject o, String key, int def) {
		String s = text(o, key, 9);
		return s.matches("#[0-9a-fA-F]{6}") ? 0xFF000000 | Integer.parseInt(s.substring(1), 16) : def;
	}

	static @Nullable UUID uuid(JsonObject o, String key) {
		try {
			return UUID.fromString(text(o, key, 36));
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	static List<JsonObject> list(JsonObject o, String key, int max) {
		List<JsonObject> out = new ArrayList<>();
		if (o.get(key) instanceof JsonArray a) for (JsonElement e : a) if (e.isJsonObject() && out.size() < max) out.add(e.getAsJsonObject());
		return out;
	}

	/** One note from the server. */
	public static void take(String json) {
		try {
			JsonObject o = JsonParser.parseString(json).getAsJsonObject();
			switch (text(o, "type", 20)) {
				case "hello" -> hello(o);
				case "rules" -> rules(o);
				case "friends" -> {
					FRIENDS.clear();
					if (o.get("ids") instanceof JsonArray a) for (JsonElement e : a) if (FRIENDS.size() < 2000) FRIENDS.add(UUID.fromString(e.getAsString()));
				}
				case "chapter" -> Story.chapter(o);
				case "say" -> Story.say(o);
				case "scene" -> Story.scene(o);
				case "camera" -> Story.camera(o);
				case "goal" -> Story.goal(o);
				case "candles" -> Story.candles(o);
				case "point" -> point(o);
				case "toast" -> Toasts.show("link:" + text(o, "id", 40), icon(o, "bell"), text(o, "title", 60), text(o, "text", 120).isEmpty() ? null : text(o, "text", 120), color(o, "color", Pal.SOFT), num(o, "seconds", 4, 1, 20));
				default -> {}
			}
		} catch (RuntimeException e) {
			Hollow.LOG.warn("A note from the server made no sense: {}", e.toString());
		}
	}

	static String icon(JsonObject o, String def) {
		String s = text(o, "icon", 30);
		return !s.isEmpty() && Icons.code(s) != 0 ? s : def;
	}

	private static void hello(JsonObject o) {
		server = text(o, "name", 40);
		if (server.isEmpty()) server = "This server";
		greet();
		String hi = text(o, "text", 120);
		if (!hi.isEmpty()) Toasts.show("link:hello", Cafe.isCafe(server) ? "coffee" : "gem", hi, null, Cafe.isCafe(server) ? Pal.WARM : Pal.SOFT, 4);
	}

	/** What the server may know: the versions, and whether the player wants films. */
	static void greet() {
		if (server == null) return;
		JsonObject me = new JsonObject();
		me.addProperty("version", Hollow.VERSION);
		me.addProperty("minecraft", FabricLoader.getInstance().getModContainer("minecraft").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse(""));
		me.addProperty("scenes", scenes = Theme.SCENES.on);
		send("hello", me);
	}
	private static boolean scenes;

	/** Every tick. */
	public static void tick() { if (server != null && scenes != Theme.SCENES.on) greet(); }

	private static void rules(JsonObject o) {
		Set<String> off = new HashSet<>();
		if (o.get("off") instanceof JsonArray a) for (JsonElement e : a) off.add(e.getAsString());
		if (noCrystals) off.addAll(helpers());
		off(off, server == null ? "this server" : server, true);
	}

	private static Set<String> helpers() { return new HashSet<>(Fights.predictions().stream().map(m -> m.id).toList()); }

	/** Switches off what a server does not want. With all, everything it did not name may be used again. */
	private static void off(Set<String> off, String by, boolean all) {
		List<String> gone = new ArrayList<>();
		for (Module m : Modules.ALL) {
			boolean was = m.on();
			if (all || off.contains(m.id)) m.block(off.contains(m.id) ? by : null);
			if (was && !m.on()) gone.add(m.name);
		}
		if (!gone.isEmpty()) Toasts.show(all ? "link:rules" : "link:crystals", "shield", String.join(", ", gone.subList(0, Math.min(3, gone.size()))) + (gone.size() > 3 ? " and " + (gone.size() - 3) + " more" : "") + " off", "Not allowed on " + by, Pal.WARN, 5);
	}

	private static void point(JsonObject o) {
		String id = text(o, "id", 60);
		if (flag(o, "clear", false)) { if (id.isEmpty()) Points.given().clear(); else Points.given().remove(id); return; }
		if (Points.given().size() > 60) return;
		Points.Point p = new Points.Point();
		p.name = text(o, "name", 40);
		p.world = text(o, "world", 80);
		p.x = o.get("x").getAsDouble(); p.y = o.get("y").getAsDouble(); p.z = o.get("z").getAsDouble();
		p.color = color(o, "color", Pal.SOFT);
		p.icon = icon(o, "flag");
		if (Double.isFinite(p.x) && Double.isFinite(p.y) && Double.isFinite(p.z)) Points.given().put(id, p);
	}
}
