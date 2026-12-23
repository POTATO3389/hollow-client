package dev.hollow.gfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.hollow.compat.Mc;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The drawing board. Coordinates are plain floats in "units"; {@link #scale} decides how big a unit is on screen, so
 * the same layout code works for a menu that ignores the game's GUI scale and for a HUD that follows it.
 */
public final class Gfx {
	/** Which corners are cut: top left, top right, bottom right, bottom left. */
	public static final int TL = 1, TR = 2, BR = 4, BL = 8, ALL = 15, GEM = TL | BR;

	private static final Gfx ONE = new Gfx();

	public GuiGraphicsExtractor raw;
	private float ox, oy, sc = 1, alpha = 1;
	private float cx0, cy0, cx1, cy1;
	private int gs = 1;
	private final float[] stack = new float[8 * 64];
	private int depth;
	private @Nullable Batch batch;

	private Gfx() {}

	public static Gfx begin(GuiGraphicsExtractor raw) {
		Gfx g = ONE;
		g.raw = raw;
		g.gs = Mc.guiScale();
		// something may already have been moved or enlarged by the game, for example a notification sliding in
		var m = raw.pose();
		g.ox = m.m20;
		g.oy = m.m21;
		g.sc = m.m00;
		g.alpha = 1;
		g.cx0 = g.cy0 = 0;
		g.cx1 = raw.guiWidth();
		g.cy1 = raw.guiHeight();
		g.depth = 0;
		g.batch = null;
		return g;
	}

	/** Hands everything drawn so far to the game. Needed before vanilla drawing, and at the end. */
	public void flush() {
		if (batch != null && !batch.isEmpty()) {
			batch.seal();
			if (batch.bounds() != null) raw.guiRenderState.addGuiElement(batch);
		}
		batch = null;
	}

	public static void nextFrame() { Batch.nextFrame(); }

	// ---------------------------------------------------------------- space
	public void push() {
		int i = depth++ * 8;
		stack[i] = ox; stack[i + 1] = oy; stack[i + 2] = sc; stack[i + 3] = alpha;
		stack[i + 4] = cx0; stack[i + 5] = cy0; stack[i + 6] = cx1; stack[i + 7] = cy1;
	}

	public void pop() {
		int i = --depth * 8;
		ox = stack[i]; oy = stack[i + 1]; sc = stack[i + 2]; alpha = stack[i + 3];
		cx0 = stack[i + 4]; cy0 = stack[i + 5]; cx1 = stack[i + 6]; cy1 = stack[i + 7];
	}

	public void move(float x, float y) { ox += x * sc; oy += y * sc; }
	public void scale(float s) { sc *= s; }
	public void scaleAt(float s, float x, float y) { move(x, y); sc *= s; move(-x, -y); }
	public void fade(float a) { alpha *= a; }
	public float alpha() { return alpha; }

	/** Everything outside is cut off, exactly at the pixel, without costing a separate draw call. */
	public void clip(float x, float y, float w, float h) {
		cx0 = Math.max(cx0, ox + x * sc);
		cy0 = Math.max(cy0, oy + y * sc);
		cx1 = Math.min(cx1, ox + (x + w) * sc);
		cy1 = Math.min(cy1, oy + (y + h) * sc);
	}

	public boolean visible(float x, float y, float w, float h) {
		return ox + (x + w) * sc > cx0 && ox + x * sc < cx1 && oy + (y + h) * sc > cy0 && oy + y * sc < cy1;
	}

	/** Real pixels per unit. */
	public float px() { return sc * gs; }
	public float screenW() { return raw.guiWidth() / sc; }
	public float screenH() { return raw.guiHeight() / sc; }
	public float toGuiX(float x) { return ox + x * sc; }
	public float toGuiY(float y) { return oy + y * sc; }
	/** Moves a coordinate onto a whole pixel, so thin lines stay thin. */
	public float snapX(float x) { return (Math.round((ox + x * sc) * gs) / (float) gs - ox) / sc; }
	public float snapY(float y) { return (Math.round((oy + y * sc) * gs) / (float) gs - oy) / sc; }

	// ---------------------------------------------------------------- shapes
	private Batch batch(RenderPipeline p, TextureSetup t) {
		var s = raw.scissorStack.peek();
		if (batch == null || !batch.matches(p, t, s)) {
			flush();
			batch = Batch.take();
			batch.begin(p, t, s);
		}
		return batch;
	}

	private int fade(int c) {
		if (alpha >= 1f) return c;
		return (Math.round((c >>> 24) * Math.max(0f, alpha)) << 24) | (c & 0xFFFFFF);
	}

	private void shape(RenderPipeline pipe, float x, float y, float w, float h, float pad, int tl, int tr, int br, int bl, int type, float cut, float border, int mask, float soft) {
		if (w <= 0 || h <= 0) return;
		float x0 = ox + x * sc, y0 = oy + y * sc, x1 = x0 + w * sc, y1 = y0 + h * sc;
		float hw = (x1 - x0) * gs * 0.5f, hh = (y1 - y0) * gs * 0.5f;
		float p = pad / gs, lx = hw + pad, ly = hh + pad;
		x0 -= p; y0 -= p; x1 += p; y1 += p;
		if (x1 <= cx0 || y1 <= cy0 || x0 >= cx1 || y0 >= cy1) return;
		tl = fade(tl); tr = fade(tr); br = fade(br); bl = fade(bl);
		float u0 = -lx, v0 = -ly, u1 = lx, v1 = ly;
		if (x0 < cx0 || y0 < cy0 || x1 > cx1 || y1 > cy1) {
			float fx0 = Math.max(0, (cx0 - x0) / (x1 - x0)), fx1 = Math.min(1, (cx1 - x0) / (x1 - x0));
			float fy0 = Math.max(0, (cy0 - y0) / (y1 - y0)), fy1 = Math.min(1, (cy1 - y0) / (y1 - y0));
			if (tl != tr || tl != br || tl != bl) {
				int a = Pal.mix4(tl, tr, br, bl, fx0, fy0), b = Pal.mix4(tl, tr, br, bl, fx1, fy0), c = Pal.mix4(tl, tr, br, bl, fx1, fy1), d = Pal.mix4(tl, tr, br, bl, fx0, fy1);
				tl = a; tr = b; br = c; bl = d;
			}
			float nx0 = x0 + (x1 - x0) * fx0, nx1 = x0 + (x1 - x0) * fx1, ny0 = y0 + (y1 - y0) * fy0, ny1 = y0 + (y1 - y0) * fy1;
			u0 = -lx + 2 * lx * fx0; u1 = -lx + 2 * lx * fx1; v0 = -ly + 2 * ly * fy0; v1 = -ly + 2 * ly * fy1;
			x0 = nx0; x1 = nx1; y0 = ny0; y1 = ny1;
		}
		int a = Batch.pack(Math.min(32767, Math.round(hw * 8)), Math.min(32767, Math.round(hh * 8)));
		int b = Batch.pack(Math.min(32767, Math.round(cut * px() * 16)), type << 12 | (mask & 15) << 8 | Math.min(255, Math.round(border * 8)));
		Batch q = batch(pipe, Atlas.setup());
		q.vertex(x0, y0, tl, u0, v0, a, b, soft);
		q.vertex(x0, y1, bl, u0, v1, a, b, soft);
		q.vertex(x1, y1, br, u1, v1, a, b, soft);
		q.vertex(x1, y0, tr, u1, v0, a, b, soft);
	}

	/** Plain rectangle. */
	public void rect(float x, float y, float w, float h, int c) { shape(Pipes.SHAPE, x, y, w, h, 1, c, c, c, c, 0, 0, 0, 0, 0); }
	public void rectV(float x, float y, float w, float h, int top, int bottom) { shape(Pipes.SHAPE, x, y, w, h, 1, top, top, bottom, bottom, 0, 0, 0, 0, 0); }
	public void rectH(float x, float y, float w, float h, int left, int right) { shape(Pipes.SHAPE, x, y, w, h, 1, left, right, right, left, 0, 0, 0, 0, 0); }

	/** A panel with sawn-off corners, the shape everything in Hollow is made of. */
	public void gem(float x, float y, float w, float h, float cut, int c) { gem(x, y, w, h, cut, GEM, c, c, c, c); }
	public void gem(float x, float y, float w, float h, float cut, int mask, int c) { gem(x, y, w, h, cut, mask, c, c, c, c); }
	public void gemV(float x, float y, float w, float h, float cut, int mask, int top, int bottom) { gem(x, y, w, h, cut, mask, top, top, bottom, bottom); }
	public void gem(float x, float y, float w, float h, float cut, int tl, int tr, int br, int bl) { gem(x, y, w, h, cut, GEM, tl, tr, br, bl); }
	public void gem(float x, float y, float w, float h, float cut, int mask, int tl, int tr, int br, int bl) { shape(Pipes.SHAPE, x, y, w, h, 1, tl, tr, br, bl, 0, cut, 0, mask, 0); }

	/** Its outline. Thickness is in real pixels, so lines never blur. */
	public void gemLine(float x, float y, float w, float h, float cut, int mask, float thick, int c) { shape(Pipes.SHAPE, x, y, w, h, 1, c, c, c, c, 0, cut, thick, mask, 0); }
	public void gemLineV(float x, float y, float w, float h, float cut, int mask, float thick, int top, int bottom) { shape(Pipes.SHAPE, x, y, w, h, 1, top, top, bottom, bottom, 0, cut, thick, mask, 0); }

	/** Light spilling out from around a panel. */
	public void gemGlow(float x, float y, float w, float h, float cut, int mask, float radius, int c) { float r = radius * px(); shape(Pipes.LIGHT, x, y, w, h, r + 1, c, c, c, c, 2, cut, 0, mask, r); }
	/** The same, but darkening. */
	public void gemShadow(float x, float y, float w, float h, float cut, int mask, float radius, int c) { float r = radius * px(); shape(Pipes.SHAPE, x, y, w, h, r + 1, c, c, c, c, 2, cut, 0, mask, r); }

	public void round(float x, float y, float w, float h, float r, int c) { shape(Pipes.SHAPE, x, y, w, h, 1, c, c, c, c, 1, r, 0, ALL, 0); }
	public void roundV(float x, float y, float w, float h, float r, int top, int bottom) { shape(Pipes.SHAPE, x, y, w, h, 1, top, top, bottom, bottom, 1, r, 0, ALL, 0); }
	public void roundLine(float x, float y, float w, float h, float r, float thick, int c) { shape(Pipes.SHAPE, x, y, w, h, 1, c, c, c, c, 1, r, thick, ALL, 0); }
	public void circle(float cx, float cy, float r, int c) { round(cx - r, cy - r, r * 2, r * 2, r, c); }
	public void ring(float cx, float cy, float r, float thick, int c) { roundLine(cx - r, cy - r, r * 2, r * 2, r, thick, c); }

	/** A soft ball of light; {@code sharp} from 1 (wide) to 8 (small bright core). */
	public void orb(float cx, float cy, float r, float sharp, int c) { orb(cx, cy, r, r, sharp, c); }
	public void orb(float cx, float cy, float rx, float ry, float sharp, int c) { shape(Pipes.LIGHT, cx - rx, cy - ry, rx * 2, ry * 2, 0, c, c, c, c, 5, 0, 0, 0, sharp); }
	/** A soft dark spot, for reading text over a busy picture. */
	public void shade(float cx, float cy, float rx, float ry, float sharp, int c) { shape(Pipes.SHAPE, cx - rx, cy - ry, rx * 2, ry * 2, 0, c, c, c, c, 5, 0, 0, 0, sharp); }

	/** A cut shape turned around its middle: lines, needles, crystals. */
	public void turned(boolean light, float cx, float cy, float w, float h, float angle, float cut, int mask, int from, int to) {
		float hw = w * px() * 0.5f, hh = h * px() * 0.5f;
		float gx = ox + cx * sc, gy = oy + cy * sc, reach = (hw + hh + 2) / gs;
		if (gx + reach < cx0 || gx - reach > cx1 || gy + reach < cy0 || gy - reach > cy1 || w <= 0 || h <= 0) return;
		from = fade(from); to = fade(to);
		int a = Batch.pack(Math.min(32767, Math.round(hw * 8)), Math.min(32767, Math.round(hh * 8)));
		int b = Batch.pack(Math.min(32767, Math.round(cut * px() * 16)), (mask & 15) << 8);
		float s = (float) Math.sin(angle), c = (float) Math.cos(angle), lx = hw + 1, ly = hh + 1;
		Batch q = batch(light ? Pipes.LIGHT : Pipes.SHAPE, Atlas.setup());
		corner(q, gx, gy, -lx, -ly, s, c, from, a, b);
		corner(q, gx, gy, -lx, ly, s, c, to, a, b);
		corner(q, gx, gy, lx, ly, s, c, to, a, b);
		corner(q, gx, gy, lx, -ly, s, c, from, a, b);
	}

	private void corner(Batch q, float gx, float gy, float x, float y, float s, float c, int col, int a, int b) {
		q.vertex(gx + (x * c - y * s) / gs, gy + (x * s + y * c) / gs, col, x, y, a, b, 0);
	}

	public void line(float x0, float y0, float x1, float y1, float thick, int c) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len > 0) turned(false, (x0 + x1) / 2, (y0 + y1) / 2, len, thick, (float) Math.atan2(dy, dx), 0, 0, c, c);
	}

	/** A line that changes colour along its length. */
	public void lineV(float x0, float y0, float x1, float y1, float thick, int from, int to) {
		float dx = x1 - x0, dy = y1 - y0, len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len <= 0 || thick <= 0) return;
		float hw = len * px() * 0.5f, hh = thick * px() * 0.5f, gx = ox + (x0 + x1) / 2 * sc, gy = oy + (y0 + y1) / 2 * sc, reach = (hw + hh + 2) / gs;
		if (gx + reach < cx0 || gx - reach > cx1 || gy + reach < cy0 || gy - reach > cy1) return;
		from = fade(from); to = fade(to);
		int a = Batch.pack(Math.min(32767, Math.round(hw * 8)), Math.min(32767, Math.round(hh * 8))), b = Batch.pack(0, 0);
		float s = dy / len, c = dx / len, lx = hw + 1, ly = hh + 1;
		Batch q = batch(Pipes.SHAPE, Atlas.setup());
		corner(q, gx, gy, -lx, -ly, s, c, from, a, b);
		corner(q, gx, gy, -lx, ly, s, c, from, a, b);
		corner(q, gx, gy, lx, ly, s, c, to, a, b);
		corner(q, gx, gy, lx, -ly, s, c, to, a, b);
	}

	/** Free triangle with plain colours; edges are smoothed by {@link #poly}. */
	private void tri(Batch q, float ax, float ay, int ac, float bx, float by, int bc, float cx, float cy, int cc) {
		int b = Batch.pack(0, 6 << 12);
		q.vertex(ax, ay, ac, 0, 0, 0, b, 0);
		q.vertex(bx, by, bc, 0, 0, 0, b, 0);
		q.vertex(cx, cy, cc, 0, 0, 0, b, 0);
		q.vertex(cx, cy, cc, 0, 0, 0, b, 0);
	}

	/** Filled convex shape from x,y pairs, one colour per corner, with a one pixel smooth edge. */
	public void poly(boolean light, float[] pts, int[] colors) {
		int n = pts.length / 2;
		float[] gx = new float[n], gy = new float[n];
		float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE, to = Float.MAX_VALUE, bo = -Float.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			gx[i] = ox + pts[i * 2] * sc; gy[i] = oy + pts[i * 2 + 1] * sc;
			lo = Math.min(lo, gx[i]); hi = Math.max(hi, gx[i]); to = Math.min(to, gy[i]); bo = Math.max(bo, gy[i]);
		}
		if (hi < cx0 || lo > cx1 || bo < cy0 || to > cy1) return;
		boolean cutOff = lo < cx0 || hi > cx1 || to < cy0 || bo > cy1;
		if (cutOff) {
			flush();
			raw.enableScissor((int) Math.floor(cx0), (int) Math.floor(cy0), (int) Math.ceil(cx1), (int) Math.ceil(cy1));
		}
		Batch q = batch(light ? Pipes.LIGHT : Pipes.SHAPE, Atlas.setup());
		float half = 0.5f / gs, area = 0;
		for (int i = 0; i < n; i++) { int j = (i + 1) % n; area += gx[i] * gy[j] - gx[j] * gy[i]; }
		float turn = area > 0 ? 1 : -1;
		float[] ix = new float[n], iy = new float[n], ex = new float[n], ey = new float[n];
		int[] in = new int[n], out = new int[n];
		for (int i = 0; i < n; i++) {
			// push the corner straight away from both edges it belongs to
			int a = (i + n - 1) % n, b = (i + 1) % n;
			float ax = gx[i] - gx[a], ay = gy[i] - gy[a], bx = gx[b] - gx[i], by = gy[b] - gy[i];
			float al = Math.max(0.0001f, (float) Math.sqrt(ax * ax + ay * ay)), bl = Math.max(0.0001f, (float) Math.sqrt(bx * bx + by * by));
			float nx = turn * (ay / al + by / bl), ny = -turn * (ax / al + bx / bl), k = half * 2 / Math.max(0.35f, nx * nx + ny * ny);
			ix[i] = gx[i] - nx * k; iy[i] = gy[i] - ny * k;
			ex[i] = gx[i] + nx * k; ey[i] = gy[i] + ny * k;
			in[i] = fade(colors[Math.min(i, colors.length - 1)]);
			out[i] = in[i] & 0xFFFFFF;
		}
		for (int i = 1; i + 1 < n; i++) tri(q, ix[0], iy[0], in[0], ix[i], iy[i], in[i], ix[i + 1], iy[i + 1], in[i + 1]);
		for (int i = 0; i < n; i++) {
			int j = (i + 1) % n;
			tri(q, ix[i], iy[i], in[i], ex[i], ey[i], out[i], ex[j], ey[j], out[j]);
			tri(q, ix[i], iy[i], in[i], ex[j], ey[j], out[j], ix[j], iy[j], in[j]);
		}
		if (cutOff) {
			flush();
			raw.disableScissor();
		}
	}

	/** Part of a ring, for timers and dials. Angles in turns, 0 is up, clockwise. */
	public void arc(float cx, float cy, float r, float width, float from, float to, int a, int b) {
		int steps = Math.max(2, (int) Math.ceil(Math.abs(to - from) * 64));
		float ri = r - width;
		for (int i = 0; i < steps; i++) {
			float t0 = (float) i / steps, t1 = (float) (i + 1) / steps;
			double a0 = (from + (to - from) * t0) * Math.PI * 2, a1 = (from + (to - from) * t1) * Math.PI * 2;
			int c0 = Pal.mix(a, b, t0), c1 = Pal.mix(a, b, t1);
			float s0 = (float) Math.sin(a0), k0 = (float) -Math.cos(a0), s1 = (float) Math.sin(a1), k1 = (float) -Math.cos(a1);
			ringPiece(cx, cy, ri, r, s0, k0, s1, k1, c0, c1);
		}
	}

	private void ringPiece(float cx, float cy, float ri, float ro, float s0, float k0, float s1, float k1, int c0, int c1) {
		Batch q = batch(Pipes.SHAPE, Atlas.setup());
		float e = 0.5f / px();
		int b = Batch.pack(0, 6 << 12);
		c0 = fade(c0); c1 = fade(c1);
		float[] rs = {ri - e, ri + e, ro - e, ro + e};
		for (int k = 0; k < 3; k++) {
			int a0 = k == 0 ? c0 & 0xFFFFFF : c0, a1 = k == 0 ? c1 & 0xFFFFFF : c1, b0 = k == 2 ? c0 & 0xFFFFFF : c0, b1 = k == 2 ? c1 & 0xFFFFFF : c1;
			q.vertex(toGuiX(cx + s0 * rs[k]), toGuiY(cy + k0 * rs[k]), a0, 0, 0, 0, b, 0);
			q.vertex(toGuiX(cx + s0 * rs[k + 1]), toGuiY(cy + k0 * rs[k + 1]), b0, 0, 0, 0, b, 0);
			q.vertex(toGuiX(cx + s1 * rs[k + 1]), toGuiY(cy + k1 * rs[k + 1]), b1, 0, 0, 0, b, 0);
			q.vertex(toGuiX(cx + s1 * rs[k]), toGuiY(cy + k1 * rs[k]), a1, 0, 0, 0, b, 0);
		}
	}

	// ---------------------------------------------------------------- text
	/** Draws text with its capitals starting at {@code y}; returns the width. */
	public float text(Face f, float size, String s, float x, float y, int color) {
		if (s.isEmpty()) return 0;
		if (!f.ready() || !f.covers(s)) return plain(s, f, size, x, y, color);
		float ps = px(), k = size * ps;
		int q = Math.max(12, Math.round(k * 4));
		float pen = (ox + x * sc) * gs, start = pen;
		int base = Math.round((oy + y * sc) * gs + f.cap * k);
		int c = fade(color);
		if ((c >>> 24) == 0) return f.width(s, size);
		int prev = 0;
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			i += Character.charCount(cp);
			pen += f.kern(prev, cp) * k;
			prev = cp;
			if (cp != ' ') {
				int at = (int) Math.floor(pen * 4 + 0.5f);
				glyph(f.glyph(cp, q, at & 3), at >> 2, base, c);
			}
			pen += f.advance(cp) * k;
		}
		return (pen - start) / ps;
	}

	private void glyph(Face.Glyph g, int left, int base, int c) {
		if (g.w == 0) return;
		float x0 = (left + g.left) / (float) gs, y0 = (base - g.top) / (float) gs, x1 = x0 + g.w / (float) gs, y1 = y0 + g.h / (float) gs;
		if (x1 <= cx0 || y1 <= cy0 || x0 >= cx1 || y0 >= cy1) return;
		float u0 = g.u, v0 = g.v, u1 = g.u + g.w, v1 = g.v + g.h;
		if (x0 < cx0) { u0 += (cx0 - x0) * gs; x0 = cx0; }
		if (y0 < cy0) { v0 += (cy0 - y0) * gs; y0 = cy0; }
		if (x1 > cx1) { u1 -= (x1 - cx1) * gs; x1 = cx1; }
		if (y1 > cy1) { v1 -= (y1 - cy1) * gs; y1 = cy1; }
		float n = 1f / Atlas.SIZE;
		int b = Batch.pack(0, 3 << 12);
		Batch q = batch(Pipes.SHAPE, Atlas.setup());
		q.vertex(x0, y0, c, u0 * n, v0 * n, 0, b, 0);
		q.vertex(x0, y1, c, u0 * n, v1 * n, 0, b, 0);
		q.vertex(x1, y1, c, u1 * n, v1 * n, 0, b, 0);
		q.vertex(x1, y0, c, u1 * n, v0 * n, 0, b, 0);
	}

	public float width(Face f, float size, String s) {
		if (f.ready() && f.covers(s)) return f.width(s, size);
		return Mc.font().width(s) * f.cap * size / 7f;
	}

	public float textR(Face f, float size, String s, float right, float y, int c) { float w = width(f, size, s); text(f, size, s, right - w, y, c); return w; }
	public float textC(Face f, float size, String s, float mid, float y, int c) { float w = width(f, size, s); text(f, size, s, mid - w / 2, y, c); return w; }
	/** Text centred on a height, which is what buttons and rows want. */
	public float textM(Face f, float size, String s, float x, float cy, int c) { return text(f, size, s, x, cy - f.cap * size / 2, c); }
	public float textCM(Face f, float size, String s, float mid, float cy, int c) { return textC(f, size, s, mid, cy - f.cap * size / 2, c); }
	public float textRM(Face f, float size, String s, float right, float cy, int c) { return textR(f, size, s, right, cy - f.cap * size / 2, c); }

	/** Shortens with an ellipsis when it does not fit. */
	public String fit(Face f, float size, String s, float max) {
		if (width(f, size, s) <= max) return s;
		int n = s.length();
		while (n > 0 && width(f, size, s.substring(0, n) + "…") > max) n--;
		return s.substring(0, n).stripTrailing() + "…";
	}

	private float plain(String s, Face f, float size, float x, float y, int color) {
		Font font = Mc.font();
		float k = f.cap * size / 7f;
		vanilla(x, y, k, () -> raw.text(font, s, 0, 0, fade(color), false));
		return font.width(s) * k;
	}

	/** The game's own lettering, for player names, chat and anything with formatting. */
	public void mc(Component c, float x, float y, float k, int color, boolean shadow) { vanilla(x, y, k, () -> raw.text(Mc.font(), c, 0, 0, fade(color), shadow)); }
	public void mc(FormattedCharSequence c, float x, float y, float k, int color, boolean shadow) { vanilla(x, y, k, () -> raw.text(Mc.font(), c, 0, 0, fade(color), shadow)); }
	public void mc(String c, float x, float y, float k, int color, boolean shadow) { vanilla(x, y, k, () -> raw.text(Mc.font(), c, 0, 0, fade(color), shadow)); }

	public void icon(String name, float x, float y, float size, int color) {
		int cp = Icons.code(name);
		if (cp == 0 || !Face.ICONS.ready()) return;
		float k = size * px();
		int q = Math.max(12, Math.round(k * 4)), c = fade(color);
		if ((c >>> 24) == 0) return;
		int at = (int) Math.floor((ox + x * sc) * gs * 4 + 0.5f);
		glyph(Face.ICONS.glyph(cp, q, at & 3), at >> 2, Math.round((oy + (y + size) * sc) * gs), c);
	}

	public void iconC(String name, float cx, float cy, float size, int color) { icon(name, cx - size / 2, cy - size / 2, size, color); }

	// ---------------------------------------------------------------- pictures
	/** Part of a texture (0..1) with cut corners. */
	public void image(@Nullable GpuTextureView view, boolean smooth, boolean light, float x, float y, float w, float h, float u0, float v0, float u1, float v1, float cut, int mask, int color) {
		if (view == null || w <= 0 || h <= 0) return;
		float x0 = ox + x * sc, y0 = oy + y * sc, x1 = x0 + w * sc, y1 = y0 + h * sc;
		if (x1 <= cx0 || y1 <= cy0 || x0 >= cx1 || y0 >= cy1) return;
		float hw = (x1 - x0) * gs * 0.5f, hh = (y1 - y0) * gs * 0.5f;
		float l0 = -hw, t0 = -hh, l1 = hw, t1 = hh;
		if (x0 < cx0) { float t = (cx0 - x0) / (x1 - x0); u0 += (u1 - u0) * t; l0 += (l1 - l0) * t; x0 = cx0; }
		if (y0 < cy0) { float t = (cy0 - y0) / (y1 - y0); v0 += (v1 - v0) * t; t0 += (t1 - t0) * t; y0 = cy0; }
		if (x1 > cx1) { float t = (x1 - cx1) / (x1 - x0); u1 -= (u1 - u0) * t; l1 -= (l1 - l0) * t; x1 = cx1; }
		if (y1 > cy1) { float t = (y1 - cy1) / (y1 - y0); v1 -= (v1 - v0) * t; t1 -= (t1 - t0) * t; y1 = cy1; }
		int c = fade(color), box = Batch.pack(s8(hw), s8(hh));
		float par = Math.min(1000, cut * px()) + mask * 1024f;
		TextureSetup tex = TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(smooth ? FilterMode.LINEAR : FilterMode.NEAREST));
		Batch q = batch(light ? Pipes.IMAGE_LIGHT : Pipes.IMAGE, tex);
		q.vertex(x0, y0, c, u0, v0, Batch.pack(s8(l0), s8(t0)), box, par);
		q.vertex(x0, y1, c, u0, v1, Batch.pack(s8(l0), s8(t1)), box, par);
		q.vertex(x1, y1, c, u1, v1, Batch.pack(s8(l1), s8(t1)), box, par);
		q.vertex(x1, y0, c, u1, v0, Batch.pack(s8(l1), s8(t0)), box, par);
	}

	private static int s8(float v) { return Math.max(-32767, Math.min(32767, Math.round(v * 8))); }

	public void image(Identifier id, boolean smooth, float x, float y, float w, float h, float u0, float v0, float u1, float v1, float cut, int mask, int color) {
		//#if MC >= 260401
		var view = Mc.mc().getTextureManager().getTexture(id).textureView();
		//#else
		var view = Mc.mc().getTextureManager().getTexture(id).getTextureView();
		//#endif
		image(view, smooth, false, x, y, w, h, u0, v0, u1, v1, cut, mask, color);
	}

	/** Face and hat layer of a skin. */
	public void head(Identifier skin, float x, float y, float size, float cut) {
		image(skin, false, x, y, size, size, 8 / 64f, 8 / 64f, 16 / 64f, 16 / 64f, cut, GEM, 0xFFFFFFFF);
		image(skin, false, x, y, size, size, 40 / 64f, 8 / 64f, 48 / 64f, 16 / 64f, cut, GEM, 0xFFFFFFFF);
	}

	private static int clock() {
		int ms = (int) (System.nanoTime() / 1_000_000L % 3_600_000L);
		return Batch.pack((ms & 0xFFFF) - 32768, (ms >>> 16) - 32768);
	}

	/** A painted scene that covers the area. {@code lookX, lookY} (-1..1) shift near things against far ones. */
	public void scene(GpuTextureView view, float x, float y, float w, float h, float u0, float v0, float u1, float v1, float lookX, float lookY, float life, int tint) {
		float x0 = ox + x * sc, y0 = oy + y * sc, x1 = x0 + w * sc, y1 = y0 + h * sc;
		TextureSetup tex = TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
		int t = clock(), look = Batch.pack(Math.round(lookX * 32767), Math.round(lookY * 32767)), c = fade(tint);
		Batch q = batch(Pipes.ART, tex);
		q.vertex(x0, y0, c, u0, v0, t, look, life);
		q.vertex(x0, y1, c, u0, v1, t, look, life);
		q.vertex(x1, y1, c, u1, v1, t, look, life);
		q.vertex(x1, y0, c, u1, v0, t, look, life);
	}

	/** Mist and slow light over the whole area, made on the graphics card. */
	public void mist(float x, float y, float w, float h, float strength, int tint) {
		float x0 = ox + x * sc, y0 = oy + y * sc, x1 = x0 + w * sc, y1 = y0 + h * sc;
		int t = clock(), r = Batch.pack(Math.min(32767, Math.round((x1 - x0) * gs)), Math.min(32767, Math.round((y1 - y0) * gs)));
		int c = fade(tint);
		Batch q = batch(Pipes.CAVERN, Atlas.setup());
		q.vertex(x0, y0, c, 0, 0, t, r, strength);
		q.vertex(x0, y1, c, 0, 1, t, r, strength);
		q.vertex(x1, y1, c, 1, 1, t, r, strength);
		q.vertex(x1, y0, c, 1, 0, t, r, strength);
	}

	// ---------------------------------------------------------------- vanilla things
	/** Runs normal game drawing at this place and size, in the right order with everything else. */
	public void vanilla(float x, float y, float k, Runnable draw) {
		flush();
		var pose = raw.pose();
		pose.pushMatrix();
		pose.identity();
		pose.translate(ox + x * sc, oy + y * sc);
		pose.scale(sc * k, sc * k);
		boolean cut = cx0 > 0 || cy0 > 0 || cx1 < raw.guiWidth() || cy1 < raw.guiHeight();
		if (cut) {
			// the scissor follows the pose, so it is set in screen space
			var m = new org.joml.Matrix3x2f(pose);
			pose.identity();
			raw.enableScissor((int) Math.floor(cx0), (int) Math.floor(cy0), (int) Math.ceil(cx1), (int) Math.ceil(cy1));
			pose.set(m);
		}
		draw.run();
		if (cut) raw.disableScissor();
		pose.popMatrix();
	}

	public void item(ItemStack s, float x, float y, float size) { vanilla(x, y, size / 16f, () -> raw.item(s, 0, 0)); }
	public void itemWithCount(ItemStack s, float x, float y, float size) {
		vanilla(x, y, size / 16f, () -> {
			raw.item(s, 0, 0);
			raw.itemDecorations(Mc.font(), s, 0, 0);
		});
	}
}
