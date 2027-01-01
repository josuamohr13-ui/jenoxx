package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jenoxx.client.HudPicture;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.MappableRingBuffer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** FPS Boost: hat Minecraft in diesem Bild nichts vom HUD gezeichnet, muss es dafuer auch keine Speicher weiterdrehen (das wartet auf die Grafikkarte). */
@Mixin(GuiRenderer.class)
public abstract class HudIdleMixin {
	@Shadow
	@Final
	private List<?> draws;

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MappableRingBuffer;rotate()V"), require = 0)
	private void jenoxx$idle(MappableRingBuffer b, Operation<Void> original) {
		if (!HudPicture.direct || !draws.isEmpty()) {
			original.call(b);
		}
	}
}
