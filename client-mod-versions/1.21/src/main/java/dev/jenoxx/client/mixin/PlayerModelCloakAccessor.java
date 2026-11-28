package dev.jenoxx.client.mixin;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Wavy Capes: Zugriff auf das Umhang-Teil des Spielermodells (1.21 / 1.21.1). */
@Mixin(PlayerModel.class)
public interface PlayerModelCloakAccessor {
	@Accessor("cloak")
	ModelPart jenoxx$cloak();
}
