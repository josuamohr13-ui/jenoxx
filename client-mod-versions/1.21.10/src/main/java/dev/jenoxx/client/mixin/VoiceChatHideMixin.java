package dev.jenoxx.client.mixin;

import dev.jenoxx.client.VoiceHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Voice Chat Overlay: die alten Gruppen-Koepfe von Simple Voice Chat ausblenden (nur wenn die Mod da ist). */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.GroupChatManager", remap = false)
public abstract class VoiceChatHideMixin {
	@Inject(method = "renderIcons", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private static void jenoxx$hideGroupHud(CallbackInfo ci) {
		if (VoiceHud.hideSvcGroupHud()) {
			ci.cancel();
		}
	}
}
