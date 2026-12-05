package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ClipSounds;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clips: welche Sounds wann, wo und wie laut gespielt wurden (fuer die Tonspur der Clips). */
@Mixin(SoundEngine.class)
public abstract class ClipSoundMixin {
	@Inject(method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;", at = @At("RETURN"), require = 0)
	private void jenoxx$clipPlayed(SoundInstance sound, CallbackInfoReturnable<?> ci) {
		ClipSounds.played(sound);
	}

	@Inject(method = "stop(Lnet/minecraft/client/resources/sounds/SoundInstance;)V", at = @At("HEAD"), require = 0)
	private void jenoxx$clipStopped(SoundInstance sound, CallbackInfo ci) {
		ClipSounds.stopped(sound);
	}

	@Inject(method = "stopAll", at = @At("HEAD"), require = 0)
	private void jenoxx$clipStopAll(CallbackInfo ci) {
		ClipSounds.stopAll();
	}
}
