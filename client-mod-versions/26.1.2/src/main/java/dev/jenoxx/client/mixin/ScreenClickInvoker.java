package dev.jenoxx.client.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Klick auf einen Text so ausfuehren, wie Minecraft es im Spiel tut (fuer die eigenen Chat-Fenster). */
@Mixin(Screen.class)
public interface ScreenClickInvoker {
	@Invoker("defaultHandleGameClickEvent")
	static void jenoxx$click(ClickEvent event, Minecraft mc, Screen screen) {
		throw new AssertionError();
	}
}
