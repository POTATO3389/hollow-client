package dev.hollow.gfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.nio.ByteBuffer;
import net.minecraft.client.gui.render.TextureSetup;
import org.lwjgl.system.MemoryUtil;
//#if MC >= 260300
import com.mojang.renderpearl.api.GpuFormat;
//#else
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.TextureFormat;
//#endif

/** The one texture all letters and icons share. Rows ("shelves") fill up from the top; when it is full it starts over. */
final class Atlas {
	static final int SIZE = 2048;
	static int version;
	private static GpuTexture texture;
	private static TextureSetup setup;
	private static int x, y, row;

	private Atlas() {}

	static TextureSetup setup() {
		if (texture == null) create();
		return setup;
	}

	private static void create() {
		var device = RenderSystem.getDevice();
		//#if MC >= 260300
		texture = device.createTexture("Hollow letters", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.R8_UNORM, SIZE, SIZE, 1, 1);
		//#else
		texture = device.createTexture("Hollow letters", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RED8, SIZE, SIZE, 1, 1);
		//#endif
		GpuTextureView view = device.createTextureView(texture);
		setup = TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		ByteBuffer zero = MemoryUtil.memCalloc(SIZE * SIZE);
		write(zero, 0, 0, SIZE, SIZE);
		MemoryUtil.memFree(zero);
	}

	private static void write(ByteBuffer data, int dx, int dy, int w, int h) {
		//#if MC >= 260300
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, data, 0, 0, dx, dy, w, h);
		//#else
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, data, NativeImage.Format.LUMINANCE, 0, 0, dx, dy, w, h);
		//#endif
	}

	/** Copies a letter in with a one pixel margin, so neighbours never bleed into each other. */
	static boolean put(Face.Glyph g, ByteBuffer src, int pitch) {
		if (texture == null) create();
		int w = g.w + 2, h = g.h + 2;
		if (w > SIZE || h > SIZE) return false;
		if (x + w > SIZE) { x = 0; y += row; row = 0; }
		if (y + h > SIZE) { x = y = row = 0; version++; }
		ByteBuffer out = MemoryUtil.memCalloc(w * h);
		int stride = Math.abs(pitch);
		for (int j = 0; j < g.h; j++) {
			int from = (pitch < 0 ? g.h - 1 - j : j) * stride, to = (j + 1) * w + 1;
			for (int i = 0; i < g.w; i++) out.put(to + i, src.get(from + i));
		}
		write(out, x, y, w, h);
		MemoryUtil.memFree(out);
		g.u = x + 1;
		g.v = y + 1;
		x += w;
		row = Math.max(row, h);
		return true;
	}
}
