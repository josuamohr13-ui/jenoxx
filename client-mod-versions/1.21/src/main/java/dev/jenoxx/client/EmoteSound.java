package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ton zu den Emotes, fuer dich und fuer JenoXx-Spieler in der Naehe: nur Toene, die Minecraft schon hat, passend zur Bewegung.
 * Die Lieder sind eigene, dazu zwei alte von Beethoven (gemeinfrei). Jeder Client spielt sie selbst, verschickt wird nichts.
 */
final class EmoteSound {
	/** Ein Ton: wann (Ticks), welcher, wie hoch, wie laut. */
	private record Hit(float at, String sound, float pitch, float vol) {}

	/** loop 0 = einmal; start = so viele Ticks nach dem Anfang geht es los. */
	private record Song(float start, float loop, List<Hit> hits) {}

	private static final float BEAT_DRUM = 7.854f, BEAT_DJ = 10.472f;
	private static final Map<String, Song> SONGS = new HashMap<>();

	private static final class Track {
		private final float start, loop;
		private final List<Hit> hits = new ArrayList<>();

		Track(float start, float loop) {
			this.start = start;
			this.loop = loop;
		}

		Track hit(float at, String sound, float pitch, float vol) {
			hits.add(new Hit(at, sound, pitch, vol));
			return this;
		}

		/** Noten 0..24 (0 = tiefes Fis) im Abstand step, "." = Pause; "3+10" klingt zusammen. */
		Track notes(String instrument, float vol, float step, String notes) {
			String[] n = notes.trim().split("[\\s|]+");
			for (int i = 0; i < n.length; i++) {
				if (!n[i].equals(".")) {
					for (String x : n[i].split("\\+")) {
						hits.add(new Hit(i * step, "block.note_block." + instrument, (float) Math.pow(2, (Integer.parseInt(x) - 12) / 12.0), vol));
					}
				}
			}
			return this;
		}

		/** Schlagzeug: k = Trommel, s = Snare, h = Becken. */
		Track drums(float vol, float step, String p) {
			p = p.replace(" ", "");
			for (int i = 0; i < p.length(); i++) {
				switch (p.charAt(i)) {
					case 'k' -> hits.add(new Hit(i * step, "block.note_block.basedrum", 0.8f, vol));
					case 's' -> hits.add(new Hit(i * step, "block.note_block.snare", 1.1f, vol * 0.8f));
					case 'h' -> hits.add(new Hit(i * step, "block.note_block.hat", 1.4f, vol * 0.35f));
					default -> { }
				}
			}
			return this;
		}

		void as(String... ids) {
			for (String id : ids) {
				SONGS.put(id, new Song(start, loop, List.copyOf(hits)));
			}
		}
	}

	static {
		// ---------- Musik ----------
		new Track(12, 144).notes("harp", 0.9f, 3, "22 21 | 22 21 22 17 20 18 | 15 . . 6 10 15 | 17 . . 10 14 17 | 18 . . 10 22 21 | 22 21 22 17 20 18 | 15 . . 6 10 15 | 17 . . 10 18 17 | 15 . . .")
				.notes("bass", 0.45f, 3, ". . | . . . . . . | 15 . . . . . | 10 . . . . . | 15 . . . . . | . . . . . . | 15 . . . . . | 10 . . . . . | 15")
				.notes("guitar", 0.35f, 3, ". . | . . . . . . | . 10 15 . . . | . 10 14 . . . | . 10 15 . . . | . . . . . . | . 10 15 . . . | . 10 14 . . . | . 10 15").as("piano");
		new Track(8, 335.1f).notes("flute", 0.7f, 5.236f, "10 . 10 . 11 . 13 . | 13 . 11 . 10 . 8 . | 6 . 6 . 8 . 10 . | 10 . . 8 8 . . . | 10 . 10 . 11 . 13 . | 13 . 11 . 10 . 8 . | 6 . 6 . 8 . 10 . | 8 . . 6 6 . . .")
				.notes("bass", 0.5f, 5.236f, "6 . . . 13 . . . | 6 . . . 13 . . . | 6 . . . 13 . . . | 6 . . . 13 . . . | 6 . . . 13 . . . | 6 . . . 13 . . . | 6 . . . 13 . . . | 13 . . . 6 . . .")
				.notes("harp", 0.3f, 5.236f, ". . 10 . . . 8 . | . . 10 . . . 8 . | . . 10 . . . 8 . | . . 10 . . . 8 . | . . 10 . . . 8 . | . . 10 . . . 8 . | . . 10 . . . 8 . | . . 8 . . . 10 .").as("conductor");
		String solo = "10 . 13 15 . 13 15 17 . 15 13 . 10 . 8 10 | 10 . 13 15 . 17 20 17 . 15 17 . 15 13 10 . | 22 . 20 22 . 20 17 . 20 17 15 . 17 15 13 . | 15 17 15 13 10 13 8 10 . . 10 . 22 . . .";
		new Track(10, 152.3f).notes("guitar", 1f, 2.38f, solo).notes("bit", 0.16f, 2.38f, solo)
				.notes("bass", 0.7f, 2.38f, "10 . . . 10 . 10 . 10 . . . 8 . 8 . | 10 . . . 10 . 10 . 13 . . . 15 . . . | 10 . . . 10 . 10 . 6 . . . 8 . . . | 6 . . . 8 . . . 10 . . . 10 . . .")
				.drums(0.7f, 2.38f, "k.h.s.h.k.k.s.h. k.h.s.h.k.k.s.h. k.h.s.h.k.k.s.h. k.h.s.h.k.k.ssss").as("guitar_solo");
		new Track(6, 111.7f).notes("guitar", 0.9f, 3.49f, "10 10 . 10 13 . 10 . 15 . 13 . 10 . 8 . | 10 10 . 10 13 . 10 . 17 . 15 . 13 . 15 .")
				.notes("bass", 0.6f, 3.49f, "10 . . . 10 . . . 6 . . . 8 . . . | 10 . . . 10 . . . 6 . . . 8 . . .")
				.drums(0.5f, 3.49f, "k.h.s.h.k.h.s.h. k.h.s.h.k.h.s.ss").as("air_guitar", "headbang");
		new Track(4, 62.83f).drums(0.9f, 1.9635f, "k.h.s.h.k.k.s.h. k.h.s.hkk.sss.sk").as("drums");
		new Track(8, 8 * BEAT_DJ).drums(0.9f, BEAT_DJ / 4, "k.h.k.h.k.h.k.h. k.h.k.h.k.h.ksss")
				.notes("bass", 0.7f, BEAT_DJ / 4, ". . 10 10 . . 10 13 . . 10 10 . . 8 6 | . . 6 6 . . 6 10 . . 8 8 . . 8 13")
				.notes("bit", 0.3f, BEAT_DJ / 4, "22 . . 17 . . 20 . 22 . . 17 . 15 17 . | 18 . . 13 . . 17 . 20 . . 15 . 17 20 .").as("dj");
		new Track(4, 8 * BEAT_DRUM).drums(0.7f, BEAT_DRUM / 2, "khkhkhkh khkhkhks")
				.notes("bass", 0.7f, BEAT_DRUM / 2, "3 15 3 15 6 18 6 18 | 11 23 11 23 1 13 1 13")
				.notes("iron_xylophone", 0.4f, BEAT_DRUM / 2, ". 15+18 . 15+18 . 13+18 . 18+22 | . 15+18 . 11+15 . 13+17 . 17+20").as("disco", "routine");
		new Track(4, 96).drums(0.55f, 3, "k..hs..hk.khs..h k..hs..hk.khs.sh")
				.notes("bass", 0.6f, 3, "10 . . 10 . . 13 . 15 . . 13 . . 8 . | 6 . . 6 . . 10 . 8 . . 8 . 13 . .")
				.notes("pling", 0.28f, 3, ". . 17 . . 20 . . . . 17 . 15 . . . | . . 18 . . 22 . . . . 20 . 17 . . .").as("dance", "groove", "shuffle", "moonwalk", "floss", "hype", "l_dance");
		// die sechste und die siebte Note der Tonleiter, genau wenn die Haende oben sind
		new Track(3.93f, 15.708f).notes("bit", 0.45f, 7.854f, "15 17").notes("pling", 0.35f, 7.854f, "15 17").drums(0.55f, 7.854f, "ks").as("six_seven");
		new Track(16, 128).notes("guitar", 0.55f, 4, "3 10 15 18 22 18 15 10 | 6 13 18 22 18 13 10 13 | 11 15 18 23 18 15 11 15 | 1 8 13 17 20 17 13 8")
				.hit(0, "block.campfire.crackle", 1f, 1f).hit(19, "block.campfire.crackle", 1.1f, 0.8f).hit(31, "block.campfire.crackle", 0.9f, 1f).hit(52, "block.campfire.crackle", 1f, 0.9f)
				.hit(74, "block.campfire.crackle", 1.1f, 1f).hit(88, "block.campfire.crackle", 0.95f, 0.8f).hit(109, "block.campfire.crackle", 1f, 1f).as("campfire");
		new Track(12, 120).notes("iron_xylophone", 0.5f, 5, "18 . 13 15 . 13 10 . 13 6 . . | 8 . 10 11 . 10 8 . 6 1 . .").notes("bell", 0.16f, 5, "6 . . 3 . . 10 . . 6 . . | 8 . . 11 . . 8 . . 1 . .").as("balloon_ride");
		new Track(14, 170).notes("bit", 0.3f, 3, "13 . 13 13 18 . . 13 18 . 22 . . 20 . 22 . . .").notes("pling", 0.5f, 3, "13 . 13 13 18 . . 13 18 . 22 . . 20 . 22 . . .").notes("bell", 0.25f, 3, ". . . . 6 . . . . . 10 . . . . 10+13")
				.drums(0.6f, 3, "k.ssk...k.k..s.k").hit(60, "entity.firework_rocket.launch", 1f, 0.35f).hit(76, "entity.firework_rocket.twinkle", 1f, 0.5f).hit(112, "entity.firework_rocket.twinkle", 1.1f, 0.4f).as("trophy");
		new Track(2, 0).hit(0, "item.goat_horn.sound.0", 1f, 0.3f).as("throne");
		new Track(14, 160).notes("chime", 0.35f, 20, "6 13 10 18 . 13 15 .").hit(0, "block.amethyst_block.resonate", 0.7f, 0.5f).hit(80, "block.amethyst_block.resonate", 0.9f, 0.5f).as("meditate");
		new Track(4, 40).notes("bit", 0.3f, 5, "12 . 5 17 . 12 . 0").hit(0, "block.piston.extend", 1.7f, 0.18f).hit(20, "block.piston.contract", 1.7f, 0.18f).as("robot");

		// ---------- Geraeusche ----------
		new Track(0, 0).hit(1, "block.beacon.power_select", 1.4f, 0.6f).hit(30, "block.beacon.activate", 1.7f, 0.6f)
				.hit(36, "block.beacon.ambient", 1.8f, 0.8f).hit(66, "block.beacon.ambient", 2f, 0.8f).hit(92, "block.beacon.deactivate", 1.6f, 0.6f)
				.hit(40, "block.note_block.flute", 0.5f, 0.35f).hit(46, "block.note_block.flute", 0.71f, 0.35f).hit(52, "block.note_block.flute", 1f, 0.35f).hit(58, "block.note_block.flute", 0.71f, 0.35f)
				.hit(64, "block.note_block.flute", 0.53f, 0.35f).hit(70, "block.note_block.flute", 0.75f, 0.35f).hit(76, "block.note_block.flute", 1.06f, 0.35f).hit(82, "block.note_block.flute", 0.75f, 0.35f)
				.hit(117, "entity.slime.squish", 1f, 0.6f).hit(126, "block.note_block.bell", 1.5f, 0.2f).hit(130, "block.note_block.bell", 1.2f, 0.2f).hit(134, "block.note_block.bell", 1.5f, 0.2f).as("ufo");
		Track power = new Track(0, 0).hit(4, "block.beacon.activate", 0.6f, 0.8f);
		for (int i = 0; i < 17; i++) {
			power.hit(9 + i * 3, "block.note_block.bit", 0.5f + i * 0.09f, 0.12f + i * 0.015f);
		}
		power.hit(62, "entity.lightning_bolt.impact", 1.1f, 0.5f).hit(62, "item.totem.use", 1.1f, 0.3f).hit(70, "block.beacon.ambient", 1.7f, 0.9f).hit(98, "block.beacon.ambient", 1.8f, 0.8f).hit(114, "block.beacon.deactivate", 1.2f, 0.6f).as("power_up");
		new Track(0, 150).hit(2, "block.beacon.ambient", 2f, 0.6f).hit(56, "block.beacon.ambient", 1.9f, 0.6f).hit(110, "item.trident.riptide_1", 1.3f, 0.3f).hit(139, "block.amethyst_block.chime", 1.2f, 1f).as("hoverboard");
		Track paint = new Track(10, 270);
		for (int i = 0; i < 11; i++) {
			paint.hit(4 + i * 18, "item.brush.brushing.generic", 1f + (i % 3) * 0.1f, 0.6f);
		}
		paint.hit(206, "block.note_block.pling", 1.06f, 0.4f).hit(210, "block.note_block.pling", 1.33f, 0.4f).hit(214, "block.note_block.pling", 1.59f, 0.5f).as("painter");
		new Track(0, 0).hit(16.6f, "block.note_block.pling", 0.89f, 0.4f).hit(27.1f, "block.note_block.pling", 1.06f, 0.4f).hit(37.6f, "block.note_block.pling", 1.33f, 0.4f).hit(EmotesNew.MAGIC_POOF, "entity.illusioner.mirror_move", 1.1f, 0.6f)
				.hit(47, "block.note_block.chime", 1f, 0.4f).hit(49, "block.note_block.chime", 1.26f, 0.4f).hit(51, "block.note_block.chime", 1.5f, 0.4f).hit(53, "block.note_block.chime", 2f, 0.4f).hit(EmotesNew.MAGIC_HIDE, "entity.item.pickup", 0.8f, 0.5f).as("magic");
		new Track(0, 120).hit(1, "block.beacon.activate", 2f, 0.4f).hit(10, "entity.player.attack.sweep", 1.6f, 0.3f).hit(21, "entity.player.attack.sweep", 1.4f, 0.3f).hit(31, "entity.player.attack.sweep", 1.6f, 0.3f).hit(42, "entity.player.attack.sweep", 1.4f, 0.3f)
				.hit(52, "entity.player.attack.sweep", 1.6f, 0.3f).hit(72, "entity.player.attack.strong", 0.7f, 0.6f).hit(72, "entity.player.attack.sweep", 0.8f, 0.6f).hit(30, "block.beacon.ambient", 1f, 0.6f).hit(90, "block.beacon.ambient", 1.1f, 0.6f).as("light_blade");
		Track ball = new Track(0, EmotesNew.BALL_LOOP);
		for (int i = 0; i < 6; i++) { // der Ball ist bei der Haelfte jeder Runde unten
			ball.hit((i + 0.5f) / 0.085f, "block.note_block.basedrum", 1.25f, 0.5f);
		}
		ball.hit(EmotesNew.BALL_THROW + 6, "entity.snowball.throw", 0.7f, 0.4f).hit(EmotesNew.BALL_THROW + 26, "block.note_block.pling", 1.33f, 0.4f).hit(EmotesNew.BALL_THROW + 29, "block.note_block.pling", 2f, 0.4f).as("basketball");
		new Track(0, 0).hit(3, "entity.breeze.idle_ground", 0.8f, 0.7f).hit(24, "entity.breeze.idle_air", 1f, 0.8f).hit(44, "entity.breeze.idle_air", 1.2f, 0.8f).hit(62, "entity.breeze.idle_air", 1.1f, 0.7f).hit(78, "entity.breeze.land", 1f, 0.7f)
				.hit(86, "block.note_block.bell", 1.5f, 0.2f).hit(90, "block.note_block.bell", 1.2f, 0.2f).hit(94, "block.note_block.bell", 1.5f, 0.2f).as("tornado");
		new Track(0, EmotesNew.FISH_LOOP).hit(9, "entity.fishing_bobber.throw", 0.5f, 0.5f).hit(22, "entity.fishing_bobber.splash", 1.4f, 0.12f).hit(EmotesNew.FISH_BITE, "entity.fishing_bobber.splash", 1f, 0.3f)
				.hit(EmotesNew.FISH_PULL, "entity.fishing_bobber.retrieve", 0.9f, 0.6f).hit(EmotesNew.FISH_PULL + 5, "entity.experience_orb.pickup", 1f, 0.25f).as("fishing");
		new Track(0, 70).hit(56, "item.book.page_turn", 1f, 0.9f).as("book");
		new Track(0, 0).hit(EmotesNew.ANVIL_HIT, "block.anvil.land", 0.9f, 0.35f).hit(EmotesNew.ANVIL_POP, "block.slime_block.break", 0.7f, 0.8f).as("anvil");
		new Track(0, 0).hit(1, "entity.player.attack.sweep", 0.7f, 0.4f).hit(17, "item.mace.smash_ground", 0.8f, 0.7f).hit(17, "entity.generic.explode", 1.2f, 0.18f).as("superhero");
		new Track(0, 0).hit(2, "entity.creeper.primed", 1.2f, 0.5f).hit(17, "entity.firework_rocket.launch", 0.8f, 0.9f).hit(19, "item.firecharge.use", 0.8f, 0.4f).hit(48, "entity.firework_rocket.twinkle", 1f, 0.5f).hit(74, "entity.generic.big_fall", 0.9f, 0.6f).as("rocket");
		new Track(0, 0).hit(11, "entity.chicken.egg", 0.7f, 0.6f).hit(12, "entity.firework_rocket.blast", 1.2f, 0.6f).hit(18, "entity.firework_rocket.twinkle", 1.2f, 0.6f).hit(14, "block.note_block.pling", 1.06f, 0.5f).hit(18, "block.note_block.pling", 1.41f, 0.5f).as("confetti", "celebrate");
		new Track(0, (float) (2 * Math.PI / Emotes.ROPE)).hit(6, "entity.player.attack.sweep", 1.9f, 0.1f).hit(2.5f, "block.wood.step", 1.2f, 0.4f).as("jump_rope");
		new Track(6, 44).hit(0, "entity.chicken.ambient", 1f, 0.5f).hit(17, "entity.chicken.ambient", 1.2f, 0.5f).as("chicken");
	}

	/** Spieler -> welches Emote, und bis zu welchem Tick es schon zu hoeren war. */
	private static final Map<Integer, Heard> HEARD = new HashMap<>();
	private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
	static int played; // fuer Tests

	private record Heard(String id, float ticks) {}

	private EmoteSound() {}

	static boolean has(String emote) {
		return SONGS.containsKey(emote);
	}

	/** In jedem Bild: spielt, was seit dem letzten Bild dran war (Ticks waeren fuer Musik zu grob). */
	static void frame() {
		Minecraft mc = Minecraft.getInstance();
		int mode = Settings.CO_EMOTE_SOUND.get(); // 0 = alle, 1 = nur meine, 2 = nur andere, 3 = aus
		if (mc.level == null || mc.player == null || mode == 3 || !Emotes.anyone()) {
			HEARD.clear();
			return;
		}
		if (mc.isPaused()) {
			return;
		}
		float volume = Settings.CO_EMOTE_VOLUME.get() / 100f;
		int others = 0;
		for (Player p : mc.level.players()) {
			boolean me = p == mc.player;
			Emotes.View v = (me ? mode != 2 : mode != 1 && p.distanceToSqr(mc.player) < 24 * 24 && others < 5) ? Emotes.sounding(p.getId()) : null;
			Song song = v == null ? null : SONGS.get(v.id());
			if (song == null) {
				HEARD.remove(p.getId());
				continue;
			}
			others += me ? 0 : 1;
			Heard h = HEARD.put(p.getId(), new Heard(v.id(), v.ticks()));
			float to = v.ticks(), from = h != null && h.id().equals(v.id()) && h.ticks() <= to ? h.ticks() : to < 10 ? -1 : to;
			play(mc, p, song, Math.max(from, to - 4), to, volume * (me ? 1f : 0.8f));
		}
	}

	private static void play(Minecraft mc, Player p, Song s, float from, float to, float volume) {
		from -= s.start();
		to -= s.start();
		if (to < 0 && s.start() > 0 || to <= from) {
			return;
		}
		int first = s.loop() <= 0 ? 0 : Math.max(0, (int) Math.floor(from / s.loop())), last = s.loop() <= 0 ? 0 : Math.max(0, (int) Math.floor(to / s.loop()));
		for (int k = first; k <= last; k++) {
			for (Hit h : s.hits()) {
				float at = h.at() + k * s.loop();
				if (at > from && at <= to && h.vol() > 0) {
					SoundEvent e = EVENTS.computeIfAbsent(h.sound(), x -> SoundEvent.createVariableRangeEvent(ResourceLocation.withDefaultNamespace(x)));
					mc.level.playLocalSound(p.getX(), p.getY() + 1, p.getZ(), e, SoundSource.PLAYERS, h.vol() * volume, h.pitch(), false);
					played++;
				}
			}
		}
	}
}
