package dev.hollow.gfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.hollow.Hollow;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import org.jspecify.annotations.Nullable;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
//#if MC >= 260300
import com.mojang.renderpearl.api.GpuFormat;
//#else
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.TextureFormat;
//#endif

/**
 * The painted backgrounds. They are read and decoded on another thread, so nothing ever waits for them, and the big
 * ones leave graphics memory while a world is open.
 */
public enum Art {
	/** The cavern; how far away each spot is sits in the alpha channel. */
	BACK("back.jpg", "depth.jpg"),
	/** Crystals right in front of the camera. */
	FRONT("front.png", null),
	/** The cavern out of focus, for behind menus. */
	SOFT("soft.jpg", null);

	private final String file;
	private final @Nullable String depth;
	private volatile @Nullable ByteBuffer ready;
	private volatile int w, h;
	private boolean asked;
	private @Nullable GpuTexture texture;
	private @Nullable GpuTextureView view;

	Art(String file, @Nullable String depth) { this.file = file; this.depth = depth; }

	/** Starts loading if needed; null until it is there. */
	public @Nullable GpuTextureView view() {
		if (view != null) return view;
		load();
		ByteBuffer b = ready;
		if (b == null) return null;
		ready = null;
		upload(b);
		return view;
	}

	public float ratio() { return h == 0 ? 16 / 9f : (float) w / h; }

	public void load() {
		if (asked) return;
		asked = true;
		Thread.ofPlatform().daemon().name("Hollow art " + file).start(() -> {
			try {
				int[] s = new int[2];
				ByteBuffer pic = decode(file, 4, s);
				if (depth != null) {
					int[] ds = new int[2];
					ByteBuffer d = decode(depth, 1, ds);
					spread(pic, s[0], s[1], d, ds[0], ds[1]);
					STBImage.stbi_image_free(d);
				}
				w = s[0]; h = s[1];
				ready = pic;
			} catch (Exception e) {
				Hollow.LOG.warn("Could not load {}", file, e);
			}
		});
	}

	private static ByteBuffer decode(String file, int channels, int[] size) throws Exception {
		byte[] raw;
		try (var in = Art.class.getResourceAsStream("/assets/hollowclient/art/" + file)) {
			if (in == null) throw new java.io.FileNotFoundException(file);
			raw = in.readAllBytes();
		}
		ByteBuffer src = MemoryUtil.memAlloc(raw.length);
		try (MemoryStack m = MemoryStack.stackPush()) {
			src.put(raw).flip();
			IntBuffer w = m.mallocInt(1), h = m.mallocInt(1), n = m.mallocInt(1);
			ByteBuffer out = STBImage.stbi_load_from_memory(src, w, h, n, channels);
			if (out == null) throw new java.io.IOException(STBImage.stbi_failure_reason());
			size[0] = w.get(0);
			size[1] = h.get(0);
			return out;
		} finally {
			MemoryUtil.memFree(src);
		}
	}

	/** Writes the small depth picture into the alpha of the big one, smoothly enlarged. */
	private static void spread(ByteBuffer to, int w, int h, ByteBuffer d, int dw, int dh) {
		for (int y = 0; y < h; y++) {
			float fy = Math.max(0, Math.min(dh - 1.001f, (y + 0.5f) * dh / h - 0.5f));
			int y0 = (int) fy, ky = (int) ((fy - y0) * 256);
			for (int x = 0; x < w; x++) {
				float fx = Math.max(0, Math.min(dw - 1.001f, (x + 0.5f) * dw / w - 0.5f));
				int x0 = (int) fx, kx = (int) ((fx - x0) * 256), i = y0 * dw + x0;
				int a = (d.get(i) & 255) * (256 - kx) + (d.get(i + 1) & 255) * kx, b = (d.get(i + dw) & 255) * (256 - kx) + (d.get(i + dw + 1) & 255) * kx;
				to.put((y * w + x) * 4 + 3, (byte) (a * (256 - ky) + b * ky >> 16));
			}
		}
	}

	private void upload(ByteBuffer b) {
		var device = RenderSystem.getDevice();
		//#if MC >= 260300
		texture = device.createTexture("Hollow " + file, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, w, h, 1, 1);
		device.createCommandEncoder().writeToTexture(texture, b, 0, 0, 0, 0, w, h);
		//#else
		texture = device.createTexture("Hollow " + file, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, 1);
		device.createCommandEncoder().writeToTexture(texture, b, NativeImage.Format.RGBA, 0, 0, 0, 0, w, h);
		//#endif
		view = device.createTextureView(texture);
		STBImage.stbi_image_free(b);
	}

	/** Gives the memory back; it loads again when it is next needed. */
	public void drop() {
		if (view == null) return;
		view.close();
		texture.close();
		view = null;
		texture = null;
		asked = false;
	}
}
