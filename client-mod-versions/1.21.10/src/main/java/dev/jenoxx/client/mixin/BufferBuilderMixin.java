package dev.jenoxx.client.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import dev.jenoxx.client.MeshHold;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** FPS Boost: fertige Ecken am Stueck anhaengen und auslesen (MeshHold). */
@Mixin(BufferBuilder.class)
public abstract class BufferBuilderMixin implements MeshHold.Out {
	@Shadow
	@Final
	private ByteBufferBuilder buffer;
	@Shadow
	private long vertexPointer;
	@Shadow
	private int vertices;
	@Shadow
	@Final
	private int vertexSize;
	@Shadow
	private int elementsToFill;

	@Override
	public long jenoxx$add(int n) {
		long p = buffer.reserve(n * vertexSize);
		vertices += n;
		vertexPointer = p + (long) (n - 1) * vertexSize;
		elementsToFill = 0;
		return p;
	}

	@Override
	public long jenoxx$last(int n) {
		return vertexPointer - (long) (n - 1) * vertexSize;
	}

	@Override
	public int jenoxx$count() {
		return vertices;
	}

	@Override
	public int jenoxx$size() {
		return vertexSize;
	}
}
