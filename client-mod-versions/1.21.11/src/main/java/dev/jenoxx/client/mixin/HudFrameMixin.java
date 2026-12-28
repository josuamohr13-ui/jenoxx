package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jenoxx.client.HudPicture;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** FPS Boost: das HUD als Bild. */
@Mixin(GameRenderer.class)
public abstract class HudFrameMixin {
	@WrapOperation(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"), require = 0)
	private void jenoxx$hudPicture(Gui gui, GuiGraphics g, DeltaTracker delta, Operation<Void> original) {
		HudPicture.frame(gui, g, delta, () -> original.call(gui, g, delta));
	}
}
