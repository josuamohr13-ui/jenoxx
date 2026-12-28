package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadataNode;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Text &amp; Picture Box: ein Feld auf dem Bildschirm mit eigenem Text, einem Bild, einem GIF oder einer Textdatei. */
public final class BoxHud {
	private static final int MAX = 512, MAX_GIF = 256, FRAMES = 60;

	/** Fertig gelesene Bilder, noch ohne Textur. */
	private record Loaded(String file, List<BufferedImage> frames, int[] ms, List<String> text, String error) {}

	private static volatile Loaded loaded;
	private static String shown = "", asked = "";
	private static final List<ResourceLocation> TEX = new ArrayList<>();
	private static int[] ms = {};
	private static int total, tw, th, counter;
	private static List<String> fileText = List.of();
	private static String error = "";

	private BoxHud() {}

	private static Path dir() {
		return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("jenoxx-box");
	}

	/** Statuszeile in den Einstellungen. */
	public static String status() {
		if (Settings.BX_KIND.get() == 0) {
			return "You can use {fps} {ping} {x} {y} {z} {time} {name} {server}";
		}
		String f = Settings.BX_FILE.getText();
		return f.isEmpty() ? "Drop a picture, GIF or .txt file onto this window" : !error.isEmpty() ? error : "File: " + f;
	}

	/** Datei-Auswahl von Windows oeffnen (eigener Faden, das Spiel laeuft weiter). */
	public static void choose() {
		Thread t = new Thread(() -> {
			String s = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog("Picture, GIF or text file", "", null, null, false);
			if (s != null) {
				use(Path.of(s));
			}
		}, "JenoXx-File");
		t.setDaemon(true);
		t.start();
	}

	/** Datei uebernehmen: sie wird kopiert, das Original darf danach weg. */
	static void use(Path file) {
		String n = file.getFileName().toString(), low = n.toLowerCase(Locale.ROOT);
		if (!low.matches(".*\\.(png|jpe?g|gif|bmp|txt)")) {
			error = "Only PNG, JPG, GIF, BMP and TXT files work";
			return;
		}
		try {
			if (Files.size(file) > 20_000_000) {
				error = "That file is too big (20 MB at most)";
				return;
			}
			Files.createDirectories(dir());
			String name = n.replaceAll("[^A-Za-z0-9._ -]", "_");
			Path to = dir().resolve(name.length() > 50 ? name.substring(name.length() - 50) : name);
			if (!file.toAbsolutePath().equals(to.toAbsolutePath())) {
				Files.copy(file, to, StandardCopyOption.REPLACE_EXISTING);
			}
			Minecraft.getInstance().execute(() -> {
				asked = "";
				Settings.BX_FILE.setText(to.getFileName().toString());
				Settings.BX_KIND.set(1);
				Settings.save();
			});
		} catch (Exception e) {
			error = "Could not copy the file (" + e.getClass().getSimpleName() + ")";
		}
	}

	private static Loaded read(String name) {
		Path p = dir().resolve(name);
		try {
			if (name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
				List<String> l = new ArrayList<>();
				for (String s : new String(Files.readAllBytes(p), StandardCharsets.UTF_8).replace("\uFEFF", "").split("\r?\n")) {
					if (l.size() < 30) {
						l.add(s.length() > 120 ? s.substring(0, 120) : s.replace("\t", "  "));
					}
				}
				return new Loaded(name, List.of(), new int[0], l, "");
			}
			List<BufferedImage> f = new ArrayList<>();
			List<Integer> d = new ArrayList<>();
			if (name.toLowerCase(Locale.ROOT).endsWith(".gif")) {
				gif(p, f, d);
			} else {
				BufferedImage img = ImageIO.read(p.toFile());
				if (img != null) {
					f.add(small(img, MAX));
					d.add(1000);
				}
			}
			return f.isEmpty() ? new Loaded(name, f, new int[0], List.of(), "This picture cannot be read")
					: new Loaded(name, f, d.stream().mapToInt(i -> i).toArray(), List.of(), "");
		} catch (Exception e) {
			return new Loaded(name, List.of(), new int[0], List.of(), Files.exists(p) ? "This file cannot be read" : "The file is gone - choose it again");
		}
	}

	/** GIF-Bilder uebereinanderlegen, so wie der Browser es macht. */
	private static void gif(Path p, List<BufferedImage> out, List<Integer> delays) throws Exception {
		ImageReader r = ImageIO.getImageReadersByFormatName("gif").next();
		try (var in = ImageIO.createImageInputStream(p.toFile())) {
			r.setInput(in);
			int n = r.getNumImages(true), step = Math.max(1, (n + FRAMES - 1) / FRAMES);
			BufferedImage canvas = null;
			int wait = 0;
			for (int i = 0; i < n; i++) {
				var root = (IIOMetadataNode) r.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0");
				var desc = (IIOMetadataNode) root.getElementsByTagName("ImageDescriptor").item(0);
				var ctl = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
				int x = Integer.parseInt(desc.getAttribute("imageLeftPosition")), y = Integer.parseInt(desc.getAttribute("imageTopPosition"));
				int delay = ctl == null ? 10 : Integer.parseInt(ctl.getAttribute("delayTime"));
				String dispose = ctl == null ? "none" : ctl.getAttribute("disposalMethod");
				BufferedImage img = r.read(i);
				if (canvas == null) {
					canvas = new BufferedImage(Math.max(r.getWidth(0), x + img.getWidth()), Math.max(r.getHeight(0), y + img.getHeight()), BufferedImage.TYPE_INT_ARGB);
				}
				BufferedImage before = dispose.equals("restoreToPrevious") ? copy(canvas) : null;
				Graphics2D g = canvas.createGraphics();
				g.drawImage(img, x, y, null);
				wait += Math.max(2, delay) * 10;
				if (i % step == 0 || i == n - 1) {
					out.add(small(canvas, MAX_GIF));
					delays.add(wait);
					wait = 0;
				}
				if (dispose.equals("restoreToBackgroundColor")) {
					g.setComposite(AlphaComposite.Clear);
					g.fillRect(x, y, img.getWidth(), img.getHeight());
				}
				g.dispose();
				if (before != null) {
					canvas = before;
				}
			}
		} finally {
			r.dispose();
		}
	}

	private static BufferedImage copy(BufferedImage s) {
		return small(s, Integer.MAX_VALUE);
	}

	private static BufferedImage small(BufferedImage s, int max) {
		double k = Math.min(1, max / (double) Math.max(s.getWidth(), s.getHeight()));
		BufferedImage o = new BufferedImage(Math.max(1, (int) (s.getWidth() * k)), Math.max(1, (int) (s.getHeight() * k)), BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = o.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		g.drawImage(s, 0, 0, o.getWidth(), o.getHeight(), null);
		g.dispose();
		return o;
	}

	private static void load(Minecraft mc, String name) {
		if (!name.equals(asked)) {
			asked = name;
			Thread t = new Thread(() -> loaded = read(name), "JenoXx-Box");
			t.setDaemon(true);
			t.start();
		}
		Loaded l = loaded;
		if (l == null) {
			return;
		}
		loaded = null;
		for (ResourceLocation r : TEX) {
			mc.getTextureManager().release(r);
		}
		TEX.clear();
		shown = l.file;
		error = l.error;
		fileText = l.text;
		ms = l.ms;
		total = 0;
		for (int i = 0; i < l.frames.size(); i++) {
			BufferedImage b = l.frames.get(i);
			tw = b.getWidth();
			th = b.getHeight();
			total += ms[i];
			DynamicTexture t = Gfx.texture(tw, th);
			NativeImage img = t.getPixels();
			int[] px = b.getRGB(0, 0, tw, th, null, 0, tw);
			for (int k = 0; k < px.length; k++) {
				Gfx.pixel(img, k % tw, k / tw, px[k]);
			}
			t.upload();
			ResourceLocation id = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "box_" + (counter++));
			mc.getTextureManager().register(id, t);
			TEX.add(id);
		}
	}

	public static void render(GuiGraphics g, Minecraft mc) {
		HudSettings h = Settings.BX_HUD;
		if (Settings.BX_KIND.get() == 0) {
			HudRenderer.drawLines(g, mc, h, HudRenderer.cached(h, () -> text(mc, List.of(Settings.BX_TEXT.getText(), Settings.BX_TEXT2.getText(),
					Settings.BX_TEXT3.getText(), Settings.BX_TEXT4.getText()))));
			return;
		}
		String name = Settings.BX_FILE.getText();
		if (!name.isEmpty()) {
			load(mc, name);
		}
		if (name.isEmpty() || !shown.equals(name) || TEX.isEmpty() && fileText.isEmpty()) {
			if (HudEditorScreen.active) {
				HudRenderer.drawLines(g, mc, h, List.of(new HudRenderer.Line("Your picture")));
			}
			return;
		}
		if (TEX.isEmpty()) {
			HudRenderer.drawLines(g, mc, h, HudRenderer.cached(h, () -> text(mc, fileText)));
			return;
		}
		int i = 0;
		if (TEX.size() > 1 && total > 0) {
			long t = System.currentTimeMillis() % total;
			while (i < ms.length - 1 && t >= ms[i]) {
				t -= ms[i++];
			}
		}
		int w = Settings.BX_WIDTH.get(), hh = Math.max(1, Math.round(w * th / (float) tw)), pad = h.background.bool() ? h.padding.get() : 0;
		HudRenderer.begin(g, h, w + 2 * pad, hh + 2 * pad);
		HudRenderer.background(g, h, w + 2 * pad, hh + 2 * pad);
		g.blit(RenderPipelines.GUI_TEXTURED, TEX.get(i), pad, pad, 0f, 0f, w, hh, w, hh, w, hh, Math.round(Settings.BX_ALPHA.get() * 2.55f) << 24 | 0xFFFFFF);
		HudRenderer.end(g);
	}

	private static List<HudRenderer.Line> text(Minecraft mc, List<String> in) {
		List<HudRenderer.Line> out = new ArrayList<>();
		int last = 0;
		for (int i = 0; i < in.size(); i++) {
			if (!in.get(i).isBlank()) {
				last = i + 1;
			}
		}
		for (int i = 0; i < last; i++) {
			out.add(new HudRenderer.Line(fill(mc, in.get(i))));
		}
		if (out.isEmpty() && HudEditorScreen.active) {
			out.add(new HudRenderer.Line("Your text"));
		}
		return out;
	}

	private static String fill(Minecraft mc, String s) {
		if (s.indexOf('{') < 0 || mc.player == null) {
			return s.replace('&', '\u00A7').replace("\u00A7 ", "& ");
		}
		int[] fps = HudOverlay.fpsHistory();
		var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		var server = mc.getCurrentServer();
		boolean hide = Streamer.hideCoords();
		return s.replace('&', '\u00A7').replace("\u00A7 ", "& ")
				.replace("{fps}", fps.length == 0 ? "-" : String.valueOf(fps[fps.length - 1])).replace("{ping}", info == null ? "-" : String.valueOf(info.getLatency()))
				.replace("{x}", hide ? "?" : String.valueOf(mc.player.getBlockX())).replace("{y}", hide ? "?" : String.valueOf(mc.player.getBlockY()))
				.replace("{z}", hide ? "?" : String.valueOf(mc.player.getBlockZ())).replace("{time}", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
				.replace("{name}", mc.getUser().getName()).replace("{server}", server == null ? "Singleplayer" : Streamer.hideIp() ? "?" : server.ip);
	}
}
