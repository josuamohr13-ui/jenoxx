package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Voice Chat Overlay fuer Simple Voice Chat: eigene, aufgeraeumte Gruppen-Anzeige mit kleinen Koepfen, Namen und
 * einem Leuchten bei jedem, der gerade spricht - dazu der eigene Mikrofon-Status. Simple Voice Chat wird nur ueber
 * Reflection gelesen (keine feste Abhaengigkeit): ohne die Mod bleibt die Anzeige einfach leer.
 */
public final class VoiceHud {
	private VoiceHud() {}

	private record Member(UUID id, String name, boolean inGroup) {}

	public static final boolean SVC = FabricLoader.getInstance().isModLoaded("voicechat");

	private static boolean broken;
	private static Method getStateManager, getGroupMembers, getClient, getTalkCache, isTalking, isWhispering;
	private static Method smGroup, smMuted, smDisabled, smDisconnected, smOwnId, groupName, psUuid, psName;

	private static final List<Member> members = new ArrayList<>();
	private static String group;
	private static boolean muted, deaf, offline;
	private static UUID ownId;
	/** Zeitpunkt, bis zu dem jemand als "spricht" gilt (fuer weiches Ausblenden). */
	private static final Map<UUID, Long> talkUntil = new HashMap<>();
	private static final Map<UUID, Boolean> whisper = new HashMap<>();
	private static int timer;

	private static boolean init() {
		if (!SVC || broken) {
			return false;
		}
		if (getStateManager != null) {
			return true;
		}
		try {
			Class<?> cm = Class.forName("de.maxhenkel.voicechat.voice.client.ClientManager");
			Class<?> gcm = Class.forName("de.maxhenkel.voicechat.voice.client.GroupChatManager");
			Class<?> psm = Class.forName("de.maxhenkel.voicechat.voice.client.ClientPlayerStateManager");
			Class<?> cv = Class.forName("de.maxhenkel.voicechat.voice.client.ClientVoicechat");
			Class<?> tc = Class.forName("de.maxhenkel.voicechat.voice.client.TalkCache");
			Class<?> ps = Class.forName("de.maxhenkel.voicechat.voice.common.PlayerState");
			Class<?> cg = Class.forName("de.maxhenkel.voicechat.voice.common.ClientGroup");
			getStateManager = cm.getMethod("getPlayerStateManager");
			getClient = cm.getMethod("getClient");
			getGroupMembers = gcm.getMethod("getGroupMembers", boolean.class);
			getTalkCache = cv.getMethod("getTalkCache");
			isTalking = tc.getMethod("isTalking", UUID.class);
			isWhispering = tc.getMethod("isWhispering", UUID.class);
			smGroup = psm.getMethod("getGroup");
			smMuted = psm.getMethod("isMuted");
			smDisabled = psm.getMethod("isDisabled");
			smDisconnected = psm.getMethod("isDisconnected");
			smOwnId = psm.getMethod("getOwnID");
			groupName = cg.getMethod("getName");
			psUuid = ps.getMethod("getUuid");
			psName = ps.getMethod("getName");
			return true;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			broken = true;
			JenoXxClient.LOGGER.warn("Voice Chat Overlay: Simple Voice Chat konnte nicht gelesen werden ({})", e.toString());
			return false;
		}
	}

	/** Gruppe, Mitglieder und wer spricht - jeden Tick (Sprechen) bzw. alle 10 Ticks (Mitglieder). */
	public static void tick(Minecraft mc) {
		if (!Settings.VOICE.enabled || mc.player == null || !init()) {
			return;
		}
		try {
			Object sm = getStateManager.invoke(null);
			if (timer++ % 10 == 0) {
				members.clear();
				Object g = smGroup.invoke(sm);
				group = g == null ? null : (String) groupName.invoke(g);
				ownId = (UUID) smOwnId.invoke(sm);
				@SuppressWarnings("unchecked")
				List<Object> list = (List<Object>) getGroupMembers.invoke(null, true);
				for (Object p : list) {
					members.add(new Member((UUID) psUuid.invoke(p), (String) psName.invoke(p), true));
				}
				muted = (Boolean) smMuted.invoke(sm);
				deaf = (Boolean) smDisabled.invoke(sm);
				offline = (Boolean) smDisconnected.invoke(sm);
			}
			Object client = getClient.invoke(null);
			Object talk = client == null ? null : getTalkCache.invoke(client);
			if (talk == null) {
				return;
			}
			long now = System.currentTimeMillis();
			List<UUID> ids = new ArrayList<>();
			for (Member m : members) {
				ids.add(m.id());
			}
			if (Settings.VC_NEARBY.bool()) {
				for (AbstractClientPlayer p : mc.level.players()) {
					ids.add(p.getUUID());
				}
			}
			ids.add(mc.player.getUUID());
			for (UUID id : ids) {
				if ((Boolean) isTalking.invoke(talk, id)) {
					talkUntil.put(id, now + 250);
					whisper.put(id, (Boolean) isWhispering.invoke(talk, id));
				}
			}
		} catch (ReflectiveOperationException | RuntimeException e) {
			broken = true;
			JenoXxClient.LOGGER.warn("Voice Chat Overlay: Fehler beim Lesen von Simple Voice Chat ({})", e.toString());
		}
	}

	/** 0 = still, 1 = spricht gerade (weich ausgeblendet). */
	private static float talking(UUID id) {
		Long t = talkUntil.get(id);
		if (t == null) {
			return 0f;
		}
		long left = t - System.currentTimeMillis();
		return left > 0 ? 1f : Math.max(0f, 1f + left / 300f);
	}

	/** Vom Mixin: Simple Voice Chat soll seine eigenen Gruppen-Koepfe nicht zeichnen. */
	public static boolean hideSvcGroupHud() {
		return Settings.VOICE.enabled && Settings.VC_HIDE_SVC.bool();
	}

	public static void render(GuiGraphicsExtractor g, Minecraft mc) {
		if (mc.player == null) {
			return;
		}
		List<Member> list = new ArrayList<>();
		String title = group;
		boolean preview = HudEditorScreen.active && (!SVC || members.isEmpty());
		UUID me = mc.player.getUUID();
		if (preview) {
			title = "Friends";
			list.add(new Member(me, mc.player.getName().getString(), true));
			list.add(new Member(new UUID(0, 1), "Alex", true));
			list.add(new Member(new UUID(0, 2), "Steve", true));
			talkUntil.put(new UUID(0, 1), System.currentTimeMillis() + 500);
		} else {
			if (!SVC || broken) {
				return;
			}
			for (Member m : members) {
				if (m.id().equals(me) && !Settings.VC_SELF.bool()) {
					continue;
				}
				list.add(m);
			}
			if (Settings.VC_NEARBY.bool()) {
				for (AbstractClientPlayer p : mc.level.players()) {
					UUID id = p.getUUID();
					if (id.equals(me) || talking(id) <= 0 || list.stream().anyMatch(x -> x.id().equals(id))) {
						continue;
					}
					list.add(new Member(id, p.getName().getString(), false));
				}
			}
			if (Settings.VC_ONLY_TALKING.bool()) {
				list.removeIf(m -> talking(m.id()) <= 0);
			}
		}
		boolean status = Settings.VC_STATUS.bool() && (muted || deaf || offline) && !preview;
		if (list.isEmpty() && !status && (title == null || !Settings.VC_GROUP.bool())) {
			return;
		}
		Font font = mc.font;
		int talkCol = 0xFF000000 | Settings.VC_TALK_COLOR.rgb();
		boolean row = Settings.VC_LAYOUT.get() == 1;
		int face = row ? 14 : 10;
		int pad = 4;
		// Groesse
		int w;
		int h = pad;
		boolean showTitle = Settings.VC_GROUP.bool() && title != null;
		int titleW = showTitle ? Math.round(font.width(title) * 0.75f) + 14 : 0;
		if (showTitle) {
			h += 11;
		}
		if (row) {
			w = Math.max(titleW, list.size() * (face + 5) - 5) + pad * 2;
			h += list.isEmpty() ? 0 : face + 3;
		} else {
			int nameW = 0;
			for (Member m : list) {
				nameW = Math.max(nameW, font.width(m.name()));
			}
			w = Math.max(titleW, face + 5 + nameW + 14) + pad * 2;
			h += list.size() * (face + 3);
		}
		String st = offline ? "Voice chat offline" : deaf ? "Sound off" : muted ? "Muted" : null;
		if (status) {
			w = Math.max(w, font.width(st) + 16 + pad * 2);
			h += 11;
		}
		h += pad - 2;
		HudSettings hud = Settings.VC_HUD;
		HudRenderer.begin(g, hud, w, h);
		HudRenderer.background(g, hud, w, h);
		int y = pad;
		if (showTitle) {
			Ui.icon(g, "friends", pad, y, 8, Ui.BLUE_TEXT);
			Gfx.push(g);
			Gfx.translate(g, pad + 11, y + 1);
			Gfx.scale(g, 0.75f);
			Gfx.text(g, font, title, 0, 0, Ui.BLUE_TEXT, true);
			Gfx.pop(g);
			y += 11;
		}
		int x = pad;
		for (Member m : list) {
			float t = talking(m.id());
			boolean wsp = Boolean.TRUE.equals(whisper.get(m.id()));
			int ring = t > 0 ? Draw.withAlpha(wsp ? 0xFF7CC4FF : talkCol, t) : 0x50000000;
			int fx = row ? x : pad;
			// Leuchten + Rand, dann der Kopf
			if (t > 0) {
				g.fill(fx - 2, y - 2, fx + face + 2, y + face + 2, Draw.withAlpha(ring, t * 0.35f));
			}
			g.fill(fx - 1, y - 1, fx + face + 1, y + face + 1, ring);
			if (!Gfx.face(g, m.id(), fx, y, face)) {
				g.fill(fx, y, fx + face, y + face, 0xFF3A3F48);
				Gfx.text(g, font, m.name().substring(0, 1), fx + (face - font.width(m.name().substring(0, 1))) / 2 + 1,
						y + (face - 8) / 2 + 1, 0xFFFFFFFF, true);
			}
			if (!m.inGroup()) {
				g.fill(fx, y, fx + face, y + face, 0x40000000);
			}
			if (row) {
				x += face + 5;
			} else {
				int col = t > 0 ? 0xFFFFFFFF : m.inGroup() ? 0xFFC8CDD5 : 0xFF8A919D;
				Gfx.text(g, font, m.name(), pad + face + 5, y + (face - 8) / 2 + 1, col, true);
				if (t > 0) {
					Ui.icon(g, "mic", w - pad - 9, y + (face - 8) / 2, 8, Draw.withAlpha(talkCol, t));
				}
				y += face + 3;
			}
		}
		if (row && !list.isEmpty()) {
			y += face + 3;
		}
		if (status) {
			Ui.icon(g, deaf ? "speaker_off" : "mic_off", pad, y, 8, 0xFFFF6B6B);
			Gfx.text(g, font, st, pad + 12, y, 0xFFFF8A8A, true);
		}
		HudRenderer.end(g);
	}
}
