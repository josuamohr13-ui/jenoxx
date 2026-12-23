package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ChatAccess;
import dev.jenoxx.client.ChatFeatures;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Chat-Modul: Stapeln, Koepfe, sanfte Animation und Treffer-Test fuer das Rechtsklick-Menue. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin implements ChatAccess {
	private static final String ADD =
			"addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V";
	private static final String QUEUE = "addMessageToDisplayQueue(Lnet/minecraft/client/GuiMessage;)V";
	private static final String RENDER = "render(Lnet/minecraft/client/gui/GuiGraphics;IIIZ)V";

	@Shadow
	private List<GuiMessage> allMessages;
	@Shadow
	private List<GuiMessage.Line> trimmedMessages;

	@Shadow
	private void refreshTrimmedMessages() {
	}

	@Invoker("getMessageLineIndexAt")
	public abstract int jenoxx$lineAtChat(double chatX, double chatY);

	@Invoker("screenToChatX")
	public abstract double jenoxx$toChatX(double x);

	@Invoker("screenToChatY")
	public abstract double jenoxx$toChatY(double y);

	@Override
	public int jenoxx$lineAt(double mouseX, double mouseY) {
		return jenoxx$lineAtChat(jenoxx$toChatX(mouseX), jenoxx$toChatY(mouseY));
	}

	@Override
	public List<GuiMessage> jenoxx$messages() {
		return allMessages;
	}

	@Override
	public List<GuiMessage.Line> jenoxx$lines() {
		return trimmedMessages;
	}

	/** Chat-Fenster: Nachricht einsortieren; auf Wunsch erscheint sie dann nur noch dort. */
	@Inject(method = ADD, at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$windows(Component message, net.minecraft.network.chat.MessageSignature signature, net.minecraft.client.GuiMessageTag tag, CallbackInfo ci) {
		if (dev.jenoxx.client.ChatWindows.onMessage(message)) {
			ci.cancel();
		}
	}

	@ModifyVariable(method = ADD, at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private Component jenoxx$prepare(Component message) {
		Component m = dev.jenoxx.client.Settings.NK_CHAT.bool() ? dev.jenoxx.client.Nick.apply(message) : message;
		return ChatFeatures.prepare(m, allMessages, this::refreshTrimmedMessages);
	}

	@Inject(method = QUEUE, at = @At("HEAD"), require = 0)
	private void jenoxx$queueBegin(GuiMessage message, CallbackInfo ci) {
		ChatFeatures.queueBegin(message, trimmedMessages.size());
	}

	@ModifyArg(method = QUEUE, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"),
			index = 1, require = 0)
	private int jenoxx$wrapWidth(int width) {
		return ChatFeatures.wrapWidth(width);
	}

	@Inject(method = QUEUE, at = @At("RETURN"), require = 0)
	private void jenoxx$queueEnd(GuiMessage message, CallbackInfo ci) {
		ChatFeatures.queueEnd(trimmedMessages);
	}

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void jenoxx$renderBegin(GuiGraphics g, int tick, int mx, int my, boolean focused, CallbackInfo ci) {
		ChatFeatures.smoothBegin(g);
	}

	@Inject(method = RENDER, at = @At("RETURN"), require = 0)
	private void jenoxx$renderEnd(GuiGraphics g, int tick, int mx, int my, boolean focused, CallbackInfo ci) {
		ChatFeatures.smoothEnd(g);
	}

	/** Ab 1.21.6 zeichnet ChatComponent.render die Zeilen in einem Lambda (Name aus den Intermediary-Mappings). */
	@WrapOperation(method = "method_71991(ILnet/minecraft/client/gui/GuiGraphics;FIIILnet/minecraft/client/GuiMessage$Line;IF)V",
			at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;III)V"),
			require = 0)
	private void jenoxx$draw(GuiGraphics g, Font font, FormattedCharSequence seq, int x, int y, int color, Operation<Void> original) {
		ChatFeatures.op = original;
		try {
			ChatFeatures.drawLine(g, font, seq, x, y, color);
		} finally {
			ChatFeatures.op = null;
		}
	}
}
