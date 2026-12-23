package dev.jenoxx.client.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.RemoteFriendListUpdateHandler;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

/** Konto-Wechsel im Spiel: das angemeldete Konto und alles, was daran haengt. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Mutable
	@Accessor("user")
	void jenoxx$user(User user);

	@Mutable
	@Accessor("userApiService")
	void jenoxx$userApiService(UserApiService service);

	@Mutable
	@Accessor("profileKeyPairManager")
	void jenoxx$profileKeyPairManager(ProfileKeyPairManager manager);

	@Accessor("remoteFriendListUpdateHandler")
	RemoteFriendListUpdateHandler jenoxx$friendUpdates();

	@Mutable
	@Accessor("remoteFriendListUpdateHandler")
	void jenoxx$friendUpdates(RemoteFriendListUpdateHandler handler);

	@Mutable
	@Accessor("playerSocialManager")
	void jenoxx$playerSocialManager(PlayerSocialManager manager);

	@Mutable
	@Accessor("profileFuture")
	void jenoxx$profileFuture(CompletableFuture<ProfileResult> profile);
}
