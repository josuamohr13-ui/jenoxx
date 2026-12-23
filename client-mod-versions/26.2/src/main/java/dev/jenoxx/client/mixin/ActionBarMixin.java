package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ActionBarHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Action Bar: die Meldung ueber der Hotbar zeichnet JenoXx selbst (Position, Groesse, Stil, Dauer). */
@Mixin(Hud.class)
public abstract class ActionBarMixin {
	@Shadow private Component overlayMessageString;
	@Shadow private int overlayMessageTime;
	@Shadow private boolean animateOverlayMessageColor;

	@Inject(method = "extractOverlayMessage", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$actionBar(net.minecraft.client.gui.GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
		if (ActionBarHud.capture(overlayMessageString, overlayMessageTime, animateOverlayMessageColor,
				delta.getGameTimeDeltaPartialTick(false))) {
			ci.cancel();
		}
	}

	@Inject(method = "setOverlayMessage", at = @At("TAIL"), require = 0)
	private void jenoxx$actionBarTime(Component message, boolean animate, CallbackInfo ci) {
		overlayMessageTime = ActionBarHud.showTicks(overlayMessageTime);
	}
}
