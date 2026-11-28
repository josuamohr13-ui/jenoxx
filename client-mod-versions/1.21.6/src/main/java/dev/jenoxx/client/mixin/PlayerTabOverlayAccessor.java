package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Tab Editor: Kopf- und Fusszeile der Tab-Liste. */
@Mixin(PlayerTabOverlay.class)
public interface PlayerTabOverlayAccessor {
	@Accessor("header")
	Component jenoxx$header();

	@Accessor("footer")
	Component jenoxx$footer();
}
