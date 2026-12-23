package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.jenoxx.client.HdScreenshot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;
import java.util.function.Consumer;

/** HD Screenshots: der F2-Screenshot wird bei Bedarf in hoeherer Aufloesung gemacht. */
@Mixin(Minecraft.class)
public abstract class ScreenshotKeyMixin {
	@WrapOperation(method = "handleGlobalKeyPress", require = 0,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Screenshot;grab(Lnet/minecraft/client/Minecraft;Z)V"))
	private void jenoxx$hdScreenshot(Minecraft mc, boolean panorama, Operation<Void> original) {
		if (panorama || !HdScreenshot.grab(() -> original.call(mc, panorama))) {
			original.call(mc, panorama);
		}
	}
}
