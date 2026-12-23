package dev.hollow.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.hollow.compat.Mc;
import dev.hollow.play.Streamer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The name above your own head. */
@Mixin(Player.class)
public class AliasMixin {
	@ModifyReturnValue(method = "getDisplayName", at = @At("RETURN"))
	private Component hollow$name(Component c) { return (Object) this == Mc.player() ? Streamer.clean(c) : c; }
}
