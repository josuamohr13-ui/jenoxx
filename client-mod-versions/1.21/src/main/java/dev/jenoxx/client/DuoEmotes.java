package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Locale;

/**
 * Duo-Emotes mit einem anderen JenoXx-Spieler: Handschlag, Umarmung und Boxkampf (am Ende fallen beide um und
 * Sterne kreisen um ihre Koepfe). Ablauf: einladen (Emote im Rad waehlen, waehrend jemand neben dir steht),
 * der andere waehlt dasselbe Emote = Zusage, dann spielen beide ihre Rolle (a = Einlader, b = Partner).
 * Andere sehen das ganz normal ueber EMOTE ("duo_boxing_a" usw.).
 */
public final class DuoEmotes {
	public static final String[] KINDS = {"handshake", "hug", "boxing"};
	public static final String[] NAMES = {"Handshake", "Big Hug", "Boxing Match"};
	private static final float PI = (float) Math.PI;
	/** So nah muss der Partner stehen (Bloecke). */
	private static final double RANGE = 4.0;
	/** So lange gilt eine Einladung (ms). */
	private static final long VALID = 30_000;

	private record Invite(String name, String kind, long time) {
		boolean fresh() {
			return System.currentTimeMillis() - time < VALID;
		}
	}

	private static Invite outgoing;
	private static Invite incoming;
	/** Partner des laufenden eigenen Duo-Emotes (zum Hinschauen). */
	private static String partner;

	private DuoEmotes() {}

	public static String nameOf(String kind) {
		for (int i = 0; i < KINDS.length; i++) {
			if (KINDS[i].equals(kind)) {
				return NAMES[i];
			}
		}
		return kind;
	}

	// ---------- Einladen / Zusagen ----------

	/** Duo-Emote im Rad gewaehlt: offene Einladung annehmen oder den naechsten Spieler einladen. */
	public static void request(String kind) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}
		if (incoming != null && incoming.kind().equals(kind) && incoming.fresh() && near(mc, incoming.name()) != null) {
			String from = incoming.name();
			incoming = null;
			FriendClient.sendDuo(from, "accept", kind);
			start(kind, "b", from);
			return;
		}
		Player target = nearest(mc);
		if (target == null) {
			say(mc, "Stand right next to another JenoXx player to do a " + nameOf(kind) + ".");
			return;
		}
		String name = target.getName().getString();
		outgoing = new Invite(name, kind, System.currentTimeMillis());
		FriendClient.sendDuo(name, "invite", kind);
		say(mc, "Asked " + name + " for a " + nameOf(kind) + " - waiting for them to pick it too...");
	}

	/** Nachricht vom Freunde-Server (DUO name aktion art). */
	public static void onRemote(String from, String action, String kind) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		switch (action) {
			case "invite" -> {
				incoming = new Invite(from, kind, System.currentTimeMillis());
				say(mc, from + " wants a " + nameOf(kind) + " with you! Open the emote wheel and pick \"" + nameOf(kind) + "\" to join.");
			}
			case "accept" -> {
				if (outgoing != null && outgoing.name().equalsIgnoreCase(from) && outgoing.kind().equals(kind) && outgoing.fresh()) {
					outgoing = null;
					start(kind, "a", from);
				}
			}
			case "cancel" -> {
				if (incoming != null && incoming.name().equalsIgnoreCase(from)) {
					incoming = null;
				}
				if (partner != null && partner.equalsIgnoreCase(from)) {
					partner = null;
					Emotes.stop();
				}
			}
			default -> { }
		}
	}

	private static void start(String kind, String role, String with) {
		partner = with;
		Emotes.playDirect("duo_" + kind + "_" + role);
	}

	/** Eigenes Emote wurde beendet (z. B. durch Bewegen): dem Partner Bescheid geben. */
	static void localStopped(String id) {
		if (id.startsWith("duo_") && partner != null) {
			String kind = id.substring(4, id.lastIndexOf('_'));
			FriendClient.sendDuo(partner, "cancel", kind);
			partner = null;
		}
	}

	private static Player nearest(Minecraft mc) {
		Player best = null;
		double bestD = RANGE * RANGE;
		for (Player p : mc.level.players()) {
			if (p == mc.player) {
				continue;
			}
			double d = p.distanceToSqr(mc.player);
			if (d < bestD) {
				bestD = d;
				best = p;
			}
		}
		return best;
	}

	private static Player near(Minecraft mc, String name) {
		for (Player p : mc.level.players()) {
			if (p != mc.player && p.getName().getString().equalsIgnoreCase(name) && p.distanceToSqr(mc.player) < RANGE * RANGE * 4) {
				return p;
			}
		}
		return null;
	}

	private static void say(Minecraft mc, String msg) {
		mc.player.displayClientMessage(Component.literal("§b[Emotes] §f" + msg), false);
	}

	// ---------- Jeden Tick ----------

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			outgoing = incoming = null;
			partner = null;
			return;
		}
		if (outgoing != null && !outgoing.fresh()) {
			say(mc, outgoing.name() + " did not join your " + nameOf(outgoing.kind()) + ".");
			outgoing = null;
		}
		if (incoming != null && !incoming.fresh()) {
			incoming = null;
		}
		// waehrend des eigenen Duo-Emotes zum Partner schauen
		Emotes.Emote cur = Emotes.current();
		if (cur != null && cur.id().startsWith("duo_") && partner != null) {
			Player p = near(mc, partner);
			if (p != null) {
				double dx = p.getX() - mc.player.getX(), dz = p.getZ() - mc.player.getZ();
				float yaw = (float) (Math.atan2(dz, dx) * 180 / Math.PI) - 90f;
				float now = mc.player.getYRot();
				float d = ((yaw - now) % 360 + 540) % 360 - 180;
				float next = now + d * 0.35f;
				mc.player.setYRot(next);
				mc.player.setYHeadRot(next);
				mc.player.yBodyRot = next;
			}
		} else if (cur == null) {
			partner = null;
		}
		// Sterne um die Koepfe der umgefallenen Boxer
		for (Player p : mc.level.players()) {
			float t = Emotes.ticksOf(p.getId(), "duo_boxing_");
			if (t < BOX_DOWN || t > BOX_UP) {
				continue;
			}
			double yaw = Math.toRadians(p.yBodyRot);
			double fx = -Math.sin(yaw), fz = Math.cos(yaw);
			// liegt auf dem Ruecken: Kopf gut anderthalb Bloecke hinter den Fuessen
			double cx = p.getX() - fx * 1.55, cy = p.getY() + 0.35, cz = p.getZ() - fz * 1.55;
			if (((int) t) % 2 != 0) {
				continue;
			}
			for (int k = 0; k < 3; k++) {
				double a = t * 0.3 + k * 2 * Math.PI / 3;
				mc.level.addParticle(k == 1 ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON, cx + Math.cos(a) * 0.45,
						cy + 0.12 + 0.06 * Math.sin(a * 2), cz + Math.sin(a) * 0.45, 0, 0, 0);
			}
		}
	}

	// ---------- Animationen ----------

	static final int BOX_LEN = 210;
	private static final float BOX_HIT = 132f;
	static final float BOX_DOWN = 144f;
	static final float BOX_UP = 192f;

	private static float s(float x) {
		return (float) Math.sin(x);
	}

	private static float clamp01(float x) {
		return Math.max(0, Math.min(1, x));
	}

	private static float smooth(float x) {
		x = clamp01(x);
		return x * x * x * (x * (x * 6 - 15) + 10);
	}

	/** 0..1..0 ueber [a, b]. */
	private static float bell(float t, float a, float b) {
		return t <= a || t >= b ? 0 : s(PI * (t - a) / (b - a));
	}

	/** Rollen-Emotes (nicht im Rad; werden ueber start() bzw. EMOTE von anderen gespielt). */
	public static final List<Emotes.Emote> ROLES = List.of(
			new Emotes.Emote("duo_handshake_a", "Handshake", 74, DuoEmotes::handshake),
			new Emotes.Emote("duo_handshake_b", "Handshake", 74, DuoEmotes::handshake),
			new Emotes.Emote("duo_hug_a", "Big Hug", 96, DuoEmotes::hug),
			new Emotes.Emote("duo_hug_b", "Big Hug", 96, DuoEmotes::hug),
			new Emotes.Emote("duo_boxing_a", "Boxing Match", BOX_LEN, (p, t) -> boxing(p, t, true)),
			new Emotes.Emote("duo_boxing_b", "Boxing Match", BOX_LEN, (p, t) -> boxing(p, t, false)));

	/** Rechte Hand nach vorne zur Mitte, dann ein paar kraeftige Schuettler und ein Nicken. */
	private static void handshake(Emotes.Parts p, float t) {
		float reach = smooth(t / 14f) * (1 - smooth((t - 60) / 12f));
		float shake = t > 16 && t < 58 ? 0.16f * s((t - 16) * 1.05f) * (1 - smooth((t - 48) / 10f)) : 0;
		p.rightArm().xRot = -1.05f * reach + shake;
		p.rightArm().yRot = -0.38f * reach;
		p.rightArm().zRot = 0.08f * reach;
		p.leftArm().zRot = -0.06f;
		p.leftArm().xRot = 0.05f * s(t * 0.2f);
		p.body().yRot = -0.1f * reach;
		p.head().xRot = 0.12f * bell(t, 20, 40) + 0.12f * bell(t, 40, 58) + shake * 0.25f;
		p.head().yRot = 0.05f * reach;
	}

	/** Arme weit auf, aufeinander zu, fest druecken und sanft hin und her wiegen. */
	private static void hug(Emotes.Parts p, float t) {
		float open = smooth(t / 14f);
		float close = smooth((t - 14) / 12f);
		float release = smooth((t - 80) / 14f);
		float sway = s(t * 0.13f) * close * (1 - release);
		float yIn = -0.65f * open + 1.45f * close;
		float k = 1 - release;
		p.rightArm().xRot = (-1.25f - 0.2f * close) * k;
		p.leftArm().xRot = (-1.25f - 0.2f * close) * k;
		p.rightArm().yRot = -yIn * k;
		p.leftArm().yRot = yIn * k;
		p.rightArm().zRot = 0.15f * open * k;
		p.leftArm().zRot = -0.15f * open * k;
		p.body().xRot = 0.14f * close * k;
		p.body().zRot = 0.06f * sway;
		p.head().zRot = 0.22f * close * k + 0.05f * sway;
		p.head().xRot = 0.1f * close * k;
		p.rightLeg().xRot = -0.08f * close * k;
		p.leftLeg().xRot = 0.04f * close * k;
		p.root()[2] = 0.4f * Math.max(0, sway); // ganz leichtes Auf-den-Zehen-Wippen
	}

	/**
	 * Boxkampf: Deckung, abwechselnd Schlaege und Ausweichen, ein letzter Doppel-Treffer - beide kippen nach
	 * hinten um, bleiben benommen liegen (Sterne um den Kopf, siehe tick) und stehen wieder auf.
	 */
	private static void boxing(Emotes.Parts p, float t, boolean a) {
		float guard = smooth(t / 12f) * (1 - smooth((t - BOX_HIT) / 6f));
		float bob = Math.abs(s(t * 0.45f));
		// Deckung
		p.rightArm().xRot = -1.35f * guard;
		p.leftArm().xRot = -1.35f * guard;
		p.rightArm().yRot = -0.5f * guard;
		p.leftArm().yRot = 0.5f * guard;
		p.rightArm().zRot = 0.2f * guard;
		p.leftArm().zRot = -0.2f * guard;
		p.body().xRot = 0.1f * guard;
		p.head().xRot = 0.15f * guard;
		p.rightLeg().xRot = 0.28f * guard;
		p.leftLeg().xRot = -0.28f * guard;
		p.root()[2] = 0.7f * bob * guard;
		// Schlagabtausch: alle 12 Ticks ein Schlag, abwechselnd a und b; der andere duckt sich weg
		if (t > 14 && t < BOX_HIT - 10) {
			int beat = (int) ((t - 14) / 12f);
			float bt = (t - 14) % 12f;
			boolean mine = (beat % 2 == 0) == a;
			float hit = bell(bt, 0, 7);
			if (mine) {
				boolean right = (beat / 2) % 2 == 0;
				if (right) {
					p.rightArm().xRot = -1.35f - 0.3f * hit;
					p.rightArm().yRot = -0.5f + 0.45f * hit;
					p.rightArm().zRot = 0.2f - 0.15f * hit;
				} else {
					p.leftArm().xRot = -1.35f - 0.3f * hit;
					p.leftArm().yRot = 0.5f - 0.45f * hit;
					p.leftArm().zRot = -0.2f + 0.15f * hit;
				}
				p.body().yRot = (right ? 0.3f : -0.3f) * hit;
				p.rightLeg().xRot = 0.28f + 0.12f * hit;
			} else {
				float dodge = bell(bt, 1, 9);
				boolean left = beat % 3 == 0;
				p.root()[1] = (left ? 0.14f : -0.14f) * dodge;
				p.head().zRot = (left ? 0.25f : -0.25f) * dodge;
				p.body().xRot = 0.1f + 0.12f * dodge;
			}
		}
		// letzter Schlag: beide gleichzeitig (Doppel-K.o.)
		float fin = bell(t, BOX_HIT - 10, BOX_HIT + 2);
		if (fin > 0) {
			p.rightArm().xRot = -1.35f - 0.35f * fin;
			p.rightArm().yRot = -0.5f + 0.5f * fin;
			p.body().yRot = 0.35f * fin;
		}
		// Umfallen nach hinten (schneller werdend), kleiner Aufprall, liegen, aufstehen
		if (t > BOX_HIT) {
			float fall = clamp01((t - BOX_HIT) / (BOX_DOWN - BOX_HIT));
			fall = fall * fall; // Schwerkraft
			float land = bell(t, BOX_DOWN, BOX_DOWN + 6);
			float up = smooth((t - BOX_UP) / 14f);
			float lie = fall * (1 - up);
			p.root()[0] = (-1.5f + 0.07f * land) * lie; // - = nach hinten
			p.root()[2] = 2.2f * lie; // nicht in den Boden sinken
			float dizzy = t > BOX_DOWN ? 1 - up : 0;
			p.rightArm().zRot = 1.25f * lie + 0.08f * s(t * 0.2f) * dizzy;
			p.leftArm().zRot = -1.25f * lie - 0.08f * s(t * 0.2f + 1) * dizzy;
			p.rightArm().xRot = -0.2f * lie;
			p.leftArm().xRot = -0.2f * lie;
			p.rightLeg().zRot = 0.18f * lie;
			p.leftLeg().zRot = -0.18f * lie;
			p.rightLeg().xRot = 0;
			p.leftLeg().xRot = 0;
			p.head().yRot = 0.45f * s(t * 0.22f) * dizzy;
			p.head().xRot = 0;
			p.head().zRot = 0;
			p.body().yRot = 0;
		}
	}

	public static String kindOf(String inviterId) {
		return inviterId.startsWith("duo_") ? inviterId.substring(4).toLowerCase(Locale.ROOT) : "";
	}
}
