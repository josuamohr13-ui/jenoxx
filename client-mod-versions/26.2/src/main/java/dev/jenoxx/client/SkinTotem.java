package dev.jenoxx.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Skin Totem: das Totem der Unsterblichkeit wird zu einer kleinen Figur aus einem Skin (eigener oder ein
 * beliebiger Spielername). Die Mod baut daraus ein Mini-Ressourcenpaket ("JenoXx Skin Totem") und schaltet es
 * selbst ein/aus - so funktioniert es in jeder Minecraft-Version gleich (Hand, Inventar und die Totem-Animation).
 */
public final class SkinTotem {
	static final String FOLDER = "JenoXx Skin Totem";
	static final String PACK_ID = "file/" + FOLDER;
	private static final int S = 32;

	/** Was gerade angewendet ist ("" = aus) und was gewuenscht ist. */
	private static String applied = null;
	private static String wanted = "";
	private static int stable;
	private static boolean busy;
	private static String status = "";

	private SkinTotem() {}

	public static String status() {
		return status;
	}

	/** Jeden Tick: Wunsch pruefen; Namensaenderungen erst nach kurzer Pause anwenden (nicht bei jedem Buchstaben). */
	public static void tick(Minecraft mc) {
		String want = Settings.SKIN_TOTEM.enabled ? who(mc) : "";
		if (!want.equals(wanted)) {
			wanted = want;
			stable = 0;
			return;
		}
		if (busy || want.equals(applied) || ++stable < 30 || mc.gui.overlay() != null) {
			return;
		}
		if (applied == null && want.isEmpty() && !selected(mc)) {
			applied = ""; // aus und nie benutzt: nichts zu tun
			return;
		}
		apply(mc, want);
	}

	/** Gewuenschter Skin: eingetragener Name, sonst der eigene. */
	private static String who(Minecraft mc) {
		String n = Settings.TT_NAME.getText().trim();
		if (n.isEmpty()) {
			n = mc.getUser().getName();
		}
		return n.matches("[A-Za-z0-9_]{1,16}") ? n + (Settings.TT_OUTER.bool() ? "" : "|flat") + (Settings.TT_OUTLINE.bool() ? "|line" : "") : "";
	}

	private static void apply(Minecraft mc, String key) {
		String name = key.split("\\|", 2)[0];
		if (name.isEmpty()) {
			applied = "";
			setPack(mc, false);
			status = "";
			return;
		}
		busy = true;
		status = "Loading the skin of " + name + "...";
		SkinTools.lookup(name).whenComplete((skin, err) -> mc.execute(() -> {
			busy = false;
			applied = key;
			if (err != null) {
				Throwable t = err.getCause() != null ? err.getCause() : err;
				status = "Could not load " + name + ": " + t.getMessage();
				return;
			}
			try {
				byte[] png = png(figure(skin));
				Path dir = mc.getResourcePackDirectory().resolve(FOLDER);
				Path tex = dir.resolve("assets/minecraft/textures/item/totem_of_undying.png");
				boolean same = Files.exists(tex) && Arrays.equals(Files.readAllBytes(tex), png);
				Files.createDirectories(tex.getParent());
				Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":34,\"supported_formats\":[0,999],\"min_format\":0,\"max_format\":999,"
						+ "\"description\":\"Made by JenoXx Client (Skin Totem)\"}}", StandardCharsets.UTF_8);
				Files.write(tex, png);
				Files.write(dir.resolve("pack.png"), png(scaled(figure(skin), 4)));
				status = "Your totem looks like " + skin.owner() + ".";
				if (!same || !selected(mc)) {
					setPack(mc, true);
				}
			} catch (Exception e) {
				status = "Could not save the totem: " + e.getMessage();
			}
		}));
	}

	private static boolean selected(Minecraft mc) {
		return mc.getResourcePackRepository().getSelectedIds().contains(PACK_ID);
	}

	/** Paket ein- oder ausschalten (ganz oben, damit es andere Pakete ueberdeckt) und neu laden. */
	private static void setPack(Minecraft mc, boolean on) {
		var repo = mc.getResourcePackRepository();
		repo.reload();
		List<String> sel = new ArrayList<>(repo.getSelectedIds());
		boolean had = sel.remove(PACK_ID);
		if (on) {
			sel.add(PACK_ID);
		} else if (!had) {
			return;
		}
		repo.setSelected(sel);
		mc.options.updateResourcePacks(repo);
	}

	// ---------- Figur aus dem Skin ----------

	/**
	 * 32x32 Figur: Kopf (Gesicht doppelt gross, mit Hut-Ebene), darunter Koerper mit Armen und Beine
	 * (je 12 Skin-Pixel hoch auf 8 gestaucht), jeweils mit der zweiten Ebene (Jacke, Aermel, Hose).
	 */
	static int[] figure(SkinTools.Skin skin) {
		int[] out = new int[S * S];
		boolean legacy = skin.height() == 32;
		int aw = skin.slim() ? 3 : 4;
		// Kopf: Gesicht (8,8) + Hut (40,8), 2x
		part(skin, out, 8, 8, 8, 8, 8, 0, 2, 1, false);
		boolean outer = Settings.TT_OUTER.bool();
		if (outer) {
			part(skin, out, 40, 8, 8, 8, 8, 0, 2, 1, false);
		}
		// Koerper (20,20) + Jacke (20,36)
		part(skin, out, 20, 20, 8, 12, 12, 16, 1, 8, false);
		// rechter Arm (Spieler-rechts = Bild-links) + Aermel
		part(skin, out, 44, 20, aw, 12, 12 - aw, 16, 1, 8, false);
		// linker Arm (alte Skins: gespiegelter rechter Arm) + Aermel
		if (legacy) {
			part(skin, out, 44, 20, aw, 12, 20, 16, 1, 8, true);
		} else {
			part(skin, out, 36, 52, aw, 12, 20, 16, 1, 8, false);
		}
		// Beine: rechtes (4,20), linkes (20,52) bzw. gespiegelt
		part(skin, out, 4, 20, 4, 12, 12, 24, 1, 8, false);
		if (legacy) {
			part(skin, out, 4, 20, 4, 12, 16, 24, 1, 8, true);
		} else {
			part(skin, out, 20, 52, 4, 12, 16, 24, 1, 8, false);
		}
		if (!legacy && outer) {
			part(skin, out, 20, 36, 8, 12, 12, 16, 1, 8, false);
			part(skin, out, 44, 36, aw, 12, 12 - aw, 16, 1, 8, false);
			part(skin, out, 52, 52, aw, 12, 20, 16, 1, 8, false);
			part(skin, out, 4, 36, 4, 12, 12, 24, 1, 8, false);
			part(skin, out, 4, 52, 4, 12, 16, 24, 1, 8, false);
		}
		if (Settings.TT_OUTLINE.bool()) {
			int[] src = out.clone();
			for (int i = 0; i < src.length; i++) {
				int x = i % S, y = i / S;
				if (src[i] == 0 && (x > 0 && src[i - 1] != 0 || x < S - 1 && src[i + 1] != 0 || y > 0 && src[i - S] != 0 || y < S - 1 && src[i + S] != 0)) {
					out[i] = 0xFF14141A;
				}
			}
		}
		return out;
	}

	/**
	 * Ein Rechteck des Skins (sx, sy, w, h) an (dx, dy) zeichnen: waagerecht scale-fach, senkrecht auf outH Zeilen
	 * gestaucht (outH = 1 heisst: wie waagerecht). Durchsichtige Pixel lassen das Darunterliegende stehen.
	 */
	private static void part(SkinTools.Skin skin, int[] out, int sx, int sy, int w, int h, int dx, int dy, int scale, int outH, boolean mirror) {
		int rows = outH <= 1 ? h * scale : outH;
		for (int y = 0; y < rows; y++) {
			int srcY = sy + (outH <= 1 ? y / scale : Math.min(h - 1, (y * h + h / 2) / rows));
			for (int x = 0; x < w * scale; x++) {
				int srcX = sx + (mirror ? w - 1 - x / scale : x / scale);
				if (srcY >= skin.height() || srcX >= skin.width()) {
					continue;
				}
				int c = skin.argb()[srcY * skin.width() + srcX];
				int ox = dx + x, oy = dy + y;
				if ((c >>> 24) < 16 || ox < 0 || oy < 0 || ox >= S || oy >= S) {
					continue;
				}
				out[oy * S + ox] = c | 0xFF000000;
			}
		}
	}

	private static int[] scaled(int[] px, int k) {
		int[] out = new int[S * k * S * k];
		for (int y = 0; y < S * k; y++) {
			for (int x = 0; x < S * k; x++) {
				out[y * S * k + x] = px[(y / k) * S + x / k];
			}
		}
		return out;
	}

	private static byte[] png(int[] px) throws java.io.IOException {
		int size = (int) Math.round(Math.sqrt(px.length));
		BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		img.setRGB(0, 0, size, size, px, 0, size);
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", out);
		return out.toByteArray();
	}
}
