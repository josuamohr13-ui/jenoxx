package dev.jenoxx.client.mixin;

import dev.jenoxx.client.FriendGames;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/** Nach den eigenen Servern stehen die Server und Welten, auf denen gerade Freunde spielen. */
@Mixin(ServerSelectionList.class)
public abstract class FriendEntriesMixin implements FriendGames.Entries {
	@Shadow
	@Final
	private JoinMultiplayerScreen screen;
	@Shadow
	@Final
	private List<ServerSelectionList.OnlineServerEntry> onlineServers;

	@Shadow
	private void refreshEntries() {}

	@SuppressWarnings({"unchecked", "rawtypes"})
	@Redirect(method = "refreshEntries", require = 0, at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V", ordinal = 0))
	private void jenoxx$friends(List all, java.util.function.Consumer add) {
		((ServerSelectionList) (Object) this).children().addAll(FriendGames.withFriends(screen, (List) onlineServers));
	}

	@Override
	public void jenoxx$refresh() {
		ServerSelectionList self = (ServerSelectionList) (Object) this;
		var was = self.getSelected();
		refreshEntries();
		if (was != null && self.getSelected() == null && self.children().contains(was)) {
			self.setSelected(was);
		}
	}
}
