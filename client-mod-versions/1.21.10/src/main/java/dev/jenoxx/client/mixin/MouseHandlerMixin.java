package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import dev.jenoxx.client.Hooks;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Zoom-Mausrad und Freelook-Mausbewegung. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	/** CPS: jeder Mausklick wird direkt beim Ereignis gezaehlt. */
	@Inject(method = "onButton(JLnet/minecraft/client/input/MouseButtonInfo;I)V", at = @At("HEAD"), require = 0)
	private void jenoxx$press(long window, net.minecraft.client.input.MouseButtonInfo info, int action, CallbackInfo ci) {
		if (action == 1) {
			dev.jenoxx.client.Clicks.press(info.button());
		}
	}

	@Inject(method = "onScroll(JDD)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$scroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
		Hooks.scroll = true;
		if (Features.handleScroll(yOffset)) {
			ci.cancel();
		}
	}

	/** Freelook: die Mausbewegung geht an die Kamera statt an den Spieler (Kopf und Koerper bleiben still). */
	@Redirect(method = "turnPlayer(D)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"), require = 0)
	private void jenoxx$turn(LocalPlayer player, double yRot, double xRot) {
		Hooks.freelook = true;
		if (Features.freelookOn) {
			Features.freelookTurn(yRot, xRot);
		} else {
			player.turn(yRot, xRot);
		}
	}
}
