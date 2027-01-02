package dev.jenoxx.client.mixin;

import dev.jenoxx.client.MeshHold;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** FPS Boost: der Zeichen-Zustand weiss, zu welchem Tier er gehoert (MeshHold). */
@Mixin(EntityRenderState.class)
public abstract class EntityStateTagMixin implements MeshHold.Tag {
	@Unique
	private int jenoxx$id;

	@Override
	public int jenoxx$id() {
		return jenoxx$id;
	}

	@Override
	public void jenoxx$id(int id) {
		jenoxx$id = id;
	}
}
