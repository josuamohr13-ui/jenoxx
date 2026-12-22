package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Kill Sound: spielt einen Sound, wenn du (oder auf Wunsch jemand in deiner Naehe) jemanden toetest. */
public final class KillSound {
	/** Name, Sound-ID und Tonhoehe (wird mit dem Regler multipliziert). */
	public record Sound(String name, String id, float pitch) {}

	public static final Sound[] SOUNDS = {
			new Sound("XP Orb", "entity.experience_orb.pickup", 1.0f),
			new Sound("Level Up", "entity.player.levelup", 1.0f),
			new Sound("Pling", "block.note_block.pling", 1.6f),
			new Sound("Arrow Ding", "entity.arrow.hit_player", 1.0f),
			new Sound("Challenge Complete", "ui.toast.challenge_complete", 1.0f),
			new Sound("Totem", "item.totem.use", 1.0f),
			new Sound("Anvil", "block.anvil.land", 1.0f),
			new Sound("Bell", "block.bell.use", 1.0f),
			new Sound("Amethyst Chime", "block.amethyst_block.chime", 1.0f),
			new Sound("Thunder", "entity.lightning_bolt.thunder", 1.0f),
			new Sound("Firework Blast", "entity.firework_rocket.blast", 1.0f),
			new Sound("Firework Twinkle", "entity.firework_rocket.twinkle", 1.0f),
			new Sound("Explosion", "entity.generic.explode", 1.0f),
			new Sound("Glass Break", "block.glass.break", 1.0f),
			new Sound("Wither Spawn", "entity.wither.spawn", 1.0f),
			new Sound("Wither Death", "entity.wither.death", 1.0f),
			new Sound("Dragon Growl", "entity.ender_dragon.growl", 1.0f),
			new Sound("Warden Roar", "entity.warden.roar", 1.0f),
			new Sound("Sonic Boom", "entity.warden.sonic_boom", 1.0f),
			new Sound("Ghast Scream", "entity.ghast.scream", 1.0f),
			new Sound("Enderman Teleport", "entity.enderman.teleport", 1.0f),
			new Sound("Villager No", "entity.villager.no", 1.0f),
			new Sound("Villager Yes", "entity.villager.yes", 1.0f),
			new Sound("Cat Meow", "entity.cat.ambient", 1.0f),
			new Sound("Goat Scream", "entity.goat.screaming.ambient", 1.0f),
			new Sound("Raid Horn", "event.raid.horn", 1.0f),
			new Sound("Trident Thunder", "item.trident.thunder", 1.0f),
			new Sound("Beacon On", "block.beacon.activate", 1.0f),
			new Sound("End Portal", "block.end_portal.spawn", 1.0f),
			new Sound("Respawn Anchor", "block.respawn_anchor.deplete", 1.0f),
			new Sound("Bit (8-bit)", "block.note_block.bit", 1.4f),
			new Sound("Chime", "block.note_block.chime", 1.2f),
			new Sound("Xylophone", "block.note_block.xylophone", 1.4f),
			new Sound("Bass Drop", "block.note_block.basedrum", 0.6f),
			new Sound("Pop", "entity.item.pickup", 0.8f),
			new Sound("Burp", "entity.player.burp", 1.0f),
			new Sound("Critical Hit", "entity.player.attack.crit", 1.0f),
			new Sound("Chicken Egg", "entity.chicken.egg", 1.0f),
	};

	/** Wann habe ich wen zuletzt getroffen (Entity-ID / Name -> Zeit). */
	private static final Map<Integer, Long> HIT = new HashMap<>();
	private static final Map<String, Long> HIT_NAME = new HashMap<>();
	/** Wer war im letzten Tick noch am Leben. */
	private static final Set<Integer> ALIVE = new HashSet<>();
	private static final Map<String, Long> PLAYED = new HashMap<>();

	private KillSound() {}

	public static Sound selected() {
		return SOUNDS[Math.max(0, Math.min(SOUNDS.length - 1, Settings.KS_SOUND.get()))];
	}

	/** Knopf "Play": aktuellen Sound testen. */
	public static void test() {
		play(1f);
	}

	public static void preview(int index) {
		Sound s = SOUNDS[index];
		playId(s.id(), s.pitch());
	}

	/** Wie oft schon gespielt (fuer Tests). */
	static int plays;

	private static void play(float volMul) {
		plays++;
		String custom = Settings.KS_CUSTOM.getText().trim().toLowerCase(Locale.ROOT);
		if (!custom.isEmpty()) {
			playId(custom, 1f, volMul);
			return;
		}
		Sound s = selected();
		playId(s.id(), s.pitch() * streakPitch, volMul);
	}

	private static float streakPitch = 1f;
	private static int streak;
	private static long streakAt;

	private static void playId(String id, float pitch) {
		playId(id, pitch, 1f);
	}

	private static void playId(String id, float pitch, float volMul) {
		ResourceLocation loc = ResourceLocation.tryParse(id.contains(":") ? id : "minecraft:" + id);
		if (loc == null) {
			return;
		}
		float vol = Settings.KS_VOLUME.get() / 100f * volMul;
		float p = Math.max(0.5f, Math.min(2f, pitch * Settings.KS_PITCH.get() / 100f));
		Minecraft.getInstance().getSoundManager().play(
				SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(loc), p, vol));
	}

	// ---------- Erkennen ----------

	/** Vom Angriffs-Event (Client): ich habe dieses Entity geschlagen. */
	public static void attacked(Entity target) {
		long now = System.currentTimeMillis();
		HIT.put(target.getId(), now);
		if (target instanceof Player p) {
			HIT_NAME.put(p.getName().getString().toLowerCase(Locale.ROOT), now);
		}
	}

	private static boolean hitByMe(Entity e, long now) {
		Long t = HIT.get(e.getId());
		return t != null && now - t < 6000;
	}

	private static void kill(String key, float volMul) {
		long now = System.currentTimeMillis();
		Long last = PLAYED.get(key);
		if (last != null && now - last < 3000) {
			return;
		}
		PLAYED.put(key, now);
		streak = Settings.KS_STREAK.bool() && now - streakAt < Settings.KS_STREAK_TIME.get() * 1000L ? Math.min(7, streak + 1) : 0;
		streakAt = now;
		streakPitch = (float) Math.pow(2, streak / 12.0);
		play(volMul);
		streakPitch = 1f;
	}

	public static void tick(Minecraft mc) {
		if (!Settings.KILL_SOUND.enabled || mc.level == null || mc.player == null) {
			ALIVE.clear();
			return;
		}
		long now = System.currentTimeMillis();
		HIT.values().removeIf(t -> now - t > 10000);
		HIT_NAME.values().removeIf(t -> now - t > 10000);
		PLAYED.values().removeIf(t -> now - t > 10000);
		boolean nearby = Settings.KS_WHO.get() == 1;
		double r2 = Math.pow(Settings.KS_RANGE.get(), 2);
		Set<Integer> seen = new HashSet<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity le) || e == mc.player) {
				continue;
			}
			boolean player = e instanceof Player;
			if (!player && !Settings.KS_MOBS.bool()) {
				continue;
			}
			int id = e.getId();
			boolean alive = le.isAlive() && !le.isDeadOrDying();
			if (alive) {
				seen.add(id);
				continue;
			}
			if (!ALIVE.contains(id)) {
				continue; // war schon tot
			}
			if (hitByMe(e, now)) {
				kill("id" + id, 1f);
			} else if (nearby && player && e.distanceToSqr(mc.player) <= r2) {
				kill("id" + id, 0.7f);
			}
		}
		// verschwundene (z. B. Server entfernt den Spieler sofort): nur mit Chat-Nachricht, siehe chat()
		for (Iterator<Integer> it = ALIVE.iterator(); it.hasNext(); ) {
			if (!seen.contains(it.next())) {
				it.remove();
			}
		}
		ALIVE.addAll(seen);
	}

	/** Todesnachricht im Chat ("X was slain by Me"): fuer Server, die tote Spieler sofort entfernen. */
	public static void chat(Component message) {
		Minecraft mc = Minecraft.getInstance();
		if (!Settings.KILL_SOUND.enabled || mc.player == null || HIT_NAME.isEmpty()) {
			return;
		}
		String text = message.getString().toLowerCase(Locale.ROOT);
		String me = mc.player.getName().getString().toLowerCase(Locale.ROOT);
		if (!text.contains(me)) {
			return;
		}
		long now = System.currentTimeMillis();
		for (Map.Entry<String, Long> e : HIT_NAME.entrySet()) {
			String victim = e.getKey();
			if (now - e.getValue() < 6000 && text.contains(victim) && text.indexOf(victim) < text.lastIndexOf(me)) {
				Entity ent = null;
				for (Player p : mc.level.players()) {
					if (p.getName().getString().equalsIgnoreCase(victim)) {
						ent = p;
					}
				}
				kill(ent != null ? "id" + ent.getId() : "name" + victim, 1f);
				return;
			}
		}
	}
}
