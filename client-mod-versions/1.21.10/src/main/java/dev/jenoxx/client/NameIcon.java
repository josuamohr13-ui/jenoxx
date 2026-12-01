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
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			return name;
		}
		String text = name.getString();
		String me = mc.player.getName().getString();
		// Wessen Namensschild ist das? (ich oder ein JenoXx-Spieler in der Naehe)
		String who = text.contains(me) ? me : null;
		if (who == null) {
			for (String n : Plus.extras().keySet()) {
				int at = text.toLowerCase(java.util.Locale.ROOT).indexOf(n);
				if (at >= 0) {
					who = text.substring(at, at + n.length());
					break;
				}
			}
		}
		Component styled = name;
		if (who != null) {
			Plus.Style st = Plus.styleOf(who);
			if (!st.fx().isEmpty()) {
				styled = NameStyle.applyTo(name, who, st.fx());
			}
		}
		if (!Settings.NAMETAGS.enabled || Settings.NAME_ICON.get() == 0) {
			return styled;
		}
		boolean show = who != null && who.equals(me);
		if (!show && Settings.NAME_ICON.get() == 2) {
			show = Settings.CL_NAME_ICON.bool() && FriendClient.jenoxxUserIn(text); // nur Spieler, die gerade JenoXx nutzen (laut Freunde-Server)
		}
		if (!show) {
			return styled;
		}
		// JXC+: Stern mit Verlauf von grau nach weiss, sonst der weisse Stern
		boolean plus = who != null && Plus.plusUser(who);
		return Component.empty()
				.append(Component.literal(plus ? "\uE001" : "\uE000").withStyle(s -> s.withFont(new net.minecraft.network.chat.FontDescription.Resource(ICON_FONT))))
				.append(Component.literal(" "))
				.append(styled);
	}
}
