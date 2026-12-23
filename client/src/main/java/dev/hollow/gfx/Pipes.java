package dev.hollow.gfx;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
//#if MC >= 260300
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
//#else
import com.mojang.blaze3d.vertex.VertexFormatElement;
//#endif

/** The few GPU programs the whole interface is drawn with. */
public final class Pipes {
	private Pipes() {}

	/** Everything the UI needs per corner: place, colour, uv, two packed short pairs and one free float. */
	static final VertexFormat FORMAT =
		//#if MC >= 260300
		VertexFormat.builder(0)
			.addAttribute("Position", GpuFormat.RGB32_FLOAT)
			.addAttribute("Color", GpuFormat.RGBA8_UNORM)
			.addAttribute("UV0", GpuFormat.RG32_FLOAT)
			.addAttribute("UV1", GpuFormat.RG16_SINT)
			.addAttribute("UV2", GpuFormat.RG16_SINT)
			.addAttribute("LineWidth", GpuFormat.R32_FLOAT)
			.build();
		//#else
		VertexFormat.builder()
			.add("Position", VertexFormatElement.POSITION)
			.add("Color", VertexFormatElement.COLOR)
			.add("UV0", VertexFormatElement.UV0)
			.add("UV1", VertexFormatElement.UV1)
			.add("UV2", VertexFormatElement.UV2)
			.add("LineWidth", VertexFormatElement.LINE_WIDTH)
			.build();
		//#endif

	/** Shapes and text in one program, so a whole screen is usually a single draw call. */
	static final RenderPipeline SHAPE = make("shape", BlendFunction.TRANSLUCENT);
	/** Same, but light adds up: glows, sparkles, crystals. */
	static final RenderPipeline LIGHT = make("shape", BlendFunction.LIGHTNING, "light");
	static final RenderPipeline IMAGE = make("image", BlendFunction.TRANSLUCENT);
	static final RenderPipeline IMAGE_LIGHT = make("image", BlendFunction.LIGHTNING, "image_light");
	/** The living background: slow light through the cavern, drawn fully on the GPU. */
	static final RenderPipeline CAVERN = make("cavern", BlendFunction.TRANSLUCENT);
	/** The painted cavern, with depth, candle flicker and moving light. */
	static final RenderPipeline ART = make("art", BlendFunction.TRANSLUCENT);

	private static RenderPipeline make(String shader, BlendFunction blend) { return make(shader, blend, shader); }

	private static RenderPipeline make(String shader, BlendFunction blend, String name) {
		Identifier sh = Identifier.fromNamespaceAndPath("hollowclient", "core/" + shader);
		//#if MC >= 260401
		return RenderPipeline.of(() -> RealPipeline.builder(RealPipelines.GLOBALS_SNIPPET)
			.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.PROJECTION)
			.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.DYNAMIC_TRANSFORMS)
			.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.SAMPLER0)
			.withLocation(Identifier.fromNamespaceAndPath("hollowclient", "pipeline/" + name))
			.withVertexShader(sh)
			.withFragmentShader(sh)
			.withCull(false)
			.withColorTargetState(new ColorTargetState(blend))
			.withVertexBinding(0, FORMAT)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			.build());
		//#else
		return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET)
			.withLocation(Identifier.fromNamespaceAndPath("hollowclient", "pipeline/" + name))
			.withVertexShader(sh)
			.withFragmentShader(sh)
			.withCull(false)
			//#if MC >= 260300
			.withColorTargetState(new ColorTargetState(blend))
			.withVertexBinding(0, FORMAT)
			.withPrimitiveTopology(PrimitiveTopology.QUADS)
			//#else
			.withBlend(blend)
			.withVertexFormat(FORMAT, VertexFormat.Mode.QUADS)
			//#endif
			.build());
		//#endif
	}

	public static void init() {}

	private static @Nullable String source(Identifier id, ShaderType type) {
		//#if MC >= 260401
		String file = "/assets/" + id.getNamespace() + "/shaders/" + id.getPath() + type.getExtension();
		//#else
		String file = "/assets/" + id.getNamespace() + "/" + type.idConverter().idToFile(id).getPath();
		//#endif
		try (var in = Pipes.class.getResourceAsStream(file)) {
			return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			return null;
		}
	}

	//#if MC >= 260300
	/** Lets the programs for the loading screen be found before the game has looked through any files. */
	public static ShaderSource early(ShaderSource game) {
		return new ShaderSource() {
			@Override public @Nullable String getShader(Identifier id, ShaderType type) { return id.getNamespace().equals("hollowclient") ? source(id, type) : game.getShader(id, type); }
			@Override public ShaderSource.@Nullable CachedIncludeSource getInclude(Identifier id) { return game.getInclude(id); }
			@Override public void close() { game.close(); }
		};
	}
	//#else
	/** Builds the programs for the loading screen before the game has looked through any files. */
	public static void early() {
		var device = com.mojang.blaze3d.systems.RenderSystem.getDevice();
		device.precompilePipeline(SHAPE, Pipes::source);
		device.precompilePipeline(LIGHT, Pipes::source);
	}
	//#endif
}
