package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Hooks;
import dev.jenoxx.client.Waypoints;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Waypoints: Klick auf das gruene "Add" im Chat fuegt den Waypoint direkt hinzu (ohne etwas an den Server zu senden). */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	// ---- Clear Background ----

	@Inject(method = "extractTransparentBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"),
			cancellable = true, require = 0)
	private void jenoxx$clearInventoryBg(net.minecraft.client.gui.GuiGraphicsExtractor g, CallbackInfo ci) {
		if (dev.jenoxx.client.ClearBackground.inventory((Screen) (Object) this, g)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractBlurredBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$noBlur(net.minecraft.client.gui.GuiGraphicsExtractor g, CallbackInfo ci) {
		if (dev.jenoxx.client.ClearBackground.noBlur((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"),
			cancellable = true, require = 0)
	private void jenoxx$clearMenuBg(net.minecraft.client.gui.GuiGraphicsExtractor g, CallbackInfo ci) {
		if (dev.jenoxx.client.ClearBackground.menu((Screen) (Object) this, g)) {
			ci.cancel();
		}
	}
}
