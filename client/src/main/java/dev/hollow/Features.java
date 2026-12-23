package dev.hollow;

import dev.hollow.hud.*;
import dev.hollow.module.Module;
import dev.hollow.module.Modules;
import dev.hollow.play.*;
import dev.hollow.util.Fight;
import java.util.List;

/** The list of everything Hollow can do, in the order the menu shows it. */
final class Features {
	private Features() {}

	static void register() {
		Fight.init();
		Peek.init();
		dev.hollow.cafe.Link.init();
		Vanilla.init();
		all(Numbers.all());
		all(Panels.all());
		all(Tale.all());
		all(Vanilla.all());
		all(Fights.all());
		all(Look.all());
		all(List.of(Talk.ME));
		all(List.of(new Moves(), new Points(), Fresh.ME, Peek.ME, Shards.ME, Find.ME, new Streamer()));
		all(Extras.all());
	}

	private static void all(List<? extends Module> list) { for (Module m : list) Modules.add(m); }
}
