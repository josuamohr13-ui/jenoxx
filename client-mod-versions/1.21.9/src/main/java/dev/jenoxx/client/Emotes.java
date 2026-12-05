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
	private static final float BLEND = 7f;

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
				p.rightArm().zRot = 2.3f;
				p.rightArm().xRot = -0.4f;
				p.leftArm().xRot = -1.7f;
				p.leftArm().yRot = 1.0f;
				p.head().xRot = 0.6f;
				p.head().yRot = 0.5f;
			}),
			new Emote("salute", "Salute", 50, (p, t) -> {
				p.rightArm().xRot = -2.3f;
				p.rightArm().yRot = -0.55f;
				p.rightArm().zRot = 0.25f;
			}),
			new Emote("facepalm", "Facepalm", 50, (p, t) -> {
				p.rightArm().xRot = -2.05f;
				p.rightArm().yRot = -0.45f;
				p.head().xRot = 0.45f + 0.04f * s(t * 0.5f);
			}),
			new Emote("shrug", "Shrug", 40, (p, t) -> {
				p.rightArm().zRot = 0.55f;
				p.leftArm().zRot = -0.55f;
				p.rightArm().xRot = -0.5f;
				p.leftArm().xRot = -0.5f;
				p.head().zRot = 0.18f * s(t * 0.3f);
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
				p.rightArm().xRot = -1.57f;
				p.rightArm().yRot = -0.1f;
				p.head().yRot = -0.1f;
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
				p.rightArm().zRot = PI / 2;
				p.leftArm().zRot = -PI / 2;
			}),
			new Emote("zombie", "Zombie", 0, (p, t) -> {
				p.rightArm().xRot = -1.5f + s(t * 0.1f) * 0.06f;
				p.leftArm().xRot = -1.5f - s(t * 0.1f) * 0.06f;
				p.rightLeg().xRot = 0.5f * s(t * 0.33f);
				p.leftLeg().xRot = -0.5f * s(t * 0.33f);
				p.head().zRot = 0.15f;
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
				float k = 0.5f + 0.5f * s(t * 0.26f); // weich zwischen oben und unten
				p.rightArm().zRot = -0.5f + 3.1f * k;
				p.rightArm().xRot = -0.4f + 0.2f * k;
				p.leftArm().zRot = -0.3f;
				p.head().xRot = 0.3f - 0.6f * k;
				p.rightLeg().zRot = 0.12f * k;
			}),
			new Emote("headbang", "Headbang", 0, (p, t) -> {
				p.head().xRot = 0.45f + 0.45f * s(t * 0.9f);
				p.rightArm().xRot = -0.8f;
				p.rightArm().yRot = -0.5f + 0.15f * s(t * 1.8f);
				p.leftArm().xRot = -1.1f;
				p.leftArm().yRot = 0.6f;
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
				p.rightArm().xRot = -2.0f;
				p.rightArm().yRot = -0.75f;
				p.rightArm().zRot = 0.2f;
				p.leftArm().xRot = -0.9f;
				p.leftArm().yRot = 0.75f;
				p.head().xRot = -0.15f;
				p.head().zRot = 0.1f + 0.05f * s(t * 0.15f);
			}),
			new Emote("heart", "Heart", 60, (p, t) -> {
				p.rightArm().zRot = 2.55f;
				p.rightArm().xRot = -0.35f;
				p.leftArm().zRot = -2.55f;
				p.leftArm().xRot = -0.35f;
				p.head().zRot = 0.1f * s(t * 0.2f);
			}),
			new Emote("robot", "Robot", 0, (p, t) -> {
				float[] r = {-1.57f, -1.57f, 0f, -0.8f};
				float[] l = {0f, -1.57f, -1.57f, -0.8f};
				float[] h = {0.5f, 0f, -0.5f, 0f};
				int step = ((int) (t / 8)) % 4, prev = (step + 3) % 4;
				float k = smooth((t % 8) / 2.5f); // ruckartig, aber nicht springend
				p.rightArm().xRot = r[prev] + (r[step] - r[prev]) * k;
				p.leftArm().xRot = l[prev] + (l[step] - l[prev]) * k;
				p.head().yRot = h[prev] + (h[step] - h[prev]) * k;
			}),
			new Emote("yes", "Yes", 40, (p, t) -> p.head().xRot = 0.35f * s(t * 0.5f)),
			new Emote("no", "No", 40, (p, t) -> p.head().yRot = 0.6f * s(t * 0.4f)),
			new Emote("swim", "Swim", 0, (p, t) -> {
				p.rightArm().xRot = -((t * 0.25f) % (2 * PI));
				p.leftArm().xRot = -((t * 0.25f + PI) % (2 * PI));
				p.rightLeg().xRot = 0.4f * s(t);
				p.leftLeg().xRot = -0.4f * s(t);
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
				p.rightArm().zRot = 2.9f;
				p.rightArm().xRot = -0.2f - 0.3f * Math.abs(s(t * 0.4f));
				p.leftArm().zRot = -0.25f;
				p.head().xRot = -0.25f;
			}),
			new Emote("air_guitar", "Air Guitar", 0, (p, t) -> {
				p.rightArm().xRot = -0.6f + 0.35f * s(t * 0.9f);
				p.rightArm().yRot = -0.3f;
				p.leftArm().xRot = -1.2f;
				p.leftArm().yRot = 0.7f;
				p.leftArm().zRot = -0.3f;
				p.head().xRot = 0.25f + 0.2f * s(t * 0.45f);
				p.rightLeg().xRot = 0.15f * s(t * 0.45f);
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
				p.head().xRot = -0.35f + 0.1f * s(t * 1.2f);
				p.body().xRot = -0.06f + 0.05f * s(t * 1.2f);
				p.rightArm().xRot = -0.6f;
				p.rightArm().yRot = -0.6f;
				p.leftArm().xRot = -0.6f;
				p.leftArm().yRot = 0.6f;
			}),
			new Emote("cry", "Cry", 60, (p, t) -> {
				p.rightArm().xRot = -2.2f;
				p.rightArm().yRot = -0.5f;
				p.leftArm().xRot = -2.2f;
				p.leftArm().yRot = 0.5f;
				p.head().xRot = 0.4f + 0.05f * s(t * 1.5f);
			}),
			new Emote("hug", "Hug", 50, (p, t) -> {
				float close = 0.5f + 0.5f * s(PI * Math.min(1, t / 30f) - PI / 2);
				p.rightArm().xRot = -1.4f;
				p.leftArm().xRot = -1.4f;
				p.rightArm().yRot = 0.5f - 0.8f * close;
				p.leftArm().yRot = -0.5f + 0.8f * close;
			}),
			new Emote("crossed", "Arms Crossed", 0, (p, t) -> {
				p.rightArm().xRot = -1.05f;
				p.rightArm().yRot = -0.62f;
				p.leftArm().xRot = -0.85f;
				p.leftArm().yRot = 0.62f;
				p.head().yRot = 0.3f * s(t * 0.05f);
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
				float jab = Math.max(0, s(t * 0.5f));
				float jab2 = Math.max(0, -s(t * 0.5f));
				p.rightArm().xRot = -1.1f - 0.5f * jab;
				p.leftArm().xRot = -1.1f - 0.5f * jab2;
				p.rightArm().yRot = -0.35f;
				p.leftArm().yRot = 0.35f;
				p.head().xRot = 0.15f + 0.05f * s(t);
				p.head().yRot = 0.1f * s(t * 0.5f);
			}),
			new Emote("wave_both", "Wave Both", 50, (p, t) -> {
				p.rightArm().zRot = 2.6f + 0.35f * s(t * 0.5f);
				p.leftArm().zRot = -2.6f - 0.35f * s(t * 0.5f + 1);
			}),
			new Emote("surrender", "Hands Up", 0, (p, t) -> {
				p.rightArm().zRot = 2.9f;
				p.leftArm().zRot = -2.9f;
				p.head().xRot = -0.1f;
			}),
			new Emote("look_around", "Look Around", 80, (p, t) -> {
				p.head().yRot = 0.9f * s(t * 0.08f);
				p.head().xRot = 0.2f * s(t * 0.13f);
				p.rightArm().zRot = 0.1f;
				p.leftArm().zRot = -0.1f;
			}),
			new Emote("shush", "Shush", 50, (p, t) -> {
				p.rightArm().xRot = -2.2f;
				p.rightArm().yRot = -0.15f;
				p.head().yRot = 0.1f * s(t * 0.2f);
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
				float e = bell(t, 30);
				p.rightLeg().xRot = -1.4f * e;
				p.rightArm().zRot = 0.6f * e;
				p.leftArm().zRot = -0.6f * e;
				p.rightArm().xRot = 0.5f * e;
			}),
			new Emote("stretch", "Stretch", 80, (p, t) -> {
				float k = 0.5f + 0.5f * s(t * 0.08f - PI / 2);
				p.rightArm().zRot = 1.5f + 1.4f * k;
				p.leftArm().zRot = -1.5f - 1.4f * k;
				p.head().xRot = -0.3f * k;
				p.body().zRot = 0.08f * s(t * 0.08f);
			}),
			new Emote("pray", "Pray", 60, (p, t) -> {
				p.rightArm().xRot = -1.3f;
				p.leftArm().xRot = -1.3f;
				p.rightArm().yRot = -0.3f;
				p.leftArm().yRot = 0.3f;
				p.head().xRot = 0.35f + 0.03f * s(t * 0.2f);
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
			new Emote("celebrate", "Celebrate", 52, BlockbenchAnim.CELEBRATE::apply));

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
		List<Emote> out = new ArrayList<>(SOLO);
		for (int i = 0; i < DuoEmotes.KINDS.length; i++) {
			out.add(new Emote("duo_" + DuoEmotes.KINDS[i], DuoEmotes.NAMES[i] + " (2P)", 1, (p, t) -> { }));
		}
		return List.copyOf(out);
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
		return null;
	}

	/** Ticks des laufenden Emotes eines Spielers, wenn seine ID mit prefix beginnt (sonst -1). */
	public static float ticksOf(int entityId, String prefix) {
		Active a = activeFor(entityId);
		return a != null && a.emote().id().startsWith(prefix) ? a.ticks() : -1;
	}

	/** Gerade gespieltes eigenes Emote (null, wenn keins laeuft oder es schon ausblendet). */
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
		playDirect(id);
	}

	/** Emote sofort abspielen (auch die Rollen der Duo-Emotes). */
	static void playDirect(String id) {
		Emote e = find(id);
		Minecraft mc = Minecraft.getInstance();
		if (e == null || mc.player == null) {
			return;
		}
		local = new Active(e, System.currentTimeMillis(), -1);
		FriendClient.sendEmote(e.id());
		if ((Settings.CO_THIRD.bool() || forceThird(e)) && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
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
		PreviewExport.tick(mc); // Cosmetics-Vorschau fuer den Launcher (gemeinsamer Tick aller Versionen)
		if (local != null) {
			if (mc.player == null) {
				local = null;
				savedCamera = null;
			} else if (local.end() < 0) {
				float t = local.ticks();
				var o = mc.options;
				boolean moving = mc.screen == null && (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown()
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
	}

	/** Freunde-Server: ein anderer Spieler hat ein Emote gestartet ("" = beendet). */
	public static void onRemote(String name, String id) {
		String key = name.toLowerCase(Locale.ROOT);
		Emote e = find(id);
		if (e == null) {
			REMOTE.computeIfPresent(key, (k, a) -> a.ending());
		} else {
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
		Hooks.emotes = true;
		Active a = activeFor(entityId);
		float w = a == null ? 0 : a.weight();
		if (w <= 0) {
			// 1.21/1.21.1 setzen diese Werte nicht selbst zurueck - Reste vom Emote entfernen (sonst immer 0)
			head.x = 0;
			head.z = 0;
			body.x = 0;
			body.z = 0;
			return false;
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
		float[] root = new float[5]; // Kippen, seitlich, Anheben, Drehen, Drehpunkt-Hoehe
		a.emote().anim().apply(new Parts(head, body, rightArm, leftArm, rightLeg, leftLeg, root), a.ticks());
		if (w < 1) {
			for (int i = 0; i < 6; i++) {
				parts[i].xRot = base[i * 3] + (parts[i].xRot - base[i * 3]) * w;
				parts[i].yRot = base[i * 3 + 1] + (parts[i].yRot - base[i * 3 + 1]) * w;
				parts[i].zRot = base[i * 3 + 2] + (parts[i].zRot - base[i * 3 + 2]) * w;
			}
		}
		followBody(head, body, rightArm, leftArm);
		if (root[0] != 0 || root[1] != 0 || root[2] != 0 || root[3] != 0) {
			applyRoot(parts, wrap(root[0]) * w, wrap(root[1]) * w, root[2] * w, wrap(root[3]) * w, root[4]);
		}
		return true;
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
