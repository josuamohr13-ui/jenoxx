package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShieldStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shield Status: erkennt, wenn das Schild eines anderen Spielers von einer Axt ausgeschaltet wird. */
@Mixin(ClientPacketListener.class)
public abstract class ShieldEventsMixin {
	@Inject(method = "handleEntityEvent", at = @At("TAIL"))
	private void jx$shieldEvent(ClientboundEntityEventPacket packet, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (packet.getEventId() == 30 && mc.level != null) {
			ShieldStatus.markDisabled(packet.getEntity(mc.level));
		}
	}

	@Inject(method = "handleSoundEvent", at = @At("TAIL"))
	private void jx$shieldSound(ClientboundSoundPacket packet, CallbackInfo ci) {
		ShieldStatus.onSound(packet.getSound(), packet.getX(), packet.getY(), packet.getZ());
	}
}
