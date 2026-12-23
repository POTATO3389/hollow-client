package dev.hollow.mixin;

import dev.hollow.play.Fights;
import dev.hollow.util.Fight;
import dev.hollow.util.Tps;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Listens in on what the server says anyway: hits, totems, deaths and the clock. */
@Mixin(ClientPacketListener.class)
public class PacketMixin {
	@Inject(method = "handleEntityEvent", at = @At("TAIL"))
	private void hollow$event(ClientboundEntityEventPacket p, CallbackInfo ci) {
		var level = dev.hollow.compat.Mc.level();
		Entity e = level == null ? null : p.getEntity(level);
		if (e == null) return;
		if (p.getEventId() == 35) Fight.pop(e);
		if (p.getEventId() == 3) Fight.died(e.getId());
	}

	@Inject(method = "handleDamageEvent", at = @At("TAIL"))
	private void hollow$damage(ClientboundDamageEventPacket p, CallbackInfo ci) { Fight.hurt(p.entityId(), p.sourceCauseId()); }

	@Inject(method = "handleRemoveEntities", at = @At("TAIL"))
	private void hollow$gone(net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket p, CallbackInfo ci) {
		//#if MC >= 260300
		var ids = p.entityIds();
		//#else
		var ids = p.getEntityIds();
		//#endif
		ids.forEach((int id) -> { Fights.CRYSTALS.removed(id); Fight.died(id); });
	}

	@Inject(method = "handleLogin", at = @At("TAIL"))
	private void hollow$hello(net.minecraft.network.protocol.game.ClientboundLoginPacket p, CallbackInfo ci) { Fight.clear(); Tps.clear(); }

	@Inject(method = "handleSetTime", at = @At("TAIL"))
	private void hollow$time(ClientboundSetTimePacket p, CallbackInfo ci) { Tps.clock(p.gameTime()); }
}
