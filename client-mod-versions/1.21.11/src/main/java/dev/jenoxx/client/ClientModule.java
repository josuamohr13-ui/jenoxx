package dev.jenoxx.client;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/** Ein Modul (Karte im Mod-Menue) mit Hotkey und eigenen Einstellungen. */
public final class ClientModule {
	/** Alle registrierten Module in Anzeige-Reihenfolge. */
	public static final List<ClientModule> ALL = new ArrayList<>();

	public final String id;
	public final String name;
	public final String description;
	public final List<Setting> settings = new ArrayList<>();

	public boolean enabled;
	public InputConstants.Key key;

	/** Meldung in der Actionbar, wenn der Hotkey das Modul umschaltet. */
	public final Setting notify = Setting.toggle("notify", "Message on hotkey", true);
	/** Nur fuer Module mit "aktiv solange gehalten" (z. B. Zoom): Hold oder Toggle. */
	public Setting keyMode;

	/** HUD-Einstellungen (nur bei Modulen mit eigenem HUD, sonst null). */
	public HudSettings hud;
	/** Optionale Pruefung, ob der noetige Mixin-Eingriff schon gelaufen ist (fuer die Diagnose). */
	public BooleanSupplier hookCheck;
	public String hookHint = "";
	/** Optionale Statuszeile (z. B. Cover-Status) oben in den Einstellungen des Moduls. */
	public Supplier<String> status;
	/** true = keine Karte im Mods-Tab (z. B. Waypoints haben einen eigenen Tab). */
	public boolean menuHidden;
	/** Reine Einstellungs-Seite (z. B. Client-Settings): kein An/Aus, kein Hotkey. */
	public boolean pageOnly;
	/** Karte mit Aktion statt An/Aus (z. B. Host World): Klick fuehrt die Aktion aus. */
	public Runnable action;

	/** Laufzeit-Zustand der Tasten-Abfrage (wird nicht gespeichert). */
	public boolean held;
	public boolean wasDown;
	public boolean active;

	public ClientModule(String id, String name, String description, boolean enabledByDefault,
						InputConstants.Key defaultKey) {
		this.id = id;
		this.name = name;
		this.description = description;
		this.enabled = enabledByDefault;
		this.key = defaultKey;
		ALL.add(this);
	}

	public static InputConstants.Key keyboard(int glfwKey) {
		return InputConstants.Type.KEYSYM.getOrCreate(glfwKey);
	}

	public static InputConstants.Key none() {
		return InputConstants.UNKNOWN;
	}

	// ---- Einstellungen anlegen ----

	public Setting header(String label) {
		Setting s = Setting.header(label);
		settings.add(s);
		return s;
	}

	public Setting toggle(String id, String label, boolean def) {
		Setting s = Setting.toggle(id, label, def);
		settings.add(s);
		return s;
	}

	public Setting slider(String id, String label, int min, int max, int step, int def, IntFunction<String> fmt) {
		Setting s = Setting.slider(id, label, min, max, step, def, fmt);
		settings.add(s);
		return s;
	}

	public Setting choice(String id, String label, int def, String... choices) {
		Setting s = Setting.choice(id, label, def, choices);
		settings.add(s);
		return s;
	}

	public Setting color(String id, String label, int rgb) {
		Setting s = Setting.color(id, label, rgb);
		settings.add(s);
		return s;
	}

	public Setting text(String id, String label, String def) {
		Setting s = Setting.text(id, label, def);
		settings.add(s);
		return s;
	}

	public Setting data(String id, String def) {
		Setting s = Setting.data(id, def);
		settings.add(s);
		return s;
	}

	public Setting button(String label, String buttonText, Runnable action) {
		Setting s = Setting.button(label, buttonText, action);
		settings.add(s);
		return s;
	}

	public Setting keyBind(String id, String label, Runnable action) {
		Setting s = Setting.keyBind(id, label, action);
		settings.add(s);
		return s;
	}

	/** Meldet, welcher Mixin-Eingriff dieses Modul braucht (zeigt die Diagnose in den Einstellungen). */
	public ClientModule needsHook(BooleanSupplier check, String hint) {
		this.hookCheck = check;
		this.hookHint = hint;
		return this;
	}

	/** Zeigt eine Statuszeile oben in den Einstellungen. */
	public ClientModule withStatus(Supplier<String> supplier) {
		this.status = supplier;
		return this;
	}

	/** Reine Einstellungs-Seite ohne An/Aus und Hotkey (immer aktiv, nicht in der Mod-Liste). */
	public ClientModule settingsPage() {
		this.menuHidden = true;
		this.pageOnly = true;
		this.enabled = true;
		return this;
	}

	/** Hinweis vor dem ersten Einschalten (z. B. Mini Map, Freecam: auf manchen Servern verboten). */
	public String warning;
	public Setting warned;

	public ClientModule withWarning(String text) {
		this.warning = text;
		this.warned = data("warned", "");
		return this;
	}

	/** Klick auf die Karte fuehrt die Aktion aus (statt An/Aus). */
	public ClientModule withAction(Runnable r) {
		this.action = r;
		return this;
	}

	/** Blendet das Modul im Mods-Tab aus. */
	public ClientModule hiddenInMenu() {
		this.menuHidden = true;
		return this;
	}

	/** Aktiviert die Auswahl "Hold / Toggle" fuer den Hotkey dieses Moduls. */
	public Setting holdMode(boolean holdByDefault) {
		keyMode = Setting.choice("key_mode", "Key mode", holdByDefault ? 0 : 1, "Hold", "Toggle");
		return keyMode;
	}

	/** Alle Einstellungen, die gespeichert werden. */
	public List<Setting> persistent() {
		List<Setting> out = new ArrayList<>();
		out.add(notify);
		if (keyMode != null) {
			out.add(keyMode);
		}
		for (Setting s : settings) {
			if (s.type != Setting.Type.HEADER && s.type != Setting.Type.BUTTON) {
				out.add(s);
			}
		}
		return out;
	}

	// ---- Hotkey ----

	public boolean hold() {
		return keyMode != null && keyMode.get() == 0;
	}

	public void toggle() {
		if (!enabled && warning != null && !"1".equals(warned.getText())) {
			CheatWarning.ask(this); // erst nach "Turn on" wirklich an
			return;
		}
		enabled = !enabled;
	}

	public boolean isBound() {
		return key != null && key.getValue() != -1;
	}

	public String keyName() {
		return isBound() ? key.getDisplayName().getString().toUpperCase(Locale.ROOT) : "NONE";
	}

	/** Weist dem Modul eine Taste zu; ist sie bei einem anderen Modul belegt, wird sie dort entfernt. */
	public void bind(InputConstants.Key newKey) {
		for (ClientModule other : ALL) {
			if (other != this && other.key.equals(newKey)) {
				other.key = InputConstants.UNKNOWN;
			}
		}
		key = newKey;
		wasDown = true; // die gerade gedrueckte Taste soll nicht sofort ausloesen
		Settings.save();
	}

	public void clearKey() {
		key = InputConstants.UNKNOWN;
		Settings.save();
	}

	/** Fragt die Taste direkt ab - unabhaengig von Minecrafts Tastenbelegung (kein Konflikt moeglich). */
	public boolean isKeyDown(long window) {
		return isDown(window, key);
	}

	public static boolean isDown(long window, InputConstants.Key k) {
		if (k == null || k.getValue() == -1) {
			return false;
		}
		if (k.getType() == InputConstants.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(window, k.getValue()) == GLFW.GLFW_PRESS;
		}
		if (k.getType() == InputConstants.Type.KEYSYM) {
			return GLFW.glfwGetKey(window, k.getValue()) == GLFW.GLFW_PRESS;
		}
		return false;
	}
}
