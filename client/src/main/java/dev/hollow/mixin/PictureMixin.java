package dev.hollow.mixin;

import dev.hollow.ui.Skin;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TextureContents.class)
public class PictureMixin {
	@Inject(method = "load", at = @At("RETURN"))
	//#if MC >= 260401
	private static void hollow$loaded(net.minecraft.server.packs.resources.ResourceProvider from, Identifier id, CallbackInfoReturnable<TextureContents> r) { Skin.loaded(id, r.getReturnValue().image()); }
	//#else
	private static void hollow$loaded(ResourceManager from, Identifier id, CallbackInfoReturnable<TextureContents> r) { Skin.loaded(id, r.getReturnValue().image()); }
	//#endif
}
