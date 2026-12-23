package dev.hollow.cafe;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.BlockPositionResolver;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import static io.papermc.paper.command.brigadier.Commands.argument;
import static io.papermc.paper.command.brigadier.Commands.literal;

/** /cafe for the people who run the story, /candles for everyone. All of it also works from the console and from command blocks. */
final class Orders {
	private final CafeLink link;
	Orders(CafeLink link) { this.link = link; }

	private interface Work { void run(CommandContext<CommandSourceStack> c) throws CommandSyntaxException; }
	private static com.mojang.brigadier.Command<CommandSourceStack> run(Work w) { return c -> { w.run(c); return 1; }; }
	private static SuggestionProvider<CommandSourceStack> offer(Supplier<Collection<String>> list) {
		return (c, b) -> { String t = b.getRemainingLowerCase(); list.get().stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(t)).forEach(b::suggest); return b.buildFuture(); };
	}

	private static void good(CommandContext<CommandSourceStack> c, String s) { c.getSource().getSender().sendMessage(Component.text(s, Colors.text("#C79BFF"))); }
	private static void bad(CommandContext<CommandSourceStack> c, String s) { c.getSource().getSender().sendMessage(Component.text(s, Colors.text("#FF7A9C"))); }
	private static String str(CommandContext<CommandSourceStack> c, String key) { return StringArgumentType.getString(c, key); }
	/** "Chapter I | A Quiet Evening | Some words" in its parts. */
	private static String[] parts(CommandContext<CommandSourceStack> c, int least) {
		String[] p = Arrays.stream(str(c, "text").split("\\|", -1)).map(String::trim).toArray(String[]::new);
		return p.length >= least ? p : Arrays.copyOf(p, least);
	}
	private static String or(String s) { return s == null ? "" : s; }
	private static List<Player> players(CommandContext<CommandSourceStack> c) throws CommandSyntaxException { return c.getArgument("players", PlayerSelectorArgumentResolver.class).resolve(c.getSource()); }

	void register(Commands all) {
		all.register(literal("candles").executes(run(c -> link.story.list(c.getSource().getSender()))).build(), "How many candles everyone has left");
		all.register(literal("cafe").requires(s -> s.getSender().hasPermission("cafelink.admin"))
			.executes(run(this::help))
			.then(literal("who").executes(run(this::who)))
			.then(chapter(false)).then(say(false)).then(toast(false))
			.then(literal("to").then(argument("players", ArgumentTypes.players()).then(chapter(true)).then(say(true)).then(toast(true))))
			.then(literal("goal")
				.then(literal("set").then(argument("text", StringArgumentType.greedyString()).executes(run(c -> {
					String[] p = parts(c, 1);
					List<Story.Step> steps = new ArrayList<>();
					for (int i = 1; i < p.length; i++) if (!p[i].isEmpty()) steps.add(new Story.Step(p[i], false));
					link.story.goal(new Story.Goal(p[0], "", Story.PURPLE, steps, ""));
					good(c, "New goal: " + p[0]);
				}))))
				.then(literal("done").then(argument("step", IntegerArgumentType.integer(1, 12)).executes(run(c -> {
					if (link.story.done(IntegerArgumentType.getInteger(c, "step"))) good(c, "Ticked"); else bad(c, "The goal has no such step");
				}))))
				.then(literal("place").then(argument("point", StringArgumentType.greedyString()).suggests(offer(() -> link.story.points().keySet())).executes(run(c -> {
					Story.Goal g = link.story.goal();
					if (g == null) { bad(c, "There is no goal yet"); return; }
					link.story.goal(new Story.Goal(g.title(), g.text(), g.color(), g.steps(), str(c, "point")));
					good(c, "The goal is at " + str(c, "point") + " now");
				}))))
				.then(literal("clear").executes(run(c -> { link.story.goal(null); good(c, "No goal any more"); }))))
			.then(literal("point")
				.then(literal("add").then(argument("name", StringArgumentType.string())
					.executes(run(c -> point(c, null, "purple")))
					.then(argument("at", ArgumentTypes.blockPosition())
						.executes(run(c -> point(c, "at", "purple")))
						.then(argument("colour", StringArgumentType.word()).suggests(offer(Colors.NAMES::keySet)).executes(run(c -> point(c, "at", str(c, "colour"))))))))
				.then(literal("remove").then(argument("text", StringArgumentType.greedyString()).suggests(offer(() -> link.story.points().keySet())).executes(run(c -> {
					if (link.story.unpoint(str(c, "text"))) good(c, "Gone"); else bad(c, "There is no such point");
				})))))
			.then(literal("candles")
				.executes(run(c -> link.story.list(c.getSource().getSender())))
				.then(literal("add").then(argument("who", StringArgumentType.word()).suggests(offer(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
					.executes(run(c -> add(c, "purple")))
					.then(argument("colour", StringArgumentType.word()).suggests(offer(Colors.NAMES::keySet)).executes(run(c -> add(c, str(c, "colour")))))))
				.then(literal("take").then(friend().executes(run(c -> change(c, -1)))))
				.then(literal("give").then(friend().executes(run(c -> change(c, 1)))))
				.then(literal("set").then(friend().then(argument("left", IntegerArgumentType.integer(0, 10)).executes(run(c -> { Story.Friend f = find(c); if (f != null) link.story.set(f.id(), IntegerArgumentType.getInteger(c, "left")); })))))
				.then(literal("remove").then(friend().executes(run(c -> { Story.Friend f = find(c); if (f != null) { link.story.remove(f.id()); good(c, f.name() + " is not part of the story any more"); } })))))
			.then(literal("play").then(argument("scene", StringArgumentType.word()).suggests(offer(() -> link.scenes.names()))
				.executes(run(c -> play(c, link.audience())))
				.then(argument("players", ArgumentTypes.players()).executes(run(c -> play(c, players(c)))))))
			.then(literal("stop").executes(run(c -> good(c, link.scenes.stop() == 0 ? "Nothing was running" : "Stopped"))))
			.then(literal("here").executes(run(this::here)))
			.then(literal("reload").executes(run(c -> {
				link.reloadConfig();
				for (Player p : Bukkit.getOnlinePlayers()) link.rules(p);
				good(c, "Read again: config.yml and " + link.scenes.names().size() + " scenes");
			})))
			.build(), "Tell the story of the Cafe");
	}

	private LiteralArgumentBuilder<CommandSourceStack> chapter(boolean some) {
		return literal("chapter").then(argument("text", StringArgumentType.greedyString()).executes(run(c -> {
			String[] p = parts(c, 3);
			boolean one = or(p[1]).isEmpty();
			var ch = one ? new Story.Chapter("", p[0], "", Story.PURPLE) : new Story.Chapter(p[0], p[1], or(p[2]), Story.PURPLE);
			link.story.chapter(ch, some ? players(c) : link.audience(), !some);
			if (!some) good(c, "The story is at: " + ch.title());
		})));
	}

	private LiteralArgumentBuilder<CommandSourceStack> say(boolean some) {
		return literal("say").then(argument("text", StringArgumentType.greedyString()).executes(run(c -> {
			String[] p = parts(c, 2);
			link.story.say(p[1] == null ? "" : p[0], p[1] == null ? p[0] : p[1], null, some ? players(c) : link.audience());
		})));
	}

	private LiteralArgumentBuilder<CommandSourceStack> toast(boolean some) {
		return literal("toast").then(argument("text", StringArgumentType.greedyString()).executes(run(c -> {
			String[] p = parts(c, 2);
			link.story.toast(p[0], or(p[1]), Story.PURPLE, "bell", some ? players(c) : link.audience());
		})));
	}

	private com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> friend() {
		return argument("friend", StringArgumentType.word()).suggests(offer(() -> link.story.friends().values().stream().map(Story.Friend::name).toList()));
	}

	private Story.Friend find(CommandContext<CommandSourceStack> c) {
		for (Story.Friend f : link.story.friends().values()) if (f.name().equalsIgnoreCase(str(c, "friend"))) return f;
		bad(c, str(c, "friend") + " has no candles. /cafe candles add <player> <colour>");
		return null;
	}

	private void add(CommandContext<CommandSourceStack> c, String colour) {
		Player p = Bukkit.getPlayerExact(str(c, "who"));
		var off = p == null ? Bukkit.getOfflinePlayerIfCached(str(c, "who")) : null;
		UUID id = p != null ? p.getUniqueId() : off != null ? off.getUniqueId() : null;
		String hex = Colors.of(colour, null);
		if (id == null) { bad(c, str(c, "who") + " has never been here"); return; }
		if (hex == null) { bad(c, "Colours: " + String.join(", ", Colors.NAMES.keySet()) + ", or #RRGGBB"); return; }
		link.story.add(id, p != null ? p.getName() : off.getName(), hex);
		good(c, str(c, "who") + " has " + link.story.friend(id).left() + " candles");
	}

	private void change(CommandContext<CommandSourceStack> c, int by) {
		Story.Friend f = find(c);
		if (f == null) return;
		link.story.candle(f.id(), by);
		good(c, f.name() + " has " + link.story.friend(f.id()).left() + " of " + f.total() + " candles");
	}

	private void point(CommandContext<CommandSourceStack> c, String at, String colour) throws CommandSyntaxException {
		Location l = c.getSource().getLocation();
		if (at != null) { var b = c.getArgument(at, BlockPositionResolver.class).resolve(c.getSource()); l = new Location(l.getWorld(), b.blockX() + 0.5, b.blockY(), b.blockZ() + 0.5); }
		link.story.point(str(c, "name"), l, Colors.of(colour, Story.PURPLE), "flag");
		good(c, "Marked " + str(c, "name"));
	}

	private void play(CommandContext<CommandSourceStack> c, List<Player> to) {
		String wrong = link.scenes.play(str(c, "scene"), to);
		if (wrong != null) bad(c, wrong); else good(c, "Playing " + str(c, "scene") + " for " + to.size() + (to.size() == 1 ? " player" : " players"));
	}

	/** The place and view of whoever asks, ready to be pasted into a scene. */
	private void here(CommandContext<CommandSourceStack> c) {
		if (!(c.getSource().getExecutor() instanceof Player p)) { bad(c, "Only a player stands somewhere"); return; }
		Location l = p.getEyeLocation();
		String s = String.format(Locale.ROOT, "- [%.1f, %.1f, %.1f, %.0f, %.0f]", l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
		c.getSource().getSender().sendMessage(Component.text(s, Colors.text("#F6F1FF")).clickEvent(ClickEvent.copyToClipboard(s)).hoverEvent(HoverEvent.showText(Component.text("Click to copy"))));
	}

	private void who(CommandContext<CommandSourceStack> c) {
		if (link.guests().isEmpty()) { good(c, "Nobody plays with Hollow right now"); return; }
		link.guests().forEach((id, g) -> { Player p = Bukkit.getPlayer(id); if (p != null) good(c, p.getName() + ": Hollow " + g.version() + ", Minecraft " + g.minecraft() + (g.scenes() ? "" : ", scenes off")); });
	}

	private void help(CommandContext<CommandSourceStack> c) {
		for (String s : new String[] {
			"/cafe chapter Chapter I | A Quiet Evening | One sentence",
			"/cafe say Ivy | Is anybody there?",
			"/cafe goal set Light the campfire | First step | Second step",
			"/cafe goal done 1",
			"/cafe point add \"The campfire\" 10 70 -20 purple",
			"/cafe candles add Ivy yellow, then take, give or set",
			"/cafe play example",
			"/cafe here, for the camera",
			"/cafe toast Title | Text",
			"/cafe to <players> chapter, say or toast",
			"/cafe who, stop, reload"}) good(c, s);
	}
}
