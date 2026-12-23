package dev.hollow.gfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import java.util.ArrayList;
import java.util.Arrays;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.jspecify.annotations.Nullable;

/**
 * Many quads handed to the game as one GUI element, in the order they were drawn. The vanilla way is one object per
 * rectangle and per letter, each checked for overlap; this skips all of that, which is why a full HUD costs so little.
 */
final class Batch implements GuiElementRenderState {
	private static final int F = 5, I = 3;
	private float[] f = new float[F * 4 * 64];
	private int[] n = new int[I * 4 * 64];
	private int count;
	private RenderPipeline pipeline;
	private TextureSetup texture;
	private @Nullable ScreenRectangle scissor;
	private float minX, minY, maxX, maxY;
	private ScreenRectangle bounds;

	void begin(RenderPipeline pipeline, TextureSetup texture, @Nullable ScreenRectangle scissor) {
		this.pipeline = pipeline;
		this.texture = texture;
		this.scissor = scissor;
		count = 0;
		minX = minY = Float.MAX_VALUE;
		maxX = maxY = -Float.MAX_VALUE;
		bounds = null;
	}

	boolean matches(RenderPipeline p, TextureSetup t, @Nullable ScreenRectangle s) {
		return pipeline == p && scissor == s && (texture == t || texture.equals(t));
	}

	boolean isEmpty() { return count == 0; }

	void vertex(float x, float y, int color, float u, float v, int uv1, int uv2, float w) {
		int a = count * F, b = count * I;
		if (a + F > f.length) {
			f = Arrays.copyOf(f, f.length * 2);
			n = Arrays.copyOf(n, n.length * 2);
		}
		f[a] = x; f[a + 1] = y; f[a + 2] = u; f[a + 3] = v; f[a + 4] = w;
		n[b] = color; n[b + 1] = uv1; n[b + 2] = uv2;
		count++;
		if (x < minX) minX = x;
		if (y < minY) minY = y;
		if (x > maxX) maxX = x;
		if (y > maxY) maxY = y;
	}

	static int pack(int lo, int hi) { return (lo & 0xFFFF) | (hi << 16); }

	void seal() {
		int x0 = (int) Math.floor(minX), y0 = (int) Math.floor(minY);
		ScreenRectangle r = new ScreenRectangle(x0, y0, Math.max(1, (int) Math.ceil(maxX) - x0), Math.max(1, (int) Math.ceil(maxY) - y0));
		bounds = scissor == null ? r : scissor.intersection(r);
	}

	@Override public void buildVertices(VertexConsumer c) {
		for (int i = 0; i < count; i++) {
			int a = i * F, b = i * I;
			int p = n[b + 1], q = n[b + 2];
			c.addVertex(f[a], f[a + 1], 0f).setColor(n[b]).setUv(f[a + 2], f[a + 3])
				.setUv1((short) p, (short) (p >> 16)).setUv2((short) q, (short) (q >> 16)).setLineWidth(f[a + 4]);
		}
	}

	@Override public RenderPipeline pipeline() { return pipeline; }
	@Override public TextureSetup textureSetup() { return texture; }
	@Override public @Nullable ScreenRectangle scissorArea() { return scissor; }
	@Override public @Nullable ScreenRectangle bounds() { return bounds; }

	// ---- pool: batches live until the frame has been drawn, then get reused, so drawing makes no garbage
	private static final ArrayList<Batch> FREE = new ArrayList<>();
	private static ArrayList<Batch> now = new ArrayList<>(), last = new ArrayList<>();

	static Batch take() {
		Batch b = FREE.isEmpty() ? new Batch() : FREE.remove(FREE.size() - 1);
		now.add(b);
		return b;
	}

	static void nextFrame() {
		FREE.addAll(last);
		last.clear();
		ArrayList<Batch> t = last;
		last = now;
		now = t;
	}
}
