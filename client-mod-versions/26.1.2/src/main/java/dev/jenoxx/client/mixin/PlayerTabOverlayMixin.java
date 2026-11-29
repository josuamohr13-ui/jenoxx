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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tab Editor (eigene Tab-Liste) und Nick Name (Namen in der Tab-Liste). */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$tab(GuiGraphicsExtractor g, int width, Scoreboard sb, Objective obj, CallbackInfo ci) {
		if (TabEditor.render((PlayerTabOverlay) (Object) this, g, width, sb, obj)) {
			ci.cancel();
		}
	}

	@Inject(method = "getNameForDisplay(Lnet/minecraft/client/multiplayer/PlayerInfo;)Lnet/minecraft/network/chat/Component;",
			at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$nick(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
		if (Settings.NICK.enabled && Settings.NK_TAB.bool()) {
			cir.setReturnValue(Nick.apply(cir.getReturnValue()));
		}
	}
}
