package dev.jenoxx.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Tasten und Packs mit einem anderen JenoXx-Spieler teilen. Der andere bekommt eine Nachricht mit [Open] und entscheidet
 * selbst, was er uebernimmt. Tasten stehen gleich in der Nachricht, ein Pack geht danach direkt zu ihm (SharePack).
 */
public final class Share {
	/** Eine Taste: id "mc:name" (Minecraft und andere Mods), "jx:modul" oder "jx:modul/einstellung". */
	public record Key(String id, String group, String label, String key, boolean changed) {}

	/** Was mir jemand geschickt hat. */
	public record Offer(String id, String from, String kind, String code, JsonObject data, long time) {}

	private static final Map<String, Offer> OFFERS = new LinkedHashMap<>();
	private static final long OPEN = 30 * 60 * 1000L;
	private static final int MAX_JSON = 200_000;

	private Share() {}

	// ---------- Tasten lesen und setzen ----------

	/** Alle Tasten, die sich teilen lassen: Minecraft, andere Mods, JenoXx. */
	public static List<Key> mine() {
		List<Key> out = new ArrayList<>();
		for (KeyMapping km : Minecraft.getInstance().options.keyMappings) {
			if (km == JenoXxClient.menuKey || km.getName().startsWith("key.debug") || km.isUnbound() && km.isDefault()) {
				continue;
			}
			out.add(new Key("mc:" + km.getName(), KeyCat.of(km), I18n.get(km.getName()), km.saveString(), !km.isDefault()));
		}
		for (ClientModule m : ClientModule.ALL) {
			if (usable(m) && m.isBound()) {
				out.add(new Key("jx:" + m.id, "JenoXx mods", m.name, m.key.getName(), true));
			}
		}
		for (ClientModule m : ClientModule.ALL) {
			for (Setting s : m.settings) {
				if (s.type == Setting.Type.KEY && s.isKeyBound()) {
					out.add(new Key("jx:" + m.id + "/" + s.id, "JenoXx menu and actions", m == Settings.CLIENT ? s.label : m.name + ": " + s.label, s.getKey().getName(), true));
				}
			}
		}
		// gleiche Gruppen zusammen, Reihenfolge bleibt
		Map<String, List<Key>> groups = new LinkedHashMap<>();
		out.forEach(k -> groups.computeIfAbsent(k.group(), x -> new ArrayList<>()).add(k));
		out.clear();
		groups.values().forEach(out::addAll);
		return out;
	}

	private static boolean usable(ClientModule m) {
		return !m.pageOnly && !m.menuHidden && m.action == null;
	}

	private static KeyMapping mapping(String id) {
		for (KeyMapping km : Minecraft.getInstance().options.keyMappings) {
			if (id.equals("mc:" + km.getName())) {
				return km;
			}
		}
		return null;
	}

	private static ClientModule module(String id) {
		String m = id.substring(3), name = m.contains("/") ? m.substring(0, m.indexOf('/')) : m;
		return ClientModule.ALL.stream().filter(x -> x.id.equals(name)).findFirst().orElse(null);
	}

	private static Setting setting(String id) {
		ClientModule m = module(id);
		String s = id.substring(id.indexOf('/') + 1);
		return m == null ? null : m.settings.stream().filter(x -> x.type == Setting.Type.KEY && x.id.equals(s)).findFirst().orElse(null);
	}

	/** Meine jetzige Taste dafuer, null = gibt es hier nicht (Mod fehlt). */
	public static String current(String id) {
		if (id.startsWith("mc:")) {
			KeyMapping km = mapping(id);
			return km == null || km == JenoXxClient.menuKey ? null : km.saveString();
		}
		if (!id.startsWith("jx:")) {
			return null;
		}
		if (id.contains("/")) {
			Setting s = setting(id);
			return s == null ? null : s.getKey().getName();
		}
		ClientModule m = module(id);
		return m == null || !usable(m) ? null : m.key.getName();
	}

	/** So steht die Taste fuer Menschen da. */
	public static String show(String key) {
		try {
			InputConstants.Key k = InputConstants.getKey(key);
			return k.equals(InputConstants.UNKNOWN) ? "None" : k.getDisplayName().getString();
		} catch (RuntimeException e) {
			return "?";
		}
	}

	/** Tasten uebernehmen; Ergebnis: was vorher galt (zum Zuruecknehmen). */
	public static Map<String, String> apply(Map<String, String> keys) {
		Map<String, String> before = new LinkedHashMap<>();
		for (var e : keys.entrySet()) {
			String id = e.getKey(), old = current(id);
			InputConstants.Key k;
			try {
				k = InputConstants.getKey(e.getValue());
			} catch (RuntimeException bad) {
				continue;
			}
			if (old == null || old.equals(k.getName()) || id.equals("jx:" + Settings.CLIENT.id + "/" + Settings.CL_MENU_KEY.id) && k.equals(InputConstants.UNKNOWN)) {
				continue; // das Menue muss immer eine Taste haben
			}
			before.put(id, old);
			if (id.startsWith("mc:")) {
				mapping(id).setKey(k);
			} else if (id.contains("/")) {
				setting(id).setKey(k);
			} else {
				module(id).key = k;
			}
		}
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
		Settings.save();
		return before;
	}

	// ---------- Schicken ----------

	/** false = zu viel auf einmal. */
	public static boolean sendKeys(String to, List<Key> keys) {
		JsonArray a = new JsonArray();
		for (Key k : keys) {
			JsonArray e = new JsonArray();
			e.add(k.id());
			e.add(k.group());
			e.add(k.label());
			e.add(k.key());
			a.add(e);
		}
		JsonObject o = new JsonObject();
		o.add("k", a);
		return send(to, "keys", o);
	}

	static boolean send(String to, String kind, JsonObject o) {
		String data = pack(o.toString());
		if (data.length() > 7000) {
			return false;
		}
		FriendClient.send("SHARE", to, kind, data);
		return true;
	}

	private static String pack(String s) {
		try {
			ByteArrayOutputStream b = new ByteArrayOutputStream();
			try (GZIPOutputStream z = new GZIPOutputStream(b)) {
				z.write(s.getBytes(StandardCharsets.UTF_8));
			}
			return Base64.getUrlEncoder().withoutPadding().encodeToString(b.toByteArray());
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	private static JsonObject unpack(String s) throws java.io.IOException {
		try (GZIPInputStream z = new GZIPInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(s)))) {
			byte[] b = z.readNBytes(MAX_JSON);
			return JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	/** Fremder Text: keine Farbcodes und Steuerzeichen, nicht endlos lang. */
	static String clean(String s, int max) {
		String t = s.replaceAll("[\\p{Cntrl}\u00a7]", "").trim();
		return t.length() > max ? t.substring(0, max) : t;
	}

	/** Die Tasten aus einem Angebot. */
	public static List<Key> keys(Offer o) {
		List<Key> out = new ArrayList<>();
		if (o.data().has("k") && o.data().get("k").isJsonArray()) {
			for (JsonElement e : o.data().getAsJsonArray("k")) {
				if (e.isJsonArray() && e.getAsJsonArray().size() == 4 && out.size() < 600) {
					JsonArray a = e.getAsJsonArray();
					out.add(new Key(a.get(0).getAsString(), clean(a.get(1).getAsString(), 40), clean(a.get(2).getAsString(), 60), a.get(3).getAsString(), true));
				}
			}
		}
		return out;
	}

	// ---------- Vom Server ----------

	/** SHARED id von art code daten */
	static void onShared(String[] p) {
		if (p.length < 6) {
			return;
		}
		int who = Settings.FR_SHARE.get();
		if (who == 2 || who == 1 && !FriendClient.isFriend(p[2])) {
			FriendClient.send("SHAREANS", p[1], "off");
			return;
		}
		Offer o;
		try {
			o = new Offer(p[1], p[2], p[3], p[4], unpack(p[5]), System.currentTimeMillis());
		} catch (Exception e) {
			return; // kaputt oder von einer neueren Version
		}
		synchronized (OFFERS) {
			OFFERS.values().removeIf(x -> System.currentTimeMillis() - x.time() > OPEN);
			if (OFFERS.size() >= 10) {
				OFFERS.remove(OFFERS.keySet().iterator().next());
			}
			OFFERS.put(o.id(), o);
		}
		boolean pack = o.kind().equals("pack");
		String what = pack ? "the pack \"" + clean(SharePack.str(o.data(), "n"), 40) + "\"" : keys(o).size() + " hotkeys";
		Component text = Component.literal(o.from() + " wants to share " + what + " with you.").withStyle(ChatFormatting.WHITE)
				.append(link(" [Open]", ChatFormatting.GREEN, "/jxshare open " + o.id())).append(link(" [No thanks]", ChatFormatting.GRAY, "/jxshare no " + o.id()));
		chat(text);
		FriendToasts.show(o.from() + " shares " + (pack ? "a pack" : "hotkeys"), "Open the chat and click [Open]", o.from(), FriendToasts.GOLD);
	}

	private static Component link(String label, ChatFormatting color, String cmd) {
		return Component.literal(label).withStyle(Style.EMPTY.withColor(color).withBold(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, cmd)));
	}

	static void chat(Component text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.displayClientMessage(Component.literal("[JenoXx] ").withStyle(ChatFormatting.BLUE).append(text), false);
			mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 1.6F, 0.6F));
		}
	}

	/** SHAREANS id antwort name */
	static void onAnswer(String[] p) {
		if (p.length < 4) {
			return;
		}
		boolean pack = SharePack.answered(p[1], p[2]);
		String text = switch (p[2]) {
			case "yes" -> p[3] + " opened what you shared.";
			case "done" -> p[3] + (pack ? " got your pack." : " uses your hotkeys now.");
			case "off" -> p[3] + " does not want to get shared things.";
			default -> p[3] + " said no thanks.";
		};
		if (!p[2].equals("yes")) {
			FriendToasts.show("Sharing", text, p[3], p[2].equals("done") ? FriendToasts.GREEN : FriendToasts.GREY);
		}
	}

	public static Offer offer(String id) {
		synchronized (OFFERS) {
			Offer o = OFFERS.get(id);
			return o != null && System.currentTimeMillis() - o.time() < OPEN ? o : null;
		}
	}

	static void answer(Offer o, String how) {
		FriendClient.send("SHAREANS", o.id(), how);
		if (!how.equals("yes")) {
			synchronized (OFFERS) {
				OFFERS.remove(o.id());
			}
		}
	}

	/** Klick auf [Open] / [No thanks] im Chat (auch als Befehl). true = gehoert uns. */
	public static boolean handleCommand(String cmd) {
		String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
		if (!c.startsWith("jxshare ")) {
			return false;
		}
		String[] a = c.split(" ");
		Offer o = a.length == 3 ? offer(a[2]) : null;
		if (o == null) {
			FriendToasts.show("Sharing", "This is no longer open.", "!", FriendToasts.GREY);
		} else if (a[1].equals("no")) {
			answer(o, "no");
			FriendToasts.show("Sharing", "You said no thanks.", o.from(), FriendToasts.GREY);
		} else {
			answer(o, "yes");
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> mc.setScreen(o.kind().equals("pack") ? new SharePackScreen(null, null, o) : new ShareKeysScreen(null, null, o)));
		}
		return true;
	}
}
