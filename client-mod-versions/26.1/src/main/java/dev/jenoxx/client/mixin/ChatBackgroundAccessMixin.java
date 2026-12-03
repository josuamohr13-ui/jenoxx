package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ChatFeatures;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Final;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chat Heads ab 1.21.11: Chat-Zeilen werden ueber diese Zeichen-Klasse ausgegeben. Kopf zeichnen und Text einruecken. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess")
public abstract class ChatBackgroundAccessMixin {
	private static final String HANDLE = "handleMessage(IFLnet/minecraft/util/FormattedCharSequence;)Z";

	@Shadow
	@Final
	private GuiGraphicsExtractor graphics;

	@Inject(method = HANDLE, at = @At("HEAD"), require = 0)
	private void jenoxx$head(int y, float opacity, FormattedCharSequence seq, CallbackInfoReturnable<Boolean> cir) {
		ChatFeatures.drawHead(graphics, seq, y, opacity);
	}

	@WrapOperation(method = HANDLE, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/ActiveTextCollector;accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/client/gui/ActiveTextCollector$Parameters;Lnet/minecraft/util/FormattedCharSequence;)V"),
			require = 0)
	private void jenoxx$indent(ActiveTextCollector out, TextAlignment align, int x, int y, ActiveTextCollector.Parameters p,
							   FormattedCharSequence seq, Operation<Void> original) {
		original.call(out, align, x + ChatFeatures.indent(seq), y, p, seq);
	}
}
