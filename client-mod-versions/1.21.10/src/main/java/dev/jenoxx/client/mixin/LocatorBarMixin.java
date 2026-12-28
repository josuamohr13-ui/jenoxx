package dev.jenoxx.client.mixin;

import dev.jenoxx.client.LocatorBar;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.contextualbar.LocatorBarRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Unsere Locator Bar liegt auf der von Minecraft: dort keine zusaetzlichen Punkte zeichnen. */
@Mixin(LocatorBarRenderer.class)
public abstract class LocatorBarMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$ours(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
		if (LocatorBar.covers()) {
			ci.cancel();
		}
	}
}
