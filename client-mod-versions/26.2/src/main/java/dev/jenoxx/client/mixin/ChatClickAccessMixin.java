package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ChatFeatures;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.util.FormattedCharSequence;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Chat Heads ab 1.21.11: Klick-Erkennung mit derselben Einrueckung wie beim Zeichnen. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$ClickableTextOnlyGraphicsAccess")
public abstract class ChatClickAccessMixin {
	@WrapOperation(method = "handleMessage(IFLnet/minecraft/util/FormattedCharSequence;)Z", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/ActiveTextCollector;accept(Lnet/minecraft/client/gui/TextAlignment;IILnet/minecraft/util/FormattedCharSequence;)V"),
			require = 0)
	private void jenoxx$indent(ActiveTextCollector out, TextAlignment align, int x, int y, FormattedCharSequence seq, Operation<Void> original) {
		original.call(out, align, x + ChatFeatures.indent(seq), y, seq);
	}
}
