package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Server hinzufuegen oder direkt verbinden: neben den Feldern erscheint, welcher Server das ist (Bild, Beschreibung,
 * Spieler, Ping, Version). Fragt den Server so ab, wie Minecraft es in der Server-Liste macht.
 */
public final class ServerPreview {
	record Result(String address, String error, List<Component> motd, String players, String version, int ping, byte[] icon) {}

	private static String typed = "", asked = "";
	private static long typedAt;
	private static volatile Result result;
	private static Result drawn;
	private static ResourceLocation icon;
	private static int counter;

	private ServerPreview() {}

	/** Gehoert zu diesem Bildschirm eine Vorschau? */
	static boolean wants(Screen s) {
		return Settings.CL_SERVER_PREVIEW.bool() && (s instanceof ManageServerScreen || s instanceof DirectJoinServerScreen);
	}

	static void render(Screen s, GuiGraphics g) {
		String now = "";
		for (var c : s.children()) {
			if (c instanceof EditBox e) {
				now = e.getValue().trim(); // das letzte Feld ist die Adresse
			}
		}
		if (!now.equals(typed)) {
			typed = now;
			typedAt = System.currentTimeMillis();
		}
		String address = typed;
		boolean ok = address.matches("[^\\s/]+\\.[A-Za-z0-9-]{1,}(:\\d{1,5})?|localhost(:\\d{1,5})?|\\[[0-9a-fA-F:]+](:\\d{1,5})?") && !address.endsWith(".");
		if (ok && !address.equals(asked) && System.currentTimeMillis() - typedAt > 600) {
			asked = address;
			Thread t = new Thread(() -> {
				Result r = ask(address);
				if (address.equals(asked)) {
					result = r;
				}
			}, "JenoXx-ServerPreview");
			t.setDaemon(true);
			t.start();
		}
		// Wirkt wie GUI-Groesse 2, damit neben den Feldern auch bei grosser GUI Platz ist
		int left = s.width / 2 + 108, room = s.width - left - 6;
		float k = Math.min(MenuFrame.scale(), Math.max(0.5f, room / 170f));
		int w = Math.min(210, (int) (room / k));
		if (w < 108) {
			return;
		}
		Gfx.push(g);
		Gfx.translate(g, left, Math.max(40, s.height / 4 - 4));
		Gfx.scale(g, k);
		card(g, ok, address, w);
		Gfx.pop(g);
	}

	private static void card(GuiGraphics g, boolean ok, String address, int w) {
		int x = 0, y = 0;
		var mc = Minecraft.getInstance();
		var font = mc.font;
		Result r = ok && result != null && result.address.equals(address) ? result : null;
		int h = r == null || !r.error.isEmpty() ? 58 : 104;
		Look.update();
		Ui.box(g, x, y, w, h, 16, Look.dark() ? 0xD0141416 : 0xE8F4F4F6, Ui.PANEL_RING);
		int tw = w - 24;
		if (r == null || !r.error.isEmpty()) {
			String a = r != null ? "Not reachable" : ok ? "Looking for the server" + ".".repeat((int) (System.currentTimeMillis() / 350 % 4)) : "Server preview";
			String b = r != null ? r.error : ok ? address : "Type an address to see which server it is";
			Ui.text(g, font, Ui.fit(font, a, tw), Ui.BOLD, x + 12, y + 14, r != null ? Ui.RED : Ui.TEXT);
			two(g, b, x + 12, y + 28, tw);
			return;
		}
		if (drawn != r) {
			drawn = r;
			picture(mc, r.icon);
		}
		if (icon != null) {
			g.blit(RenderPipelines.GUI_TEXTURED, icon, x + 12, y + 12, 0f, 0f, 32, 32, 32, 32, 32, 32, 0xFFFFFFFF);
		} else {
			Ui.fill(g, x + 12, y + 12, 32, 32, 9, Ui.SURFACE);
			Ui.icon(g, "server", x + 20, y + 20, 16, Ui.DIM);
		}
		Ui.text(g, font, Ui.fit(font, address, w - 62), Ui.BOLD, x + 52, y + 13, Ui.TEXT);
		int col = r.ping < 80 ? Ui.GREEN_HI : r.ping < 180 ? 0xFFFFB03A : Ui.RED;
		Ui.fill(g, x + 52, y + 29, 5, 5, 2, col);
		Ui.textScaled(g, font, Ui.fit(font, r.players + "  \u00b7  " + r.ping + " ms", Math.round((w - 72) / 0.85f)), Ui.REG, x + 61, y + 28, Ui.DIM, 0.85f);
		Ui.fill(g, x + 10, y + 52, w - 20, 26, 8, 0xD00B0B0D);
		int lines = Math.min(2, r.motd.size()), widest = 1;
		for (int i = 0; i < lines; i++) {
			widest = Math.max(widest, font.width(r.motd.get(i)));
		}
		float fit = Math.max(0.5f, Math.min(1f, (w - 28) / (float) widest));
		for (int i = 0; i < lines; i++) {
			Gfx.push(g);
			Gfx.translate(g, x + 14, y + 56 + i * 11 + (1 - fit) * 4);
			Gfx.scale(g, fit);
			Gfx.text(g, font, r.motd.get(i), 0, 0, 0xFFAAAAAA, false);
			Gfx.pop(g);
		}
		Ui.textScaled(g, font, Ui.fit(font, r.version, Math.round(tw / 0.8f)), Ui.REG, x + 12, y + 86, Ui.MUTE, 0.8f);
	}

	/** Nur das Bild eines Servers; null = keins. */
	static byte[] iconOf(String address) {
		return ask(address).icon;
	}

	private static void two(GuiGraphics g, String s, int x, int y, int w) {
		var font = Minecraft.getInstance().font;
		float k = 0.85f;
		int room = Math.round(w / k), cut = s.length();
		while (cut > 1 && Ui.width(font, s.substring(0, cut)) > room) {
			int sp = s.lastIndexOf(' ', cut - 1);
			cut = sp > 0 ? sp : cut - 1;
		}
		Ui.textScaled(g, font, s.substring(0, cut), Ui.REG, x, y, Ui.DIM, k);
		if (cut < s.length()) {
			Ui.textScaled(g, font, Ui.fit(font, s.substring(cut).trim(), room), Ui.REG, x, y + 11, Ui.DIM, k);
		}
	}

	/** Server-Bild als eigene Textur; null = geht nicht. */
	static ResourceLocation texture(byte[] png) {
		ResourceLocation old = icon;
		icon = null;
		picture(Minecraft.getInstance(), png);
		ResourceLocation made = icon;
		icon = old;
		return made;
	}

	private static void picture(Minecraft mc, byte[] png) {
		if (icon != null) {
			mc.getTextureManager().release(icon);
			icon = null;
		}
		if (png == null) {
			return;
		}
		try {
			NativeImage img = MusicHud.decode(png);
			icon = ResourceLocation.fromNamespaceAndPath(JenoXxClient.MOD_ID, "server_icon_" + (counter++));
			mc.getTextureManager().register(icon, new DynamicTexture(() -> "JenoXx server", img));
		} catch (Throwable e) {
			icon = null;
		}
	}

	// ---- Abfrage (Minecraft "Server List Ping") ----

	static Result ask(String address) {
		String host = address;
		int port = 25565;
		boolean own = false;
		int c = address.lastIndexOf(':');
		if (c > 0 && address.indexOf(']') < c && (address.indexOf(':') == c || address.startsWith("["))) {
			host = address.substring(0, c);
			try {
				port = Integer.parseInt(address.substring(c + 1));
			} catch (NumberFormatException e) {
				return fail(address, "The port is not a number");
			}
			own = true;
		}
		host = host.replace("[", "").replace("]", "");
		String to = host;
		if (!own) {
			String[] srv = srv(host);
			if (srv != null) {
				to = srv[0];
				port = Integer.parseInt(srv[1]);
			}
		}
		if (port < 1 || port > 65535) {
			return fail(address, "This port does not exist");
		}
		try (Socket s = new Socket()) {
			s.setSoTimeout(5000);
			s.setTcpNoDelay(true);
			InetSocketAddress at = new InetSocketAddress(to, port);
			if (at.isUnresolved()) {
				return fail(address, "There is no server with this name");
			}
			s.connect(at, 5000);
			DataOutputStream out = new DataOutputStream(s.getOutputStream());
			DataInputStream in = new DataInputStream(s.getInputStream());
			ByteArrayOutputStream b = new ByteArrayOutputStream();
			DataOutputStream d = new DataOutputStream(b);
			varInt(d, 0);
			varInt(d, net.minecraft.SharedConstants.getProtocolVersion());
			byte[] h = host.getBytes(StandardCharsets.UTF_8);
			varInt(d, h.length);
			d.write(h);
			d.writeShort(port);
			varInt(d, 1);
			packet(out, b.toByteArray());
			packet(out, new byte[] {0});
			varInt(in);
			if (varInt(in) != 0) {
				return fail(address, "This is not a Minecraft server");
			}
			int n = varInt(in);
			if (n < 2 || n > 1_000_000) {
				return fail(address, "This is not a Minecraft server");
			}
			byte[] json = new byte[n];
			in.readFully(json);
			long t = System.nanoTime();
			b.reset();
			varInt(d, 1);
			d.writeLong(t);
			packet(out, b.toByteArray());
			int ping;
			try {
				varInt(in);
				varInt(in);
				in.readLong();
				ping = (int) ((System.nanoTime() - t) / 1_000_000);
			} catch (IOException e) {
				ping = 0;
			}
			return parse(address, JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject(), ping);
		} catch (Exception e) {
			return fail(address, "The server is offline or does not answer");
		}
	}

	private static Result fail(String address, String why) {
		return new Result(address, why, List.of(), "", "", 0, null);
	}

	/** Umleitung (SRV-Eintrag) wie in Minecraft; null = keine. */
	private static String[] srv(String host) {
		try {
			var env = new java.util.Hashtable<String, String>();
			env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
			env.put("java.naming.provider.url", "dns:");
			env.put("com.sun.jndi.dns.timeout.retries", "1");
			env.put("com.sun.jndi.dns.timeout.initial", "1500");
			var a = new javax.naming.directory.InitialDirContext(env).getAttributes("_minecraft._tcp." + host, new String[] {"SRV"}).get("srv");
			if (a != null) {
				String[] p = a.get().toString().split(" ", 4);
				return new String[] {p[3].replaceAll("\\.$", ""), p[2]};
			}
		} catch (Throwable e) {
			// kein Eintrag: normale Adresse
		}
		return null;
	}

	private static void packet(DataOutputStream out, byte[] data) throws IOException {
		varInt(out, data.length);
		out.write(data);
		out.flush();
	}

	private static void varInt(DataOutputStream out, int v) throws IOException {
		while ((v & ~0x7F) != 0) {
			out.writeByte(v & 0x7F | 0x80);
			v >>>= 7;
		}
		out.writeByte(v);
	}

	private static int varInt(DataInputStream in) throws IOException {
		int v = 0;
		for (int i = 0; i < 5; i++) {
			int b = in.readUnsignedByte();
			v |= (b & 0x7F) << (7 * i);
			if ((b & 0x80) == 0) {
				return v;
			}
		}
		throw new IOException("varint");
	}

	private static Result parse(String address, JsonObject o, int ping) {
		String players = "", version = "";
		if (o.has("players") && o.get("players").isJsonObject()) {
			JsonObject p = o.getAsJsonObject("players");
			players = String.format(Locale.GERMANY, "%,d / %,d", p.get("online").getAsInt(), p.get("max").getAsInt());
		}
		if (o.has("version") && o.get("version").isJsonObject() && o.getAsJsonObject("version").has("name")) {
			version = o.getAsJsonObject("version").get("name").getAsString().replaceAll("\u00A7.", "");
		}
		List<MutableComponent> lines = new ArrayList<>(List.of(Component.empty()));
		if (o.has("description")) {
			motd(o.get("description"), Style.EMPTY, lines, 0);
		}
		byte[] png = null;
		try {
			String f = o.has("favicon") ? o.get("favicon").getAsString() : "";
			if (f.startsWith("data:image/png;base64,")) {
				png = Base64.getMimeDecoder().decode(f.substring(22));
			}
		} catch (RuntimeException e) {
			// kaputtes Bild: ohne
		}
		return new Result(address, "", new ArrayList<>(lines), players, version, ping, png);
	}

	private static final Map<String, Integer> COLORS = Map.ofEntries(Map.entry("black", 0), Map.entry("dark_blue", 0xAA), Map.entry("dark_green", 0xAA00),
			Map.entry("dark_aqua", 0xAAAA), Map.entry("dark_red", 0xAA0000), Map.entry("dark_purple", 0xAA00AA), Map.entry("gold", 0xFFAA00), Map.entry("gray", 0xAAAAAA),
			Map.entry("dark_gray", 0x555555), Map.entry("blue", 0x5555FF), Map.entry("green", 0x55FF55), Map.entry("aqua", 0x55FFFF), Map.entry("red", 0xFF5555),
			Map.entry("light_purple", 0xFF55FF), Map.entry("yellow", 0xFFFF55), Map.entry("white", 0xFFFFFF));

	/** Beschreibung (Text oder verschachteltes JSON) in Zeilen mit Farben umwandeln. */
	private static void motd(JsonElement e, Style st, List<MutableComponent> lines, int depth) {
		if (depth > 12) {
			return;
		}
		if (e instanceof JsonArray a) {
			for (JsonElement q : a) {
				motd(q, st, lines, depth + 1);
			}
			return;
		}
		String text = "";
		if (e.isJsonPrimitive()) {
			text = e.getAsString();
		} else if (e instanceof JsonObject o) {
			if (o.has("color")) {
				String c = o.get("color").getAsString();
				try {
					Integer v = c.startsWith("#") ? Integer.valueOf(Integer.parseInt(c.substring(1), 16)) : COLORS.get(c);
					if (v != null) {
						st = st.withColor(v.intValue());
					}
				} catch (NumberFormatException x) {
					// unbekannte Farbe
				}
			}
			if (o.has("bold")) {
				st = st.withBold(o.get("bold").getAsBoolean());
			}
			if (o.has("italic")) {
				st = st.withItalic(o.get("italic").getAsBoolean());
			}
			text = o.has("text") ? o.get("text").getAsString() : "";
		}
		String[] parts = text.split("\n", -1);
		for (int i = 0; i < parts.length; i++) {
			if (i > 0) {
				lines.add(Component.empty());
			}
			String p = i == 0 ? parts[i] : parts[i].stripLeading();
			if (!p.isEmpty()) {
				lines.get(lines.size() - 1).append(Component.literal(p).withStyle(st));
			}
		}
		if (e instanceof JsonObject o && o.has("extra")) {
			motd(o.get("extra"), st, lines, depth + 1);
		}
	}
}
