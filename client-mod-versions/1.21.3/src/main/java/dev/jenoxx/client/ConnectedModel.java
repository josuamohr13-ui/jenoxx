package dev.jenoxx.client;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/** Huelle um das normale Blockmodell: laesst {@link ConnectedTextures} die Flaechen aendern. */
final class ConnectedModel extends ForwardingBakedModel {
	private static final ThreadLocal<MeshBuilder> MESH = ThreadLocal.withInitial(() -> RendererAccess.INSTANCE.getRenderer().meshBuilder());

	private ConnectedModel(BakedModel inner) {
		wrapped = inner;
	}

	static void init() {
		ModelLoadingPlugin.register(c -> c.modifyModelAfterBake().register((model, at) -> model != null && wants(at.topLevelId()) ? new ConnectedModel(model) : model));
	}

	private static boolean wants(ModelResourceLocation id) {
		return id != null && !id.variant().equals(ModelResourceLocation.INVENTORY_VARIANT) && ConnectedTextures.wants(BuiltInRegistries.BLOCK.getValue(id.id()).defaultBlockState());
	}

	@Override
	public boolean isVanillaAdapter() {
		return false;
	}

	@Override
	public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, RenderContext out) {
		if (!ConnectedTextures.active(state)) {
			super.emitBlockQuads(level, state, pos, random, out);
			return;
		}
		// erst alle Flaechen sammeln, dann geaendert weitergeben
		MeshBuilder all = MESH.get();
		out.pushTransform(q -> {
			all.getEmitter().copyFrom(q).emit();
			return false;
		});
		super.emitBlockQuads(level, state, pos, random, out);
		out.popTransform();
		Mesh mesh = all.build();
		ConnectedTextures.emit(mesh::forEach, false, out.getEmitter(), level, pos, state);
	}
}
