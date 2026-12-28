package dev.jenoxx.client.mixin;

import dev.jenoxx.client.HudPicture;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** FPS Boost: Vignette und Fadenkreuz brauchen die Welt dahinter und kommen nicht mit ins HUD-Bild. */
@Mixin(Gui.class)
public abstract class HudPartsMixin implements HudPicture.Parts {
	@Shadow
	private void renderCameraOverlays(GuiGraphics g, DeltaTracker delta) {}

	@Shadow
	private void renderCrosshair(GuiGraphics g, DeltaTracker delta) {}

	@Override
	public void jenoxx$overlays(GuiGraphics g, DeltaTracker delta) {
		renderCameraOverlays(g, delta);
	}

	@Override
	public void jenoxx$crosshair(GuiGraphics g, DeltaTracker delta) {
		renderCrosshair(g, delta);
	}

	@Inject(method = {"renderCameraOverlays", "renderCrosshair"}, at = @At("HEAD"), cancellable = true)
	private void jenoxx$notInPicture(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		if (HudPicture.painting()) {
			ci.cancel();
		}
	}
}
