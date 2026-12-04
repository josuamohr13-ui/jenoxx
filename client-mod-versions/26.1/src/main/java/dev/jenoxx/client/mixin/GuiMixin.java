package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Hooks;
import dev.jenoxx.client.SaturationOverlay;
import dev.jenoxx.client.Settings;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Potion Status: blendet die Vanilla-Effektanzeige aus, wenn gewuenscht. */
@Mixin(value = Gui.class, priority = 500)
public abstract class GuiMixin {
	@Inject(method = "extractEffects(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$hideVanillaEffects(GuiGraphicsExtractor graphics, DeltaTracker tracker, CallbackInfo ci) {
		Hooks.effects = true;
		if ((Settings.POTION.enabled && Settings.POTION_HIDE_VANILLA.bool()) || Settings.VANILLA_POTIONS.enabled) {
			ci.cancel();
		}
	}

	/** Scoreboard: Vanilla-Seitenleiste aus, wenn das eigene Scoreboard-HUD an ist. */
	@Inject(method = "displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/scores/Objective;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void jenoxx$scoreboard(GuiGraphicsExtractor graphics, net.minecraft.world.scores.Objective objective, CallbackInfo ci) {
		Hooks.scoreboard = true;
		if (Settings.SCOREBOARD.enabled) {
			ci.cancel();
		}
	}

	/** Crosshair: das Vanilla-Fadenkreuz wird durch das eigene ersetzt (Angriffs-Anzeige bleibt). */
	@org.spongepowered.asm.mixin.injection.Redirect(method = "extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"),
			require = 0)
	private void jenoxx$crosshair(GuiGraphicsExtractor g, com.mojang.blaze3d.pipeline.RenderPipeline type,
								  net.minecraft.resources.Identifier sprite, int x, int y, int w, int h) {
		Hooks.crosshair = true;
		if (dev.jenoxx.client.CrosshairRenderer.replace(g, sprite, x, y, w, h)) {
			return;
		}
		boolean jxScaled = dev.jenoxx.client.CrosshairRenderer.attackPush(g, sprite.getPath());
		g.blitSprite(type, sprite, x, y, w, h);
		if (jxScaled) {
			dev.jenoxx.client.CrosshairRenderer.attackPop(g);
		}
	}

	/** Crosshair: Fortschritt der Angriffs-Anzeige ausblenden, wenn gewuenscht. */
	@org.spongepowered.asm.mixin.injection.Redirect(method = "extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIIIIII)V"),
			require = 0)
	private void jenoxx$attackProgress(GuiGraphicsExtractor g, com.mojang.blaze3d.pipeline.RenderPipeline type,
									   net.minecraft.resources.Identifier sprite, int a, int b, int c, int d, int e, int f, int h, int i) {
		if (!dev.jenoxx.client.CrosshairRenderer.hideAttackIndicator(sprite)) {
			boolean jxScaled = dev.jenoxx.client.CrosshairRenderer.attackPush(g, sprite.getPath());
			g.blitSprite(type, sprite, a, b, c, d, e, f, h, i);
			if (jxScaled) {
				dev.jenoxx.client.CrosshairRenderer.attackPop(g);
			}
		}
	}

	/** Crosshair: in der dritten Person anzeigen, falls gewuenscht. */
	@org.spongepowered.asm.mixin.injection.Redirect(method = "extractCrosshair(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z"), require = 0)
	private boolean jenoxx$crosshairThirdPerson(net.minecraft.client.CameraType type) {
		return type.isFirstPerson() || (Settings.CROSSHAIR.enabled && Settings.CH_THIRD.bool());
	}

	/** Vanilla Potion Status: Stufe und Restzeit an den normalen Effekt-Symbolen. */
	@Inject(method = "extractEffects(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At("TAIL"), require = 0)
	private void jenoxx$vanillaPotions(GuiGraphicsExtractor graphics, net.minecraft.client.DeltaTracker delta, CallbackInfo ci) {
		dev.jenoxx.client.VanillaPotions.render(graphics);
	}

	/** Saturation: zeichnet nach den Hungerkeulen die gelben Balken (y = Hoehe, x = rechte Kante der Leiste). */
	@Inject(method = "extractFood(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/entity/player/Player;II)V",
			at = @At("RETURN"), require = 0)
	private void jenoxx$saturation(GuiGraphicsExtractor graphics, Player player, int y, int x, CallbackInfo ci) {
		Hooks.saturation = true;
		SaturationOverlay.render(graphics, player, y, x);
	}
}
