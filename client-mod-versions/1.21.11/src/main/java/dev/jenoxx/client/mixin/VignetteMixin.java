package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.jenoxx.client.HudPicture;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** FPS Boost: der dunkle Rand liegt ueber dem ganzen Schirm, auch wenn er am Tag ganz durchsichtig ist. */
@Mixin(Gui.class)
public abstract class VignetteMixin {
	@WrapOperation(method = "renderVignette", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphics;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIII)V"), require = 0)
	private void jenoxx$edge(GuiGraphics g, RenderPipeline p, Identifier tex, int x, int y, float u, float v, int w, int h, int tw, int th, int color, Operation<Void> original) {
		if (!HudPicture.vignette(color)) {
			original.call(g, p, tex, x, y, u, v, w, h, tw, th, color);
		}
	}
}
