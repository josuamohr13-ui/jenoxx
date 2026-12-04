package dev.jenoxx.client.mixin;

import dev.jenoxx.client.NameIcon;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tab-Liste: Zuschauer werden mit 0x90FFFFFF (halb durchsichtig) gezeichnet - von Vanilla und auch von Tab-Mods wie
 * OverflowAnimations ("Legacy Tab List", OneClient), die die ganze Liste selbst malen. Text mit dem JenoXx-Stern
 * bekommt hier wieder volle Deckkraft, egal wer ihn zeichnet.
 */
@Mixin(GuiGraphics.class)
public abstract class TextAlphaMixin {
	@Shadow
	public abstract int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow);

	@Inject(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$fullAlpha(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow, CallbackInfoReturnable<Integer> ci) {
		if ((color >>> 24) == 0x90 && NameIcon.hasIcon(text)) {
			ci.setReturnValue(drawString(font, text, x, y, color | 0xFF000000, shadow));
		}
	}
}
