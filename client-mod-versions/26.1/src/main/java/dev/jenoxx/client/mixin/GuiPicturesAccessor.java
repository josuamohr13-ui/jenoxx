package dev.jenoxx.client.mixin;

import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

@Mixin(GuiRenderer.class)
public interface GuiPicturesAccessor {
	@Accessor("pictureInPictureRenderers")
	Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> jenoxx$pictures();

	@Mutable
	@Accessor("pictureInPictureRenderers")
	void jenoxx$pictures(Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> map);
}
