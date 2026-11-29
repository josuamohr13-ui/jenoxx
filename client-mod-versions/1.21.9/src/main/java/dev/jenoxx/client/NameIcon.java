package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/** Nametags: setzt das (weisse, transparente) JenoXx-Icon vor den Spielernamen. */
public final class NameIcon {
	public static final ResourceLocation ICON_FONT = ResourceLocation.fromNamespaceAndPath("jenoxxclient", "icons");

	private NameIcon() {}

	public static Component apply(Component name) {
		if (!Settings.NAMETAGS.enabled || Settings.NAME_ICON.get() == 0) {
			return name;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return name;
		}
		String text = name.getString();
		boolean me = text.contains(mc.player.getGameProfile().name());
		boolean show = me;
		if (!show && Settings.NAME_ICON.get() == 2) {
			show = Settings.CL_NAME_ICON.bool() && FriendClient.jenoxxUserIn(text); // nur Spieler, die gerade JenoXx nutzen (laut Freunde-Server)
		}
		if (!show) {
			return name;
		}
		return Component.empty()
				.append(Component.literal("\uE000").withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(ICON_FONT))))
				.append(Component.literal(" "))
				.append(name);
	}
}
