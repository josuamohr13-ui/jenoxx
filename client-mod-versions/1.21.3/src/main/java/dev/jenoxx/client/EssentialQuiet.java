package dev.jenoxx.client;

/**
 * Discord zeigt immer nur ein Spiel. Steht JenoXx Client dort, wird dafuer in Essential dessen eigener Schalter
 * "Discord Rich Presence" ausgemacht - und wieder an, sobald man unsere Anzeige ausschaltet. Ohne Essential passiert nichts.
 */
final class EssentialQuiet {
	private static Boolean last;
	private static int wait;

	private EssentialQuiet() {}

	static void tick() {
		boolean want = JenoXxClient.ownDiscord();
		if (last != null && last == want || ++wait % 20 != 1) {
			return;
		}
		last = want;
		try {
			Class<?> c = Class.forName("gg.essential.config.EssentialConfig");
			Object config = c.getField("INSTANCE").get(null);
			boolean on = (boolean) c.getMethod("getDiscordRichPresence").invoke(config);
			boolean ours = Settings.CL_DISCORD_ESSENTIAL.getText().equals("off"); // haben wir es ausgemacht?
			if (want == on && (want || ours)) {
				c.getMethod("setDiscordRichPresence", boolean.class).invoke(config, !want);
				JenoXxClient.LOGGER.info("Discord-Anzeige von Essential {}", want ? "aus" : "wieder an");
			}
			Settings.CL_DISCORD_ESSENTIAL.setText(want && (on || ours) ? "off" : "");
			Settings.save();
		} catch (ClassNotFoundException e) {
			// Essential ist nicht installiert
		} catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
			JenoXxClient.LOGGER.warn("Discord-Anzeige von Essential nicht erreichbar: {}", e.toString());
		}
	}
}
