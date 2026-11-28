package dev.jenoxx.client.mixin;

import com.mojang.authlib.GameProfile;
import dev.jenoxx.client.HostWorld;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/** Welt-Hosting: "Invite only" - nur eingeladene Freunde duerfen beitreten. */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {
	@Inject(method = "canPlayerLogin(Ljava/net/SocketAddress;Lnet/minecraft/server/players/NameAndId;)Lnet/minecraft/network/chat/Component;",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$inviteOnly(SocketAddress address, net.minecraft.server.players.NameAndId profile, CallbackInfoReturnable<Component> cir) {
		Component reason = HostWorld.checkLogin(profile, ((PlayerList) (Object) this).getPlayerCount());
		if (reason != null) {
			cir.setReturnValue(reason);
		}
	}
}
