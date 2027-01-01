package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import dev.jenoxx.client.Hooks;
import dev.jenoxx.client.Settings;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom: skaliert den Welt-FOV. Merkt sich ausserdem den echten FOV fuer die Projektion von Beschriftungen. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	/** Eigenes Emote in der Ich-Ansicht: merken, wann die Welt gezeichnet wird (und nicht ein Menue). */
	@org.spongepowered.asm.mixin.injection.Inject(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V", at = @At("HEAD"), require = 0)
	private void jenoxx$worldStart(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.jenoxx.client.FirstEmote.world(true);
	}

	@org.spongepowered.asm.mixin.injection.Inject(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V", at = @At("RETURN"), require = 0)
	private void jenoxx$worldEnd(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.jenoxx.client.FirstEmote.world(false);
	}

	@Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$zoomFov(Camera camera, float partialTick, boolean useFovSetting,
								CallbackInfoReturnable<Float> cir) {
		Hooks.fov = true;
		if (!useFovSetting) {
			return; // Handansicht bleibt unveraendert
		}
		float base = cir.getReturnValue();
		if (dev.jenoxx.client.Settings.FOV_CHANGER.enabled) {
			int opt = net.minecraft.client.Minecraft.getInstance().options.fov().get();
			base = base * dev.jenoxx.client.Settings.FV_BASE.get() / Math.max(1, opt);
		}
		float fov = Features.applyZoom(base, partialTick);
		Features.lastFov = fov;
		// Nur eingreifen, wenn JenoXx den FOV wirklich aendert. Sonst springt die Methode hier vorzeitig zurueck
		// und andere Mods (Zoomify, Ok Zoomer, ...) kommen mit ihrem Zoom nicht mehr dran.
		if (fov != base || dev.jenoxx.client.Settings.FOV_CHANGER.enabled) {
			cir.setReturnValue(fov);
		}
	}

	/** Glint Colorizer: Staerke des Verzauberungs-Glanzes (ab 1.21.6 ein globaler Shader-Wert). */
	@org.spongepowered.asm.mixin.injection.ModifyArg(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlobalSettingsUniform;update(IIDJLnet/minecraft/client/DeltaTracker;ILnet/minecraft/client/Camera;Z)V"),
			index = 2, require = 0)
	private double jenoxx$glintStrength(double strength) {
		return dev.jenoxx.client.GlintColorizer.glintAlpha(strength);
	}

	/** Motion Blur: direkt nach dem Zeichnen der Welt (inkl. Hand), bevor das GUI dazukommt. */
	@Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
			shift = At.Shift.AFTER), require = 0)
	private void jenoxx$motionBlur(net.minecraft.client.DeltaTracker delta, boolean tick, CallbackInfo ci) {
		dev.jenoxx.client.MotionBlur.afterWorld(net.minecraft.client.Minecraft.getInstance());
	}

	/** Glas-Menues: Bild der Welt merken, bevor das GUI dazukommt. */
	@Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
			shift = At.Shift.AFTER), require = 0)
	private void jenoxx$glass(net.minecraft.client.DeltaTracker delta, boolean tick,
							  org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		dev.jenoxx.client.FarCull.newFrame();
		dev.jenoxx.client.Glass.afterWorld(net.minecraft.client.Minecraft.getInstance());
	}

	private static final String BOB_HURT = "bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V";

	/** No Hurtcam: skaliert die Staerke des Schadens-Wackelns. */
	@Redirect(method = BOB_HURT, at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;sin(D)F"), require = 0)
	private float jenoxx$hurtShake(double value) {
		Hooks.hurtcam = true;
		float sin = Mth.sin(value);
		var p = net.minecraft.client.Minecraft.getInstance().player;
		boolean full = p != null && p.getHealth() < Settings.NH_LOW.get() * 2f;
		return Settings.NO_HURTCAM.enabled && !full ? sin * (Settings.NH_STRENGTH.get() / 100f) : sin;
	}

	/** No Hurtcam: optional keine Kippbewegung beim Sterben. */
	@Redirect(method = BOB_HURT, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;isDeadOrDying()Z"), require = 0)
	private boolean jenoxx$deathTilt(LivingEntity entity) {
		boolean dead = entity.isDeadOrDying();
		return dead && !(Settings.NO_HURTCAM.enabled && Settings.NH_DEATH.bool());
	}
}
