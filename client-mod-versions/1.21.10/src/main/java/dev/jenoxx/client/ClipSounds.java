package dev.jenoxx.client;

import net.minecraft.client.resources.sounds.SoundInstance;

/** Oeffentlicher Zugang fuer das Sound-Mixin (ClipAudio bleibt paketintern). */
public final class ClipSounds {
	private ClipSounds() {}

	public static void played(SoundInstance s) {
		ClipAudio.played(s);
	}

	public static void stopped(SoundInstance s) {
		ClipAudio.stopped(s);
	}

	public static void stopAll() {
		ClipAudio.stopAll();
	}
}
