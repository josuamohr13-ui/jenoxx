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
		Plus.Style st = who != null ? Plus.styleOf(who) : Plus.Style.NONE;
		if (who != null) {
			styled = NameStyle.applyTo(name, who, st);
		}
		if (!Settings.NAMETAGS.enabled || Settings.NAME_ICON.get() == 0 || !Settings.CL_SHOW_ICON.bool()) {
			return styled;
		}
		boolean show = who != null && who.equals(me);
		if (!show && Settings.NAME_ICON.get() == 2) {
			show = Settings.CL_NAME_ICON.bool() && FriendClient.jenoxxUserIn(text); // nur Spieler, die gerade JenoXx nutzen (laut Freunde-Server)
		}
		if (!show) {
			return styled;
		}
		// JenoXx+: eigener Stern (Farbe, Verlauf, Regenbogen) oder der graue Verlauf, sonst der weisse Stern
		boolean plus = who != null && Plus.plusUser(who);
		return Component.empty()
				.append(NameStyle.icon(plus ? st : null, plus))
				.append(Component.literal(" "))
				.append(styled);
	}

	/** Name des Spielers aus PlayerInfo (je nach Version getName() oder name()). */
	public static String profileName(net.minecraft.client.multiplayer.PlayerInfo info) {
		return info.getProfile().getName();
	}

	/** UUID des Spielers aus PlayerInfo (je nach Version getId() oder id()). */
	public static java.util.UUID profileId(net.minecraft.client.multiplayer.PlayerInfo info) {
		return info.getProfile().getId();
	}

	/**
	 * Tab-Liste: Spezialname (JenoXx+) und JenoXx-Icon vor den Namen. Laeuft in getNameForDisplay, damit auch
	 * andere Tab-Mods (die diese Methode benutzen) beides zeigen.
	 */
	public static Component forTab(Component name, String player) {
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.CL_TAB_ICON.bool() || mc.player == null || player == null || name == null) {
			return name;
		}
		String me = mc.player.getName().getString();
		boolean isMe = player.equals(me);
		boolean known = isMe || Plus.extras().containsKey(player.toLowerCase(java.util.Locale.ROOT));
		Plus.Style st = known ? Plus.styleOf(player) : Plus.Style.NONE;
		Component styled = known ? NameStyle.applyTo(name, player, st, true) : name;
		if (known) {
			// Zuschauer bekommen von Vanilla Kursiv - JenoXx-Namen bleiben gerade
			styled = styled.copy().withStyle(s -> s.withItalic(false));
		}
		boolean show = Settings.CL_SHOW_ICON.bool() && (isMe || (Settings.CL_NAME_ICON.bool() && FriendClient.jenoxxUserIn(player)));
		if (!show) {
			return styled;
		}
		boolean plus = Plus.plusUser(player);
		return Component.empty()
				.append(NameStyle.icon(plus ? st : null, plus))
				.append(Component.literal(" "))
				.append(styled);
	}

	/** Enthaelt der Text das JenoXx-Sternsymbol (Zeichen aus dem privaten Bereich der Icon-Schrift)? */
	public static boolean hasIcon(net.minecraft.util.FormattedCharSequence text) {
		if (text == null) {
			return false;
		}
		boolean[] found = {false};
		text.accept((i, style, cp) -> {
			if (cp >= 0xE000 && cp <= 0xF8FF) {
				found[0] = true;
				return false;
			}
			return true;
		});
		return found[0];
	}
}
