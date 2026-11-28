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
 * Andere JenoXx-Spieler in der Naehe sehen deine Emotes ueber den Freunde-Server (EMOTE).
 * Fuer alle Minecraft-Versionen gleich.
 */
public final class Emotes {
	/** Koerperteile des Modells. */
	public record Parts(ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart rightLeg, ModelPart leftLeg) {}

	public interface Anim {
		void apply(Parts p, float t);
	}

	/** length in Ticks; 0 = laeuft, bis man sich bewegt. */
	public record Emote(String id, String name, int length, Anim anim) {}

	private static final float PI = (float) Math.PI;

	private static float s(float x) {
		return (float) Math.sin(x);
	}

	public static final List<Emote> ALL = List.of(
			new Emote("wave", "Wave", 60, (p, t) -> {
				p.rightArm().zRot = 2.6f + s(t * 0.5f) * 0.35f;
				p.head().zRot = 0.05f;
			}),
			new Emote("clap", "Clap", 60, (p, t) -> {
				float k = 0.5f + 0.5f * s(t * 0.9f);
				p.rightArm().xRot = -1.25f;
				p.leftArm().xRot = -1.25f;
				p.rightArm().yRot = -0.15f - 0.4f * k;
				p.leftArm().yRot = 0.15f + 0.4f * k;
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
				p.head().xRot = 0.45f;
			}),
			new Emote("shrug", "Shrug", 40, (p, t) -> {
				p.rightArm().zRot = 0.55f;
				p.leftArm().zRot = -0.55f;
				p.rightArm().xRot = -0.5f;
				p.leftArm().xRot = -0.5f;
				p.head().zRot = 0.18f * s(t * 0.3f);
			}),
			new Emote("cheer", "Cheer", 0, (p, t) -> {
				p.rightArm().zRot = 2.8f + s(t * 0.7f) * 0.25f;
				p.leftArm().zRot = -2.8f - s(t * 0.7f + 1) * 0.25f;
				p.head().xRot = -0.25f;
			}),
			new Emote("point", "Point", 50, (p, t) -> {
				p.rightArm().xRot = -1.57f;
				p.rightArm().yRot = -0.1f;
			}),
			new Emote("bow", "Bow", 50, (p, t) -> {
				float e = s(PI * Math.min(1f, t / 50f));
				p.head().xRot = 0.8f * e;
				p.body().xRot = 0.35f * e;
				p.rightArm().xRot = 0.3f * e;
				p.leftArm().xRot = 0.3f * e;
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
				float c = (float) Math.cos(t * 0.55f);
				p.rightArm().zRot = 0.45f * a;
				p.leftArm().zRot = 0.45f * a;
				p.rightArm().xRot = 0.4f * c;
				p.leftArm().xRot = -0.4f * c;
				p.body().yRot = 0.12f * a;
				p.rightLeg().zRot = -0.08f * a;
				p.leftLeg().zRot = -0.08f * a;
			}),
			new Emote("dance", "Dance", 0, (p, t) -> {
				float a = s(t * 0.4f);
				p.rightArm().zRot = 1.6f + 0.9f * a;
				p.leftArm().zRot = -1.6f + 0.9f * a;
				p.rightLeg().xRot = 0.35f * s(t * 0.8f);
				p.leftLeg().xRot = -0.35f * s(t * 0.8f);
				p.head().xRot = 0.15f * Math.abs(s(t * 0.8f));
			}),
			new Emote("disco", "Disco", 0, (p, t) -> {
				boolean up = ((int) (t / 12)) % 2 == 0;
				p.rightArm().zRot = up ? 2.6f : -0.5f;
				p.rightArm().xRot = up ? -0.2f : -0.4f;
				p.leftArm().zRot = -0.3f;
				p.head().xRot = up ? -0.3f : 0.3f;
				p.rightLeg().zRot = up ? 0.12f : 0f;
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
			}),
			new Emote("think", "Think", 60, (p, t) -> {
				p.rightArm().xRot = -2.0f;
				p.rightArm().yRot = -0.75f;
				p.rightArm().zRot = 0.2f;
				p.leftArm().xRot = -0.9f;
				p.leftArm().yRot = 0.75f;
				p.head().xRot = -0.15f;
				p.head().zRot = 0.1f;
			}),
			new Emote("heart", "Heart", 60, (p, t) -> {
				p.rightArm().zRot = 2.55f;
				p.rightArm().xRot = -0.35f;
				p.leftArm().zRot = -2.55f;
				p.leftArm().xRot = -0.35f;
				p.head().zRot = 0.1f * s(t * 0.2f);
			}),
			new Emote("robot", "Robot", 0, (p, t) -> {
				int step = ((int) (t / 8)) % 4;
				float[] r = {-1.57f, -1.57f, 0f, -0.8f};
				float[] l = {0f, -1.57f, -1.57f, -0.8f};
				float[] h = {0.5f, 0f, -0.5f, 0f};
				p.rightArm().xRot = r[step];
				p.leftArm().xRot = l[step];
				p.head().yRot = h[step];
			}),
			new Emote("yes", "Yes", 40, (p, t) -> p.head().xRot = 0.35f * s(t * 0.5f)),
			new Emote("no", "No", 40, (p, t) -> p.head().yRot = 0.6f * s(t * 0.4f)),
			new Emote("swim", "Swim", 0, (p, t) -> {
				p.rightArm().xRot = -((t * 0.25f) % (2 * PI));
				p.leftArm().xRot = -((t * 0.25f + PI) % (2 * PI));
				p.rightLeg().xRot = 0.4f * s(t);
				p.leftLeg().xRot = -0.4f * s(t);
			}));

	private record Active(Emote emote, long start) {
		float ticks() {
			return (System.currentTimeMillis() - start) / 50f;
		}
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
		return null;
	}

	public static Emote current() {
		return local != null ? local.emote() : null;
	}

	/** Emote abspielen (eigener Spieler). */
	public static void play(String id) {
		Emote e = find(id);
		Minecraft mc = Minecraft.getInstance();
		if (e == null || mc.player == null) {
			return;
		}
		local = new Active(e, System.currentTimeMillis());
		FriendClient.sendEmote(e.id());
		if (Settings.CO_THIRD.bool() && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
			savedCamera = CameraType.FIRST_PERSON;
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		}
	}

	public static void stop() {
		if (local == null) {
			return;
		}
		local = null;
		FriendClient.sendEmote("");
		Minecraft mc = Minecraft.getInstance();
		if (savedCamera != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
			mc.options.setCameraType(savedCamera);
		}
		savedCamera = null;
	}

	/** Jeden Tick: eigenes Emote beenden (Bewegung / Ende), alte fremde Emotes aufraeumen. */
	public static void tick(Minecraft mc) {
		if (local != null) {
			float t = local.ticks();
			var o = mc.options;
			boolean moving = mc.screen == null && (o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown()
					|| o.keyRight.isDown() || o.keyJump.isDown() || o.keyShift.isDown() || o.keyAttack.isDown());
			if (mc.player == null || (moving && t > 5) || (local.emote().length() > 0 && t >= local.emote().length())) {
				stop();
			}
		}
		REMOTE.values().removeIf(a -> a.ticks() > 6000 || (a.emote().length() > 0 && a.ticks() >= a.emote().length()));
	}

	/** Freunde-Server: ein anderer Spieler hat ein Emote gestartet ("" = beendet). */
	public static void onRemote(String name, String id) {
		String key = name.toLowerCase(Locale.ROOT);
		Emote e = find(id);
		if (e == null) {
			REMOTE.remove(key);
		} else {
			REMOTE.put(key, new Active(e, System.currentTimeMillis()));
		}
	}

	private static Active activeFor(int entityId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && entityId == mc.player.getId()) {
			return local;
		}
		if (REMOTE.isEmpty() || mc.level == null) {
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
		if (a == null) {
			return false;
		}
		for (ModelPart part : new ModelPart[]{head, body, rightArm, leftArm, rightLeg, leftLeg}) {
			part.xRot = 0;
			part.yRot = 0;
			part.zRot = 0;
		}
		a.emote().anim().apply(new Parts(head, body, rightArm, leftArm, rightLeg, leftLeg), a.ticks());
		return true;
	}

	/** Emotes fuer das Rad (bis zu 8, in den Einstellungen gespeichert). */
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

	public static boolean onWheel(Emote e) {
		return wheel().contains(e);
	}

	/** Emote aufs Rad legen bzw. herunternehmen (max. 8). @return false, wenn das Rad voll ist. */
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
