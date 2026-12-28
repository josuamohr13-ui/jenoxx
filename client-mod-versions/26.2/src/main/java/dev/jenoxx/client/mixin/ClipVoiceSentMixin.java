package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ClipVoice;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clips: die eigene Stimme, so wie Simple Voice Chat sie verschickt (nur wenn die Mod da ist). */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.MicThread", remap = false)
public abstract class ClipVoiceSentMixin {
	@Inject(method = "sendAudioPacket", at = @At("HEAD"), require = 0, remap = false)
	private void jenoxx$clipSent(short[] pcm, boolean whispering, CallbackInfo ci) {
		ClipVoice.sent(pcm);
	}
}
