package dev.jenoxx.client.mixin;

import dev.jenoxx.client.ItemPhysicsExt;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Item Physics: haengt Bodenkontakt und Wasser an den Render-Zustand des Item-Entitys. */
@Mixin(ItemEntityRenderState.class)
public abstract class ItemEntityRenderStateMixin implements ItemPhysicsExt {
	@Unique
	private boolean jenoxx$ground;
	@Unique
	private boolean jenoxx$water;

	@Override
	public boolean jenoxx$onGround() {
		return jenoxx$ground;
	}

	@Override
	public void jenoxx$setOnGround(boolean value) {
		jenoxx$ground = value;
	}

	@Override
	public boolean jenoxx$inWater() {
		return jenoxx$water;
	}

	@Override
	public void jenoxx$setInWater(boolean value) {
		jenoxx$water = value;
	}
}
