package dev.jenoxx.client;

import net.minecraft.client.multiplayer.chat.GuiMessage;

import java.util.List;

/** Wird von ChatComponent (per Mixin) umgesetzt: Zugriff auf Zeilen und Treffer-Test. */
public interface ChatAccess {
	/** Index der Zeile unter der Maus oder -1. */
	int jenoxx$lineAt(double mouseX, double mouseY);

	List<GuiMessage.Line> jenoxx$lines();

	/** Alle Nachrichten (neueste zuerst). */
	List<GuiMessage> jenoxx$messages();
}
