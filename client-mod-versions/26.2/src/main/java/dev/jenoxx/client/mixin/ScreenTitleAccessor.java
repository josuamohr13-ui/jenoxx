package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** JenoXx-Pausemenue: den Titel "Game Menu" ausblenden (das Menue zeichnet seinen eigenen Kopf). */
@Mixin(Screen.class)
public interface ScreenTitleAccessor {
	@Mutable
	@Accessor("title")
	void jenoxx$setTitle(Component title);
}
