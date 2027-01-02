package dev.jenoxx.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Emotes: bewegen Kopf, Arme und Beine des Spielermodells (PlayerModel-Mixin, Ende von setupAnim).
 * Jedes Emote wird weich ein- und ausgeblendet (aus der normalen Pose heraus und wieder zurueck).
 * Andere JenoXx-Spieler in der Naehe sehen deine Emotes ueber den Freunde-Server (EMOTE).
 * Fuer alle Minecraft-Versionen gleich.
 */
public final class Emotes {
	/** Koerperteile des Modells. */
	/**
	 * root = ganzer Koerper (um die Fuesse): {Kippen nach vorne/hinten, seitlich, Anheben in Pixeln}.
	 * So koennen Emotes den Spieler z. B. umfallen oder wippen lassen.
	 */
	public record Parts(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg, float[] root) {}

	public interface Anim {
		void apply(Parts p, float t);
	}

	/** length in Ticks; 0 = laeuft, bis man sich bewegt. */
	public record Emote(String id, String name, int length, Anim anim) {}

	private static final float PI = (float) Math.PI;
	/** Ein-/Ausblenden in Ticks. */
	private static final float BLEND = 6f;

	private static float s(float x) {
		return (float) Math.sin(x);
	}

	private static float c(float x) {
		return (float) Math.cos(x);
	}

	/** 0..1..0 ueber die Dauer (fuer einmalige Bewegungen). */
	private static float bell(float t, float len) {
		return s(PI * Math.max(0, Math.min(1, t / len)));
	}

	/** Drehtempo des Springseils (Radiant je Tick), gemeinsam fuer Pose und Seil. */
	static final float ROPE = 0.52f;

	private static final List<Emote> SOLO = List.of(
			new Emote("wave", "Wave", 60, (p, t) -> {
				float w = s(t * 0.55f);
				p.rightArm().zRot = 2.55f + 0.38f * w;
				p.rightArm().xRot = -0.15f;
				p.leftArm().zRot = -0.1f - 0.04f * w; // lockerer Arm schwingt leicht mit
				p.body().zRot = 0.035f * w;
				p.head().zRot = 0.08f + 0.04f * w;
				p.head().yRot = 0.12f;
				p.root()[2] = 0.25f * (1 - c(t * 1.1f)); // leichtes Wippen auf den Zehen
			}),
			new Emote("clap", "Clap", 60, (p, t) -> {
				float k = 0.5f + 0.5f * s(t * 0.9f);
				float hit = (float) Math.pow(1 - k, 3); // kurzer Ruck beim Zusammenklatschen
				p.rightArm().xRot = -1.25f - 0.08f * hit;
				p.leftArm().xRot = -1.25f - 0.08f * hit;
				p.rightArm().yRot = -0.05f - 0.26f * k;
				p.leftArm().yRot = 0.05f + 0.26f * k;
				p.body().xRot = 0.06f + 0.03f * hit;
				p.head().xRot = 0.05f + 0.08f * hit;
				p.root()[2] = 0.3f * hit;
			}),
			new Emote("dab", "Dab", 40, (p, t) -> {
				float in = snap(t, 3, 9), hold = 0.05f * s(t * 0.5f);
				p.rightArm().zRot = 2.25f * in + hold;
				p.rightArm().xRot = -0.35f * in;
				p.leftArm().xRot = -1.75f * in;
				p.leftArm().yRot = 1.05f * in;
				p.head().xRot = 0.65f * in;
				p.head().yRot = 0.55f * in;
				p.body().zRot = 0.12f * in;
				p.body().yRot = 0.15f * in;
				p.rightLeg().zRot = 0.1f * in;
				p.leftLeg().zRot = -0.22f * in;
				p.root()[2] = -0.7f * in + 1.2f * bellIn(t, 0, 7);
			}),
			new Emote("salute", "Salute", 50, (p, t) -> {
				float up = snap(t, 2, 8), chest = snap(t, 0, 6);
				p.rightArm().xRot = -2.35f * up;
				p.rightArm().yRot = -0.55f * up;
				p.rightArm().zRot = 0.25f * up;
				p.leftArm().zRot = -0.02f;
				p.body().xRot = -0.05f * chest;
				p.head().xRot = -0.08f * chest + 0.12f * bellIn(t, 30, 42);
				p.root()[2] = 0.5f * bellIn(t, 0, 8);
			}),
			new Emote("facepalm", "Facepalm", 50, (p, t) -> {
				float up = snap(t, 4, 11), shake = up * 0.12f * s(t * 0.42f);
				p.rightArm().xRot = -2.1f * up;
				p.rightArm().yRot = -0.48f * up;
				p.leftArm().zRot = -0.12f * up;
				p.head().xRot = -0.2f * bellIn(t, 0, 8) + 0.5f * up;
				p.head().yRot = shake;
				p.body().xRot = 0.12f * up;
				p.body().yRot = shake * 0.4f;
				p.root()[2] = -0.4f * up;
			}),
			new Emote("shrug", "Shrug", 40, (p, t) -> {
				float up = snap(t, 3, 10) * (1 - snap(t, 28, 35));
				p.rightArm().zRot = 0.75f * up;
				p.leftArm().zRot = -0.75f * up;
				p.rightArm().xRot = -0.65f * up;
				p.leftArm().xRot = -0.65f * up;
				p.rightArm().yRot = -0.5f * up;
				p.leftArm().yRot = 0.5f * up;
				p.head().zRot = 0.24f * up + 0.05f * s(t * 0.4f);
				p.head().xRot = -0.12f * up;
				p.body().xRot = -0.04f * up;
				p.root()[2] = 0.7f * up;
			}),
			new Emote("cheer", "Cheer", 0, (p, t) -> {
				float hop = Math.max(0, s(t * 0.38f));
				float air = hop * hop; // kleine Spruenge
				p.rightArm().zRot = 2.75f + 0.25f * s(t * 0.76f);
				p.leftArm().zRot = -2.75f - 0.25f * s(t * 0.76f + 1);
				p.rightArm().xRot = -0.15f * air;
				p.leftArm().xRot = -0.15f * air;
				p.head().xRot = -0.3f + 0.12f * (1 - air);
				p.rightLeg().xRot = -0.35f * air;
				p.leftLeg().xRot = 0.25f * air;
				p.root()[2] = 3.2f * air;
			}),
			new Emote("point", "Point", 50, (p, t) -> {
				float wind = bellIn(t, 0, 9), out = snap(t, 6, 11);
				p.rightArm().xRot = 0.5f * wind - 1.57f * out + 0.03f * s(t * 0.6f);
				p.rightArm().yRot = -0.1f * out;
				p.leftArm().xRot = 0.25f * out;
				p.leftArm().zRot = -0.12f * out;
				p.body().yRot = 0.22f * wind - 0.28f * out;
				p.head().yRot = 0.28f * out;
				p.rightLeg().xRot = 0.18f * out;
				p.leftLeg().xRot = -0.22f * out;
			}),
			new Emote("bow", "Bow", 50, (p, t) -> {
				float e = bell(t, 50);
				p.head().xRot = 0.35f * e;
				p.body().xRot = 0.45f * e;
				p.rightArm().xRot = 0.15f * e;
				p.leftArm().xRot = 0.15f * e;
				p.rightArm().zRot = 0.08f * e;
				p.leftArm().zRot = -0.08f * e;
			}),
			new Emote("tpose", "T-Pose", 0, (p, t) -> {
				float in = snap(t, 0, 7), hover = in * s(t * 0.09f);
				p.rightArm().zRot = PI / 2 * in + 0.03f * hover;
				p.leftArm().zRot = -PI / 2 * in - 0.03f * hover;
				p.head().xRot = -0.05f * in;
				p.rightLeg().zRot = 0.02f;
				p.leftLeg().zRot = -0.02f;
				p.root()[2] = 2.4f * in + 0.8f * hover; // schwebt
				p.root()[3] = 0.25f * s(t * 0.045f) * in;
			}),
			new Emote("zombie", "Zombie", 0, (p, t) -> {
				float st = s(t * 0.22f), sway = s(t * 0.11f);
				p.rightArm().xRot = -1.55f + 0.12f * st;
				p.leftArm().xRot = -1.35f - 0.12f * st;
				p.rightArm().yRot = -0.08f + 0.1f * sway;
				p.leftArm().yRot = 0.12f + 0.1f * sway;
				p.rightLeg().xRot = 0.42f * st;
				p.leftLeg().xRot = -0.3f * st;
				p.head().zRot = 0.32f + 0.1f * sway;
				p.head().xRot = 0.1f * s(t * 0.22f + 1);
				p.body().xRot = 0.16f;
				p.body().zRot = 0.07f * sway;
				p.root()[1] = 0.05f * sway;
				p.root()[2] = 0.5f * Math.abs(st);
			}),
			new Emote("floss", "Floss", 0, (p, t) -> {
				float a = s(t * 0.55f);
				float b = c(t * 0.55f);
				p.rightArm().zRot = 0.45f * a;
				p.leftArm().zRot = 0.45f * a;
				p.rightArm().xRot = 0.4f * b;
				p.leftArm().xRot = -0.4f * b;
				p.body().yRot = 0.12f * a;
				p.rightLeg().zRot = -0.08f * a;
				p.leftLeg().zRot = -0.08f * a;
				p.root()[1] = -0.05f * a; // Huefte schwingt gegen die Arme
				p.root()[2] = 0.35f * Math.abs(b);
				p.head().zRot = 0.06f * a;
			}),
			new Emote("dance", "Dance", 0, (p, t) -> {
				float a = s(t * 0.4f);
				float beat = Math.abs(s(t * 0.8f));
				p.rightArm().zRot = 1.6f + 0.9f * a;
				p.leftArm().zRot = -1.6f + 0.9f * a;
				p.rightLeg().xRot = 0.35f * s(t * 0.8f);
				p.leftLeg().xRot = -0.35f * s(t * 0.8f);
				p.body().yRot = 0.14f * a;
				p.body().zRot = -0.05f * a;
				p.head().xRot = 0.15f * beat;
				p.head().zRot = 0.08f * a;
				p.root()[2] = 0.9f * beat; // auf jeden Schlag hochwippen
				p.root()[1] = 0.03f * a;
			}),
			new Emote("disco", "Disco", 0, (p, t) -> {
				float k = 0.5f + 0.5f * s(t * 0.4f), side = s(t * 0.2f), beat = Math.abs(s(t * 0.4f));
				p.rightArm().zRot = -0.55f + 3.1f * k;
				p.rightArm().xRot = -0.5f + 0.25f * k;
				p.leftArm().xRot = -0.5f;
				p.leftArm().yRot = 0.6f;
				p.head().xRot = 0.25f - 0.55f * k;
				p.head().yRot = 0.3f - 0.6f * k;
				p.body().yRot = 0.2f - 0.4f * k;
				p.body().zRot = 0.08f * side;
				p.rightLeg().zRot = 0.1f + 0.14f * k;
				p.leftLeg().zRot = -0.1f;
				p.leftLeg().xRot = -0.18f * beat;
				p.root()[1] = 0.05f * (1 - 2 * k);
				p.root()[2] = 0.8f * beat;
			}),
			new Emote("headbang", "Headbang", 0, (p, t) -> {
				float b = s(t * 0.75f), d = 0.5f - 0.5f * b;
				p.head().xRot = -0.35f + 1.05f * d;
				p.head().zRot = 0.12f * s(t * 0.375f);
				p.body().xRot = 0.05f + 0.22f * d;
				p.rightArm().xRot = -0.55f - 0.25f * d;
				p.leftArm().xRot = -0.55f - 0.25f * d;
				p.rightArm().zRot = 0.3f;
				p.leftArm().zRot = -0.3f;
				p.rightLeg().zRot = 0.16f;
				p.leftLeg().zRot = -0.16f;
				p.root()[2] = -0.6f - 0.7f * d;
			}),
			new Emote("jacks", "Jumping Jacks", 0, (p, t) -> {
				float k = 0.5f + 0.5f * s(t * 0.45f - PI / 2);
				p.rightArm().zRot = 0.2f + 2.6f * k;
				p.leftArm().zRot = -(0.2f + 2.6f * k);
				p.rightLeg().zRot = 0.35f * k;
				p.leftLeg().zRot = -0.35f * k;
				p.root()[2] = 1.8f * Math.abs(s(t * 0.45f)); // springt bei jedem Wechsel
				p.head().xRot = -0.05f * k;
			}),
			new Emote("think", "Think", 60, (p, t) -> {
				float in = snap(t, 2, 11), idea = snap(t, 42, 46);
				p.rightArm().xRot = -2.0f * in - 0.55f * idea;
				p.rightArm().yRot = -0.75f * in * (1 - idea);
				p.rightArm().zRot = 0.2f * in;
				p.leftArm().xRot = -0.95f * in * (1 - 0.6f * idea);
				p.leftArm().yRot = 0.75f * in * (1 - 0.6f * idea);
				p.head().xRot = 0.12f * in - 0.4f * idea;
				p.head().zRot = (0.14f + 0.07f * s(t * 0.16f)) * in * (1 - idea);
				p.head().yRot = 0.3f * s(t * 0.09f) * in * (1 - idea);
				p.body().zRot = 0.04f * s(t * 0.12f);
				p.root()[2] = 1.6f * bellIn(t, 42, 50); // Idee!
			}),
			new Emote("heart", "Heart", 60, (p, t) -> {
				float in = snap(t, 2, 11), beat = (float) Math.pow(Math.max(0, s(t * 0.42f)), 3);
				p.rightArm().zRot = 2.55f * in + 0.12f * beat;
				p.rightArm().xRot = -0.35f * in;
				p.leftArm().zRot = -2.55f * in - 0.12f * beat;
				p.leftArm().xRot = -0.35f * in;
				p.head().zRot = 0.14f * s(t * 0.21f);
				p.body().zRot = -0.05f * s(t * 0.21f);
				p.root()[1] = 0.03f * s(t * 0.21f);
				p.root()[2] = 0.9f * beat;
			}),
			new Emote("robot", "Robot", 0, (p, t) -> {
				float[] r = {-1.57f, -1.57f, 0f, -0.8f};
				float[] l = {0f, -1.57f, -1.57f, -0.8f};
				float[] h = {0.5f, 0f, -0.5f, 0f};
				float[] b = {0.2f, 0f, -0.2f, 0f};
				int step = ((int) (t / 8)) % 4, prev = (step + 3) % 4;
				float k = smooth((t % 8) / 2.2f); // ruckartig, federt am Ende kurz nach
				p.rightArm().xRot = r[prev] + (r[step] - r[prev]) * k;
				p.leftArm().xRot = l[prev] + (l[step] - l[prev]) * k;
				p.head().yRot = h[prev] + (h[step] - h[prev]) * k;
				p.body().yRot = b[prev] + (b[step] - b[prev]) * k;
				p.body().xRot = 0.12f * (step % 2 == 0 ? k : 1 - k);
				p.root()[2] = -0.5f * (step % 2 == 0 ? k : 1 - k);
			}),
			new Emote("yes", "Yes", 40, (p, t) -> p.head().xRot = 0.35f * s(t * 0.5f)),
			new Emote("no", "No", 40, (p, t) -> p.head().yRot = 0.6f * s(t * 0.4f)),
			new Emote("swim", "Swim", 0, (p, t) -> {
				float a = t * 0.25f;
				p.rightArm().xRot = -a;
				p.leftArm().xRot = -a - PI;
				p.rightArm().zRot = 0.18f;
				p.leftArm().zRot = -0.18f;
				p.rightLeg().xRot = 0.35f * s(t * 0.8f);
				p.leftLeg().xRot = -0.35f * s(t * 0.8f);
				p.head().xRot = -1.0f;
				p.body().yRot = 0.16f * s(a);
				p.root()[0] = 1.3f; // liegt im Wasser
				p.root()[1] = 0.12f * s(a);
				p.root()[2] = 9 + 1.2f * s(t * 0.125f);
				p.root()[4] = 12;
			}),
			// ---- neu ----
			new Emote("flex", "Flex", 60, (p, t) -> {
				float pump = 0.12f * s(t * 0.6f);
				p.rightArm().zRot = 1.45f + pump;
				p.leftArm().zRot = -1.45f - pump;
				p.rightArm().xRot = -0.6f;
				p.leftArm().xRot = -0.6f;
				p.head().xRot = -0.15f;
			}),
			new Emote("victory", "Victory", 50, (p, t) -> {
				float up = snap(t, 4, 9), pump = Math.max(0, s((t - 8) * 0.42f)) * up;
				p.rightArm().zRot = 2.9f * up;
				p.rightArm().xRot = 0.35f * bellIn(t, 0, 7) - 0.45f * pump;
				p.leftArm().zRot = -0.35f * up;
				p.leftArm().xRot = -0.5f * up;
				p.leftArm().yRot = 0.5f * up;
				p.head().xRot = -0.35f * up + 0.12f * pump;
				p.body().yRot = -0.15f * up;
				p.rightLeg().xRot = -0.25f * pump;
				p.root()[2] = -1.2f * bellIn(t, 0, 7) + 2.6f * pump;
			}),
			new Emote("air_guitar", "Air Guitar", 0, (p, t) -> {
				float st = s(t * 0.9f), gr = s(t * 0.45f);
				p.rightArm().xRot = -0.75f + 0.3f * st;
				p.rightArm().yRot = -0.45f;
				p.leftArm().xRot = -1.2f + 0.05f * s(t * 0.3f);
				p.leftArm().yRot = 0.55f + 0.12f * s(t * 0.17f);
				p.leftArm().zRot = -0.35f;
				p.head().xRot = 0.2f + 0.3f * gr;
				p.head().zRot = 0.1f * s(t * 0.225f);
				p.body().xRot = -0.12f + 0.08f * gr;
				p.rightLeg().zRot = 0.2f;
				p.leftLeg().zRot = -0.2f;
				p.rightLeg().xRot = -0.12f * Math.max(0, gr);
				p.root()[2] = -0.5f + 0.7f * Math.max(0, gr);
			}),
			new Emote("drums", "Drums", 0, (p, t) -> {
				p.rightArm().xRot = -0.9f - 0.45f * s(t * 0.8f);
				p.leftArm().xRot = -0.9f + 0.45f * s(t * 0.8f);
				p.rightArm().yRot = -0.2f;
				p.leftArm().yRot = 0.2f;
				p.head().xRot = 0.1f * s(t * 1.6f);
			}),
			new Emote("conductor", "Conductor", 0, (p, t) -> {
				p.rightArm().xRot = -1.5f + 0.45f * s(t * 0.3f);
				p.rightArm().zRot = 0.4f * c(t * 0.3f);
				p.leftArm().xRot = -1.0f + 0.2f * s(t * 0.3f + 1);
				p.head().yRot = 0.15f * s(t * 0.15f);
			}),
			new Emote("laugh", "Laugh", 50, (p, t) -> {
				float in = snap(t, 0, 6), ha = Math.abs(s(t * 0.75f)), lean = s(t * 0.12f);
				p.head().xRot = (-0.45f + 0.75f * smooth((t - 22) / 10f)) * in + 0.12f * ha;
				p.body().xRot = (-0.14f + 0.42f * smooth((t - 22) / 10f)) * in + 0.06f * ha;
				p.rightArm().xRot = -0.75f * in - 0.05f * ha;
				p.rightArm().yRot = -0.65f * in;
				p.leftArm().xRot = -0.6f * in - 0.05f * ha;
				p.leftArm().yRot = 0.65f * in;
				p.body().zRot = 0.05f * lean;
				p.root()[2] = 0.6f * ha;
			}),
			new Emote("cry", "Cry", 60, (p, t) -> {
				float in = snap(t, 0, 9), sob = Math.max(0, s(t * 0.5f));
				p.rightArm().xRot = -2.2f * in - 0.05f * sob;
				p.rightArm().yRot = -0.5f * in;
				p.leftArm().xRot = -2.2f * in - 0.05f * sob;
				p.leftArm().yRot = 0.5f * in;
				p.head().xRot = 0.5f * in - 0.14f * sob;
				p.head().yRot = 0.1f * s(t * 0.25f);
				p.body().xRot = 0.22f * in - 0.06f * sob;
				p.root()[2] = -0.8f * in + 0.7f * sob;
			}),
			new Emote("hug", "Hug", 50, (p, t) -> {
				float open = snap(t, 0, 10), close = snap(t, 13, 22), sq = close * s(t * 0.3f);
				p.rightArm().xRot = -1.35f * open;
				p.leftArm().xRot = -1.35f * open;
				p.rightArm().yRot = 0.75f * open - 1.25f * close;
				p.leftArm().yRot = -0.75f * open + 1.25f * close;
				p.head().zRot = 0.25f * close;
				p.head().xRot = 0.12f * close;
				p.body().zRot = 0.06f * sq;
				p.body().xRot = 0.1f * close;
				p.root()[1] = 0.04f * sq;
			}),
			new Emote("crossed", "Arms Crossed", 0, (p, t) -> {
				float in = snap(t, 0, 8), tap = Math.max(0, s(t * 0.38f));
				p.rightArm().xRot = -1.05f * in;
				p.rightArm().yRot = -0.62f * in;
				p.leftArm().xRot = -0.85f * in;
				p.leftArm().yRot = 0.62f * in;
				p.body().xRot = -0.05f * in + 0.012f * s(t * 0.13f);
				p.head().yRot = 0.32f * s(t * 0.05f);
				p.head().zRot = 0.06f * s(t * 0.05f + 1);
				p.rightLeg().xRot = -0.2f * tap * in; // Fuss tippt ungeduldig
				p.rightLeg().zRot = 0.06f;
			}),
			new Emote("yawn", "Yawn", 60, (p, t) -> {
				float e = bell(t, 60);
				p.rightArm().zRot = 2.7f * e;
				p.leftArm().zRot = -2.7f * e;
				p.head().xRot = -0.45f * e;
			}),
			new Emote("karate", "Karate", 0, (p, t) -> {
				float k = 0.5f + 0.5f * s(t * 0.4f);
				p.rightArm().xRot = -0.5f - 1.07f * k;
				p.leftArm().xRot = -1.57f + 1.07f * k;
				p.body().yRot = 0.25f * (k * 2 - 1);
				p.rightLeg().xRot = -0.2f;
				p.leftLeg().xRot = 0.2f;
			}),
			new Emote("boxing", "Boxing", 0, (p, t) -> {
				float a = s(t * 0.55f), jab = (float) Math.pow(Math.max(0, a), 2), jab2 = (float) Math.pow(Math.max(0, -a), 2);
				p.rightArm().xRot = -1.35f - 0.35f * jab;
				p.leftArm().xRot = -1.35f - 0.35f * jab2;
				p.rightArm().yRot = -0.5f + 0.42f * jab;
				p.leftArm().yRot = 0.5f - 0.42f * jab2;
				p.body().yRot = 0.35f * (jab2 - jab);
				p.body().xRot = 0.14f;
				p.head().yRot = -0.3f * (jab2 - jab);
				p.head().zRot = 0.08f * s(t * 0.275f);
				p.rightLeg().xRot = 0.22f;
				p.leftLeg().xRot = -0.22f;
				p.root()[2] = 0.8f * Math.abs(s(t * 0.55f));
				p.root()[1] = 0.05f * s(t * 0.275f);
			}),
			new Emote("wave_both", "Wave Both", 50, (p, t) -> {
				p.rightArm().zRot = 2.6f + 0.35f * s(t * 0.5f);
				p.leftArm().zRot = -2.6f - 0.35f * s(t * 0.5f + 1);
			}),
			new Emote("surrender", "Hands Up", 0, (p, t) -> {
				float up = snap(t, 0, 6), shiver = up * 0.035f * s(t * 1.9f);
				p.rightArm().zRot = 2.75f * up + shiver;
				p.leftArm().zRot = -2.75f * up + shiver;
				p.rightArm().xRot = -0.2f * up;
				p.leftArm().xRot = -0.2f * up;
				p.head().yRot = 0.35f * s(t * 0.09f);
				p.head().xRot = 0.08f;
				p.body().xRot = -0.07f * up;
				p.root()[1] = shiver * 0.25f;
				p.root()[2] = -0.4f * up;
			}),
			new Emote("look_around", "Look Around", 80, (p, t) -> {
				p.head().yRot = 0.9f * s(t * 0.08f);
				p.head().xRot = 0.2f * s(t * 0.13f);
				p.rightArm().zRot = 0.1f;
				p.leftArm().zRot = -0.1f;
			}),
			new Emote("shush", "Shush", 50, (p, t) -> {
				float in = snap(t, 3, 11);
				p.rightArm().xRot = -2.15f * in;
				p.rightArm().yRot = -0.28f * in;
				p.leftArm().xRot = -0.3f * in;
				p.leftArm().zRot = -0.2f * in;
				p.body().xRot = 0.2f * in; // beugt sich verschwoererisch vor
				p.head().xRot = -0.08f * in;
				p.head().yRot = 0.35f * s(t * 0.16f) * in;
				p.root()[2] = -0.6f * in;
			}),
			new Emote("chicken", "Chicken", 0, (p, t) -> {
				float f = Math.abs(s(t * 0.9f));
				p.rightArm().zRot = 0.3f + 0.6f * f;
				p.leftArm().zRot = -0.3f - 0.6f * f;
				p.rightArm().xRot = 0.4f;
				p.leftArm().xRot = 0.4f;
				p.head().xRot = 0.3f * s(t * 0.9f);
				p.rightLeg().xRot = 0.25f * s(t * 0.45f);
				p.leftLeg().xRot = -0.25f * s(t * 0.45f);
			}),
			new Emote("routine", "Party Routine", 0, (p, t) -> {
				// Arm-Posen {rechts x, y, z, links x, y, z}, je 10 Ticks, weich ineinander uebergehend
				float[][] k = {
						{-1.57f, 0, 0, 0, 0, 0}, {-1.57f, 0, 0, -1.57f, 0, 0},
						{-1.5f, -0.9f, 0, -1.57f, 0, 0}, {-1.5f, -0.9f, 0, -1.5f, 0.9f, 0},
						{-2.6f, -0.4f, 0, -1.5f, 0.9f, 0}, {-2.6f, -0.4f, 0, -2.6f, 0.4f, 0},
						{0.3f, 0, 0.6f, -2.6f, 0.4f, 0}, {0.3f, 0, 0.6f, 0.3f, 0, -0.6f}};
				int step = ((int) (t / 10)) % 8, prev = (step + 7) % 8;
				float f = smooth((t % 10) / 4f);
				float[] v = new float[6];
				for (int i = 0; i < 6; i++) {
					v[i] = k[prev][i] + (k[step][i] - k[prev][i]) * f;
				}
				p.rightArm().xRot = v[0];
				p.rightArm().yRot = v[1];
				p.rightArm().zRot = v[2];
				p.leftArm().xRot = v[3];
				p.leftArm().yRot = v[4];
				p.leftArm().zRot = v[5];
				p.body().yRot = 0.12f * s(t * 0.3f);
				p.head().xRot = 0.08f * s(t * 0.6f);
			}),
			new Emote("twist", "Twist", 0, (p, t) -> {
				float a = s(t * 0.5f);
				p.body().yRot = 0.3f * a;
				p.rightArm().xRot = -0.9f;
				p.leftArm().xRot = -0.9f;
				p.rightArm().yRot = -0.4f * a;
				p.leftArm().yRot = -0.4f * a;
				p.rightLeg().zRot = 0.2f * a;
				p.leftLeg().zRot = 0.2f * a;
			}),
			new Emote("kick", "Kick", 30, (p, t) -> {
				float wind = bellIn(t, 0, 10), k = bellIn(t, 7, 25);
				p.rightLeg().xRot = 0.55f * wind - 1.65f * k;
				p.leftLeg().xRot = 0.12f * k;
				p.rightArm().zRot = 0.75f * k;
				p.leftArm().zRot = -0.75f * k;
				p.rightArm().xRot = 0.6f * k;
				p.leftArm().xRot = -0.8f * k;
				p.body().xRot = 0.1f * wind - 0.28f * k;
				p.body().yRot = -0.25f * wind + 0.35f * k;
				p.head().xRot = 0.15f * k;
				p.root()[2] = 1.4f * k;
			}),
			new Emote("stretch", "Stretch", 80, (p, t) -> {
				float k = 0.5f + 0.5f * s(t * 0.08f - PI / 2);
				p.rightArm().zRot = 1.5f + 1.4f * k;
				p.leftArm().zRot = -1.5f - 1.4f * k;
				p.head().xRot = -0.3f * k;
				p.body().zRot = 0.08f * s(t * 0.08f);
			}),
			new Emote("pray", "Pray", 60, (p, t) -> {
				float in = snap(t, 0, 11), br = s(t * 0.11f);
				p.rightArm().xRot = -1.35f * in + 0.02f * br;
				p.leftArm().xRot = -1.35f * in + 0.02f * br;
				p.rightArm().yRot = -0.42f * in;
				p.leftArm().yRot = 0.42f * in;
				p.head().xRot = 0.45f * in + 0.03f * br;
				p.body().xRot = 0.1f * in + 0.012f * br;
				p.rightLeg().xRot = 0.95f * in; // kniet
				p.leftLeg().xRot = -0.55f * in;
				p.root()[2] = -4.4f * in;
			}),
			// ---- neu (beta.63): ganzer Koerper dreht/kippt um die Huefte ----
			new Emote("backflip", "Backflip", 42, (p, t) -> {
				float crouch = bellIn(t, 0, 10);
				float fly = smooth((t - 8) / 22f);
				float air = bellIn(t, 8, 32);
				float land = bellIn(t, 28, 42);
				p.rightArm().xRot = 0.7f * crouch - 2.9f * air;
				p.leftArm().xRot = 0.7f * crouch - 2.9f * air;
				p.rightArm().zRot = 0.9f * land;
				p.leftArm().zRot = -0.9f * land;
				p.body().xRot = 0.25f * crouch + 0.1f * land;
				p.head().xRot = 0.2f * crouch - 0.3f * air;
				p.rightLeg().xRot = -0.9f * air;
				p.leftLeg().xRot = -0.9f * air;
				p.root()[0] = -2 * PI * fly; // ganze Rolle rueckwaerts
				p.root()[2] = 13f * air - 1.2f * crouch - 0.8f * land;
				p.root()[4] = 12; // um die Huefte drehen
			}),
			new Emote("sit", "Sit", 0, (p, t) -> {
				p.rightLeg().xRot = -1.45f;
				p.leftLeg().xRot = -1.45f;
				p.rightLeg().yRot = 0.2f;
				p.leftLeg().yRot = -0.2f;
				p.rightArm().xRot = -0.7f;
				p.leftArm().xRot = -0.7f;
				p.rightArm().zRot = -0.12f;
				p.leftArm().zRot = 0.12f;
				p.body().xRot = 0.04f * s(t * 0.12f); // atmen
				p.head().yRot = 0.45f * s(t * 0.035f);
				p.head().xRot = 0.08f + 0.05f * s(t * 0.05f);
				p.root()[2] = -10f; // Huefte auf den Boden
			}),
			new Emote("spin", "Spin", 46, (p, t) -> {
				float k = smooth((t - 4) / 34f);
				float open = bellIn(t, 0, 46);
				p.rightArm().zRot = 1.5f * open;
				p.leftArm().zRot = -1.5f * open;
				p.head().xRot = -0.2f * open;
				p.rightLeg().zRot = 0.08f * open;
				p.leftLeg().zRot = -0.08f * open;
				p.root()[3] = 2 * PI * k; // eine ganze Drehung
				p.root()[2] = 1.2f * bellIn(t, 4, 38);
			}),
			new Emote("chill", "Chill", 0, (p, t) -> {
				p.rightArm().xRot = -2.9f;
				p.leftArm().xRot = -2.9f;
				p.rightArm().zRot = 0.55f;
				p.leftArm().zRot = -0.55f;
				p.head().xRot = -0.25f;
				p.leftLeg().xRot = -0.45f;
				p.rightLeg().xRot = 0.05f * s(t * 0.15f);
				p.body().xRot = 0.015f * s(t * 0.12f);
				p.root()[0] = -1.5f; // auf dem Ruecken liegen
				p.root()[2] = 2.2f;
				p.root()[3] = 1.3f; // fast quer zur Blickrichtung (von hinten sieht man dich liegen)
			}),
			// ---- neu (beta.64) ----
			new Emote("fist_pump", "Fist Pump", 48, (p, t) -> {
				float up = Math.max(0, s(t * 0.42f));
				float hit = up * up * up;
				p.rightArm().zRot = 0.5f + 2.2f * hit;
				p.rightArm().xRot = -0.3f - 0.5f * hit;
				p.leftArm().xRot = -0.9f;
				p.leftArm().yRot = 0.5f;
				p.body().yRot = -0.12f * hit;
				p.head().xRot = -0.25f * hit;
				p.root()[2] = 2.4f * hit; // springt bei jedem Hoch mit
				p.rightLeg().xRot = -0.25f * hit;
			}),
			new Emote("sleepy", "Sleepy", 0, (p, t) -> {
				float nod = smooth(((t % 70) - 30) / 25f) * (1 - smooth(((t % 70) - 58) / 6f)); // langsam einnicken, dann hochschrecken
				p.head().xRot = 0.15f + 0.55f * nod;
				p.head().zRot = 0.12f * nod;
				p.body().xRot = 0.08f * nod;
				p.rightArm().xRot = 0.1f * nod;
				p.leftArm().xRot = 0.1f * nod;
				p.rightArm().zRot = 0.05f;
				p.leftArm().zRot = -0.05f;
				p.root()[2] = -0.4f * nod;
			}),
			new Emote("bounce", "Bounce", 0, (p, t) -> {
				float b = Math.abs(s(t * 0.5f));
				float sw = s(t * 0.25f);
				p.rightArm().zRot = 0.35f + 0.25f * b;
				p.leftArm().zRot = -0.35f - 0.25f * b;
				p.rightArm().xRot = -0.6f * sw;
				p.leftArm().xRot = 0.6f * sw;
				p.head().xRot = 0.12f * b;
				p.head().yRot = 0.25f * sw;
				p.body().yRot = 0.1f * sw;
				p.root()[2] = 1.6f * b;
				p.root()[1] = 0.04f * sw;
			}),
			// ---- neu (beta.65) ----
			new Emote("l_dance", "L Dance", 0, BlockbenchAnim.L_DANCE::apply),
			new Emote("hype", "Hype", 0, BlockbenchAnim.HYPE::apply),
			new Emote("groove", "Groove", 0, BlockbenchAnim.GROOVE::apply),
			new Emote("shuffle", "Shuffle", 0, BlockbenchAnim.SHUFFLE::apply),
			new Emote("moonwalk", "Moonwalk", 0, BlockbenchAnim.MOONWALK::apply),
			new Emote("celebrate", "Celebrate", 52, BlockbenchAnim.CELEBRATE::apply),
			// ---- neu: Akrobatik und Emotes mit Requisiten (Effekte in EmoteFx) ----
			new Emote("frontflip", "Frontflip", 42, (p, t) -> {
				float crouch = bellIn(t, 0, 10), air = bellIn(t, 8, 31), land = bellIn(t, 28, 42);
				p.rightArm().xRot = 0.8f * crouch - 1.5f * air;
				p.leftArm().xRot = 0.8f * crouch - 1.5f * air;
				p.rightArm().zRot = 0.9f * land;
				p.leftArm().zRot = -0.9f * land;
				p.body().xRot = 0.3f * crouch + 0.35f * air + 0.15f * land;
				p.head().xRot = 0.5f * air;
				p.rightLeg().xRot = -1.3f * air - 0.2f * land;
				p.leftLeg().xRot = -1.3f * air + 0.2f * land;
				p.root()[0] = 2 * PI * smooth((t - 8) / 21f);
				p.root()[2] = 14f * air - 1.4f * crouch - 1.2f * land;
				p.root()[4] = 12;
			}),
			new Emote("cartwheel", "Cartwheel", 84, (p, t) -> {
				// ein Rad nach links und eins zurueck
				float k = smooth((t - 6) / 28f) - smooth((t - 46) / 28f);
				float on = snap(t, 0, 7) * (1 - snap(t, 74, 82));
				p.rightArm().zRot = 2.75f * on;
				p.leftArm().zRot = -2.75f * on;
				p.rightLeg().zRot = 0.75f * on;
				p.leftLeg().zRot = -0.75f * on;
				p.root()[1] = 2 * PI * k;
				p.root()[2] = 4f * (1 - c(2 * PI * k)) - 1.2f * on;
				p.root()[4] = 14;
				p.root()[5] = 27 * k;
			}),
			new Emote("handstand", "Handstand", 0, (p, t) -> {
				float k = smooth((t - 3) / 15f), b = k * s(t * 0.13f), b2 = k * s(t * 0.21f + 1);
				p.rightArm().xRot = -2.95f * k;
				p.leftArm().xRot = -2.95f * k;
				p.rightArm().zRot = 0.14f * k;
				p.leftArm().zRot = -0.14f * k;
				p.head().xRot = -0.55f * k;
				p.rightLeg().xRot = 0.22f * k + 0.12f * b2;
				p.leftLeg().xRot = -0.3f * k - 0.12f * b2;
				p.rightLeg().zRot = 0.1f * k;
				p.leftLeg().zRot = -0.1f * k;
				p.root()[0] = PI * k + 0.05f * b;
				p.root()[1] = 0.05f * b2;
				p.root()[2] = 7.6f * k;
				p.root()[4] = 14;
			}),
			new Emote("windmill", "Windmill", 0, (p, t) -> {
				float in = smooth(t / 12f), a = t * 0.42f;
				p.rightLeg().zRot = (0.85f + 0.2f * s(a)) * in;
				p.leftLeg().zRot = -(0.85f + 0.2f * c(a)) * in;
				p.rightLeg().xRot = (-0.5f + 0.35f * s(a)) * in;
				p.leftLeg().xRot = (-0.5f - 0.35f * s(a)) * in;
				p.rightArm().zRot = 1.35f * in;
				p.leftArm().zRot = -1.35f * in;
				p.rightArm().xRot = 0.35f * in;
				p.leftArm().xRot = 0.35f * in;
				p.head().xRot = 0.35f * in;
				p.root()[0] = -1.3f * in;
				p.root()[1] = 0.22f * s(a) * in;
				p.root()[2] = -8.4f * in + 1.1f * Math.abs(s(a)) * in;
				p.root()[3] = a * in;
				p.root()[4] = 12;
			}),
			new Emote("pushups", "Push-ups", 0, (p, t) -> {
				float in = smooth(t / 12f), k = 0.5f + 0.5f * c(Math.max(0, t - 12) * 0.26f); // 1 = oben
				float pitch = 1.42f - 0.3f * k;
				p.root()[0] = pitch * in;
				p.root()[2] = 1.4f * in;
				p.rightArm().xRot = (-1.15f - 0.28f * k) * in;
				p.leftArm().xRot = (-1.15f - 0.28f * k) * in;
				p.rightArm().zRot = (0.2f + 0.95f * (1 - k)) * in;
				p.leftArm().zRot = -(0.2f + 0.95f * (1 - k)) * in;
				p.head().xRot = -0.55f * in + 0.12f * k;
				p.rightLeg().zRot = 0.05f * in;
				p.leftLeg().zRot = -0.05f * in;
			}),
			new Emote("meditate", "Meditate", 0, (p, t) -> {
				float in = smooth(t / 12f), up = smooth((t - 10) / 30f), br = s(t * 0.08f);
				p.rightLeg().xRot = -1.42f * in;
				p.leftLeg().xRot = -1.42f * in;
				p.rightLeg().yRot = 0.78f * in;
				p.leftLeg().yRot = -0.78f * in;
				p.rightArm().xRot = -0.7f * in + 0.03f * br;
				p.leftArm().xRot = -0.7f * in + 0.03f * br;
				p.rightArm().zRot = 0.32f * in;
				p.leftArm().zRot = -0.32f * in;
				p.head().xRot = 0.16f * in + 0.03f * br;
				p.body().xRot = -0.02f * br;
				p.root()[2] = -10f * in + (9f + 1.6f * br) * up; // hebt langsam ab
				p.root()[1] = 0.03f * s(t * 0.05f) * up;
			}),
			new Emote("superhero", "Superhero Landing", 58, (p, t) -> {
				float air = bellIn(t, 0, 17), hit = snap(t, 15, 19) * (1 - snap(t, 44, 52));
				p.rightArm().xRot = -2.9f * air - 0.75f * hit;
				p.leftArm().xRot = 0.5f * air + 0.7f * hit;
				p.leftArm().zRot = -0.3f * air - 1.0f * hit;
				p.rightArm().zRot = 0.12f * hit;
				p.body().xRot = 0.62f * hit;
				p.head().xRot = -0.25f * air + 0.25f * hit - 0.75f * smooth((t - 28) / 8f) * hit; // schaut langsam hoch
				p.rightLeg().xRot = 0.35f * air + 0.9f * hit;
				p.leftLeg().xRot = -0.5f * air - 1.15f * hit;
				p.root()[2] = 17f * air - 4.8f * hit;
			}),
			new Emote("dodge", "Slow-Mo Dodge", 72, (p, t) -> {
				float k = smooth((t - 4) / 16f) * (1 - smooth((t - 52) / 14f)), a = t * 0.22f;
				p.root()[0] = -0.62f * k;
				p.body().xRot = -0.62f * k;
				p.head().xRot = 0.3f * k;
				p.rightLeg().xRot = 0.16f * k;
				p.leftLeg().xRot = -0.24f * k;
				p.rightLeg().zRot = 0.16f * k;
				p.leftLeg().zRot = -0.16f * k;
				p.rightArm().zRot = (1.5f + 0.75f * s(a)) * k;
				p.leftArm().zRot = -(1.5f + 0.75f * s(a + 2)) * k;
				p.rightArm().xRot = 0.75f * c(a) * k;
				p.leftArm().xRot = 0.75f * c(a + 2) * k;
				p.root()[1] = 0.08f * s(t * 0.12f) * k;
				p.root()[2] = -0.6f * k;
			}),
			new Emote("pirouette", "Pirouette", 66, (p, t) -> {
				float on = snap(t, 2, 12) * (1 - snap(t, 54, 62)), wind = bellIn(t, 0, 12);
				p.rightArm().zRot = 2.65f * on + 0.5f * wind;
				p.leftArm().zRot = -2.65f * on - 0.5f * wind;
				p.rightArm().xRot = -0.25f * on;
				p.leftArm().xRot = -0.25f * on;
				p.rightLeg().zRot = 0.55f * on;
				p.rightLeg().xRot = -0.55f * on;
				p.head().xRot = -0.12f * on;
				p.root()[3] = -0.4f * wind + 6 * PI * smooth((t - 9) / 44f);
				p.root()[2] = -1f * wind + 1.5f * on;
				p.root()[1] = 0.03f * s(t * 0.4f) * on;
			}),
			new Emote("jump_rope", "Jump Rope", 0, (p, t) -> {
				float turn = t * ROPE, hop = (float) Math.pow(Math.max(0, c(turn)), 1.5);
				p.rightArm().zRot = 0.62f + 0.05f * s(turn);
				p.leftArm().zRot = -0.62f - 0.05f * s(turn);
				p.rightArm().xRot = -0.35f + 0.14f * c(turn);
				p.leftArm().xRot = -0.35f + 0.14f * c(turn);
				p.head().xRot = -0.05f + 0.08f * (1 - hop);
				p.body().xRot = 0.05f * (1 - hop);
				p.rightLeg().xRot = 0.35f * hop;
				p.leftLeg().xRot = 0.35f * hop;
				p.root()[2] = 4.6f * hop; // genau dann, wenn das Seil unten ist
			}),
			new Emote("guitar_solo", "Guitar Solo", 0, (p, t) -> {
				float in = snap(t, 0, 10), st = s(t * 1.3f), b = s(t * 0.33f), wail = smooth(s(t * 0.05f) * 2);
				p.rightArm().xRot = (-0.75f + 0.28f * st) * in;
				p.rightArm().yRot = -0.45f * in;
				p.leftArm().xRot = (-1.25f - 0.2f * wail) * in;
				p.leftArm().yRot = (0.5f + 0.15f * s(t * 0.21f)) * in;
				p.leftArm().zRot = -0.35f * in;
				p.body().xRot = (-0.12f - 0.3f * wail) * in + 0.06f * b;
				p.head().xRot = (0.25f - 0.65f * wail) * in + 0.18f * b * (1 - wail);
				p.head().zRot = 0.14f * s(t * 0.165f);
				p.rightLeg().xRot = (0.3f + 0.6f * wail) * in; // geht beim Solo auf die Knie
				p.leftLeg().xRot = (-0.3f - 0.5f * wail) * in;
				p.rightLeg().zRot = 0.12f * in;
				p.leftLeg().zRot = -0.12f * in;
				p.root()[2] = (-0.8f - 3.4f * wail) * in + 0.5f * Math.abs(b) * (1 - wail);
				p.root()[1] = 0.05f * b;
			}),
			new Emote("rocket", "Rocket", 92, (p, t) -> {
				float charge = snap(t, 0, 8) * (1 - snap(t, 16, 20)), fly = bellIn(t, 17, 73), land = bellIn(t, 71, 88);
				float up = smooth((t - 17) / 30f) * (1 - smooth((t - 48) / 25f));
				float shake = (charge + 0.25f * fly) * s(t * 2.6f);
				p.rightArm().zRot = 0.4f * charge + 0.14f * fly + 1.0f * land;
				p.leftArm().zRot = -0.4f * charge - 0.14f * fly - 1.0f * land;
				p.rightArm().xRot = 0.5f * charge;
				p.leftArm().xRot = 0.5f * charge;
				p.body().xRot = 0.35f * charge + 0.2f * land;
				p.head().xRot = 0.25f * charge - 0.5f * fly;
				p.rightLeg().xRot = -0.25f * charge - 0.2f * land;
				p.leftLeg().xRot = 0.15f * charge + 0.2f * land;
				p.root()[1] = 0.035f * shake;
				p.root()[2] = -2.2f * charge + 58f * up - 1.6f * land;
				p.root()[3] = 2 * PI * smooth((t - 22) / 44f);
			}),
			new Emote("dj", "DJ", 0, (p, t) -> {
				float in = snap(t, 0, 10), beat = Math.abs(s(t * 0.3f)), sc = s(t * 0.4f), up = smooth(s(t * 0.04f) * 3 - 1.4f);
				p.rightArm().xRot = (-0.95f + 0.07f * s(t * 0.3f)) * in * (1 - up) - 2.7f * up - 0.2f * beat * up;
				p.rightArm().yRot = -0.05f * in * (1 - up);
				p.leftArm().xRot = -0.95f * in;
				p.leftArm().yRot = (0.02f + 0.2f * sc) * in;
				p.head().xRot = 0.12f + 0.28f * beat;
				p.head().zRot = 0.12f * in;
				p.body().xRot = 0.1f * in + 0.05f * beat;
				p.body().yRot = 0.08f * s(t * 0.15f);
				p.leftLeg().xRot = -0.14f * beat;
				p.root()[2] = 0.7f * beat;
			}),
			new Emote("confetti", "Confetti", 74, (p, t) -> {
				float wind = bellIn(t, 0, 14), up = snap(t, 10, 15), sway = up * s(t * 0.25f);
				p.rightArm().xRot = 0.55f * wind - 0.2f * up;
				p.leftArm().xRot = 0.55f * wind - 0.2f * up;
				p.rightArm().zRot = 2.5f * up + 0.12f * sway;
				p.leftArm().zRot = -2.5f * up + 0.12f * sway;
				p.body().xRot = 0.3f * wind - 0.08f * up;
				p.head().xRot = 0.2f * wind - 0.4f * up;
				p.head().yRot = 0.2f * sway;
				p.body().zRot = 0.05f * sway;
				p.root()[2] = -2.4f * wind + 5f * bellIn(t, 11, 24);
			}));

	/** Zuegige Bewegung von 0 auf 1 zwischen a und b. */
	private static float snap(float t, float a, float b) {
		return smooth((t - a) / (b - a));
	}

	/** Emotes, die immer in die 3. Person wechseln (man soll sie sehen). */
	private static boolean forceThird(Emote e) {
		return e.id().equals("l_dance");
	}

	/** 0..1..0 zwischen a und b (sanft). */
	private static float bellIn(float t, float a, float b) {
		return t <= a || t >= b ? 0 : s(PI * (t - a) / (b - a));
	}

	/** Alle Emotes im Rad: die normalen plus die Duo-Emotes (laden den Spieler neben dir ein). */
	public static final List<Emote> ALL = withDuo();

	private static List<Emote> withDuo() {
		List<Emote> out = new ArrayList<>(EmotesMore.LIST);
		out.addAll(EmotesNew.LIST);
		out.addAll(SOLO);
		for (int i = 0; i < DuoEmotes.KINDS.length; i++) {
			out.add(new Emote("duo_" + DuoEmotes.KINDS[i], DuoEmotes.NAMES[i] + " (2P)", 1, (p, t) -> { }));
		}
		return List.copyOf(out);
	}

	/** Kategorien der Emote-Seite; ab 2 stehen die Emotes jeder Kategorie in KINDS. */
	static final String[] CATEGORIES = {"All", "Favourites", "Dance", "Action", "Gestures", "Chill", "Together", "Premium"};
	private static final Set<String> DANCE = Set.of("floss", "dance", "disco", "headbang", "robot", "swim", "chicken", "routine", "twist", "spin", "bounce",
			"l_dance", "hype", "groove", "shuffle", "moonwalk", "windmill", "pirouette", "air_guitar", "drums", "conductor", "guitar_solo", "dj", "worm", "six_seven", "piano");
	private static final Set<String> ACTION = Set.of("jacks", "karate", "boxing", "kick", "backflip", "frontflip", "cartwheel", "handstand", "pushups",
			"superhero", "dodge", "jump_rope", "rocket", "zombie", "flex", "anvil", "juggle", "basketball", "light_blade", "magic", "tornado", "ufo", "power_up", "hoverboard", "trophy");
	private static final Set<String> CHILL = Set.of("sit", "chill", "sleepy", "yawn", "meditate", "stretch", "bench", "campfire", "throne", "fishing", "crossed", "book", "balloon_ride", "painter");

	static String kind(Emote e) {
		return e.id().startsWith("duo_") || e.id().equals("bench") ? "Together" : DANCE.contains(e.id()) ? "Dance" : ACTION.contains(e.id()) ? "Action"
				: CHILL.contains(e.id()) ? "Chill" : "Gesture";
	}

	static boolean inCategory(Emote e, int cat) {
		return switch (cat) {
			case 0 -> true;
			case 1 -> onWheel(e);
			case 2 -> DANCE.contains(e.id());
			case 3 -> ACTION.contains(e.id());
			case 4 -> kind(e).equals("Gesture");
			case 5 -> CHILL.contains(e.id());
			case 6 -> kind(e).equals("Together");
			default -> Plus.PAID_EMOTES.contains(e.id());
		};
	}

	/** Ein Satz zum Emote (unter der Vorschau). */
	static String describe(Emote e) {
		String more = EmotesMore.describe(e.id());
		if (more != null) {
			return more;
		}
		return switch (e.id()) {
			case "bench" -> "A park bench for up to 5 JenoXx players. Others press " + Settings.CO_BENCH_KEY.display() + " to sit down.";
			case "anvil" -> "An anvil drops on your head and squashes you flat.";
			case "campfire" -> "Light a campfire and warm your hands.";
			case "magic" -> "Pull a rabbit out of your hat.";
			case "light_blade" -> "Spin a glowing blade around you.";
			case "basketball" -> "Dribble, spin the ball on your finger and dunk.";
			case "juggle" -> "Three balls, always one in the air.";
			case "tornado" -> "Spin so fast that you become a tornado.";
			case "fishing" -> "Cast your rod and wait for the big one.";
			case "throne" -> "A golden throne for someone important: you.";
			case "book" -> "Read a book that turns its own pages.";
			default -> e.id().startsWith("duo_") ? "Stand next to another JenoXx player - it invites them."
					: Plus.PAID_EMOTES.contains(e.id()) ? "Emote with its own effects." : e.length() == 0 ? "Loops until you move." : "Plays once.";
		};
	}

	/** Laufendes Emote: start = Beginn, end = Beginn des Ausblendens (-1 = laeuft noch). */
	private record Active(Emote emote, long start, long end) {
		float ticks() {
			return (System.currentTimeMillis() - start) / 50f;
		}

		Active ending() {
			return end >= 0 ? this : new Active(emote, start, System.currentTimeMillis());
		}

		/** Ausgeblendet? */
		boolean done() {
			if (end >= 0) {
				return (System.currentTimeMillis() - end) / 50f >= BLEND;
			}
			return emote.length() > 0 && ticks() >= emote.length();
		}

		/** Gewicht 0..1 fuer das weiche Ein- und Ausblenden. */
		float weight() {
			float t = ticks();
			float w = smooth(t / BLEND);
			if (emote.length() > 0) {
				w = Math.min(w, smooth((emote.length() - t) / BLEND));
			}
			if (end >= 0) {
				w = Math.min(w, 1 - smooth((System.currentTimeMillis() - end) / 50f / BLEND));
			}
			return w;
		}
	}

	/** Weiches Ein-/Ausblenden (smootherstep: startet und endet ohne Ruck). */
	private static float smooth(float x) {
		x = Math.max(0, Math.min(1, x));
		return x * x * x * (x * (x * 6 - 15) + 10);
	}

	private static Active local;
	private static CameraType savedCamera;
	/** Emotes anderer JenoXx-Spieler (Name klein geschrieben). */
	private static final Map<String, Active> REMOTE = new ConcurrentHashMap<>();

	private Emotes() {}

	public static Emote find(String id) {
		for (Emote e : ALL) {
			if (e.id().equals(id)) {
				return e;
			}
		}
		for (Emote e : DuoEmotes.ROLES) {
			if (e.id().equals(id)) {
				return e;
			}
		}
		return Bench.find(id);
	}

	/** Laufendes Emote eines Spielers fuer die Effekte. */
	record View(String id, float ticks, float weight) {}

	/** Wie view, aber nur solange das Emote noch nicht beendet ist (fuer den Ton). */
	static View sounding(int entityId) {
		Active a = activeFor(entityId);
		return a == null || a.end() >= 0 || a.done() ? null : new View(a.emote().id(), a.ticks(), 1);
	}

	static boolean anyone() {
		return local != null || !REMOTE.isEmpty();
	}

	static View view(int entityId) {
		Active a = activeFor(entityId);
		if (a == null) {
			return null;
		}
		float w = a.weight();
		return w <= 0 ? null : new View(a.emote().id(), a.ticks(), w);
	}

	/** Ticks des laufenden Emotes eines Spielers, wenn seine ID mit prefix beginnt (sonst -1). */
	public static float ticksOf(int entityId, String prefix) {
		Active a = activeFor(entityId);
		return a != null && a.emote().id().startsWith(prefix) ? a.ticks() : -1;
	}

	/** Gerade gespieltes eigenes Emote (null, wenn keins laeuft oder es schon ausblendet). */
	/** Laeuft genau dieses Emote gerade (die Bank heisst unterwegs "bench_12")? */
	static boolean playing(Emote e) {
		Emote c = current();
		return c != null && (c == e || e.id().equals("bench") && Bench.isBench(c.id()));
	}

	/** Wie stark das eigene Emote gerade wirkt (0 = keins). */
	static float ownWeight() {
		return local == null ? 0 : Math.max(0, local.weight());
	}

	static boolean own(String id) {
		return local != null && local.emote().id().equals(id);
	}

	public static Emote current() {
		return local != null && local.end() < 0 ? local.emote() : null;
	}

	/** Emote abspielen (eigener Spieler); Duo-Emotes laden stattdessen den Spieler neben dir ein. */
	public static void play(String id) {
		String kind = DuoEmotes.kindOf(id);
		if (java.util.Arrays.asList(DuoEmotes.KINDS).contains(kind)) {
			DuoEmotes.request(kind);
			return;
		}
		if (!Plus.ownsEmote(id)) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		playDirect(id.equals("bench") && mc.player != null ? Bench.start(mc.player) : id);
	}

	/** Emote sofort abspielen (auch die Rollen der Duo-Emotes). */
	static void playDirect(String id) {
		Emote e = find(id);
		Minecraft mc = Minecraft.getInstance();
		if (e == null || mc.player == null) {
			return;
		}
		restoreCamera(); // das vorige Emote lief vielleicht von aussen gesehen
		local = new Active(e, System.currentTimeMillis(), -1);
		FriendClient.sendEmote(e.id());
		if ((Settings.CO_EMOTE_VIEW.get() == 1 || forceThird(e)) && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
			savedCamera = CameraType.FIRST_PERSON;
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
	}

	/** Eigenes Emote beenden (blendet weich aus). */
	public static void stop() {
		if (local == null || local.end() >= 0) {
			return;
		}
		DuoEmotes.localStopped(local.emote().id());
		local = local.ending();
		FriendClient.sendEmote("");
		restoreCamera();
	}

	private static void restoreCamera() {
		Minecraft mc = Minecraft.getInstance();
		if (savedCamera != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
			mc.options.setCameraType(savedCamera);
		}
		savedCamera = null;
	}

	/** Jeden Tick: eigenes Emote beenden (Bewegung / Ende), alte fremde Emotes aufraeumen. */
	public static void tick(Minecraft mc) {
		Motion.tick(mc);
		PreviewExport.tick(mc); // Cosmetics-Vorschau fuer den Launcher (gemeinsamer Tick aller Versionen)
		if (local != null) {
			if (mc.player == null) {
				local = null;
				savedCamera = null;
			} else if (local.end() < 0) {
				float t = local.ticks();
				var o = mc.options;
				boolean moving = mc.gui.screen() == null && (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown()
						|| o.keyRight.isDown() || o.keyJump.isDown() || o.keyShift.isDown() || o.keyAttack.isDown()
						|| o.keyUse.isDown());
				if ((moving && t > 5) || (local.emote().length() > 0 && t >= local.emote().length() - BLEND)) {
					stop();
				}
			} else if (local.done()) {
				local = null;
			}
		}
		REMOTE.values().removeIf(a -> a.ticks() > 6000 || a.done());
		DuoEmotes.tick(mc);
		Bench.tick(mc);
		EmoteSound.frame();
	}

	/** Freunde-Server: ein anderer Spieler hat ein Emote gestartet ("" = beendet). */
	public static void onRemote(String name, String id) {
		String key = name.toLowerCase(Locale.ROOT);
		Emote e = find(id);
		if (e == null) {
			REMOTE.computeIfPresent(key, (k, a) -> a.ending());
		} else {
			Active was = REMOTE.get(key);
			if (was != null && was.end() < 0 && e.length() == 0 && was.emote().id().equals(e.id())) {
				return; // nur eine Wiederholung (Bank): nicht von vorn anfangen
			}
			REMOTE.put(key, new Active(e, System.currentTimeMillis(), -1));
		}
	}

	/** Menue-Vorschaufiguren (EmotePreview): Entity-ID -> Emote in Schleife. */
	private static final Map<Integer, Active> PREVIEW = new ConcurrentHashMap<>();

	/** Was die Vorschau zeigt: Duo-Emotes zeigen ihre erste Rolle. */
	static Emote previewOf(Emote e) {
		if (e.id().startsWith("duo_") && e.length() <= 1) {
			Emote role = find(e.id() + "_a");
			return role != null ? role : e;
		}
		return e;
	}

	static void restartPreview(int entityId, Emote e) {
		if (e == null) {
			PREVIEW.remove(entityId);
		} else {
			PREVIEW.put(entityId, new Active(e, System.currentTimeMillis(), -1));
		}
	}

	private static Active activeFor(int entityId) {
		Active pv = PREVIEW.isEmpty() ? null : PREVIEW.get(entityId);
		if (pv != null) {
			// Schleife: Emote zu Ende + kurze Pause -> von vorn
			if (pv.emote().length() > 0 && pv.ticks() >= pv.emote().length() + EmotePreview.GAP) {
				pv = new Active(pv.emote(), System.currentTimeMillis(), -1);
				PREVIEW.put(entityId, pv);
			}
			return pv;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && entityId == mc.player.getId()) {
			return local;
		}
		if (REMOTE.isEmpty() || mc.level == null || !Settings.CO_EMOTES_OTHERS.bool()) {
			return null;
		}
		Entity e = mc.level.getEntity(entityId);
		return e instanceof Player ? REMOTE.get(e.getName().getString().toLowerCase(Locale.ROOT)) : null;
	}

	/** Vom PlayerModel-Mixin (Ende von setupAnim). @return true = Emote aktiv (Pose wurde gesetzt). */
	public static boolean apply(int entityId, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm,
								ModelPart rightLeg, ModelPart leftLeg) {
		boolean on = pose(entityId, head, body, rightArm, leftArm, rightLeg, leftLeg);
		handsFree = on;
		FirstEmote.head(entityId, head);
		return on;
	}

	private static boolean handsFree;

	/** Waehrend eines Emotes ist die Hand leer: das Schwert wuerde sonst durch Gitarre, Buch oder Gesicht gehen. */
	public static void holdNothing(com.mojang.blaze3d.vertex.PoseStack pose) {
		if (handsFree) {
			pose.scale(0.0001f, 0.0001f, 0.0001f);
		}
	}

	private static boolean pose(int entityId, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm,
								ModelPart rightLeg, ModelPart leftLeg) {
		Hooks.emotes = true;
		Active a = activeFor(entityId);
		float w = a == null ? 0 : a.weight();
		if (w <= 0) {
			// 1.21/1.21.1 setzen diese Werte nicht selbst zurueck - Reste vom Emote entfernen (sonst immer 0)
			head.x = 0;
			head.z = 0;
			body.x = 0;
			body.z = 0;
			boolean flat = body.yScale != 1 && body.yScale == head.yScale; // vom Amboss noch gestaucht
			if (flat) {
				scale(new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}, 1, 1);
			}
			return flat;
		}
		ModelPart[] parts = {head, body, rightArm, leftArm, rightLeg, leftLeg};
		// normale Pose merken, Emote-Pose berechnen, dann weich ueberblenden
		float[] base = new float[18];
		for (int i = 0; i < 6; i++) {
			base[i * 3] = parts[i].xRot;
			base[i * 3 + 1] = parts[i].yRot;
			base[i * 3 + 2] = parts[i].zRot;
			parts[i].xRot = 0;
			parts[i].yRot = 0;
			parts[i].zRot = 0;
		}
		float[] root = new float[7]; // Kippen, seitlich, Anheben, Drehen, Drehpunkt-Hoehe, Versatz zur Seite, nach hinten
		a.emote().anim().apply(new Parts(head, body, rightArm, leftArm, rightLeg, leftLeg, root), a.ticks());
		Bench.look(entityId, a.emote().id(), head);
		Bench.place(entityId, a.emote().id(), root);
		follow(entityId, a, parts, root);
		if (w < 1) {
			for (int i = 0; i < 6; i++) {
				parts[i].xRot = base[i * 3] + (parts[i].xRot - base[i * 3]) * w;
				parts[i].yRot = base[i * 3 + 1] + (parts[i].yRot - base[i * 3 + 1]) * w;
				parts[i].zRot = base[i * 3 + 2] + (parts[i].zRot - base[i * 3 + 2]) * w;
			}
		}
		followBody(head, body, rightArm, leftArm);
		if (FirstEmote.hides(entityId)) {
			FirstEmote.turn(wrap(root[0]) * w, wrap(root[1]) * w, wrap(root[3]) * w);
		}
		if (root[0] != 0 || root[1] != 0 || root[2] != 0 || root[3] != 0 || root[5] != 0) {
			applyRoot(parts, wrap(root[0]) * w, wrap(root[1]) * w, root[2] * w, wrap(root[3]) * w, root[4]);
			for (ModelPart m : parts) {
				m.x += root[5] * w;
				m.z += root[6] * w;
			}
		}
		if (a.emote().id().equals("anvil")) {
			float[] q = EmotesNew.squash(a.ticks());
			float h = 1 + (q[0] - 1) * w, b = 1 + (q[1] - 1) * w;
			for (ModelPart m : parts) {
				m.y = 24 - (24 - m.y) * h;
				m.x *= b;
				m.z *= b;
			}
			scale(parts, h, b);
		} else if (body.yScale != 1 && body.yScale == head.yScale) {
			scale(parts, 1, 1);
		}
		return true;
	}

	private static void scale(ModelPart[] parts, float high, float wide) {
		for (ModelPart m : parts) {
			m.xScale = wide;
			m.yScale = high;
			m.zScale = wide;
		}
	}

	/** Traegheit eines Spielers im Emote: Lage und Tempo jeder Achse (6 Teile mal 3, dazu die Wurzel). */
	private static final class Follow {
		long start = -1, last;
		final float[] x = new float[24], v = new float[24];
	}

	private static final Map<Integer, Follow> FOLLOW = new ConcurrentHashMap<>();

	/**
	 * Laesst die Pose ueber Federn laufen: Bewegungen schwingen kurz nach, Arme und Kopf ziehen bei Spruengen hinterher.
	 * Der Kopf ist traeger als Arme und Beine, dadurch wirkt es weniger wie eine Maschine.
	 */
	private static void follow(int entityId, Active a, ModelPart[] parts, float[] root) {
		if (FOLLOW.size() > 128) {
			long now = System.nanoTime();
			FOLLOW.values().removeIf(f -> now - f.last > 2_000_000_000L);
		}
		Follow f = FOLLOW.computeIfAbsent(entityId, k -> new Follow());
		long now = System.nanoTime();
		float[] goal = new float[24];
		for (int i = 0; i < 6; i++) {
			goal[i * 3] = parts[i].xRot;
			goal[i * 3 + 1] = parts[i].yRot;
			goal[i * 3 + 2] = parts[i].zRot;
		}
		System.arraycopy(root, 0, goal, 18, 4);
		goal[22] = root[5];
		goal[23] = root[6];
		if (f.start != a.start() || now - f.last > 500_000_000L) {
			f.start = a.start();
			System.arraycopy(goal, 0, f.x, 0, 24);
			java.util.Arrays.fill(f.v, 0);
		} else {
			float dt = Math.min(4, (now - f.last) / 5e7f);
			int steps = Math.max(1, (int) Math.ceil(dt / 0.12f));
			float h = dt / steps;
			for (int n = 0; n < steps; n++) {
				for (int i = 0; i < 24; i++) {
					// Kopf weicher, Wurzel straffer (sonst rutschen die Fuesse)
					float k = i < 3 ? 1.5f : i < 18 ? 2.4f : 5.5f;
					float d = i < 18 ? 1.05f * (float) Math.sqrt(k) : 1.7f * (float) Math.sqrt(k);
					f.v[i] += ((goal[i] - f.x[i]) * k - f.v[i] * d) * h;
					f.x[i] += f.v[i] * h;
				}
			}
		}
		f.last = now;
		for (int i = 0; i < 6; i++) {
			parts[i].xRot = f.x[i * 3];
			parts[i].yRot = f.x[i * 3 + 1];
			parts[i].zRot = f.x[i * 3 + 2];
		}
		System.arraycopy(f.x, 18, root, 0, 4);
		root[5] = f.x[22];
		root[6] = f.x[23];
		// Springen: beim Fallen heben sich die Arme, beim Steigen drueckt es sie an
		float drop = Math.max(-0.12f, Math.min(0.4f, -f.v[20] * 0.09f));
		parts[2].zRot += drop;
		parts[3].zRot -= drop;
		parts[0].xRot += Math.max(-0.12f, Math.min(0.12f, f.v[20] * 0.03f));
		// Gewicht: kippt oder dreht sich der Koerper schnell, bleiben Arme und Kopf kurz zurueck
		float tip = swing(f.v[18] + f.v[3], 0.16f, 0.3f), side = swing(f.v[19] + f.v[5], 0.16f, 0.3f), turn = swing(f.v[21] + f.v[4], 0.12f, 0.26f);
		parts[2].xRot -= tip + turn;
		parts[3].xRot -= tip - turn;
		parts[2].zRot -= side;
		parts[3].zRot -= side;
		parts[0].xRot -= tip * 0.45f;
		parts[0].zRot -= side * 0.45f;
		parts[0].yRot -= turn * 0.5f;
		// Atmen: auch in ruhigen Posen steht nie etwas ganz still
		float breath = s((float) (now / 1_000_000 % 3_600_000L) * 0.0019f + entityId);
		parts[1].xRot += breath * 0.012f;
		parts[2].zRot += 0.02f + breath * 0.02f;
		parts[3].zRot -= 0.02f + breath * 0.02f;
		parts[0].xRot -= breath * 0.014f;
	}

	private static float swing(float speed, float how, float most) {
		return Math.max(-most, Math.min(most, speed * how));
	}

	/** Winkel auf -PI..PI (ganze Drehungen blenden sonst rueckwaerts aus). */
	private static float wrap(float a) {
		a = (float) Math.IEEEremainder(a, 2 * Math.PI);
		return a;
	}

	/** Ganzen Koerper um die Fuesse kippen (pitch = vor/zurueck, roll = seitlich) und anheben (lift, Pixel). */
	private static void applyRoot(ModelPart[] parts, float pitch, float roll, float lift, float yaw, float pivot) {
		org.joml.Matrix3f r = new org.joml.Matrix3f().rotationZYX(roll, yaw, pitch);
		org.joml.Vector3f euler = new org.joml.Vector3f();
		float py = 24 - pivot; // Drehpunkt: Fuesse (0) oder hoeher, z. B. Huefte (12)
		for (ModelPart m : parts) {
			org.joml.Vector3f off = r.transform(new org.joml.Vector3f(m.x, m.y - py, m.z));
			m.x = off.x;
			m.y = py + off.y - lift;
			m.z = off.z;
			new org.joml.Matrix3f(r).mul(new org.joml.Matrix3f().rotationZYX(m.zRot, m.yRot, m.xRot)).getEulerAnglesZYX(euler);
			m.xRot = euler.x;
			m.yRot = euler.y;
			m.zRot = euler.z;
		}
	}

	/**
	 * Dreht oder neigt ein Emote den Rumpf, bleibt die Huefte stehen und Kopf und Arme gehen mit (in Minecraft
	 * haengen sie nicht am Rumpf - ohne das loesen sie sich vom Koerper).
	 */
	private static void followBody(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm) {
		float bx = body.xRot, by = body.yRot, bz = body.zRot;
		if (bx == 0 && by == 0 && bz == 0) {
			return;
		}
		org.joml.Matrix3f r = new org.joml.Matrix3f().rotationZYX(bz, by, bx);
		float y0 = body.y;
		org.joml.Vector3f hip = r.transform(new org.joml.Vector3f(0, 12, 0));
		float px = -hip.x, py = y0 + 12 - hip.y, pz = -hip.z; // neuer Drehpunkt des Rumpfes (Hals)
		for (ModelPart m : new ModelPart[]{head, rightArm, leftArm}) {
			org.joml.Vector3f off = r.transform(new org.joml.Vector3f(m == head ? 0 : m.x, m.y - y0, m.z - body.z));
			m.x = px + off.x;
			m.y = py + off.y;
			m.z = pz + off.z;
			m.xRot += bx;
			m.yRot += by;
			m.zRot += bz;
		}
		body.x = px;
		body.y = py;
		body.z = pz;
	}

	// ---------- Emote-Rad ----------

	/** Seite 1 des Rads: Favoriten (bis zu 8, in den Einstellungen gespeichert). */
	public static List<Emote> wheel() {
		List<Emote> out = new ArrayList<>();
		for (String id : Settings.CO_WHEEL.getText().split(",")) {
			Emote e = find(id.trim());
			if (e != null && !out.contains(e) && out.size() < 8) {
				out.add(e);
			}
		}
		return out;
	}

	/** Alle Seiten des Rads: zuerst die Favoriten, dann alle Emotes in Achtergruppen. */
	public static List<List<Emote>> wheelPages() {
		List<List<Emote>> pages = new ArrayList<>();
		List<Emote> fav = wheel();
		if (!fav.isEmpty()) {
			pages.add(fav);
		}
		for (int i = 0; i < ALL.size(); i += 8) {
			pages.add(ALL.subList(i, Math.min(ALL.size(), i + 8)));
		}
		return pages;
	}

	public static boolean hasFavourites() {
		return !wheel().isEmpty();
	}

	public static boolean onWheel(Emote e) {
		return wheel().contains(e);
	}

	/** Emote auf die Favoriten-Seite legen bzw. herunternehmen (max. 8). @return false, wenn die Seite voll ist. */
	public static boolean toggleWheel(Emote e) {
		List<Emote> w = new ArrayList<>(wheel());
		if (!w.remove(e)) {
			if (w.size() >= 8) {
				return false;
			}
			w.add(e);
		}
		List<String> ids = new ArrayList<>();
		for (Emote x : w) {
			ids.add(x.id());
		}
		Settings.CO_WHEEL.setText(String.join(",", ids));
		Settings.save();
		return true;
	}
}
