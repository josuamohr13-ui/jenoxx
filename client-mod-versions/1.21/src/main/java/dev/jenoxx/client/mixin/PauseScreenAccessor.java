package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Confirm Disconnect: der "Save and Quit to Title" / "Disconnect"-Knopf. */
@Mixin(PauseScreen.class)
public interface PauseScreenAccessor {
	@Accessor("disconnectButton")
	Button jenoxx$disconnectButton();
}
