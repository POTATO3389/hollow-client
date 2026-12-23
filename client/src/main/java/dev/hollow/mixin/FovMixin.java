package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.play.Look;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

//#if MC >= 260300
@Mixin(net.minecraft.client.Camera.class)
//#else
@Mixin(net.minecraft.client.renderer.GameRenderer.class)
//#endif
public class FovMixin {
	//#if MC >= 260300
	@ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float hollow$zoom(float fov) { return Look.ZOOM.fov(fov); }
	//#else
	@ModifyReturnValue(method = "getFov", at = @At("RETURN"))
	private float hollow$zoom(float fov, net.minecraft.client.Camera c, float partial, boolean world) { return world ? Look.ZOOM.fov(fov) : fov; }
	//#endif
}
