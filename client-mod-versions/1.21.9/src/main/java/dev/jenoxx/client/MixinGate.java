package dev.jenoxx.client;

import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mixins in fremde Mods nur dann, wenn dort alle erwarteten Methoden genau so da sind. Aendert eine andere Version
 * von Sodium etwas, laeuft das Spiel einfach ohne die Hilfe weiter, statt abzustuerzen.
 */
public final class MixinGate implements IMixinConfigPlugin {
	private static final Map<String, Set<String>> NEEDS = Map.of(
			"SodiumTerrainMixin", Set.of("tickVisibleRenders()V", "needsUpdate()Z", "update(*)V", "onSectionRemoved(*)V"),
			"SodiumFrustumMixin", Set.of("testAab(FFFFFF)Z", "testSection(FFF)Z"),
			"XaeroMapMixin", Set.of("onRenderProcess(*)V"));

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		Set<String> needs = NEEDS.get(mixin.substring(mixin.lastIndexOf('.') + 1));
		if (needs == null) {
			return true;
		}
		try {
			ClassNode c = MixinService.getService().getBytecodeProvider().getClassNode(target.replace('.', '/'));
			return needs.stream().allMatch(n -> c.methods.stream().anyMatch(m -> fits(n, m)));
		} catch (Exception | LinkageError e) {
			return false; // Mod ist nicht da
		}
	}

	private static boolean fits(String need, MethodNode m) {
		int any = need.indexOf("(*)");
		return any < 0 ? need.equals(m.name + m.desc) : m.name.equals(need.substring(0, any)) && m.desc.endsWith(need.substring(any + 2));
	}

	@Override
	public void onLoad(String mixinPackage) {}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public void acceptTargets(Set<String> mine, Set<String> others) {}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}

	@Override
	public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
