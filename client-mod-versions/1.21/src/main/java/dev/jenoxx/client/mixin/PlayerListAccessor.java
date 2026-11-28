package dev.jenoxx.client.mixin;

import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Welt-Hosting: Anzahl der Plaetze (2-15) setzen. */
@Mixin(PlayerList.class)
public interface PlayerListAccessor {
	@Mutable
	@Accessor("maxPlayers")
	void jenoxx$setMaxPlayers(int max);
}
