package dev.jenoxx.client;

/** Wird von ItemEntityRenderState (per Mixin) umgesetzt: merkt sich Bodenkontakt und Wasser des Item-Entitys. */
public interface ItemPhysicsExt {
	boolean jenoxx$onGround();

	void jenoxx$setOnGround(boolean value);

	boolean jenoxx$inWater();

	void jenoxx$setInWater(boolean value);
}
