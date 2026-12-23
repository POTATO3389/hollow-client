package dev.hollow.play;

import dev.hollow.compat.Mc;
import dev.hollow.gfx.Pal;
import dev.hollow.module.Module;
import dev.hollow.module.Setting.*;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** Everything that changes how the world looks. None of it tells the player anything the game would not. */
public final class Look {
	private Look() {}

	public static final Zoom ZOOM = new Zoom();
	public static final FreeLook FREE = new FreeLook();
	public static final Bright BRIGHT = new Bright();
	public static final Clear CLEAR = new Clear();
	public static final Hand HAND = new Hand();
	public static final Hurt HURT = new Hurt();
	public static final Outline OUTLINE = new Outline();
	public static final Boxes BOXES = new Boxes();
	public static final Sky SKY = new Sky();
	public static final Names NAMES = new Names();
	public static final Still STILL = new Still();
	public static final Blur BLUR = new Blur();
	public static final Motion MOTION = new Motion();

	public static List<Module> all() { return List.of(ZOOM, FREE, BRIGHT, OUTLINE, MOTION, BLUR, CLEAR, HAND, HURT, BOXES, SKY, NAMES, STILL); }

	/** True while the game is drawing a frame, false while it is working out what happens. Changes to weather and time only apply to the picture. */
	public static boolean drawing;

	/** Once per frame, when lines and boxes may be added to the world. */
	public static void world(float partial) {
		if (BOXES.on()) BOXES.draw(partial);
		Points.beams();
	}

	private static boolean playing() { return Mc.player() != null && Mc.screen() == null; }

	// ---------------------------------------------------------------- zoom
	public static final class Zoom extends Module {
		private final Bind hold = bind("hold", "Hold to zoom", "key.keyboard.c");
		private final Num power = num("power", "Strength", 4, 1.5f, 12, 0.5f, "x");
		private final Bool scroll = flag("scroll", "Scroll to go closer", true), glide = flag("glide", "Glide in and out", true), slow = flag("slow", "Slower mouse while zoomed", true), hideHand = flag("hand", "Hide your hand", true);
		private float more = 1, now = 1;
		private long last;
		Zoom() {
			super("zoom", "Zoom", Cat.LOOK, "zoom-in", true, "Look closer without a spyglass.");
			yieldsTo("zoomify", "ok_zoomer", "logical_zoom", "justzoom");
		}
		public boolean active() { return on() && playing() && hold.held(); }

		public float fov(float fov) {
			long t = System.nanoTime();
			float dt = Math.min(0.1f, (t - last) / 1e9f), to = active() ? Math.max(1, Math.min(60, power.v * more)) : 1;
			last = t;
			if (to == 1) more = 1;
			now = glide.on ? (float) Math.exp(Math.log(now) + (Math.log(to) - Math.log(now)) * (1 - Math.exp(-16 * dt))) : to;
			if (Math.abs(now - to) < 0.002f) now = to;
			return fov / now;
		}
		public boolean scrolled(double by) {
			if (!active() || !scroll.on || by == 0) return false;
			more = Math.max(1 / power.v, Math.min(60 / power.v, more * (by > 0 ? 1.18f : 1 / 1.18f)));
			return true;
		}
		public double mouse() { return on() && slow.on && now > 1.01f ? 1 / now : 1; }
		public boolean noHand() { return on() && hideHand.on && now > 1.15f; }
	}

	// ---------------------------------------------------------------- look around
	public static final class FreeLook extends Module {
		private static final String[] BANNED = {"hypixel.net"};
		private final Bind hold = bind("hold", "Hold to look around", "key.keyboard.left.alt");
		private final Pick view = pick("view", "Camera", 0, "Behind you", "From your eyes");
		private boolean active;
		private float yaw, pitch;
		private @Nullable CameraType before;
		FreeLook() {
			super("freelook", "Free look", Cat.LOOK, "rotate-3d", false, "Hold a key to look around while you keep running straight ahead.");
			yieldsTo("freelook", "perspectivemod");
		}
		@Override public void tick() {
			var s = Mc.mc().getCurrentServer();
			if (s != null && blockedBy == null) for (String b : BANNED) if (s.ip.toLowerCase(Locale.ROOT).contains(b)) { stop(); block(b); return; }
		}
		public void frame() {
			boolean want = on() && playing() && hold.held();
			if (want && !active) {
				active = true;
				yaw = Mc.player().getYRot();
				pitch = Mc.player().getXRot();
				before = Mc.mc().options.getCameraType();
				if (view.i == 0) Mc.mc().options.setCameraType(CameraType.THIRD_PERSON_BACK);
			} else if (!want && active) stop();
		}
		private void stop() {
			if (!active) return;
			active = false;
			if (before != null) Mc.mc().options.setCameraType(before);
		}
		/** Takes the mouse movement instead of the player. */
		public boolean turn(double dx, double dy) {
			if (!active) return false;
			yaw += (float) dx * 0.15f;
			pitch = Math.max(-90, Math.min(90, pitch + (float) dy * 0.15f));
			return true;
		}
		public float yaw(Entity e, float v) { return active && e == Mc.player() ? yaw : v; }
		public float pitch(Entity e, float v) { return active && e == Mc.player() ? pitch : v; }
	}

	// ---------------------------------------------------------------- brightness
	public static final class Bright extends Module {
		private final Num amount = num("amount", "Brightness", 10, 1, 15, 0.5f, "x");
		Bright() { super("bright", "Full brightness", Cat.LOOK, "sun", false, "See in caves and at night without torches."); }
		public float gamma(float v) { return on() ? amount.v : v; }
	}

	// ---------------------------------------------------------------- a clear view
	public static final class Clear extends Module {
		private final Num fire = num("fire", "Fire height", 0.45f, 0, 1, 0.05f, "%"), shield = num("shield", "Shield height", 0.75f, 0.3f, 1, 0.05f, "%"), totem = num("totem", "Totem height", 1, 0.3f, 1, 0.05f, "%");
		private final Bool pumpkin = flag("pumpkin", "No pumpkin over your eyes", true), frost = flag("frost", "No frost from powder snow", false), vignette = flag("vignette", "No dark edges", false), portal = flag("portal", "No purple swirl in portals", false);
		Clear() { super("clear", "Clear view", Cat.LOOK, "flame", false, "Lower fire and shield, no pumpkin and other things that cover the screen."); }
		/** How far to push the flames down; more than 1 leaves them out. */
		public float fire() { return !on() ? 0 : fire.v < 0.03f ? 2 : (1 - fire.v) * 0.55f; }
		public float shield() { return on() ? (1 - shield.v) * 0.75f : 0; }
		public float totem() { return on() ? (1 - totem.v) * 0.75f : 0; }
		public boolean hides(String texture) { return on() && (pumpkin.on && texture.contains("pumpkin") || frost.on && texture.contains("powder_snow")); }
		public boolean noVignette() { return on() && vignette.on; }
		public boolean noPortal() { return on() && portal.on; }
	}

	// ---------------------------------------------------------------- your hand
	public static final class Hand extends Module {
		private final Pick side = pick("side", "Change", 0, "Main hand", "Off hand");
		private final Num[][] v = new Num[2][];
		Hand() {
			super("hand", "Held items", Cat.LOOK, "hand", false, "Size, place and angle of what you hold.");
			for (int h = 0; h < 2; h++) {
				int k = h;
				String p = h == 0 ? "" : "off";
				v[h] = new Num[] {
					num(p + "size", "Size", 1, 0.2f, 1.8f, 0.05f, "%"), num(p + "x", "Left and right", 0, -1, 1, 0.02f, ""), num(p + "y", "Up and down", 0, -1, 1, 0.02f, ""), num(p + "z", "Near and far", 0, -1, 1, 0.02f, ""),
					num(p + "tilt", "Tilt", 0, -90, 90, 5, "\u00b0"), num(p + "turn", "Turn", 0, -90, 90, 5, "\u00b0"), num(p + "roll", "Roll", 0, -90, 90, 5, "\u00b0")};
				for (Num n : v[h]) n.when(() -> side.i == k);
			}
		}
		public float get(boolean main, int i) { return v[main ? 0 : 1][i].v; }
	}

	// ---------------------------------------------------------------- hurt colour
	public static final class Hurt extends Module {
		private final Tint color = tint("color", "Colour", 0x80A64DFF);
		private int shown;
		Hurt() { super("hurt", "Hit colour", Cat.PVP, "droplet", false, "The colour players and mobs flash in when they are hit."); }
		/** The colour as the game wants it, where see-through means strong. */
		public int argb() { int c = on() ? color.get() : 0x4DFF0000; return (255 - (c >>> 24)) << 24 | c & 0xFFFFFF; }
		public boolean changed() { int c = argb(); if (c == shown) return false; shown = c; return true; }
	}

	// ---------------------------------------------------------------- block outline
	public static final class Outline extends Module {
		private final Tint color = tint("color", "Line colour", 0xFFC79BFF, true);
		private final Num width = num("width", "Line width", 3, 1, 10, 0.5f, "px");
		private final Bool fill = flag("fill", "Fill the block", true);
		private final Tint inside = this.<Tint>add(new Tint("inside", "Fill colour", 0x30A56BFF, true, null)).when(() -> fill.on);
		private final Bool glide = flag("glide", "Glide from block to block", true);
		private Vec3 at = Vec3.ZERO;
		private long last;
		Outline() { super("outline", "Block outline", Cat.LOOK, "box", true, "A crystal-coloured outline around the block you look at."); }

		public void draw(BlockOutlineRenderState s) {
			Vec3 to = Vec3.atLowerCornerOf(s.pos());
			long t = System.nanoTime();
			float dt = Math.min(0.1f, (t - last) / 1e9f);
			at = !glide.on || t - last > 200_000_000L || at.distanceToSqr(to) > 12 ? to : at.lerp(to, 1 - Math.exp(-28 * dt));
			if (at.distanceToSqr(to) < 0.00002) at = to;
			last = t;
			VoxelShape shape = s.shape();
			int c = color.get();
			shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> Gizmos.line(at.add(x0, y0, z0), at.add(x1, y1, z1), c, width.v));
			if (fill.on) {
				GizmoStyle st = GizmoStyle.fill(inside.get());
				for (AABB b : shape.toAabbs()) Gizmos.cuboid(b.move(at).inflate(0.002), st);
			}
		}
	}

	// ---------------------------------------------------------------- hitboxes
	public static final class Boxes extends Module {
		private final Tint color = tint("color", "Colour", 0xC0C79BFF), aimed = tint("aimed", "When you can hit it", 0xFFFF7A9C);
		private final Num width = num("width", "Line width", 2, 1, 6, 0.5f, "px");
		private final Bool players = flag("players", "Players", true), mobs = flag("mobs", "Animals and monsters", true), items = flag("items", "Items", false), arrows = flag("arrows", "Arrows and thrown things", true);
		Boxes() { super("boxes", "Hitboxes", Cat.PVP, "scan", false, "Shows where players and mobs can be hit, like F3 + B but nicer to look at."); }

		void draw(float partial) {
			var level = Mc.level();
			var me = Mc.player();
			if (level == null || me == null) return;
			for (Entity e : level.entitiesForRendering()) {
				if (e == me && Mc.mc().options.getCameraType().isFirstPerson() || e.isInvisibleTo(me) || e.distanceToSqr(me) > 64 * 64) continue;
				if (!(e instanceof Player ? players.on : e instanceof LivingEntity ? mobs.on : e instanceof ItemEntity ? items.on : e instanceof Projectile ? arrows.on : mobs.on)) continue;
				Vec3 d = e.getPosition(partial).subtract(e.position());
				Gizmos.cuboid(e.getBoundingBox().move(d), GizmoStyle.stroke(e == Mc.mc().crosshairPickEntity ? aimed.get() : color.get(), width.v));
			}
		}
	}

	// ---------------------------------------------------------------- time and weather
	public static final class Sky extends Module {
		private final Bool time = flag("time", "Change the time", true);
		private final Num hour = this.<Num>add(new Num("hour", "Hour", 18.5f, 0, 23.75f, 0.25f, "h", "Only on your screen. Monsters and crops keep to the real time.")).when(() -> time.on);
		private final Pick weather = pick("weather", "Weather", 0, "Real", "Clear", "Rain", "Storm");
		Sky() { super("sky", "Time and weather", Cat.LOOK, "moon", false, "Always sunset, always clear, or whatever you like. Only on your own screen."); }
		public long time(long real) { return drawing && on() && time.on ? real - Math.floorMod(real, 24000L) + (long) (((hour.v + 18) % 24) * 1000) : real; }
		public float rain(float real) { return drawing && on() && weather.i > 0 ? weather.i > 1 ? 1 : 0 : real; }
		public float thunder(float real) { return drawing && on() && weather.i > 0 ? weather.i > 2 ? 1 : 0 : real; }
		public boolean silent() { return on() && weather.i == 1; }
	}

	// ---------------------------------------------------------------- names
	public static final class Names extends Module {
		private final Bool own = flag("own", "My own name in third person", true), none = flag("none", "Hide the names of other players", false, "For clean pictures and videos.");
		Names() { super("names", "Name tags", Cat.LOOK, "tag", false, "See your own name above your head, like everyone else does, or none at all."); }
		public boolean shows(boolean v, Entity e) {
			if (!on()) return v;
			if (e == Mc.player()) return v || own.on && !Mc.hudHidden() && !Mc.mc().options.getCameraType().isFirstPerson();
			return v && !(none.on && e instanceof Player);
		}
	}

	public static final class Still extends Module {
		private final Num height = num("height", "Height", 0.3f, 0, 1, 0.05f, "%");
		Still() { super("still", "Steady crystals", Cat.PVP, "gem", false, "End crystals stay in one place instead of bouncing up and down."); }
		public float y(float v) { return on() ? height.v * 0.8f - 1.4f + 0.4f : v; }
	}

	// ---------------------------------------------------------------- behind menus
	public static final class Blur extends Module {
		private final Num power = num("power", "Strength", 6, 1, 20, 1, "px");
		private final Bool bags = flag("bags", "Behind inventories and chests too", true), ease = flag("ease", "Fade in", true);
		private long since;
		Blur() {
			super("blur", "Menu blur", Cat.LOOK, "aperture", true, "The world goes softly out of focus behind menus and inventories.");
			yieldsTo("blurperfected", "blur");
		}
		/** Notices when a menu opens; going from one menu to the next does not count. */
		public void frame() {
			if (Mc.level() == null || Mc.screen() == null) since = 0;
			else if (since == 0) since = System.nanoTime();
		}
		/** 0 to 1 while it comes in. */
		public float part() {
			if (!on() || !ease.on || Mc.level() == null) return 1;
			float t = since == 0 ? 0 : Math.min(1, (System.nanoTime() - since) / 1.6e8f);
			return 1 - (1 - t) * (1 - t);
		}
		public boolean bags() { return on() && bags.on && Mc.level() != null; }
		public int radius(int game) { return on() && Mc.level() != null ? Math.round(power.v * part()) : game; }
	}

	// ---------------------------------------------------------------- motion blur
	public static final class Motion extends Module {
		private final Pick kind = add(new Pick("kind", "Kind", 0, "Film blurs with the camera, the way a real one would. Trails mixes in the last pictures, so players and mobs leave a trace too.", "Film", "Trails"));
		private final Num power = num("power", "Strength", 0.5f, 0.1f, 1, 0.05f, "%");
		Motion() {
			super("motion", "Motion blur", Cat.LOOK, "wind", false, "Smooth, film-like movement. Your hand and the HUD stay sharp. Rests while a shader pack is on.");
			yieldsTo("naturalmotionblur", "motionblurplus", "motionblur", "afkzmotionblur", "polyblur");
		}
		public boolean film() { return kind.i == 0; }
		public float power() { return power.v; }
	}

	/** Shades for things in the world, so they match the menus. */
	public static int shade(float o) { return Pal.wave(o); }
}
