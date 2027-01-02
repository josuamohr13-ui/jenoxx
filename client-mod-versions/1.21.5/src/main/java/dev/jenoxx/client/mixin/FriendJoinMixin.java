package dev.jenoxx.client.mixin;

import dev.jenoxx.client.FriendGames;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Eintraege von Freunden treten ueber JenoXx bei (offene Welten laufen ueber eine eigene Verbindung). */
@Mixin(JoinMultiplayerScreen.class)
public abstract class FriendJoinMixin {
	@Inject(method = "join", at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$join(ServerData data, CallbackInfo ci) {
		if (FriendGames.takeJoin(data.ip)) {
			ci.cancel();
		}
	}
}
