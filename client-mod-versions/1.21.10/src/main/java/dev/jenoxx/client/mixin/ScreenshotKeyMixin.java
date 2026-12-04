package dev.jenoxx.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.jenoxx.client.HdScreenshot;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.io.File;
import java.util.function.Consumer;

/** HD Screenshots: der F2-Screenshot wird bei Bedarf in hoeherer Aufloesung gemacht. */
@Mixin(KeyboardHandler.class)
public abstract class ScreenshotKeyMixin {
	@WrapOperation(method = "keyPress(JILnet/minecraft/client/input/KeyEvent;)V", require = 0,
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Screenshot;grab(Ljava/io/File;Lcom/mojang/blaze3d/pipeline/RenderTarget;Ljava/util/function/Consumer;)V"))
	private void jenoxx$hdScreenshot(File dir, RenderTarget target, Consumer<Component> msg, Operation<Void> original) {
		if (!HdScreenshot.grab(() -> original.call(dir, target, msg))) {
			original.call(dir, target, msg);
		}
	}
}
