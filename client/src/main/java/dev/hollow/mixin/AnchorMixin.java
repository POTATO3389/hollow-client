package dev.hollow.mixin;

import dev.hollow.play.Fights;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RespawnAnchorBlock.class)
public class AnchorMixin {
	@Inject(method = "useWithoutItem", at = @At("RETURN"))
	private void hollow$used(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> r) {
		if (r.getReturnValue().consumesAction()) Fights.ANCHORS.used(s, level, pos);
	}
}
