package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ChatAccess;
import dev.jenoxx.client.ChatFeatures;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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
			"addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V";
	private static final String QUEUE = "addMessageToDisplayQueue(Lnet/minecraft/client/multiplayer/chat/GuiMessage;)V";
	private static final String RENDER = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V";

	@Shadow
	private List<GuiMessage> allMessages;
	@Shadow
	private List<GuiMessage.Line> trimmedMessages;

	@Shadow
	private void refreshTrimmedMessages() {
	}

	@Shadow
	private int chatScrollbarPos;
	@Shadow
	@org.spongepowered.asm.mixin.Final
	private net.minecraft.client.Minecraft minecraft;

	@Shadow
	private double getScale() {
		return 1;
	}

	@Shadow
	private int getLineHeight() {
		return 9;
	}

	@Shadow
	public abstract int getWidth();

	@Shadow
	public abstract int getLinesPerPage();

	@Shadow
	public abstract boolean isChatFocused();

	/** Ab 26.1 gibt es isChatHidden() nicht mehr: Chat-Sichtbarkeit aus den Optionen. */
	private boolean isChatHidden() {
		return minecraft.options.chatVisibility().get() == net.minecraft.world.entity.player.ChatVisiblity.HIDDEN;
	}

	/** Treffer-Test wie bis 1.21.10 (screenToChatX/Y + getMessageLineIndexAt), dort gibt es ihn ab 1.21.11 nicht mehr. */
	@Override
	public int jenoxx$lineAt(double mouseX, double mouseY) {
		if (!isChatFocused() || isChatHidden()) {
			return -1;
		}
		double scale = getScale();
		double x = mouseX / scale - 4.0;
		double y = (minecraft.getWindow().getGuiScaledHeight() - mouseY - 40.0) / (scale * getLineHeight());
		if (x < -4.0 || x > net.minecraft.util.Mth.floor(getWidth() / scale)) {
			return -1;
		}
		int n = Math.min(getLinesPerPage(), trimmedMessages.size());
		if (y >= 0.0 && y < n) {
			int j = net.minecraft.util.Mth.floor(y + chatScrollbarPos);
			if (j >= 0 && j < trimmedMessages.size()) {
				return j;
			}
		}
		return -1;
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
	private void jenoxx$windows(Component message, net.minecraft.network.chat.MessageSignature signature, net.minecraft.client.multiplayer.chat.GuiMessageSource source,
								net.minecraft.client.multiplayer.chat.GuiMessageTag tag, CallbackInfo ci) {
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
			target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"),
			index = 1, require = 0)
	private int jenoxx$wrapWidth(int width) {
		return ChatFeatures.wrapWidth(width);
	}

	@Inject(method = QUEUE, at = @At("RETURN"), require = 0)
	private void jenoxx$queueEnd(GuiMessage message, CallbackInfo ci) {
		ChatFeatures.queueEnd(trimmedMessages);
	}

	@Inject(method = RENDER, at = @At("HEAD"), require = 0)
	private void jenoxx$renderBegin(GuiGraphicsExtractor g, Font font, int tick, int mx, int my, net.minecraft.client.gui.components.ChatComponent.DisplayMode mode, boolean insertions, CallbackInfo ci) {
		ChatFeatures.smoothBegin(g);
	}

	@Inject(method = RENDER, at = @At("RETURN"), require = 0)
	private void jenoxx$renderEnd(GuiGraphicsExtractor g, Font font, int tick, int mx, int my, net.minecraft.client.gui.components.ChatComponent.DisplayMode mode, boolean insertions, CallbackInfo ci) {
		ChatFeatures.smoothEnd(g);
	}
}
