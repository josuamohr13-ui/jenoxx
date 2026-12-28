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
	// ---------- Tab-Liste mit VanillaHUD (OneClient) ----------

	public static final boolean VANILLA_HUD = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vanillahud");

	/** Bild jedes Icon-Zeichens (wie in font/icons.json). */
	private static ResourceLocation iconTexture(int cp) {
		if (cp == 0xE000) {
			return ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/font/logo.png");
		}
		if (cp == 0xE001) {
			return ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/font/logo_plus.png");
		}
		if (cp >= 0xE010 && cp <= 0xE017) {
			return ResourceLocation.fromNamespaceAndPath("jenoxxclient", "textures/font/star_band_" + (cp - 0xE010) + ".png");
		}
		return null;
	}

	/**
	 * VanillaHUD nimmt Tab-Text nur auf, wenn er keine eigene Schrift benutzt - sonst bleibt er unter den
	 * Hintergruenden von VanillaHUD liegen (wirkt blass, "wie hinter einer dreckigen Scheibe"). Darum hier: Stern als
	 * Bild, Name als normaler Text (ohne eigene Schriften), beides voll deckend. Beides wird von VanillaHUD
	 * aufgenommen und ueber den Hintergruenden gezeichnet.
	 */
	public static void drawTabCapturable(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.gui.Font font, Component text, int x, int y, int color) {
		int base = color | 0xFF000000;
		java.util.List<Object[]> chars = new java.util.ArrayList<>();
		text.getVisualOrderText().accept((i, style, cp) -> {
			chars.add(new Object[] {style, cp});
			return true;
		});
		float pen = x;
		int restX = -1;
		java.util.List<Object[]> rest = new java.util.ArrayList<>();
		for (Object[] c : chars) {
			net.minecraft.network.chat.Style st = (net.minecraft.network.chat.Style) c[0];
			int cp = (int) c[1];
			int adv = font.width(net.minecraft.util.FormattedCharSequence.codepoint(cp, st));
			ResourceLocation tex = iconTexture(cp);
			if (tex != null) {
				int col = st.getColor() != null ? 0xFF000000 | st.getColor().getValue() : base;
				int shadow = 0xFF000000 | ((col >> 16 & 0xFF) / 4) << 16 | ((col >> 8 & 0xFF) / 4) << 8 | (col & 0xFF) / 4;
				int ix = Math.round(pen);
				g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, ix + 1, y, 0f, 0f, 9, 9, 144, 144, 144, 144, shadow);
				g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, ix, y - 1, 0f, 0f, 9, 9, 144, 144, 144, 144, col);
			} else if (cp >= 0xE000 && cp <= 0xF8FF) {
				// Abstandszeichen der Icon-Schrift (z. B. zurueckspringen)
			} else {
				if (restX < 0) {
					restX = Math.round(pen);
				}
				rest.add(new Object[] {st.withFont(net.minecraft.network.chat.Style.DEFAULT_FONT), cp});
			}
			pen += adv;
		}
		if (!rest.isEmpty()) {
			net.minecraft.util.FormattedCharSequence seq = sink -> {
				for (int i = 0; i < rest.size(); i++) {
					if (!sink.accept(i, (net.minecraft.network.chat.Style) rest.get(i)[0], (int) rest.get(i)[1])) {
						return false;
					}
				}
				return true;
			};
			g.drawString(font, seq, restX, y, base, true);
		}
	}
}
