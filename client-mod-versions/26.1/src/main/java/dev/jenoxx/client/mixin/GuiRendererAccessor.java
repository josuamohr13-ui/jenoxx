package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameRenderer.class)
public interface GuiRendererAccessor {
	@Accessor("guiRenderer")
	GuiRenderer jenoxx$guiRenderer();
}
