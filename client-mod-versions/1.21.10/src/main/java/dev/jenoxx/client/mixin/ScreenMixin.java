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
	@Inject(method = "handleComponentClicked(Lnet/minecraft/network/chat/Style;)Z", at = @At("HEAD"),
			cancellable = true, require = 0)
	private void jenoxx$chatClick(Style style, CallbackInfoReturnable<Boolean> cir) {
		Hooks.chatClick = true;
		if (style == null) {
			return;
		}
		ClickEvent click = style.getClickEvent();
		if (click instanceof ClickEvent.RunCommand run && (Waypoints.handleCommand(run.command())
				|| dev.jenoxx.client.HostWorld.handleCommand(run.command()))) {
			cir.setReturnValue(true);
		}
	}

	// ---- Clear Background ----

	@Inject(method = "renderTransparentBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"),
			cancellable = true, require = 0)
	private void jenoxx$clearInventoryBg(net.minecraft.client.gui.GuiGraphics g, CallbackInfo ci) {
		if (dev.jenoxx.client.ClearBackground.inventory((Screen) (Object) this, g)) {
			ci.cancel();
		}
	}

	@Inject(method = "renderBlurredBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$noBlur(net.minecraft.client.gui.GuiGraphics g, CallbackInfo ci) {
		if (dev.jenoxx.client.ClearBackground.noBlur((Screen) (Object) this)) {
			ci.cancel();
		}
	}

	@Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"),
			cancellable = true, require = 0)
	private void jenoxx$clearMenuBg(net.minecraft.client.gui.GuiGraphics g, CallbackInfo ci) {
		if (dev.jenoxx.client.ClearBackground.menu((Screen) (Object) this, g)) {
			ci.cancel();
		}
	}
}
