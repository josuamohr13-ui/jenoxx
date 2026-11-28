package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Hooks;
import dev.jenoxx.client.Waypoints;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Waypoints/Welt-Hosting: Klick auf die Links im Chat direkt ausfuehren (ab 1.21.11 in ChatScreen statt Screen). */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
	@Inject(method = "handleComponentClicked(Lnet/minecraft/network/chat/Style;Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$chatClick(Style style, boolean insertion, CallbackInfoReturnable<Boolean> cir) {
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
}
