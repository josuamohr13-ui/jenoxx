package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.components.Button;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Confirm Disconnect: Aktion eines Knopfes lesen und ersetzen. */
@Mixin(Button.class)
public interface ButtonAccessor {
	@Accessor("onPress")
	Button.OnPress jenoxx$getOnPress();

	@Mutable
	@Accessor("onPress")
	void jenoxx$setOnPress(Button.OnPress onPress);
}
