package dev.hollow.mixin;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.hollow.play.Look;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//#if MC >= 260401
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import org.spongepowered.asm.mixin.Mutable;
//#else
import net.minecraft.client.renderer.texture.DynamicTexture;
//#endif

/** Repaints the small texture that holds the hurt colour whenever the player picks another one. */
@Mixin(OverlayTexture.class)
public class OverlayMixin {
	//#if MC >= 260401
	@Shadow @Final @Mutable private GpuTextureView textureView;

	/** The game paints it once and closes it, so there is a new one for each colour. */
	@Inject(method = "getTextureView", at = @At("HEAD"))
	private void hollow$color(CallbackInfoReturnable<GpuTextureView> ci) {
		if (!Look.HURT.changed()) return;
		int c = Look.HURT.argb();
		var device = RenderSystem.getDevice();
		var fresh = device.createTexture(() -> "Hollow hurt colour", 5, GpuFormat.RGBA8_UNORM, 16, 16, 1, 1);
		GpuTextureView old = textureView;
		textureView = device.createTextureView(fresh);
		try (NativeImage px = new NativeImage(16, 16, false)) {
			for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) px.setPixel(x, y, y < 8 ? c : (int) ((1 - x / 15f * 0.75f) * 255) << 24 | 0xFFFFFF);
			px.writeToGpuTexture(device.createCommandEncoder(), fresh);
		}
		fresh.close();
		old.close();
	}
	//#else
	@Shadow @Final private DynamicTexture texture;

	@Inject(method = "getTextureView", at = @At("HEAD"))
	private void hollow$color(CallbackInfoReturnable<GpuTextureView> ci) {
		var px = texture.getPixels();
		if (px == null || !Look.HURT.changed()) return;
		int c = Look.HURT.argb();
		for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) px.setPixel(x, y, c);
		texture.upload();
	}
	//#endif
}
