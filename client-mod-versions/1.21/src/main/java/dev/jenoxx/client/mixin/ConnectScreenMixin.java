package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ServerButton;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Serverwechsel aus dem Spiel heraus: vor dem Verbinden die jetzige Welt oder den Server richtig verlassen. */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
	@Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true)
	private static void jenoxx$leaveFirst(Screen parent, Minecraft mc, ServerAddress address, ServerData data, boolean quickPlay,
			TransferState transfer, CallbackInfo ci) {
		Screen back = transfer == null ? ServerButton.leaveFirst(mc) : null;
		if (back != null && mc.level == null) {
			ci.cancel();
			ConnectScreen.startConnecting(back, mc, address, data, quickPlay, null);
		}
	}
}
