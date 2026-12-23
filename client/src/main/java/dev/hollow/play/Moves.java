package dev.hollow.play;

import dev.hollow.compat.Mc;
import dev.hollow.hud.LineHud;
import dev.hollow.module.Setting.*;

/** Running without holding the key down. */
public final class Moves extends LineHud {
	private final Pick sprint = pick("sprint", "Sprint", 0, "Always", "Toggle", "Hold"), sneak = pick("sneak", "Sneak", 1, "Toggle", "Hold");
	private final Bool show = flag("show", "Say it on the screen", false);
	private boolean touched, wasSprint, wasSneak;

	public Moves() { super("sprint", "Toggle sprint", Cat.PLAY, "footprints", true, "Keep running without holding the key, and sneak with one press.", 0, 1, 6, -112); }

	@Override public void tick() {
		var o = Mc.mc().options;
		if (!touched) { touched = true; wasSprint = o.toggleSprint().get(); wasSneak = o.toggleCrouch().get(); }
		if (o.toggleSprint().get() != (sprint.i == 1)) o.toggleSprint().set(sprint.i == 1);
		if (o.toggleCrouch().get() != (sneak.i == 0)) o.toggleCrouch().set(sneak.i == 0);
		if (sprint.i == 0 && Mc.player() != null && Mc.screen() == null && !o.keySprint.isDown()) o.keySprint.setDown(true);
	}

	/** Leaves the game's own options the way they were. */
	@Override protected void switched(boolean on) {
		if (on || !touched) return;
		var o = Mc.mc().options;
		o.toggleSprint().set(wasSprint);
		o.toggleCrouch().set(wasSneak);
		o.keySprint.setDown(false);
		touched = false;
	}

	@Override protected void lines(boolean sample) {
		var p = Mc.player();
		if (!show.on || p == null && !sample) return;
		if (p != null && p.getAbilities().flying) row().val("Flying");
		else if (p != null && p.isShiftKeyDown()) row().val("Sneaking");
		else if (p != null && p.isSprinting() || sample) row().val("Sprinting");
	}
}
