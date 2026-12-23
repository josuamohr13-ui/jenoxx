package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * MCStory: Screenshots (F2) direkt aus dem Chat kopieren, hochladen, oeffnen oder loeschen und als Story teilen
 * (24 Stunden sichtbar, mit Likes, Dislikes und Kommentaren). Server: friend-server/src/stories.js.
 */
public final class McStory {
	private McStory() {}

	public static final String COMMAND = "jenoxx-story";
	static final ExecutorService IO = Executors.newFixedThreadPool(2, r -> {
		Thread t = new Thread(r, "JenoXx MCStory");
		t.setDaemon(true);
		return t;
	});
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

	// ---------- Screenshots im Chat ----------

	private static long seenUntil = -1;
	private static int tick;

	/** Jede Sekunde: neue Screenshots (F2 oder andere Mods) bekommen im Chat die MCStory-Knoepfe. */
	public static void tick(Minecraft mc) {
		if (++tick % 20 != 0) {
			return;
		}
		File dir = screenshotDir();
		long now = System.currentTimeMillis();
		if (seenUntil < 0) {
			seenUntil = now; // alte Screenshots nicht melden
			return;
		}
		if (!dir.isDirectory() || dir.lastModified() < seenUntil - 2000) {
			return;
		}
		File[] files = dir.listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".png"));
		if (files == null) {
			return;
		}
		long newest = seenUntil;
		List<File> fresh = new ArrayList<>();
		for (File f : files) {
			long m = f.lastModified();
			// fertig geschrieben (eine halbe Sekunde alt) und neuer als alles bisher Gemeldete
			if (m > seenUntil && m < now - 500) {
				fresh.add(f);
				newest = Math.max(newest, m);
			}
		}
		seenUntil = newest;
		if (!Settings.CL_MCSTORY_CHAT.bool() || mc.player == null) {
			return;
		}
		fresh.sort(java.util.Comparator.comparingLong(File::lastModified));
		for (File f : fresh) {
			mc.gui.hud.getChat().addClientSystemMessage(actionsLine(f.getName()));
		}
	}

	static File screenshotDir() {
		return new File(Minecraft.getInstance().gameDirectory, "screenshots");
	}

	private static MutableComponent tag() {
		return Component.literal("[MCStory] ").withStyle(s -> s.withColor(0x3D8BFF).withBold(true));
	}

	private static MutableComponent button(String label, int color, String cmd) {
		return Component.literal("[" + label + "]").withStyle(s -> run(s, cmd).withColor(color).withBold(false));
	}

	/** Klick fuehrt den (nur im Client behandelten) Befehl aus. */
	static Style run(Style s, String cmd) {
		return s.withClickEvent(new ClickEvent.RunCommand(cmd));
	}

	static Component actionsLine(String file) {
		String c = "/" + COMMAND + " ";
		return tag()
				.append(button("Copy", 0x7FE0A8, c + "copy " + file)).append(" ")
				.append(button("Upload", 0x6FB0FF, c + "upload " + file)).append(" ")
				.append(button("Open", 0xE8ECF3, c + "open " + file)).append(" ")
				.append(button("Delete", 0xFF8A8A, c + "delete " + file));
	}

	private static void say(String msg, int color) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.player != null) {
				mc.gui.hud.getChat().addClientSystemMessage(tag().append(Component.literal(msg).withStyle(s -> s.withColor(color))));
			}
		});
	}

	private static File safeFile(String name) {
		if (name == null || name.isEmpty() || name.contains("/") || name.contains("\\") || name.contains("..")
				|| !name.toLowerCase(java.util.Locale.ROOT).endsWith(".png")) {
			return null;
		}
		File f = new File(screenshotDir(), name);
		return f.isFile() ? f : null;
	}

	/** Aus ChatClicks: unsere Knoepfe im Chat. @return true = behandelt. */
	public static boolean handleCommand(String cmd) {
		if (cmd == null) {
			return false;
		}
		String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
		if (!c.startsWith(COMMAND + " ")) {
			return false;
		}
		String[] p = c.substring(COMMAND.length() + 1).trim().split(" ", 2);
		String op = p[0];
		String arg = p.length > 1 ? p[1].trim() : "";
		if (op.equals("view")) {
			openStoryPage(arg);
			return true;
		}
		File f = safeFile(arg);
		if (f == null) {
			say("That screenshot is not there anymore.", 0xFF8A8A);
			return true;
		}
		switch (op) {
			case "copy" -> IO.execute(() -> {
				String e = copyImage(f.toPath());
				say(e == null ? "Copied to the clipboard - paste it anywhere (Ctrl+V)." : e, e == null ? 0x7FE0A8 : 0xFF8A8A);
			});
			case "upload" -> {
				say("Uploading " + f.getName() + " ...", 0xAAB4C3);
				upload(f.toPath(), "", r -> {
					if (r.error != null) {
						say(r.error, 0xFF8A8A);
						return;
					}
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> mc.gui.hud.getChat().addClientSystemMessage(tag()
							.append(Component.literal("Your story is online! ").withStyle(ChatFormatting.WHITE))
							.append(button("Open in browser", 0x6FB0FF, "/" + COMMAND + " view " + r.id))));
				});
			}
			case "open" -> Minecraft.getInstance().execute(() -> openFile(f));
			case "delete" -> {
				try {
					Files.delete(f.toPath());
					say("Deleted " + f.getName() + ".", 0xAAB4C3);
				} catch (Exception e) {
					say("Could not delete it: " + e.getMessage(), 0xFF8A8A);
				}
			}
			default -> say("Unknown action.", 0xFF8A8A);
		}
		return true;
	}

	static void openFile(File f) {
		net.minecraft.util.Util.getPlatform().openFile(f);
	}

	static void openUri(String uri) {
		net.minecraft.util.Util.getPlatform().openUri(URI.create(uri));
	}

	static void openStoryPage(String id) {
		String base = Plus.httpBase();
		if (base != null && id.matches("\\d{1,12}")) {
			Minecraft.getInstance().execute(() -> openUri(base + "/story/view/" + id));
		}
	}

	// ---------- Zwischenablage (Windows, ueber JNA aus Minecraft) ----------

	/** @return null = ok, sonst Fehlertext. */
	static String copyImage(Path png) {
		if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) {
			Minecraft.getInstance().execute(() -> Minecraft.getInstance().keyboardHandler.setClipboard(png.toAbsolutePath().toString()));
			return "Copying pictures works on Windows - the file path was copied instead.";
		}
		try {
			BufferedImage img = javax.imageio.ImageIO.read(png.toFile());
			if (img == null) {
				return "Could not read the picture.";
			}
			int w = img.getWidth(), h = img.getHeight();
			ByteBuffer dib = ByteBuffer.allocate(40 + w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
			dib.putInt(40).putInt(w).putInt(h).putShort((short) 1).putShort((short) 32).putInt(0).putInt(w * h * 4)
					.putInt(2835).putInt(2835).putInt(0).putInt(0);
			for (int y = h - 1; y >= 0; y--) { // Zeilen von unten nach oben
				for (int x = 0; x < w; x++) {
					dib.putInt(img.getRGB(x, y) | 0xFF000000); // BGRA in Little Endian
				}
			}
			byte[] data = dib.array();
			com.sun.jna.NativeLibrary user32 = com.sun.jna.NativeLibrary.getInstance("user32");
			com.sun.jna.NativeLibrary kernel32 = com.sun.jna.NativeLibrary.getInstance("kernel32");
			boolean open = false;
			for (int i = 0; i < 10 && !open; i++) {
				open = user32.getFunction("OpenClipboard").invokeInt(new Object[] {com.sun.jna.Pointer.NULL}) != 0;
				if (!open) {
					Thread.sleep(30);
				}
			}
			if (!open) {
				return "The clipboard is busy - try again.";
			}
			try {
				user32.getFunction("EmptyClipboard").invokeInt(new Object[0]);
				com.sun.jna.Pointer mem = kernel32.getFunction("GlobalAlloc").invokePointer(new Object[] {0x0002, (long) data.length});
				if (mem == null) {
					return "Not enough memory for the clipboard.";
				}
				com.sun.jna.Pointer p = kernel32.getFunction("GlobalLock").invokePointer(new Object[] {mem});
				p.write(0, data, 0, data.length);
				kernel32.getFunction("GlobalUnlock").invokeInt(new Object[] {mem});
				if (user32.getFunction("SetClipboardData").invokePointer(new Object[] {8, mem}) == null) { // CF_DIB
					return "Windows did not take the picture.";
				}
			} finally {
				user32.getFunction("CloseClipboard").invokeInt(new Object[0]);
			}
			return null;
		} catch (Throwable e) {
			JenoXxClient.LOGGER.warn("MCStory: Kopieren fehlgeschlagen", e);
			return "Copy failed: " + e.getClass().getSimpleName();
		}
	}

	// ---------- Server ----------

	private static volatile String token = "";
	private static volatile long tokenAt;
	private static final List<Runnable> WAITING = new ArrayList<>();

	/** Vom Freunde-Server: einmaliges Token fuer MCStory (30 Minuten gueltig). */
	static void onToken(String t) {
		token = t;
		tokenAt = System.currentTimeMillis();
		List<Runnable> run;
		synchronized (WAITING) {
			run = new ArrayList<>(WAITING);
			WAITING.clear();
		}
		run.forEach(IO::execute);
	}

	/** Mit gueltigem Token ausfuehren (holt bei Bedarf ein neues). */
	private static void withToken(Runnable r, Consumer<String> fail) {
		if (!token.isEmpty() && System.currentTimeMillis() - tokenAt < 20 * 60 * 1000) {
			IO.execute(r);
			return;
		}
		if (!FriendClient.connected()) {
			fail.accept("Not connected to the JenoXx server - try again in a moment.");
			return;
		}
		synchronized (WAITING) {
			WAITING.add(r);
		}
		FriendClient.send("TOKEN", "story");
		IO.execute(() -> {
			try {
				Thread.sleep(8000);
			} catch (InterruptedException ignored) {
				return;
			}
			boolean stuck;
			synchronized (WAITING) {
				stuck = WAITING.remove(r);
			}
			if (stuck) {
				fail.accept("The JenoXx server did not answer - try again.");
			}
		});
	}

	public record Result(String error, long id, JsonObject json) {
		static Result fail(String e) {
			return new Result(e, 0, null);
		}
	}

	private static Result call(String method, String path, byte[] body, String caption) {
		String base = Plus.httpBase();
		if (base == null) {
			return Result.fail("No JenoXx server.");
		}
		try {
			HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(30))
					.header("x-jx-token", token);
			if (caption != null) {
				b.header("x-jx-caption", URLEncoder.encode(caption, StandardCharsets.UTF_8).replace("+", "%20"));
			}
			b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
			HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
			JsonObject j = JsonParser.parseString(r.body()).getAsJsonObject();
			if (r.statusCode() == 401) {
				token = "";
			}
			if (j.has("error")) {
				return Result.fail(j.get("error").getAsString());
			}
			return new Result(null, j.has("id") ? j.get("id").getAsLong() : 0, j);
		} catch (Exception e) {
			return Result.fail("Server error: " + e.getClass().getSimpleName());
		}
	}

	/** Bild in bester Qualitaet hochladen, die unter das Server-Limit passt (bis 2560 breit, JPEG ohne Farb-Unterabtastung). */
	public static void upload(Path png, String caption, Consumer<Result> done) {
		withToken(() -> {
			try {
				BufferedImage src = javax.imageio.ImageIO.read(png.toFile());
				if (src == null) {
					throw new java.io.IOException("no image");
				}
				int[][] steps = {{2560, 95}, {2560, 90}, {1920, 93}, {1920, 88}, {1600, 88}, {1280, 85}, {1280, 75}};
				byte[] jpeg = null;
				for (int[] st : steps) {
					jpeg = toJpeg(src, st[0], st[1] / 100f);
					if (jpeg.length <= 1_750_000) {
						break;
					}
				}
				done.accept(call("POST", "/story/upload", jpeg, caption));
			} catch (Exception e) {
				done.accept(Result.fail("Could not read the picture: " + e.getClass().getSimpleName()));
			}
		}, e -> done.accept(Result.fail(e)));
	}

	static byte[] toJpeg(Path png, int maxW, float quality) throws java.io.IOException {
		BufferedImage src = javax.imageio.ImageIO.read(png.toFile());
		if (src == null) {
			throw new java.io.IOException("no image");
		}
		return toJpeg(src, maxW, quality);
	}

	/** Verkleinern in Halbierungs-Schritten (scharf, ohne Treppen) und als JPEG 4:4:4 speichern. */
	static byte[] toJpeg(BufferedImage src, int maxW, float quality) throws java.io.IOException {
		int w = src.getWidth(), h = src.getHeight();
		if (w > maxW) {
			h = Math.max(1, h * maxW / w);
			w = maxW;
		}
		BufferedImage cur = src;
		int cw = src.getWidth(), ch = src.getHeight();
		do {
			int nw = Math.max(w, cw / 2), nh = Math.max(h, ch / 2);
			if (cur != src && nw == cw) {
				break;
			}
			BufferedImage next = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
			java.awt.Graphics2D g = next.createGraphics();
			g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
			g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
			g.drawImage(cur, 0, 0, nw, nh, null);
			g.dispose();
			cur = next;
			cw = nw;
			ch = nh;
		} while (cw > w);
		var writer = javax.imageio.ImageIO.getImageWritersByFormatName("jpg").next();
		var param = writer.getDefaultWriteParam();
		param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
		param.setCompressionQuality(quality);
		javax.imageio.metadata.IIOMetadata meta = writer.getDefaultImageMetadata(new javax.imageio.ImageTypeSpecifier(cur), param);
		try {
			// volle Farbaufloesung (4:4:4): kein Farbsaum an Kanten, Pixel-Texturen bleiben knackig
			var tree = (javax.imageio.metadata.IIOMetadataNode) meta.getAsTree("javax_imageio_jpeg_image_1.0");
			var comps = tree.getElementsByTagName("componentSpec");
			for (int i = 0; i < comps.getLength(); i++) {
				var c = (javax.imageio.metadata.IIOMetadataNode) comps.item(i);
				c.setAttribute("HsamplingFactor", "1");
				c.setAttribute("VsamplingFactor", "1");
			}
			meta.setFromTree("javax_imageio_jpeg_image_1.0", tree);
		} catch (Exception ignored) {
			// ohne Metadaten geht es auch (dann 4:2:0)
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		try (var ios = javax.imageio.ImageIO.createImageOutputStream(out)) {
			writer.setOutput(ios);
			writer.write(null, new javax.imageio.IIOImage(cur, null, meta), param);
		} finally {
			writer.dispose();
		}
		return out.toByteArray();
	}

	public record Story(long id, String name, long created, String caption, int likes, int dislikes, int comments, int my, boolean mine) {}

	public record Comment(long id, String uid, String name, String text) {}

	/** Liste der Storys; owner = darf alles loeschen. */
	public record Feed(List<Story> stories, String me, boolean owner) {}

	public static void list(Consumer<Result> done) {
		withToken(() -> done.accept(call("GET", "/story/list", null, null)), e -> done.accept(Result.fail(e)));
	}

	static Feed parseFeed(JsonObject j) {
		List<Story> out = new ArrayList<>();
		for (JsonElement e : j.getAsJsonArray("stories")) {
			JsonObject o = e.getAsJsonObject();
			out.add(new Story(o.get("id").getAsLong(), o.get("name").getAsString(), o.get("created").getAsLong(),
					o.get("caption").getAsString(), o.get("likes").getAsInt(), o.get("dislikes").getAsInt(),
					o.get("comments").getAsInt(), o.get("my").getAsInt(), o.get("mine").getAsBoolean()));
		}
		return new Feed(out, j.has("me") ? j.get("me").getAsString() : "", j.has("owner") && j.get("owner").getAsBoolean());
	}

	public static void vote(long id, int v, Consumer<Result> done) {
		withToken(() -> done.accept(call("POST", "/story/vote/" + id + "/" + v, null, null)), e -> done.accept(Result.fail(e)));
	}

	public static void comment(long id, String text, Consumer<Result> done) {
		withToken(() -> done.accept(call("POST", "/story/comment/" + id, text.getBytes(StandardCharsets.UTF_8), null)),
				e -> done.accept(Result.fail(e)));
	}

	public static void deleteComment(long story, long id, Consumer<Result> done) {
		withToken(() -> done.accept(call("POST", "/story/uncomment/" + story + "/" + id, null, null)), e -> done.accept(Result.fail(e)));
	}

	public static void delete(long id, Consumer<Result> done) {
		withToken(() -> done.accept(call("POST", "/story/delete/" + id, null, null)), e -> done.accept(Result.fail(e)));
	}

	public static void comments(long id, Consumer<List<Comment>> done) {
		IO.execute(() -> {
			Result r = call("GET", "/story/comments/" + id, null, null);
			List<Comment> out = new ArrayList<>();
			if (r.json != null) {
				JsonArray a = r.json.getAsJsonArray("comments");
				for (JsonElement e : a) {
					JsonObject o = e.getAsJsonObject();
					out.add(new Comment(o.get("id").getAsLong(), o.get("uid").getAsString(), o.get("name").getAsString(), o.get("text").getAsString()));
				}
			}
			done.accept(out);
		});
	}

	/** Bild einer Story (JPEG) laden. */
	public static CompletableFuture<byte[]> image(long id) {
		return CompletableFuture.supplyAsync(() -> {
			String base = Plus.httpBase();
			if (base == null) {
				return null;
			}
			try {
				HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(base + "/story/img/" + id)).timeout(Duration.ofSeconds(30)).build(),
						HttpResponse.BodyHandlers.ofByteArray());
				return r.statusCode() == 200 ? r.body() : null;
			} catch (Exception e) {
				return null;
			}
		}, IO);
	}

	/** "5 min", "3 h" ... */
	static String ago(long created) {
		long s = Math.max(0, (System.currentTimeMillis() - created) / 1000);
		if (s < 60) {
			return "now";
		}
		if (s < 3600) {
			return s / 60 + " min";
		}
		return s / 3600 + " h";
	}
}
