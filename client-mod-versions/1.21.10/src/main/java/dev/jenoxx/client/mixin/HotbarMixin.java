package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.jenoxx.client.SmoothHotbar;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Smooth Hotbar: Der Rahmen um den gewaehlten Platz gleitet. */
@Mixin(Gui.class)
public abstract class HotbarMixin {
	@WrapOperation(method = "renderItemHotbar(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIII)V"),
			require = 0)
	private void jenoxx$select(GuiGraphics g, RenderPipeline type, ResourceLocation sprite, int x, int y, int w, int h, Operation<Void> original) {
		if (!SmoothHotbar.draw(g, sprite.getPath(), x, () -> original.call(g, type, sprite, x, y, w, h))) {
			original.call(g, type, sprite, x, y, w, h);
		}
	}
}
