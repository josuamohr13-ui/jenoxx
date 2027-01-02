package dev.jenoxx.client.mixin;

import com.mojang.serialization.Lifecycle;
import dev.jenoxx.client.HotRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Hotwire: ein Register (Items, Bloecke, Toene ...) kurz wieder oeffnen, damit eine neue Mod ihre Sachen eintragen kann. */
@Mixin(MappedRegistry.class)
public abstract class HotRegistryMixin<T> implements HotRegistry {
	@Shadow private boolean frozen;
	@Shadow private Map<T, Holder.Reference<T>> unregisteredIntrusiveHolders;
	@Shadow @Final private Map<T, Holder.Reference<T>> byValue;
	@Unique private boolean jenoxx$intrusive;
	@Unique private boolean jenoxx$open;

	@Inject(method = "<init>(Lnet/minecraft/resources/ResourceKey;Lcom/mojang/serialization/Lifecycle;Z)V", at = @At("RETURN"))
	private void jenoxx$kind(ResourceKey<? extends Registry<T>> key, Lifecycle lifecycle, boolean intrusive, CallbackInfo ci) {
		jenoxx$intrusive = intrusive;
	}

	@Override
	public void jenoxx$open() {
		if (frozen) {
			frozen = false;
			jenoxx$open = true;
			if (jenoxx$intrusive) {
				unregisteredIntrusiveHolders = new IdentityHashMap<>();
			}
		}
	}

	@Override
	@SuppressWarnings("unchecked")
	public void jenoxx$close() {
		if (!jenoxx$open && frozen) {
			return;
		}
		jenoxx$open = false;
		byValue.forEach((v, r) -> {
			HotHolderAccessor<T> h = (HotHolderAccessor<T>) r;
			if (!r.isBound()) {
				h.jenoxx$value(v);
			}
			if (h.jenoxx$tags() == null) {
				h.jenoxx$bind(List.of());
			}
		});
		unregisteredIntrusiveHolders = null;
		frozen = true;
	}
}
