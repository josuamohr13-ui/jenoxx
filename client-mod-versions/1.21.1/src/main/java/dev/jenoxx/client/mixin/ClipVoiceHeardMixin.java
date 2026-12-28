package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ClipVoice;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clips: was andere ueber Simple Voice Chat sagen (nur wenn die Mod da ist). */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.speaker.ALSpeakerBase", remap = false)
public abstract class ClipVoiceHeardMixin {
	@Inject(method = "play", at = @At("HEAD"), require = 0, remap = false)
	private void jenoxx$clipHeard(short[] pcm, float volume, Vec3 pos, String category, float maxDistance, CallbackInfo ci) {
		ClipVoice.heard(this, pcm, volume, pos, maxDistance);
	}
}
