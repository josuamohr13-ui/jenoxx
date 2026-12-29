package dev.jenoxx.client;

import com.mojang.blaze3d.platform.InputConstants;

import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

/** Eine einzelne Einstellung eines Moduls: Schalter, Regler, Auswahl, Text, Taste oder Ueberschrift. */
public final class Setting {
	public enum Type { HEADER, BOOL, INT, CHOICE, TEXT, KEY, BUTTON, COLOR }

	/** Bit 24 eines COLOR-Wertes: Rainbow an. Bits 0-23: RGB. */
	public static final int RAINBOW_BIT = 1 << 24;

	public static final IntFunction<String> PCT = v -> v + "%";
	public static final IntFunction<String> PX = v -> v + "px";

	public final String id;
	public final String label;
	public final Type type;
	public final int min;
	public int max;
	public final int step;
	public final int def;
	public String[] choices;

	/** Nur fuer KEY: wird ausgefuehrt, wenn die Taste gedrueckt wird. */
	public Runnable action;
	/** Laufzeit-Zustand der Tastenabfrage (KEY). */
	public boolean wasDown;

	private final IntFunction<String> formatter;
	private BooleanSupplier visible = () -> true;
	private int value;
	private String text = "";
	/** Maximale Textlaenge (TEXT); versteckte Daten-Einstellungen duerfen laenger sein. */
	private int maxLen = 60;
	private InputConstants.Key keyValue = InputConstants.UNKNOWN;

	private Setting(String id, String label, Type type, int min, int max, int step, int def,
					String[] choices, IntFunction<String> formatter) {
		this.id = id;
		this.label = label;
		this.type = type;
		this.min = min;
		this.max = max;
		this.step = Math.max(1, step);
		this.def = def;
		this.choices = choices;
		this.formatter = formatter;
		this.value = def;
	}

	public static Setting header(String label) {
		return new Setting("", label, Type.HEADER, 0, 0, 1, 0, null, null);
	}

	public static Setting toggle(String id, String label, boolean def) {
		return new Setting(id, label, Type.BOOL, 0, 1, 1, def ? 1 : 0, null, null);
	}

	public static Setting slider(String id, String label, int min, int max, int step, int def,
								 IntFunction<String> formatter) {
		return new Setting(id, label, Type.INT, min, max, step, def, null, formatter);
	}

	public static Setting choice(String id, String label, int def, String... choices) {
		return new Setting(id, label, Type.CHOICE, 0, choices.length - 1, 1, def, choices, null);
	}

	/** Farbe (RGB) mit optionalem Rainbow-Schalter; wird in einem int gespeichert. */
	public static Setting color(String id, String label, int rgb) {
		return new Setting(id, label, Type.COLOR, 0, RAINBOW_BIT | 0xFFFFFF, 1, rgb & 0xFFFFFF, null, null);
	}

	public static Setting text(String id, String label, String def) {
		Setting s = new Setting(id, label, Type.TEXT, 0, 0, 1, 0, null, null);
		s.text = def;
		return s;
	}

	/** Unsichtbare Text-Einstellung fuer gespeicherte Daten (z. B. eigenes Fadenkreuz). */
	public static Setting data(String id, String def) {
		Setting s = new Setting(id, "", Type.TEXT, 0, 0, 1, 0, null, null);
		s.maxLen = 4000;
		s.text = def;
		s.visible = () -> false;
		return s;
	}

	/** Text-Einstellung mit Item-Auswahl (Klick oeffnet eine Liste aller Items): 0 = keine, 1 = ein Item, 2 = mehrere. */
	public int itemPicker;

	public Setting itemPicker(boolean multi) {
		this.itemPicker = multi ? 2 : 1;
		return this;
	}

	/** Auswahl mit Bildern: jede Moeglichkeit wird als kleine Vorschau gezeigt statt nur als Wort. */
	public boolean pictures;

	public Setting pictures() {
		this.pictures = true;
		return this;
	}

	/** Laengere Texte erlauben (z. B. Namenslisten). */
	public Setting maxLength(int n) {
		this.maxLen = n;
		return this;
	}

	/** Standard-Taste fuer eine KEY-Einstellung. */
	public Setting defaultKey(InputConstants.Key k) {
		this.keyValue = k;
		return this;
	}

	public static Setting keyBind(String id, String label, Runnable action) {
		Setting s = new Setting(id, label, Type.KEY, 0, 0, 1, 0, null, null);
		s.action = action;
		return s;
	}

	/** Knopf in den Einstellungen (z. B. "Edit aliases..."); id wird nicht gespeichert. */
	public static Setting button(String label, String buttonText, Runnable action) {
		Setting s = new Setting("", label, Type.BUTTON, 0, 0, 1, 0, null, null);
		s.text = buttonText;
		s.action = action;
		return s;
	}

	public Setting visibleIf(BooleanSupplier supplier) {
		this.visible = supplier;
		return this;
	}

	public boolean isVisible() {
		return visible.getAsBoolean();
	}

	public int get() {
		return value;
	}

	public boolean bool() {
		return value != 0;
	}

	// ---- COLOR ----
	public int rgb() {
		return value & 0xFFFFFF;
	}

	public boolean rainbow() {
		return (value & RAINBOW_BIT) != 0;
	}

	/** Aktuelle Farbe als ARGB (bei Rainbow animiert). */
	public int argb() {
		return 0xFF000000 | (rainbow() ? Draw.rainbowRgb(0f) : rgb());
	}

	public void setRgb(int rgb) {
		value = (value & RAINBOW_BIT) | (rgb & 0xFFFFFF);
	}

	public void setRainbow(boolean on) {
		value = on ? (value | RAINBOW_BIT) : (value & ~RAINBOW_BIT);
	}

	public void set(int v) {
		if (type == Type.COLOR) {
			value = v & (RAINBOW_BIT | 0xFFFFFF);
			return;
		}
		if (type == Type.INT) {
			int snapped = min + Math.round((v - min) / (float) step) * step;
			value = Math.max(min, Math.min(max, snapped));
		} else {
			value = Math.max(min, Math.min(max, v));
		}
	}

	public double fraction() {
		return max == min ? 0 : (value - min) / (double) (max - min);
	}

	public void setFraction(double f) {
		set(min + (int) Math.round(Math.max(0, Math.min(1, f)) * (max - min)));
	}

	/** Schaltet um (BOOL) bzw. geht in der Auswahl vor/zurueck (CHOICE). */
	public void cycle(int dir) {
		if (type == Type.BOOL) {
			value = value == 0 ? 1 : 0;
		} else if (type == Type.CHOICE) {
			int n = choices.length;
			value = ((value + dir) % n + n) % n;
		}
	}

	// ---- TEXT ----
	public String getText() {
		return text;
	}

	public void setText(String t) {
		this.text = t == null ? "" : (t.length() > maxLen ? t.substring(0, maxLen) : t);
		if (onText != null) {
			onText.run();
		}
	}

	private Runnable onText;

	/** Wird nach jeder Aenderung des Textes ausgefuehrt (auch beim Laden). */
	public Setting onText(Runnable r) {
		this.onText = r;
		return this;
	}

	/** Moeglichkeiten zur Laufzeit aendern (z. B. eigene Himmel). */
	public void setChoices(String[] names) {
		this.choices = names;
		this.max = names.length - 1;
		this.value = Math.min(value, max);
	}

	// ---- KEY ----
	public InputConstants.Key getKey() {
		return keyValue;
	}

	public void setKey(InputConstants.Key k) {
		this.keyValue = k == null ? InputConstants.UNKNOWN : k;
	}

	public boolean isKeyBound() {
		return keyValue.getValue() != -1;
	}

	public String display() {
		switch (type) {
			case BOOL:
				return value != 0 ? "ON" : "OFF";
			case CHOICE:
				return choices[value];
			case INT:
				return formatter != null ? formatter.apply(value) : String.valueOf(value);
			case COLOR:
				return rainbow() ? "Rainbow" : String.format("#%06X", rgb());
			case TEXT:
				return text.isEmpty() ? "(click to type)" : text;
			case KEY:
				return isKeyBound() ? keyValue.getDisplayName().getString().toUpperCase(java.util.Locale.ROOT) : "NONE";
			default:
				return label;
		}
	}
}
