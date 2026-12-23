package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Gemeinsame Logik des Chat-Moduls: Absender erkennen, Duplikate stapeln, Koepfe, sanftes Einblenden. */
public final class ChatFeatures {
	public static final int HEAD_INDENT = 11;

	/** Wissen ueber eine Nachricht (Text ohne Zaehler, Absender, Skin, Anzahl). */
	public static final class Info {
		public final String text;
		public String sender;
		public PlayerSkin skin;
		public int count = 1;
		public boolean head;

		Info(String text) {
			this.text = text;
		}
	}

	public record LineInfo(Info info, boolean first) {}

	private static final Map<Component, Info> INFOS = Collections.synchronizedMap(new WeakHashMap<>());
	/** Zeile (nach Identitaet) -> Nachricht, zu der sie gehoert. */
	public static final Map<FormattedCharSequence, LineInfo> LINES = new IdentityHashMap<>();
	private static final Map<String, Pattern> PATTERNS = new HashMap<>();

	// ---- Zustand waehrend addMessageToDisplayQueue ----
	private static Info queueInfo;
	private static int queueBefore;

	// ---- Sanftes Einblenden ----
	private static float offset;
	private static long lastNs;

	private ChatFeatures() {}

	private static boolean active() {
		return Settings.CHAT.enabled;
	}

	public static Info infoFor(Component c) {
		Info i = INFOS.get(c);
		if (i == null) {
			i = analyze(c.getString());
			i.head = Settings.CHAT_HEADS.bool() && i.sender != null;
			INFOS.put(c, i);
		}
		return i;
	}

	private static Pattern pattern(String name) {
		return PATTERNS.computeIfAbsent(name, n -> Pattern.compile(
				"(?<![A-Za-z0-9_])(" + Pattern.quote(n) + ")(?![A-Za-z0-9_])\\s*(?:[>\\]:»›])"));
	}

	/** Alle Spieler, die in dieser Sitzung in der Tabliste waren (Name -> Skin), damit auch Nachrichten
	 *  ueber Spieler einen Kopf bekommen, die gerade in einer anderen Runde/Welt sind. */
	private static final Map<String, PlayerSkin> SEEN = Collections.synchronizedMap(new java.util.LinkedHashMap<>(64, .75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, PlayerSkin> e) {
			return size() > 600;
		}
	});

	private static Pattern wordPattern(String name) {
		return PATTERNS.computeIfAbsent("\u0000" + name, n -> Pattern.compile(
				"(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])"));
	}

	/**
	 * Findet den Spieler zur Nachricht: zuerst den Absender (Name vorne, danach ":" ">" "]" ...),
	 * sonst den ersten Spielernamen, der irgendwo in der Nachricht steht (z. B. "Du hast X besiegt").
	 */
	private static Info analyze(String text) {
		Info info = new Info(text);
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener conn = mc.getConnection();
		if (conn == null) {
			return info;
		}
		for (PlayerInfo pi : conn.getOnlinePlayers()) {
			String n = pi.getProfile().name();
			if (n != null && n.length() >= 2) {
				SEEN.put(n, pi.getSkin());
			}
		}
		String[] names;
		synchronized (SEEN) {
			names = SEEN.keySet().toArray(new String[0]);
		}
		// 1. Absender
		int bestIdx = Integer.MAX_VALUE;
		String bestName = null;
		for (String n : names) {
			if (!text.contains(n)) {
				continue;
			}
			Matcher m = pattern(n).matcher(text);
			if (m.find() && m.start(1) <= 40) {
				int idx = m.start(1);
				if (idx < bestIdx || (idx == bestIdx && bestName != null && n.length() > bestName.length())) {
					bestIdx = idx;
					bestName = n;
				}
			}
		}
		// 2. Sonst: erster erwaehnter Spieler
		if (bestName == null) {
			for (String n : names) {
				if (!text.contains(n)) {
					continue;
				}
				Matcher m = wordPattern(n).matcher(text);
				if (m.find()) {
					int idx = m.start();
					if (idx < bestIdx || (idx == bestIdx && bestName != null && n.length() > bestName.length())) {
						bestIdx = idx;
						bestName = n;
					}
				}
			}
		}
		if (bestName != null) {
			info.sender = bestName;
			info.skin = SEEN.get(bestName);
		}
		return info;
	}

	/** Absender (oder erster erwaehnter Spieler) in einem Text, sonst null. */
	static String senderOf(String text) {
		return analyze(text).sender;
	}

	private static Component counter(int n) {
		String s = switch (Settings.CHAT_STACK_STYLE.get()) {
			case 1 -> " (x" + n + ")";
			case 2 -> " [" + n + "]";
			default -> " x" + n;
		};
		int rgb = Settings.CHAT_STACK_COLOR.argb() & 0xFFFFFF;
		return Component.literal(s).withStyle(Style.EMPTY.withColor(rgb));
	}

	/** Uhrzeit vor die Nachricht setzen (wenn eingeschaltet). */
	static Component stamp(Component c) {
		int mode = Settings.CHAT_TIME.get();
		if (mode == 0) {
			return c;
		}
		String t = java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern(mode == 2 ? "HH:mm:ss" : "HH:mm"));
		return Component.empty().append(Component.literal(t + " ").withStyle(Style.EMPTY.withColor(Settings.CHAT_TIME_COLOR.argb() & 0xFFFFFF))).append(c);
	}

	// =============== ChatComponent.addMessage ===============

	/** Wird vor dem Hinzufuegen jeder Nachricht aufgerufen; gibt die (evtl. geaenderte) Nachricht zurueck. */
	public static Component prepare(Component original, List<GuiMessage> all, Runnable refreshTrimmed) {
		Hooks.chat = true;
		if (ChatHistory.restoring || !active()) {
			return original;
		}
		Info info = analyze(original.getString());
		original = stamp(original);
		Component result = original;
		if (Settings.CHAT_STACK.bool() && !info.text.isBlank()) {
			int look = Math.min(Settings.CHAT_STACK_LOOK.get(), all.size());
			for (int i = 0; i < look; i++) {
				Component prev = all.get(i).content();
				Info pi = INFOS.get(prev);
				String prevBase = pi != null ? pi.text : prev.getString();
				if (prevBase.equals(info.text)) {
					info.count = (pi != null ? pi.count : 1) + 1;
					all.remove(i);
					refreshTrimmed.run();
					result = original.copy().append(counter(info.count));
					ChatHistory.replace(prev, result);
					info.head = Settings.CHAT_HEADS.bool() && info.sender != null;
					INFOS.put(result, info);
					return result;
				}
			}
		}
		info.head = Settings.CHAT_HEADS.bool() && info.sender != null;
		INFOS.put(result, info);
		ChatHistory.record(result);
		return result;
	}

	// =============== ChatComponent.addMessageToDisplayQueue ===============

	public static void queueBegin(GuiMessage message, int trimmedSize) {
		queueInfo = active() ? infoFor(message.content()) : null;
		queueBefore = trimmedSize;
	}

	/** Zeilenbreite fuer den Umbruch: bei Koepfen etwas schmaler. */
	public static int wrapWidth(int width) {
		return queueInfo != null && queueInfo.head && Settings.CHAT_HEADS.bool() ? width - HEAD_INDENT : width;
	}

	public static void queueEnd(List<GuiMessage.Line> trimmed) {
		Info info = queueInfo;
		queueInfo = null;
		if (info == null) {
			return;
		}
		int added = trimmed.size() - queueBefore;
		if (added <= 0) {
			return;
		}
		// Die erste sichtbare Zeile der Nachricht steht ganz hinten in der neuen Gruppe.
		for (int i = 0; i < added; i++) {
			LINES.put(trimmed.get(i).content(), new LineInfo(info, i == added - 1));
		}
		if (LINES.size() > 2500) {
			Map<FormattedCharSequence, Boolean> alive = new IdentityHashMap<>();
			for (GuiMessage.Line l : trimmed) {
				alive.put(l.content(), Boolean.TRUE);
			}
			LINES.keySet().removeIf(k -> !alive.containsKey(k));
		}
		if (!ChatHistory.restoring && Settings.CHAT_SMOOTH.bool()) {
			Minecraft mc = Minecraft.getInstance();
			double scale = mc.options.chatScale().get();
			offset = Math.min(offset + (float) (added * 9.0 * scale), 60f);
		}
	}

	// =============== ChatComponent.render ===============

	/** Ab 1.21.11: Einrueckung der Zeile (Platz fuer den Kopf). */
	public static int indent(FormattedCharSequence seq) {
		return headLine(seq) != null ? HEAD_INDENT : 0;
	}

	/** Ab 1.21.11: Kopf vor der ersten Zeile einer Nachricht zeichnen (Koordinaten im Chat-Raum, Text beginnt bei x = 0). */
	public static void drawHead(GuiGraphicsExtractor g, FormattedCharSequence seq, int y, float opacity) {
		LineInfo li = headLine(seq);
		if (li != null && li.first()) {
			PlayerFaceExtractor.extractRenderState(g, li.info().skin, 1, y, 8, ARGB.white(opacity));
		}
	}

	private static LineInfo headLine(FormattedCharSequence seq) {
		if (active() && Settings.CHAT_HEADS.bool()) {
			LineInfo li = LINES.get(seq);
			if (li != null && li.info().head && li.info().skin != null) {
				return li;
			}
		}
		return null;
	}

	public static int drawLine(GuiGraphicsExtractor g, Font font, FormattedCharSequence seq, int x, int y, int color) {
		if (active() && Settings.CHAT_HEADS.bool()) {
			LineInfo li = LINES.get(seq);
			if (li != null && li.info().head && li.info().skin != null) {
				if (li.first()) {
					PlayerFaceExtractor.extractRenderState(g, li.info().skin, x + 1, y, 8, ARGB.color(color >>> 24, 255, 255, 255));
				}
				return drawRaw(g, font, seq, x + HEAD_INDENT, y, color);
			}
		}
		return drawRaw(g, font, seq, x, y, color);
	}

	/** Chat-Farben kommen von Vanilla mit Ausblend-Alpha: unveraendert zeichnen. */
	/** Original-Aufruf (WrapOperation), damit andere Chat-Mods ihren Teil auch zeichnen koennen. */
	public static com.llamalad7.mixinextras.injector.wrapoperation.Operation<?> op;

	private static int drawRaw(GuiGraphicsExtractor g, Font font, FormattedCharSequence seq, int x, int y, int color) {
		if (op != null) {
			op.call(g, font, seq, x, y, color);
		} else {
			g.text(font, seq, x, y, color);
		}
		return x + font.width(seq) + 1;
	}

	public static void smoothBegin(GuiGraphicsExtractor g) {
		long now = System.nanoTime();
		double dt = lastNs == 0 ? 0.016 : Math.min(0.1, (now - lastNs) / 1_000_000_000.0);
		lastNs = now;
		if (!active() || !Settings.CHAT_SMOOTH.bool()) {
			offset = 0f;
			return;
		}
		double tau = Settings.CHAT_SMOOTH_MS.get() / 1000.0 / 3.0;
		offset *= (float) Math.exp(-dt / Math.max(0.01, tau));
		if (offset < 0.15f) {
			offset = 0f;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(0f, offset);
		pushed = true;
	}

	private static boolean pushed;

	public static void smoothEnd(GuiGraphicsExtractor g) {
		if (pushed) {
			pushed = false;
			g.pose().popMatrix();
		}
	}
}
