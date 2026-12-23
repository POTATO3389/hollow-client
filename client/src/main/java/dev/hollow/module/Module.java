package dev.hollow.module;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.hollow.module.Setting.*;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/** A feature that can be switched on, off and tuned. */
public abstract class Module {
	public enum Cat {
		HUD("HUD", "layout-dashboard"), PVP("PvP", "swords"), LOOK("Visuals", "eye"), CHAT("Chat", "message-square"), PLAY("Utility", "wand-sparkles");
		public final String title, icon;
		Cat(String title, String icon) { this.title = title; this.icon = icon; }
	}

	public final String id, name, about, icon;
	public final Cat cat;
	public final List<Setting> settings = new ArrayList<>();
	public final boolean startsOn;
	private boolean on;
	/** Set by a server that does not allow this feature; Hollow always listens to that. */
	public @Nullable String blockedBy;
	/** Another installed mod that already does this, so Hollow steps back. */
	public @Nullable String handledBy;
	public @Nullable Bind key;

	protected Module(String id, String name, Cat cat, String icon, boolean startsOn, String about) {
		this.id = id; this.name = name; this.cat = cat; this.icon = icon; this.about = about;
		this.startsOn = on = startsOn;
	}

	public final boolean wanted() { return on; }
	/** The switch is on and nothing stands in the way. */
	public final boolean on() { return on && blockedBy == null && handledBy == null; }

	public final void set(boolean v) {
		if (on == v) return;
		on = v;
		if (blockedBy == null && handledBy == null) switched(v);
		Modules.dirty();
	}

	public final void block(@Nullable String by) {
		boolean was = on();
		blockedBy = by;
		if (was != on()) switched(on());
	}

	/** Steps back when one of these mods is installed. */
	protected final void yieldsTo(String... mods) {
		for (String m : mods) {
			var c = FabricLoader.getInstance().getModContainer(m);
			if (c.isPresent()) { handledBy = c.get().getMetadata().getName(); return; }
		}
	}

	protected void switched(boolean on) {}
	/** Every game tick while on. */
	public void tick() {}
	/** Any key went down while playing. */
	public void key(String name) {}
	/** Pressed the module's own key. By default that flips the switch. */
	public void pressed() {
		set(!on);
		dev.hollow.ui.Toasts.flip(this);
	}

	protected Bool flag(String id, String name, boolean def) { return flag(id, name, def, null); }
	protected Bool flag(String id, String name, boolean def, @Nullable String help) { return add(new Bool(id, name, def, help)); }
	protected Num num(String id, String name, float def, float min, float max, float step, String unit) { return add(new Num(id, name, def, min, max, step, unit, null)); }
	protected Num num(String id, String name, float def, float min, float max, float step, String unit, String help) { return add(new Num(id, name, def, min, max, step, unit, help)); }
	protected Pick pick(String id, String name, int def, String... names) { return add(new Pick(id, name, def, null, names)); }
	protected Tint tint(String id, String name, int def) { return add(new Tint(id, name, def, false, null)); }
	protected Tint tint(String id, String name, int def, boolean wave) { return add(new Tint(id, name, def, wave, null)); }
	protected Bind bind(String id, String name, String def) { return add(new Bind(id, name, def, null)); }
	protected Words words(String id, String name, String def, String hint) { return add(new Words(id, name, def, hint, null)); }
	protected <S extends Setting> S add(S s) { s.changed = Modules::dirty; settings.add(s); return s; }

	/** Room for a small live picture above the settings; 0 for none. */
	public float previewHeight() { return 0; }
	public void preview(dev.hollow.gfx.Gfx g, float x, float y, float w, float h) {}

	/** The order in which they are shown. */
	public List<Setting> ordered() { return settings; }

	public void reset() {
		for (Setting s : settings) s.reset();
		if (key != null) key.reset();
	}

	public JsonObject save() {
		JsonObject o = new JsonObject();
		o.addProperty("on", on);
		if (key != null && !key.isDefault()) o.add("key", key.save());
		for (Setting s : settings) if (!s.isDefault()) o.add(s.id, s.save());
		return o;
	}

	public void load(JsonObject o) {
		boolean v = o.has("on") ? o.get("on").getAsBoolean() : startsOn;
		for (Setting s : settings) {
			JsonElement e = o.get(s.id);
			try {
				if (e != null) s.load(e); else s.reset();
			} catch (RuntimeException bad) {
				s.reset(); // hand-edited or from another version: keep going with the default
			}
		}
		if (key != null) { if (o.has("key")) key.load(o.get("key")); else key.reset(); }
		set(v);
	}
}
