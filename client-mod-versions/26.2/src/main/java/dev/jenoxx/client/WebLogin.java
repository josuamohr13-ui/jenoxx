package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;

import java.util.List;

/**
 * Anmelden auf der JenoXx Website: Wer dort seinen Namen eingibt, wird hier im Spiel gefragt und klickt auf den Code, der
 * auf der Website steht. Mitten im Spiel geht nichts auf - dann wartet die Frage, bis man Esc drueckt.
 */
final class WebLogin {
	record Ask(String id, List<String> codes, long since) {}

	private static final long OPEN = 10 * 60 * 1000L;
	private static Ask ask;

	private WebLogin() {}

	static Ask current() {
		return ask != null && System.currentTimeMillis() - ask.since() < OPEN ? ask : null;
	}

	/** Vom Freunde-Server: WEBLOGIN id code code code */
	static void onAsk(String[] p) {
		if (p.length < 5 || !Settings.WEB_LOGIN.bool() || !p[1].matches("[a-f0-9]{32}")) {
			return;
		}
		for (int i = 2; i < 5; i++) {
			if (!p[i].matches("[A-Z0-9]{4}")) {
				return;
			}
		}
		boolean again = ask != null && ask.id().equals(p[1]);
		ask = new Ask(p[1], List.of(p[2], p[3], p[4]), System.currentTimeMillis());
		Minecraft mc = Minecraft.getInstance();
		if (free(mc.gui.screen()) || mc.gui.screen() == null && !mc.isWindowActive()) {
			open(mc.gui.screen());
		} else if (!again) {
			FriendToasts.show("Sign in on the website?", "Press Esc to answer", "", FriendToasts.BLUE);
		}
	}

	/** Woanders beantwortet oder abgelaufen. */
	static void onDone(String id) {
		if (ask != null && ask.id().equals(id)) {
			ask = null;
			Minecraft mc = Minecraft.getInstance();
			if (mc.gui.screen() instanceof WebLoginScreen s) {
				s.onClose();
			}
		}
	}

	private static boolean free(Screen s) {
		return s instanceof PauseScreen || s instanceof TitleScreen || s instanceof JenoTitleScreen;
	}

	/** Pausen- oder Titelbildschirm geht auf: jetzt fragen. */
	static void onScreen(Minecraft mc, Screen s) {
		if (current() != null && free(s)) {
			Ask a = ask;
			mc.execute(() -> {
				if (mc.gui.screen() == s && ask == a) {
					open(s);
				}
			});
		}
	}

	private static void open(Screen parent) {
		Minecraft.getInstance().gui.setScreen(new WebLoginScreen(parent, ask));
	}

	/** code leer = das war ich nicht. */
	static void answer(Ask a, String code) {
		if (ask == a) {
			ask = null;
		}
		if (code.isEmpty()) {
			FriendClient.send("WEBNO", a.id());
		} else {
			FriendClient.send("WEBOK", a.id(), code);
		}
	}
}
