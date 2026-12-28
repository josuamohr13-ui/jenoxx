package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Nick;
import dev.jenoxx.client.Settings;
import dev.jenoxx.client.TabEditor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$tab(GuiGraphicsExtractor g, int width, Scoreboard sb, Objective obj, CallbackInfo ci) {
		jenoxx$late.clear();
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
	 * JenoXx-Namen (mit Stern) nicht hier zeichnen, sondern am Ende ganz oben: Vanilla dimmt Zuschauer, und Tab-Mods
	 * (z. B. VanillaHUD von OneClient) legen Hintergruende darueber oder schneiden ab.
	 */
	@WrapOperation(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), require = 0)
	private void jenoxx$bright(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, Component text, int x, int y, int color, Operation<Void> original) {
		if (jenoxx$marked(text) && dev.jenoxx.client.NameIcon.VANILLA_HUD) {
			// VanillaHUD (OneClient) zeichnet die Tab-Liste selbst nach: Name so zeichnen, dass es ihn mitnimmt
			dev.jenoxx.client.NameIcon.drawTabCapturable(g, font, text, x, y, color);
			return;
		}
		if (jenoxx$marked(text)) {
			jenoxx$late.add(new Object[] {new org.joml.Matrix3x2f(g.pose()), font, text, x, y, color | 0xFF000000});
			return;
		}
		original.call(g, font, text, x, y, color);
	}

	private static final java.util.List<Object[]> jenoxx$late = new java.util.ArrayList<>();

	/** Am Ende der Tab-Liste: gemerkte JenoXx-Namen ueber allem anderen zeichnen (voll hell, nicht abgeschnitten). */
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V", at = @At("RETURN"), require = 0)
	private void jenoxx$lateNames(GuiGraphicsExtractor g, int width, Scoreboard sb, Objective obj, CallbackInfo ci) {
		if (jenoxx$late.isEmpty()) {
			return;
		}
		g.nextStratum();
		for (Object[] e : jenoxx$late) {
			g.pose().pushMatrix();
			g.pose().set((org.joml.Matrix3x2f) e[0]);
			g.text((net.minecraft.client.gui.Font) e[1], (Component) e[2], (int) e[3], (int) e[4], (int) e[5]);
			g.pose().popMatrix();
		}
		jenoxx$late.clear();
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
