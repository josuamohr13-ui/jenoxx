package dev.jenoxx.client.mixin;

import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Collection;
import java.util.Set;

@Mixin(Holder.Reference.class)
public interface HotHolderAccessor<T> {
	@Accessor("tags")
	Set<TagKey<T>> jenoxx$tags();

	@Invoker("bindValue")
	void jenoxx$value(T value);

	@Invoker("bindTags")
	void jenoxx$bind(Collection<TagKey<T>> tags);
}
