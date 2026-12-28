package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Nick;
import dev.jenoxx.client.Settings;
import dev.jenoxx.client.TabEditor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tab Editor (eigene Tab-Liste) und Nick Name (Namen in der Tab-Liste). */
/** priority 500: unser Abbruch am Anfang laeuft vor dem anderer Tab-Mods, damit die JenoXx-Tab-Liste gewinnt. */
@Mixin(value = PlayerTabOverlay.class, priority = 500)
public abstract class PlayerTabOverlayMixin {
	@Inject(method = "render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$tab(GuiGraphics g, int width, Scoreboard sb, Objective obj, CallbackInfo ci) {
		if (TabEditor.render((PlayerTabOverlay) (Object) this, g, width, sb, obj)) {
			ci.cancel();
		}
	}

	@Inject(method = "getNameForDisplay(Lnet/minecraft/client/multiplayer/PlayerInfo;)Lnet/minecraft/network/chat/Component;",
			at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$nick(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		Component name = dev.jenoxx.client.NameIcon.forTab(cir.getReturnValue(), dev.jenoxx.client.NameIcon.profileName(info));
		if (Settings.NICK.enabled && Settings.NK_TAB.bool()) {
			name = Nick.apply(name);
		}
		name = dev.jenoxx.client.TierTagger.tab(name, dev.jenoxx.client.NameIcon.profileId(info));
		if (name != cir.getReturnValue()) {
			cir.setReturnValue(name);
		}
	}

	/**
	 * Vanilla zeichnet Namen von Zuschauern (Spectator, z. B. in Warte-Lobbys) halb durchsichtig. JenoXx-Namen
	 * (mit Stern) bleiben trotzdem voll hell.
	 */
	@WrapOperation(method = "render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)I"), require = 0)
	private int jenoxx$bright(GuiGraphics g, net.minecraft.client.gui.Font font, Component text, int x, int y, int color, Operation<Integer> original) {
		if ((color >>> 24) != 0xFF && (color >>> 24) != 0 && jenoxx$marked(text)) {
			color = color | 0xFF000000;
		}
		return original.call(g, font, text, x, y, color);
	}

	private static boolean jenoxx$marked(Component text) {
		if (text == null || !Settings.CL_TAB_ICON.bool()) {
			return false;
		}
		String s = text.getString();
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c >= '\ue000' && c <= '\uf8ff') {
				return true;
			}
		}
		return false;
	}
}
