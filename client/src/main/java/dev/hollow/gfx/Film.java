package dev.hollow.gfx;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import dev.hollow.Hollow;
import dev.hollow.compat.Mc;
import dev.hollow.mixin.ChainAccess;
import dev.hollow.mixin.PassAccess;
import dev.hollow.play.Look;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** Motion blur, drawn after the world and before the hand, so only the world moves. */
public final class Film {
	private Film() {}

	/** Two matrices and three groups of four numbers, see motion.fsh. One group in trails.fsh. */
	private static final int FILM_SIZE = 2 * 64 + 3 * 16, TRAILS_SIZE = 16;

	private static final Matrix4f lens = new Matrix4f();
	private static final Matrix4d now = new Matrix4d(), before = new Matrix4d();
	private static Vec3 was = Vec3.ZERO;
	private static @Nullable ClientLevel where;
	private static @Nullable CameraType view;
	private static long last;
	private static int wide, high;
	private static @Nullable MappableRingBuffer film, trails;

	/** What the world is seen through in this frame, with the walking movement in it. */
	public static void lens(Matrix4f m) { lens.set(m); }

	public static void draw(GraphicsResourceAllocator pool) {
		var mode = Look.MOTION;
		if (!mode.on() || Mc.level() == null || busy()) { where = null; return; }
		var cam = Mc.camera();
		//#if MC >= 260300
		RenderTarget screen = Mc.mc().gameRenderer.mainRenderTarget();
		//#else
		RenderTarget screen = Mc.mc().getMainRenderTarget();
		//#endif
		CameraType kind = Mc.mc().options.getCameraType();
		Vec3 at = cam.position();
		long t = System.nanoTime();
		double dt = (t - last) / 1e9;
		now.set(lens).rotate(cam.rotation().conjugate(new Quaternionf()));
		// after a teleport, a pause or a switch of the view there is no movement to show
		boolean cut = where != Mc.level() || view != kind || dt > 0.25 || at.distanceToSqr(was) > 64 || wide != screen.width || high != screen.height;
		if (!mode.film()) trails(screen, pool, cut ? 0 : (float) Math.exp(-dt / (0.005 + 0.06 * mode.power())));
		else if (!cut) film(screen, pool, at, mode.power() / 40 / Math.max(dt, 0.001));
		before.set(now);
		was = at;
		where = Mc.level();
		view = kind;
		last = t;
		wide = screen.width;
		high = screen.height;
	}

	private static void film(RenderTarget screen, GraphicsResourceAllocator pool, Vec3 at, double open) {
		Vec3 step = at.subtract(was);
		if (step.lengthSqr() < 1e-10 && now.equals(before, 1e-6)) return;
		boolean half = false;
		//#if MC >= 260300
		half = com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo().isZZeroToOne();
		//#endif
		// from a pixel and its depth to its place in the world, and from there to where it was in the last picture
		Matrix4d place = new Matrix4d(now).invert().mul(new Matrix4d().translation(-1, -1, half ? 0 : -1).scale(2, 2, half ? 1 : 2));
		Matrix4d back = new Matrix4d().translation(0.5, 0.5, 0).scale(0.5, 0.5, 1).mul(before).translate(step.x, step.y, step.z).mul(place);
		AABB box = along(at);
		if (film == null) film = new MappableRingBuffer(() -> "Hollow motion blur", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, FILM_SIZE);
		run("motion", "MotionConfig", film, screen, pool, b -> {
			b.putMat4f(new Matrix4f().set(back)).putMat4f(new Matrix4f().set(place));
			if (box == null) b.putVec4(0, 0, 0, (float) open).putVec4(0, 0, 0, 0);
			else b.putVec4((float) box.minX, (float) box.minY, (float) box.minZ, (float) open).putVec4((float) box.maxX, (float) box.maxY, (float) box.maxZ, 1);
			b.putVec4(screen.height * 0.12f, 0, 0, 0);
		});
	}

	private static void trails(RenderTarget screen, GraphicsResourceAllocator pool, float keep) {
		if (trails == null) trails = new MappableRingBuffer(() -> "Hollow trails", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, TRAILS_SIZE);
		run("trails", "TrailsConfig", trails, screen, pool, b -> b.putVec4(keep, 0, 0, 0));
	}

	/** The game can draw effects from a file, but their numbers are fixed. For the moment of drawing, ours take their place. */
	private static void run(String name, String block, MappableRingBuffer ring, RenderTarget screen, GraphicsResourceAllocator pool, Consumer<Std140Builder> numbers) {
		PostChain chain = Mc.mc().getShaderManager().getPostChain(Identifier.fromNamespaceAndPath(Hollow.ID, name), LevelTargetBundle.MAIN_TARGETS);
		if (chain == null) return;
		GpuBuffer mine = ring.currentBuffer();
		//#if MC >= 260300
		try (var room = mine.map(false, true)) { numbers.accept(Std140Builder.intoBuffer(room.data())); }
		//#else
		try (var room = com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().mapBuffer(mine, false, true)) { numbers.accept(Std140Builder.intoBuffer(room.data())); }
		//#endif
		var all = ((PassAccess) ((ChainAccess) chain).hollow$passes().getFirst()).hollow$numbers();
		GpuBuffer own = all.put(block, mine);
		try {
			chain.process(screen, pool);
		} finally {
			if (own != null) all.put(block, own);
			else all.remove(block);
			ring.rotate();
		}
	}

	/** What moves along with the camera stays sharp: you in third person, and whatever you sit on. Seen from the camera. */
	private static @Nullable AABB along(Vec3 at) {
		Entity me = Mc.mc().getCameraEntity();
		if (me == null) return null;
		AABB box = view != null && !view.isFirstPerson() ? body(me) : null;
		Entity seat = me.getVehicle();
		if (seat != null) box = box == null ? body(seat) : box.minmax(body(seat));
		return box == null ? null : box.move(-at.x, -at.y, -at.z);
	}

	private static AABB body(Entity e) {
		// lying flat, as in the water or with an elytra, the body is longer than its box
		boolean flat = e.getBbHeight() < 1 && !(e.getVehicle() == null && e.isVehicle());
		double more = flat ? 1.5 : 0.7;
		Vec3 d = e.getPosition(Mc.partial()).subtract(e.position());
		AABB b = e.getBoundingBox().move(d.x, d.y, d.z);
		return new AABB(b.minX - more, b.minY + (flat ? -0.5 : 0.03), b.minZ - more, b.maxX + more, b.maxY + more, b.maxZ + more);
	}

	// --- shader packs draw the world their own way, and most of them bring their own motion blur ---

	private static final boolean VULKAN = FabricLoader.getInstance().isModLoaded("vulkanmod");
	private static @Nullable Object iris;
	private static @Nullable Method packs;

	static {
		if (FabricLoader.getInstance().isModLoaded("iris")) try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			iris = api.getMethod("getInstance").invoke(null);
			packs = api.getMethod("isShaderPackInUse");
		} catch (ReflectiveOperationException | LinkageError e) {
			Hollow.LOG.warn("Can't tell whether a shader pack is on", e);
		}
	}

	private static boolean busy() {
		if (packs == null) return VULKAN;
		try {
			return (boolean) packs.invoke(iris);
		} catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
