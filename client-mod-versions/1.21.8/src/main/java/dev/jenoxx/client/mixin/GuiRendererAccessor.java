package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** FPS Boost: das HUD-Bild zeichnet mit demselben Werkzeug wie Minecraft. */
@Mixin(GameRenderer.class)
public interface GuiRendererAccessor {
	@Accessor("guiRenderer")
	GuiRenderer jenoxx$guiRenderer();

	@Accessor("fogRenderer")
	FogRenderer jenoxx$fogRenderer();
}
