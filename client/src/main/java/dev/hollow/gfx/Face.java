package dev.hollow.gfx;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_Vector;
import org.lwjgl.util.freetype.FreeType;

/**
 * One typeface. Letters are drawn by FreeType at the exact pixel size they appear at (and at quarter-pixel steps), so
 * text is as sharp as on a website at any window size, instead of being stretched like the usual bitmap font.
 */
public final class Face {
	public static final Face DISPLAY = new Face("display"), HEAVY = new Face("heavy"), BODY = new Face("body"), STRONG = new Face("strong"), ICONS = new Face("icons");

	/** A letter inside the shared texture. */
	static final class Glyph {
		int u, v, w, h, left, top;
	}

	private static final Glyph BLANK = new Glyph();
	/** Snap letters to whole pixel rows only, which keeps their shape. Not every LWJGL version has a name for it. */
	private static final int TARGET_LIGHT = 1 << 16;

	final String name;
	private @Nullable FT_Face ft;
	private ByteBuffer memory;
	private boolean failed;
	/** Height of capital letters, as a part of the font size. Layouts line text up by this. */
	public float cap = 0.7f;
	private final float[] advance = new float[0x600];
	private final Int2IntOpenHashMap kern = new Int2IntOpenHashMap();
	private float unit = 1f / 1000f;
	private Long2ObjectOpenHashMap<Glyph> glyphs = new Long2ObjectOpenHashMap<>();
	private int atlasVersion = -1;

	private Face(String name) { this.name = name; }

	private static InputStream open(String file) throws IOException {
		InputStream in = Face.class.getResourceAsStream("/assets/hollowclient/fonts/" + file);
		if (in == null) throw new IOException("Missing font file " + file);
		return in;
	}

	private @Nullable FT_Face face() {
		if (ft != null || failed) return ft;
		try (InputStream in = open(name + ".ttf")) {
			byte[] bytes = in.readAllBytes();
			memory = MemoryUtil.memAlloc(bytes.length);
			memory.put(bytes).flip();
			synchronized (FreeTypeUtil.LIBRARY_LOCK) {
				try (MemoryStack stack = MemoryStack.stackPush()) {
					PointerBuffer p = stack.mallocPointer(1);
					FreeTypeUtil.assertError(FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), memory, 0L, p), "Opening " + name);
					ft = FT_Face.create(p.get(0));
				}
				FreeTypeUtil.assertError(FreeType.FT_Select_Charmap(ft, FreeType.FT_ENCODING_UNICODE), "Reading the character map of " + name);
			}
			unit = 1f / ft.units_per_EM();
			java.util.Arrays.fill(advance, Float.NaN);
			if (this != ICONS) {
				try (BufferedReader r = new BufferedReader(new InputStreamReader(open(name + ".kern"), StandardCharsets.UTF_8))) {
					String[] head = r.readLine().split(" ");
					cap = Integer.parseInt(head[1]) / (float) Integer.parseInt(head[0]);
					for (String l; (l = r.readLine()) != null; ) {
						String[] t = l.split(" ");
						int a = Integer.parseInt(t[0]), v = Integer.parseInt(t[1]);
						for (int i = 2; i < t.length; i++) kern.put(a << 16 | Integer.parseInt(t[i]), v);
					}
				}
			}
		} catch (Exception e) {
			failed = true;
			ft = null;
			dev.hollow.Hollow.LOG.error("Could not load the font {}", name, e);
		}
		return ft;
	}

	public boolean ready() { return face() != null; }

	public boolean has(int cp) {
		FT_Face f = face();
		return f != null && (cp < advance.length && advance[cp] == advance[cp] || FreeType.FT_Get_Char_Index(f, cp) != 0);
	}

	/** True when every letter can be drawn; other scripts fall back to the game's own font. */
	public boolean covers(String s) {
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			if (cp == 0xA7 || !has(cp)) return false;
			i += Character.charCount(cp);
		}
		return true;
	}

	/** Width of one letter at size 1. */
	float advance(int cp) {
		boolean small = cp < advance.length;
		if (small && advance[cp] == advance[cp]) return advance[cp];
		FT_Face f = face();
		if (f == null) return 0.5f;
		float a;
		synchronized (FreeTypeUtil.LIBRARY_LOCK) {
			int err = FreeType.FT_Load_Char(f, cp, FreeType.FT_LOAD_NO_SCALE);
			FT_GlyphSlot slot = f.glyph();
			a = err != 0 || slot == null ? 0.5f : (float) slot.metrics().horiAdvance() * unit;
		}
		if (small) advance[cp] = a;
		return a;
	}

	float kern(int a, int b) {
		return a > 0x7f || b > 0x7f || kern.isEmpty() ? 0f : kern.get(a << 16 | b) * unit;
	}

	public float width(String s, float size) {
		face();
		float w = 0;
		int prev = 0;
		for (int i = 0; i < s.length(); ) {
			int cp = s.codePointAt(i);
			w += advance(cp) + kern(prev, cp);
			prev = cp;
			i += Character.charCount(cp);
		}
		return w * size;
	}

	/** Finds or draws a letter. {@code quarters}: font size in quarter pixels; {@code sub}: quarter-pixel shift 0..3. */
	Glyph glyph(int cp, int quarters, int sub) {
		if (atlasVersion != Atlas.version) {
			glyphs = new Long2ObjectOpenHashMap<>();
			atlasVersion = Atlas.version;
		}
		long key = (long) quarters << 32 | (long) sub << 24 | cp;
		Glyph g = glyphs.get(key);
		if (g == null) {
			g = raster(cp, quarters, sub);
			if (atlasVersion != Atlas.version) { // the atlas was emptied to make room, so older entries are gone
				glyphs = new Long2ObjectOpenHashMap<>();
				atlasVersion = Atlas.version;
			}
			glyphs.put(key, g);
		}
		return g;
	}

	private Glyph raster(int cp, int quarters, int sub) {
		FT_Face f = face();
		if (f == null) return BLANK;
		synchronized (FreeTypeUtil.LIBRARY_LOCK) {
			try (MemoryStack stack = MemoryStack.stackPush()) {
				FreeType.FT_Set_Char_Size(f, 0, quarters * 16L, 72, 72);
				FreeType.FT_Set_Transform(f, null, FreeTypeUtil.setVector(FT_Vector.malloc(stack), sub * 0.25f, 0f));
				int flags = FreeType.FT_LOAD_RENDER | (this == ICONS ? FreeType.FT_LOAD_NO_HINTING : FreeType.FT_LOAD_FORCE_AUTOHINT | TARGET_LIGHT);
				if (FreeType.FT_Load_Char(f, cp, flags) != 0) return BLANK;
				FT_GlyphSlot slot = f.glyph();
				if (slot == null) return BLANK;
				FT_Bitmap bm = slot.bitmap();
				int w = bm.width(), h = bm.rows();
				if (w <= 0 || h <= 0) return BLANK;
				ByteBuffer src = bm.buffer(Math.abs(bm.pitch()) * h);
				if (src == null) return BLANK;
				Glyph g = new Glyph();
				g.w = w;
				g.h = h;
				g.left = slot.bitmap_left();
				g.top = slot.bitmap_top();
				return Atlas.put(g, src, bm.pitch()) ? g : BLANK;
			}
		}
	}
}
