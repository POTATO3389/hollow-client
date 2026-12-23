package dev.hollow.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.hollow.gfx.Pal;
import java.util.function.BooleanSupplier;
import org.jspecify.annotations.Nullable;

/** One thing the player can change. Saved by id, so names and order can change later without losing anything. */
public abstract sealed class Setting {
	public final String id, name;
	public final @Nullable String help;
	private BooleanSupplier when = () -> true;
	public Runnable changed = () -> {};

	Setting(String id, String name, @Nullable String help) { this.id = id; this.name = name; this.help = help; }

	/** Only shown while this is true, so panels stay short. */
	@SuppressWarnings("unchecked") public <S extends Setting> S when(BooleanSupplier c) { when = c; return (S) this; }
	public boolean shown() { return when.getAsBoolean(); }
	public abstract boolean isDefault();
	public abstract void reset();
	public abstract JsonElement save();
	public abstract void load(JsonElement e);

	public static final class Bool extends Setting {
		public boolean on;
		private final boolean def;
		public Bool(String id, String name, boolean def, @Nullable String help) { super(id, name, help); this.def = on = def; }
		public boolean on() { return on; }
		public void set(boolean v) { on = v; changed.run(); }
		@Override public boolean isDefault() { return on == def; }
		@Override public void reset() { set(def); }
		@Override public JsonElement save() { return new JsonPrimitive(on); }
		@Override public void load(JsonElement e) { on = e.getAsBoolean(); }
	}

	public static final class Num extends Setting {
		public float v;
		public final float min, max, step, def;
		public final String unit;
		public Num(String id, String name, float def, float min, float max, float step, String unit, @Nullable String help) {
			super(id, name, help);
			this.def = v = def; this.min = min; this.max = max; this.step = step; this.unit = unit;
		}
		public float get() { return v; }
		public int i() { return Math.round(v); }
		public float part() { return (v - min) / (max - min); }
		public void set(float x) { v = Math.max(min, Math.min(max, Math.round((x - min) / step) * step + min)); changed.run(); }
		public String text() {
			if (unit.equals("%")) return Math.round(v * 100) + "%";
			String n = step >= 1 ? Integer.toString(Math.round(v)) : String.format(java.util.Locale.ROOT, step >= 0.1f ? "%.1f" : "%.2f", v);
			return unit.isEmpty() ? n : unit.equals("x") ? n + "x" : n + " " + unit;
		}
		@Override public boolean isDefault() { return Math.abs(v - def) < step / 2; }
		@Override public void reset() { v = def; changed.run(); }
		@Override public JsonElement save() { return new JsonPrimitive(Math.round(v * 1000) / 1000f); }
		@Override public void load(JsonElement e) { v = Math.max(min, Math.min(max, e.getAsFloat())); }
	}

	public static final class Pick extends Setting {
		public int i;
		private final int def;
		public final String[] names;
		public Pick(String id, String name, int def, @Nullable String help, String... names) { super(id, name, help); this.def = i = def; this.names = names; }
		public int get() { return i; }
		public String now() { return names[i]; }
		public void set(int v) { i = Math.floorMod(v, names.length); changed.run(); }
		@Override public boolean isDefault() { return i == def; }
		@Override public void reset() { set(def); }
		@Override public JsonElement save() { return new JsonPrimitive(names[i]); }
		@Override public void load(JsonElement e) {
			String s = e.getAsString();
			for (int k = 0; k < names.length; k++) if (names[k].equals(s)) i = k;
		}
	}

	/** A colour with see-through amount; can also drift slowly through the amethyst shades. */
	public static final class Tint extends Setting {
		public int argb;
		public boolean wave;
		private final int def;
		private final boolean defWave;
		public Tint(String id, String name, int def, boolean wave, @Nullable String help) { super(id, name, help); this.def = argb = def; this.defWave = this.wave = wave; }
		public int get() { return get(0); }
		public int get(float offset) { return wave ? (Pal.wave(offset) & 0xFFFFFF) | (argb & 0xFF000000) : argb; }
		public void set(int c) { argb = c; changed.run(); }
		@Override public boolean isDefault() { return argb == def && wave == defWave; }
		@Override public void reset() { argb = def; wave = defWave; changed.run(); }
		@Override public JsonElement save() {
			JsonArray a = new JsonArray();
			a.add(String.format("#%08X", argb));
			a.add(wave);
			return a;
		}
		@Override public void load(JsonElement e) {
			if (e.isJsonArray()) {
				argb = (int) Long.parseLong(e.getAsJsonArray().get(0).getAsString().substring(1), 16);
				wave = e.getAsJsonArray().get(1).getAsBoolean();
			}
		}
	}

	/** A key, kept by name ("key.keyboard.c") because the numbers differ between game versions. */
	public static final class Bind extends Setting {
		public String key;
		private final String def;
		public Bind(String id, String name, String def, @Nullable String help) { super(id, name, help); this.def = key = def; }
		public boolean set() { return !key.isEmpty(); }
		public boolean held() { return !key.isEmpty() && dev.hollow.compat.Mc.held(dev.hollow.compat.Mc.key(key)); }
		public void set(String k) { key = k; changed.run(); }
		@Override public boolean isDefault() { return key.equals(def); }
		@Override public void reset() { set(def); }
		@Override public JsonElement save() { return new JsonPrimitive(key); }
		@Override public void load(JsonElement e) { key = e.getAsString(); }
	}

	public static final class Words extends Setting {
		public String text;
		public final String hint;
		private final String def;
		public Words(String id, String name, String def, String hint, @Nullable String help) { super(id, name, help); this.def = text = def; this.hint = hint; }
		public void set(String s) { text = s; changed.run(); }
		@Override public boolean isDefault() { return text.equals(def); }
		@Override public void reset() { set(def); }
		@Override public JsonElement save() { return new JsonPrimitive(text); }
		@Override public void load(JsonElement e) { text = e.getAsString(); }
	}
}
