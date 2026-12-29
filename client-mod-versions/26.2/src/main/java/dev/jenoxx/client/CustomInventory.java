package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Custom Inventory: baut aus den Vanilla-GUI-Texturen ein eigenes Texturpaket in einem Farbthema -
 * Inventar und alle Behaelter (Truhe, Ofen, Kreativ ...), Hotbar und die Knoepfe (z. B. im ESC-Menue).
 * Graue Vanilla-Pixel werden ueber ihre Helligkeit auf die Themenfarben abgebildet (Rand, Schatten, Slot,
 * Flaeche, Licht); farbige Pixel (Pfeile, Flammen ...) bleiben. Funktioniert ueber jedem anderen Texturpaket.
 */
public final class CustomInventory {
	static final String FOLDER = "JenoXx Custom Inventory";
	static final String PACK_ID = "file/" + FOLDER;

	/** Themenfarben: Umriss, Schatten (dunkle Kante), Slot, Flaeche, Licht (helle Kante), Akzent. */
	public record Theme(int outline, int shadow, int slot, int bg, int light, int accent, int alpha) {
		boolean dark() {
			return CustomSky.lum(bg) < 120;
		}
	}

	public static final String[] NAMES = {"Custom", "Midnight", "Glass", "Ocean", "Sakura", "Emerald", "Sunset", "Lavender", "Snow"};
	private static final Theme[] THEMES = {
			null,
			new Theme(0x05070C, 0x0D1119, 0x151A24, 0x1D2330, 0x2D3546, 0x3D8BFF, 255),
			new Theme(0x000000, 0x0E1116, 0x181C23, 0x20252D, 0x3A404C, 0x7CC4FF, 200),
			new Theme(0x02121C, 0x082331, 0x0E3142, 0x134357, 0x2A6A82, 0x36D2FF, 255),
			new Theme(0x5A2A3C, 0xC98AA2, 0xE7B4C7, 0xF6D5E1, 0xFFF3F7, 0xFF5C9A, 255),
			new Theme(0x03140D, 0x0A281C, 0x0F3729, 0x154935, 0x2C7556, 0x3DDC84, 255),
			new Theme(0x1E0A05, 0x431B0E, 0x632914, 0x82381C, 0xB9602F, 0xFFB347, 255),
			new Theme(0x1D1530, 0x3A2D5C, 0x52437E, 0x6A5A9C, 0x9A8BD0, 0xC8A8FF, 255),
			new Theme(0x56606E, 0xB9C2CF, 0xD9DFE8, 0xEEF2F7, 0xFFFFFF, 0x3D8BFF, 255),
	};

	static final Theme MINECRAFT = new Theme(0x000000, 0x555555, 0x8B8B8B, 0xC6C6C6, 0xFFFFFF, 0x3D8BFF, 255);

	private static String applied;
	private static String wanted = "";
	private static int stable;
	private static volatile boolean busy;
	private static String status = "";

	private CustomInventory() {}

	public static String status() {
		return status;
	}

	/** Aktuelles Thema (null = aus). */
	public static Theme theme() {
		return Settings.CUSTOM_INV.enabled ? look() : null;
	}

	/** So sieht es mit den Einstellungen aus - auch wenn die Mod noch aus ist. */
	static Theme look() {
		int t = Settings.CI_THEME.get();
		if (t <= 0 || t >= THEMES.length) {
			int bg = Settings.CI_BG.rgb();
			int slot = Settings.CI_SLOT.rgb();
			boolean dark = CustomSky.lum(bg) < 120;
			int alpha = Math.round(255 * Settings.CI_OPACITY.get() / 100f);
			return new Theme(CustomSky.mix(bg, 0x000000, dark ? 0.75f : 0.6f), CustomSky.mix(bg, 0x000000, dark ? 0.45f : 0.28f),
					slot, bg, CustomSky.mix(bg, 0xFFFFFF, dark ? 0.18f : 0.6f), Settings.CI_ACCENT.rgb(), alpha);
		}
		Theme th = THEMES[t];
		int alpha = Math.min(th.alpha(), Math.round(255 * Settings.CI_OPACITY.get() / 100f));
		return new Theme(th.outline(), th.shadow(), th.slot(), th.bg(), th.light(), th.accent(), alpha);
	}

	/** Schriftfarbe fuer Behaelter-Titel ("Inventar", "Truhe" ...): hell auf dunklen Themen. */
	public static int labelColor(int vanilla) {
		Theme t = theme();
		if (t == null || applied == null || applied.isEmpty() || !t.dark()) {
			return vanilla;
		}
		return (vanilla & 0xFF000000) | 0xD8DEE9;
	}

	private static String key(Theme t) {
		return t == null ? "" : t + "|" + Settings.CI_HOTBAR.bool() + Settings.CI_BUTTONS.bool();
	}

	/** Jeden Tick: Wunsch pruefen; erst anwenden, wenn die Einstellungen eine Weile ruhen und kein Menue offen ist. */
	public static void tick(Minecraft mc) {
		String want = key(theme());
		if (!want.equals(wanted)) {
			wanted = want;
			stable = 0;
			return;
		}
		if (busy || want.equals(applied) || ++stable < 20 || mc.gui.overlay() != null
				|| mc.gui.screen() instanceof ModSettingsScreen || mc.gui.screen() instanceof ModMenuScreen) {
			return;
		}
		if (applied == null && want.isEmpty() && !selected(mc)) {
			applied = "";
			return;
		}
		apply(mc, want, theme());
	}

	/** Sofort anwenden (Knopf in den Einstellungen). */
	public static void applyNow() {
		Minecraft mc = Minecraft.getInstance();
		applied = null;
		stable = 100;
		apply(mc, key(theme()), theme());
	}

	private static void apply(Minecraft mc, String want, Theme t) {
		applied = want;
		if (t == null) {
			setPack(mc, false);
			status = "";
			return;
		}
		busy = true;
		status = "Painting your inventory...";
		boolean hotbar = Settings.CI_HOTBAR.bool(), buttons = Settings.CI_BUTTONS.bool();
		// Texturen sammeln (Hauptthread: Vanilla-Paket lesen), dann im Hintergrund umfaerben und schreiben
		Map<String, byte[]> src = new LinkedHashMap<>();
		try {
			mc.getVanillaPackResources().listResources(PackType.CLIENT_RESOURCES, "minecraft", "textures/gui", (loc, io) -> {
				String p = loc.getPath();
				if (wanted(p, hotbar, buttons)) {
					try (InputStream in = io.get()) {
						src.put(p, in.readAllBytes());
					} catch (Exception ignored) {
					}
				}
			});
		} catch (Exception e) {
			busy = false;
			status = "Could not read the game textures: " + e.getMessage();
			return;
		}
		Path dir = mc.getResourcePackDirectory().resolve(FOLDER);
		new Thread(() -> {
			int n = 0;
			try {
				Path assets = dir.resolve("assets/minecraft");
				if (Files.exists(assets)) {
					try (var walk = Files.walk(assets)) {
						for (Path f : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
							Files.deleteIfExists(f);
						}
					}
				}
				for (var e : src.entrySet()) {
					Path out = assets.resolve(e.getKey());
					Files.createDirectories(out.getParent());
					if (e.getKey().endsWith(".mcmeta")) {
						Files.write(out, e.getValue()); // Neun-Teile-Skalierung der Sprites muss mit ins Paket
						continue;
					}
					byte[] png = recolor(e.getValue(), t, e.getKey());
					if (png != null) {
						Files.write(out, png);
						n++;
					}
				}
				Files.writeString(dir.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":34,\"supported_formats\":[0,999],\"min_format\":0,\"max_format\":999,"
						+ "\"description\":\"Made by JenoXx Client (Custom Inventory)\"}}", StandardCharsets.UTF_8);
				Files.write(dir.resolve("pack.png"), icon(t));
				int count = n;
				mc.execute(() -> {
					busy = false;
					status = "Theme active - " + count + " textures painted.";
					setPack(mc, true);
				});
			} catch (Exception ex) {
				mc.execute(() -> {
					busy = false;
					status = "Could not save the theme: " + ex.getMessage();
				});
			}
		}, "JenoXx Custom Inventory").start();
	}

	/** Welche Texturen das Thema bekommt. */
	private static boolean wanted(String p, boolean hotbar, boolean buttons) {
		if (!p.endsWith(".png") && !p.endsWith(".png.mcmeta")) {
			return false;
		}
		if (p.startsWith("textures/gui/container/") || p.startsWith("textures/gui/sprites/container/")
				|| p.startsWith("textures/gui/sprites/recipe_book/")) {
			return true;
		}
		if (hotbar && p.startsWith("textures/gui/sprites/hud/hotbar")) {
			return true;
		}
		return buttons && (p.startsWith("textures/gui/sprites/widget/button") || p.startsWith("textures/gui/sprites/widget/slider")
				|| p.startsWith("textures/gui/sprites/widget/text_field") || p.startsWith("textures/gui/sprites/widget/tab"));
	}

	// ---------- Umfaerben ----------

	static byte[] recolor(byte[] data, Theme t, String path) throws java.io.IOException {
		BufferedImage src = javax.imageio.ImageIO.read(new ByteArrayInputStream(data));
		if (src == null) {
			return null;
		}
		int w = src.getWidth(), h = src.getHeight();
		int[] px = src.getRGB(0, 0, w, h, null, 0, w);
		boolean button = path.contains("/widget/");
		boolean highlighted = path.contains("highlighted") || path.contains("selection") || path.contains("_selected");
		boolean hotbar = path.contains("/hud/hotbar");
		Theme pal = t;
		if (button && !t.dark()) {
			// helle Themen: Knoepfe dunkler halten, sonst ist die weisse Schrift nicht lesbar
			pal = new Theme(t.outline(), CustomSky.mix(t.shadow(), t.outline(), 0.4f), CustomSky.mix(t.slot(), t.outline(), 0.45f),
					CustomSky.mix(t.bg(), t.outline(), 0.55f), CustomSky.mix(t.light(), t.outline(), 0.3f), t.accent(), t.alpha());
		}
		for (int i = 0; i < px.length; i++) {
			int c = px[i];
			int a = c >>> 24;
			if (a == 0) {
				continue;
			}
			int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
			int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
			if (max - min > 26) {
				continue; // farbige Pixel (Pfeile, Flammen, Symbole) behalten
			}
			int l = (r + g + b) / 3;
			int rgb;
			if ((highlighted || hotbar && path.contains("selection")) && l > 200) {
				rgb = pal.accent(); // Rahmen von markierten Knoepfen / Hotbar-Auswahl in Akzentfarbe
			} else {
				rgb = map(l, pal);
			}
			int na = a;
			if (a == 255 && pal.alpha() < 255 && !button) {
				na = l < 40 ? Math.min(255, pal.alpha() + 40) : pal.alpha(); // Glas: Flaechen durchscheinend, Umriss kraeftiger
			}
			px[i] = (na << 24) | rgb;
		}
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		out.setRGB(0, 0, w, h, px, 0, w);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(out, "png", bytes);
		return bytes.toByteArray();
	}

	/** Grauwert (0..255) auf die Themenfarben: 0 Umriss, 85 Schatten, 139 Slot, 198 Flaeche, 255 Licht. */
	private static int map(int l, Theme t) {
		int[] at = {0, 55, 85, 139, 198, 255};
		int[] col = {t.outline(), CustomSky.mix(t.outline(), t.shadow(), 0.6f), t.shadow(), t.slot(), t.bg(), t.light()};
		for (int i = 1; i < at.length; i++) {
			if (l <= at[i]) {
				return CustomSky.mix(col[i - 1], col[i], (l - at[i - 1]) / (float) (at[i] - at[i - 1]));
			}
		}
		return t.light();
	}

	/** Paket-Bild: kleine Vorschau der Themenfarben. */
	private static byte[] icon(Theme t) throws java.io.IOException {
		BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 64; y++) {
			for (int x = 0; x < 64; x++) {
				boolean edge = x < 3 || y < 3 || x > 60 || y > 60;
				boolean slot = x >= 10 && x < 54 && y >= 34 && y < 52 && (x - 10) % 15 < 13;
				int c = edge ? t.outline() : slot ? t.slot() : y < 26 && x > 8 && x < 40 && y > 10 ? t.accent() : t.bg();
				img.setRGB(x, y, 0xFF000000 | c);
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(img, "png", out);
		return out.toByteArray();
	}

	private static boolean selected(Minecraft mc) {
		return mc.getResourcePackRepository().getSelectedIds().contains(PACK_ID);
	}

	/** Paket ein- oder ausschalten (ganz oben) und neu laden. */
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
		if (on && had) {
			mc.reloadResourcePacks(); // schon aktiv: neue Farben laden (gleiche Auswahl laedt sonst nicht neu)
		}
	}
}
