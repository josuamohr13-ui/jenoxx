package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ShieldStatus;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shield Status (1.21.2/1.21.3, 3. Person): Schild im Render-State durch die eingefaerbte Kopie ersetzen. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerShieldStateMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;F)V",
			at = @At("TAIL"))
	private void jx$shield(AbstractClientPlayer player, PlayerRenderState state, float pt, CallbackInfo ci) {
		int r = ShieldStatus.tintColor(player, state.rightHandItem, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
		if (r != 0) {
			state.rightHandItem = ShieldStatus.tinted(state.rightHandItem, r);
		}
		int l = ShieldStatus.tintColor(player, state.leftHandItem, ItemDisplayContext.THIRD_PERSON_LEFT_HAND);
		if (l != 0) {
			state.leftHandItem = ShieldStatus.tinted(state.leftHandItem, l);
		}
	}
}
