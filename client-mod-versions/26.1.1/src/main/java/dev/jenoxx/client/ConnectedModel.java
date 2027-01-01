package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Predicate;

/** Huelle um das normale Blockmodell: laesst {@link ConnectedTextures} die Flaechen aendern. */
final class ConnectedModel implements BlockStateModel {
	private static final ThreadLocal<MutableMesh> MESH = ThreadLocal.withInitial(() -> Renderer.get().mutableMesh());
	private final BlockStateModel inner;

	private ConnectedModel(BlockStateModel inner) {
		this.inner = inner;
	}

	static void init() {
		ModelLoadingPlugin.register(c -> c.modifyBlockModelAfterBake().register((model, at) -> ConnectedTextures.wants(at.state()) ? new ConnectedModel(model) : model));
	}

	@Override
	public void emitQuads(QuadEmitter out, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
		if (!ConnectedTextures.active(state)) {
			inner.emitQuads(out, level, pos, state, random, cull);
			return;
		}
		MutableMesh mesh = MESH.get();
		mesh.clear();
		// Oberseite wird fuer die Seiten gebraucht, auch wenn man sie nicht sieht
		inner.emitQuads(mesh.emitter(), level, pos, state, random, d -> d != Direction.UP && cull.test(d));
		ConnectedTextures.emit(mesh::forEach, cull.test(Direction.UP), out, level, pos, state);
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
		inner.collectParts(random, parts);
	}

	@Override
	public Material.Baked particleMaterial() {
		return inner.particleMaterial();
	}

	@Override
	public int materialFlags() {
		return inner.materialFlags();
	}
}
