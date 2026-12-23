package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.hollow.cafe.Story;
import dev.hollow.play.Look;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Free look: the camera turns, the player does not. */
@Mixin(Camera.class)
public class CameraMixin {
	@Shadow private Entity entity;
	@Shadow private boolean detached;
	@Shadow protected void setRotation(float yaw, float pitch) {}
	@Shadow protected void setPosition(double x, double y, double z) {}

	//#if MC >= 260300
	@ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	//#else
	@ModifyExpressionValue(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	//#endif
	private float hollow$yaw(float v) { return Look.FREE.yaw(entity, v); }

	//#if MC >= 260300
	@ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	//#else
	@ModifyExpressionValue(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	//#endif
	private float hollow$pitch(float v) { return Look.FREE.pitch(entity, v); }

	/** A scene of the story: the camera flies its own way and the player stays where they are. */
	//#if MC >= 260300
	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	//#else
	@Inject(method = "setup", at = @At("RETURN"))
	//#endif
	private void hollow$film(CallbackInfo ci) {
		double[] s = Story.spot();
		if (s == null) return;
		setRotation((float) s[3], (float) s[4]);
		setPosition(s[0], s[1], s[2]);
		detached = true;
	}
}
