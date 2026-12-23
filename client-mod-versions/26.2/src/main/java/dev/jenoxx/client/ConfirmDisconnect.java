package dev.jenoxx.client;

import dev.jenoxx.client.mixin.ButtonAccessor;
import dev.jenoxx.client.mixin.PauseScreenAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Confirm Disconnect: "Save and Quit to Title" / "Disconnect" im Pausemenue braucht einen zweiten Klick.
 * Nach dem ersten Klick steht "Now" (optional rot) davor; erst der zweite Klick verlaesst die Welt.
 */
public final class ConfirmDisconnect {
	private ConfirmDisconnect() {}

	/** Von ScreenEvents.AFTER_INIT: Knopf des Pausemenues umhaengen. */
	public static void onScreen(Screen screen) {
		if (!Settings.CONFIRM_DC.enabled || !(screen instanceof PauseScreen ps)) {
			return;
		}
		boolean own = net.minecraft.client.Minecraft.getInstance().hasSingleplayerServer();
		if (Settings.CD_WHERE.get() == 1 && own || Settings.CD_WHERE.get() == 2 && !own) {
			return;
		}
		Button b = ((PauseScreenAccessor) ps).jenoxx$disconnectButton();
		if (b == null) {
			return;
		}
		ButtonAccessor acc = (ButtonAccessor) b;
		Button.OnPress original = acc.jenoxx$getOnPress();
		Component label = b.getMessage();
		long[] armed = {0}; // Zeit des ersten Klicks
		acc.jenoxx$setOnPress(btn -> {
			long now0 = System.currentTimeMillis();
			int secs = Settings.CD_TIME.get();
			if (armed[0] > 0 && (secs == 0 || now0 - armed[0] < secs * 1000L)) {
				original.onPress(btn);
				return;
			}
			armed[0] = now0;
			Component now = Settings.CD_RED.bool()
					? Component.literal("Now ").withStyle(ChatFormatting.RED)
					: Component.literal("Now ");
			btn.setMessage(Component.empty().append(now).append(label));
		});
	}
}
