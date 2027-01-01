package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.DelegateBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Predicate;
import java.util.function.Supplier;

/** Huelle um das normale Blockmodell: laesst {@link ConnectedTextures} die Flaechen aendern. */
final class ConnectedModel extends DelegateBakedModel {
	private static final ThreadLocal<MutableMesh> MESH = ThreadLocal.withInitial(() -> Renderer.get().mutableMesh());

	private ConnectedModel(BakedModel inner) {
		super(inner);
	}

	static void init() {
		ModelLoadingPlugin.register(c -> c.modifyBlockModelAfterBake().register((model, at) ->
				model != null && ConnectedTextures.wants(BuiltInRegistries.BLOCK.getValue(at.id().id()).defaultBlockState()) ? new ConnectedModel(model) : model));
	}

	@Override
	public boolean isVanillaAdapter() {
		return false;
	}

	@Override
	public void emitBlockQuads(QuadEmitter out, BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, Predicate<Direction> cull) {
		if (!ConnectedTextures.active(state)) {
			parent.emitBlockQuads(out, level, state, pos, random, cull);
			return;
		}
		MutableMesh mesh = MESH.get();
		mesh.clear();
		// Oberseite wird fuer die Seiten gebraucht, auch wenn man sie nicht sieht
		parent.emitBlockQuads(mesh.emitter(), level, state, pos, random, d -> d != Direction.UP && cull.test(d));
		ConnectedTextures.emit(mesh::forEach, cull.test(Direction.UP), out, level, pos, state);
	}
}
