package dev.hollow.ui;

import dev.hollow.compat.Mc;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Little amethyst sounds for the interface. */
public final class Sfx {
	private Sfx() {}

	private static long last;

	private static SimpleSoundInstance ui(SoundEvent e, float pitch, float volume) {
		//#if MC >= 260401
		return SimpleSoundInstance.forUI(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(e), pitch, volume);
		//#else
		return SimpleSoundInstance.forUI(e, pitch, volume);
		//#endif
	}
	private static final SoundEvent PLACE = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("block.amethyst_cluster.place"));

	public static void chime(float pitch) {
		if (!dev.hollow.Theme.sounds()) return;
		long now = System.nanoTime();
		if (now - last < 25_000_000L) return;
		last = now;
		float p = pitch * (0.97f + ThreadLocalRandom.current().nextFloat() * 0.06f);
		Mc.mc().getSoundManager().play(ui(SoundEvents.AMETHYST_BLOCK_CHIME, p, 0.55f * dev.hollow.Theme.volume()));
	}

	/** Landing a hit; works even when menu sounds are off, because it has its own switch. */
	public static void hit(boolean crystal, float pitch) {
		if (crystal) Mc.mc().getSoundManager().play(ui(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, 0.9f));
		else Mc.mc().getSoundManager().play(ui(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.35f));
	}

	/** A low, long note for the story, some ticks from now. */
	public static void story(float pitch, int ticks) {
		if (!dev.hollow.Theme.sounds()) return;
		var s = ui(SoundEvents.AMETHYST_BLOCK_CHIME, pitch, 1);
		if (ticks == 0) Mc.mc().getSoundManager().play(s); else Mc.mc().getSoundManager().playDelayed(s, ticks);
	}

	public static void candle(boolean lit) { Mc.mc().getSoundManager().play(ui(lit ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.CANDLE_EXTINGUISH, lit ? 1.1f : 0.8f, 0.9f)); }

	public static void place(float pitch) {
		if (!dev.hollow.Theme.sounds()) return;
		Mc.mc().getSoundManager().play(ui(PLACE, pitch, 0.4f * dev.hollow.Theme.volume()));
	}
}
