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
 * Ton zu den Emotes, fuer dich und fuer JenoXx-Spieler in der Naehe: eigene Musik mit nachgebauten Instrumenten (tools/emote-music)
 * und passende Geraeusche aus Minecraft. Zwei Stuecke sind von Beethoven (gemeinfrei). Jeder Client spielt sie selbst, verschickt wird nichts.
 */
final class EmoteSound {
	/** Ein Ton: wann (Ticks), welcher, wie hoch, wie laut. */
	private record Hit(float at, String sound, float pitch, float vol) {}

	/** loop 0 = einmal; start = so viele Ticks nach dem Anfang geht es los. */
	private record Song(float start, float loop, List<Hit> hits, String music) {}

	private static final float BEAT_DRUM = 7.854f, BEAT_DJ = 10.472f;
	private static final Map<String, Song> SONGS = new HashMap<>();

	private static final class Track {
		private final float start, loop;
		private final List<Hit> hits = new ArrayList<>();
		private String music = "";

		Track(float start, float loop) {
			this.start = start;
			this.loop = loop;
		}

		Track hit(float at, String sound, float pitch, float vol) {
			hits.add(new Hit(at, sound, pitch, vol));
			return this;
		}

		/** Ein ganzes Stueck, beginnt mit jeder Runde neu. */
		Track music(String name) {
			music = name;
			return this;
		}

		void as(String... ids) {
			for (String id : ids) {
				SONGS.put(id, new Song(start, loop, List.copyOf(hits), music));
			}
		}
	}

	static {
		// ---------- Musik (fertige Stuecke: tools/emote-music) ----------
		new Track(12, 144).music("piano").as("piano");
		new Track(8, 335.1f).music("conductor").as("conductor");
		new Track(10, 152.3f).music("guitar_solo").as("guitar_solo");
		new Track(6, 111.7f).music("rock").as("air_guitar", "headbang");
		new Track(4, 62.83f).music("drums").as("drums");
		new Track(8, 8 * BEAT_DJ).music("dj").as("dj");
		new Track(4, 8 * BEAT_DRUM).music("disco").as("disco", "routine");
		new Track(4, 96).music("dance").as("dance", "groove", "shuffle", "moonwalk", "floss", "hype", "l_dance");
		new Track(3.93f, 15.708f).music("six_seven").as("six_seven"); // die Toene kommen genau, wenn die Haende oben sind
		new Track(16, 128).music("campfire")
				.hit(0, "block.campfire.crackle", 1f, 1f).hit(19, "block.campfire.crackle", 1.1f, 0.8f).hit(31, "block.campfire.crackle", 0.9f, 1f).hit(52, "block.campfire.crackle", 1f, 0.9f)
				.hit(74, "block.campfire.crackle", 1.1f, 1f).hit(88, "block.campfire.crackle", 0.95f, 0.8f).hit(109, "block.campfire.crackle", 1f, 1f).as("campfire");
		new Track(12, 120).music("balloon").as("balloon_ride");
		new Track(14, 170).music("trophy").hit(60, "entity.firework_rocket.launch", 1f, 0.35f).hit(76, "entity.firework_rocket.twinkle", 1f, 0.5f).hit(112, "entity.firework_rocket.twinkle", 1.1f, 0.4f).as("trophy");
		new Track(2, 0).music("throne").as("throne");
		new Track(14, 160).music("meditate").hit(0, "block.amethyst_block.resonate", 0.7f, 0.3f).as("meditate");
		new Track(4, 40).music("robot").hit(0, "block.piston.extend", 1.7f, 0.18f).hit(20, "block.piston.contract", 1.7f, 0.18f).as("robot");

		// ---------- Geraeusche ----------
		new Track(0, 0).hit(1, "block.beacon.power_select", 1.4f, 0.6f).hit(30, "block.beacon.activate", 1.7f, 0.6f)
				.hit(36, "block.beacon.ambient", 1.8f, 0.8f).hit(66, "block.beacon.ambient", 2f, 0.8f).hit(92, "block.beacon.deactivate", 1.6f, 0.6f)
				.hit(40, "n_theremin", 0.5f, 0.35f).hit(46, "n_theremin", 0.71f, 0.35f).hit(52, "n_theremin", 1f, 0.35f).hit(58, "n_theremin", 0.71f, 0.35f)
				.hit(64, "n_theremin", 0.53f, 0.35f).hit(70, "n_theremin", 0.75f, 0.35f).hit(76, "n_theremin", 1.06f, 0.35f).hit(82, "n_theremin", 0.75f, 0.35f)
				.hit(117, "entity.slime.squish", 1f, 0.6f).hit(126, "n_bell", 1.5f, 0.2f).hit(130, "n_bell", 1.2f, 0.2f).hit(134, "n_bell", 1.5f, 0.2f).as("ufo");
		Track power = new Track(0, 0).hit(4, "block.beacon.activate", 0.6f, 0.8f);
		for (int i = 0; i < 17; i++) {
			power.hit(9 + i * 3, "n_synth", 0.5f + i * 0.09f, 0.12f + i * 0.015f);
		}
		power.hit(62, "entity.lightning_bolt.impact", 1.1f, 0.5f).hit(62, "item.totem.use", 1.1f, 0.3f).hit(70, "block.beacon.ambient", 1.7f, 0.9f).hit(98, "block.beacon.ambient", 1.8f, 0.8f).hit(114, "block.beacon.deactivate", 1.2f, 0.6f).as("power_up");
		new Track(0, 150).hit(2, "block.beacon.ambient", 2f, 0.6f).hit(56, "block.beacon.ambient", 1.9f, 0.6f).hit(110, "item.trident.riptide_1", 1.3f, 0.3f).hit(139, "block.amethyst_block.chime", 1.2f, 1f).as("hoverboard");
		Track paint = new Track(10, 270);
		for (int i = 0; i < 11; i++) {
			paint.hit(4 + i * 18, "item.brush.brushing.generic", 1f + (i % 3) * 0.1f, 0.6f);
		}
		paint.hit(206, "n_vibes", 1.06f, 0.4f).hit(210, "n_vibes", 1.33f, 0.4f).hit(214, "n_vibes", 1.59f, 0.5f).as("painter");
		new Track(0, 0).hit(16.6f, "n_vibes", 0.89f, 0.4f).hit(27.1f, "n_vibes", 1.06f, 0.4f).hit(37.6f, "n_vibes", 1.33f, 0.4f).hit(EmotesNew.MAGIC_POOF, "entity.illusioner.mirror_move", 1.1f, 0.6f)
				.hit(47, "n_chime", 1f, 0.4f).hit(49, "n_chime", 1.26f, 0.4f).hit(51, "n_chime", 1.5f, 0.4f).hit(53, "n_chime", 2f, 0.4f).hit(EmotesNew.MAGIC_HIDE, "entity.item.pickup", 0.8f, 0.5f).as("magic");
		new Track(0, 120).hit(1, "block.beacon.activate", 2f, 0.4f).hit(10, "entity.player.attack.sweep", 1.6f, 0.3f).hit(21, "entity.player.attack.sweep", 1.4f, 0.3f).hit(31, "entity.player.attack.sweep", 1.6f, 0.3f).hit(42, "entity.player.attack.sweep", 1.4f, 0.3f)
				.hit(52, "entity.player.attack.sweep", 1.6f, 0.3f).hit(72, "entity.player.attack.strong", 0.7f, 0.6f).hit(72, "entity.player.attack.sweep", 0.8f, 0.6f).hit(30, "block.beacon.ambient", 1f, 0.6f).hit(90, "block.beacon.ambient", 1.1f, 0.6f).as("light_blade");
		Track ball = new Track(0, EmotesNew.BALL_LOOP);
		for (int i = 0; i < 6; i++) { // der Ball ist bei der Haelfte jeder Runde unten
			ball.hit((i + 0.5f) / 0.085f, "n_ball", 1.25f, 0.5f);
		}
		ball.hit(EmotesNew.BALL_THROW + 6, "entity.snowball.throw", 0.7f, 0.4f).hit(EmotesNew.BALL_THROW + 26, "n_vibes", 1.33f, 0.4f).hit(EmotesNew.BALL_THROW + 29, "n_vibes", 2f, 0.4f).as("basketball");
		new Track(0, 0).hit(3, "entity.breeze.idle_ground", 0.8f, 0.7f).hit(24, "entity.breeze.idle_air", 1f, 0.8f).hit(44, "entity.breeze.idle_air", 1.2f, 0.8f).hit(62, "entity.breeze.idle_air", 1.1f, 0.7f).hit(78, "entity.breeze.land", 1f, 0.7f)
				.hit(86, "n_bell", 1.5f, 0.2f).hit(90, "n_bell", 1.2f, 0.2f).hit(94, "n_bell", 1.5f, 0.2f).as("tornado");
		new Track(0, EmotesNew.FISH_LOOP).hit(9, "entity.fishing_bobber.throw", 0.5f, 0.5f).hit(22, "entity.fishing_bobber.splash", 1.4f, 0.12f).hit(EmotesNew.FISH_BITE, "entity.fishing_bobber.splash", 1f, 0.3f)
				.hit(EmotesNew.FISH_PULL, "entity.fishing_bobber.retrieve", 0.9f, 0.6f).hit(EmotesNew.FISH_PULL + 5, "entity.experience_orb.pickup", 1f, 0.25f).as("fishing");
		new Track(0, 70).hit(56, "item.book.page_turn", 1f, 0.9f).as("book");
		new Track(0, 0).hit(EmotesNew.ANVIL_HIT, "block.anvil.land", 0.9f, 0.35f).hit(EmotesNew.ANVIL_POP, "block.slime_block.break", 0.7f, 0.8f).as("anvil");
		new Track(0, 0).hit(1, "entity.player.attack.sweep", 0.7f, 0.4f).hit(17, "item.mace.smash_ground", 0.8f, 0.7f).hit(17, "entity.generic.explode", 1.2f, 0.18f).as("superhero");
		new Track(0, 0).hit(2, "entity.creeper.primed", 1.2f, 0.5f).hit(17, "entity.firework_rocket.launch", 0.8f, 0.9f).hit(19, "item.firecharge.use", 0.8f, 0.4f).hit(48, "entity.firework_rocket.twinkle", 1f, 0.5f).hit(74, "entity.generic.big_fall", 0.9f, 0.6f).as("rocket");
		new Track(0, 0).hit(11, "entity.chicken.egg", 0.7f, 0.6f).hit(12, "entity.firework_rocket.blast", 1.2f, 0.6f).hit(18, "entity.firework_rocket.twinkle", 1.2f, 0.6f).hit(14, "n_vibes", 1.06f, 0.5f).hit(18, "n_vibes", 1.41f, 0.5f).as("confetti", "celebrate");
		new Track(0, (float) (2 * Math.PI / Emotes.ROPE)).hit(6, "entity.player.attack.sweep", 1.9f, 0.1f).hit(2.5f, "block.wood.step", 1.2f, 0.4f).as("jump_rope");
		new Track(6, 44).hit(0, "entity.chicken.ambient", 1f, 0.5f).hit(17, "entity.chicken.ambient", 1.2f, 0.5f).as("chicken");
	}

	/** Spieler -> welches Emote, und bis zu welchem Tick es schon zu hoeren war. */
	private static final Map<Integer, Heard> HEARD = new HashMap<>();
	private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
	static int played; // fuer Tests

	private record Heard(String id, float ticks) {}

	/** Laufende Musik je Spieler (am Ende einer Runde klingt die alte noch aus). */
	private static final Map<Integer, List<Music>> MUSIC = new HashMap<>();

	/** Musik, die beim Spieler bleibt und leise ausgeht, wenn sein Emote endet. */
	private static final class Music extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
		private final Player player;
		private final float base;
		private boolean ending;

		Music(Player player, String name, float base) {
			super(event("n:" + name), SoundSource.PLAYERS, net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
			this.player = player;
			this.base = base;
			this.volume = base * Settings.CO_EMOTE_VOLUME.get() / 100f;
			move();
		}

		private void move() {
			x = player.getX();
			y = player.getY() + 1;
			z = player.getZ();
		}

		@Override
		public void tick() {
			move();
			float want = base * Settings.CO_EMOTE_VOLUME.get() / 100f;
			volume = ending ? volume - want / 6 - 0.001f : want;
			if (volume <= 0 || player.isRemoved()) {
				stop();
			}
		}
	}

	private static SoundEvent event(String name) {
		return EVENTS.computeIfAbsent(name, x -> SoundEvent.createVariableRangeEvent(x.startsWith("n:") ? ResourceLocation.fromNamespaceAndPath("jenoxxclient", "emote." + x.substring(2))
				: x.startsWith("n_") ? ResourceLocation.fromNamespaceAndPath("jenoxxclient", "emote." + x) : ResourceLocation.withDefaultNamespace(x)));
	}

	/** Emote vorbei: Musik ausblenden. */
	private static void end(int player) {
		HEARD.remove(player);
		List<Music> l = MUSIC.remove(player);
		if (l != null) {
			l.forEach(m -> m.ending = true);
		}
	}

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
			if (!MUSIC.isEmpty()) {
				List.copyOf(MUSIC.keySet()).forEach(EmoteSound::end);
			}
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
				end(p.getId());
				continue;
			}
			others += me ? 0 : 1;
			Heard before = HEARD.get(p.getId());
			if (before != null && !before.id().equals(v.id())) {
				end(p.getId());
			}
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
			float begin = k * s.loop();
			if (!s.music().isEmpty() && begin > from && begin <= to) {
				Music m = new Music(p, s.music(), volume == 0 ? 0 : p == mc.player ? 0.8f : 0.7f);
				MUSIC.computeIfAbsent(p.getId(), x -> new ArrayList<>()).removeIf(net.minecraft.client.resources.sounds.TickableSoundInstance::isStopped);
				MUSIC.get(p.getId()).add(m);
				mc.getSoundManager().play(m);
				played++;
			}
			for (Hit h : s.hits()) {
				float at = h.at() + k * s.loop();
				if (at > from && at <= to && h.vol() > 0) {
					SoundEvent e = event(h.sound());
					mc.level.playLocalSound(p.getX(), p.getY() + 1, p.getZ(), e, SoundSource.PLAYERS, h.vol() * volume, h.pitch(), false);
					played++;
				}
			}
		}
	}
}
