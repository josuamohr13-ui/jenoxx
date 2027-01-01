package dev.jenoxx.client.mixin;

import dev.jenoxx.client.Features;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Freelook: setzt die Kamera-Drehung auf die Freelook-Werte (Position/Abstand rechnet Minecraft danach selbst). */
@Mixin(Camera.class)
public abstract class CameraMixin {
	private static final String SETUP = "alignWithEntity(F)V";

	private static final String SET_ROTATION = "Lnet/minecraft/client/Camera;setRotation(FF)V";

	@org.spongepowered.asm.mixin.Shadow
	private net.minecraft.world.phys.Vec3 position;

	@org.spongepowered.asm.mixin.Shadow
	protected abstract void setPosition(net.minecraft.world.phys.Vec3 pos);

	/** Eigenes Emote in der Ich-Ansicht: die Kamera geht mit dem Kopf mit. */
	@org.spongepowered.asm.mixin.injection.Inject(method = SETUP, at = @At("TAIL"), require = 0)
	private void jenoxx$emoteHead(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) float partialTick) {
		net.minecraft.world.phys.Vec3 to = dev.jenoxx.client.FirstEmote.camera(position, partialTick);
		if (to != position) {
			setPosition(to);
		}
	}

	private static boolean jenoxx$active() {
		Minecraft mc = Minecraft.getInstance();
		return Features.freelookOn && mc.player != null && mc.getCameraEntity() == mc.player && !mc.player.isSleeping();
	}

	/** ordinal = 1: der normale Aufruf (0 = Minecart-Sonderfall, 2 = Frontansicht, 3 = Bett). */
	@ModifyArg(method = SETUP, at = @At(value = "INVOKE", target = SET_ROTATION, ordinal = 1), index = 0, require = 0)
	private float jenoxx$yaw(float yaw) {
		return jenoxx$active() ? Features.freelookYaw : yaw;
	}

	@ModifyArg(method = SETUP, at = @At(value = "INVOKE", target = SET_ROTATION, ordinal = 1), index = 1, require = 0)
	private float jenoxx$pitch(float pitch) {
		return jenoxx$active() ? Features.freelookPitch : pitch;
	}

	/** Zoom (ab 26.1 rechnet die Kamera den FOV selbst aus; die Hand nutzt calculateHudFov und bleibt unveraendert). */
	@Inject(method = "calculateFov(F)F", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$zoomFov(float partialTick, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
		dev.jenoxx.client.Hooks.fov = true;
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

	/** Clear Water und Clear Lava: in klarer Fluessigkeit ist es fuer Minecraft (und Shader), als waere man in der Luft. */
	@org.spongepowered.asm.mixin.injection.Inject(method = "getFluidInCamera", at = @At("RETURN"), cancellable = true, require = 0)
	private void jenoxx$clear(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.level.material.FogType> cir) {
		if (dev.jenoxx.client.ClearFluids.hides(cir.getReturnValue())) {
			cir.setReturnValue(net.minecraft.world.level.material.FogType.NONE);
		}
	}
}
