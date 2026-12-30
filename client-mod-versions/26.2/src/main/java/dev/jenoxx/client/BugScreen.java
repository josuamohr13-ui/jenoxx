package dev.jenoxx.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.nio.file.Path;

/** Einen Fehler melden, oder die Frage nach einem Absturz: darf der Bericht an das JenoXx-Team? */
public class BugScreen extends PanelScreen {
	private final Path crash;
	private FlatEditBox text;
	private String typed = "";
	private boolean always, sent;

	/** crash = null: selbst etwas schreiben. */
	static void open() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		mc.gui.setScreen(new BugScreen(mc.gui.screen(), null));
	}

	public BugScreen(Screen parent, Path crash) {
		super(parent, crash == null ? "Report a bug" : "Minecraft crashed last time", 340, crash == null ? 150 : 176);
		this.crash = crash;
	}

	@Override
	protected void build() {
		int right = px + pw - 16, by = py + ph - 30;
		text = null;
		if (sent) {
			button(right - 80, by, 80, "Done", 1, this::onClose);
			return;
		}
		if (crash == null) {
			text = new FlatEditBox(font, px + 16, py + 66, pw - 32, 20, Component.literal("What is broken?"));
			text.setMaxLength(400);
			text.setHint(Component.literal("e.g. The mini player is black after a restart"));
			text.setValue(typed);
			text.setResponder(s -> typed = s);
			addRenderableWidget(text);
			setInitialFocus(text);
		}
		button(right - 100, by, 100, "Send", 1, () -> {
			if (crash != null) {
				if (always) {
					Settings.CL_CRASH.set(1);
					Settings.save();
				}
				BugReport.send(crash);
			} else if (typed.trim().length() >= 5) {
				BugReport.post("report", BugReport.clean(typed.trim()));
			} else {
				return;
			}
			sent = true;
			rebuild();
		});
		button(right - 186, by, 80, crash == null ? "Cancel" : "No thanks", 0, this::onClose);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mx, int my) {
		int w = pw - 36;
		if (sent) {
			Ui.icon(g, "check", px + pw / 2 - 10, py + 48, 20, OK);
			Ui.center(g, font, FriendClient.connected() ? "Thank you! We take a look at it." : "Thank you! It is sent when you are connected.", px + pw / 2, py + 78, Ui.TEXT);
			return;
		}
		if (crash == null) {
			para(g, "Tell the JenoXx team what is broken. Your Minecraft version and the list of your mods are sent along.", px + 18, py + 38, w, Ui.DIM);
			small(g, typed.length() > 0 && typed.trim().length() < 5 ? "Write a little more." : "", px + 18, py + 92, Ui.MUTE, w);
			return;
		}
		int y = para(g, "Do you want to send the crash report to the JenoXx team, so we can fix it?", px + 18, py + 38, w, Ui.TEXT);
		para(g, "It has the error, your versions and the list of your mods, together with your player name. Folder names are removed, and no chats or passwords are in it.", px + 18, y + 5, w, Ui.DIM);
		int cy = py + ph - 56;
		boolean hov = Ui.in(mx, my, px + 14, cy - 3, 180, 17);
		check(g, px + 18, cy, always ? 1 : 0, hov);
		small(g, "Always send crash reports", px + 35, cy + 2, Ui.TEXT, w);
		hit(px + 14, cy - 3, 180, 17, () -> always = !always);
	}
}
