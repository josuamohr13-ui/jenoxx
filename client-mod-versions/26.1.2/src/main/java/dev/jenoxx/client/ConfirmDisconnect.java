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
		Button b = ((PauseScreenAccessor) ps).jenoxx$disconnectButton();
		if (b == null) {
			return;
		}
		ButtonAccessor acc = (ButtonAccessor) b;
		Button.OnPress original = acc.jenoxx$getOnPress();
		Component label = b.getMessage();
		boolean[] armed = {false};
		acc.jenoxx$setOnPress(btn -> {
			if (armed[0]) {
				original.onPress(btn);
				return;
			}
			armed[0] = true;
			Component now = Settings.CD_RED.bool()
					? Component.literal("Now ").withStyle(ChatFormatting.RED)
					: Component.literal("Now ");
			btn.setMessage(Component.empty().append(now).append(label));
		});
	}
}
