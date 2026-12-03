package dev.jenoxx.client;

/** Gemeinsame HUD-Einstellungen: Hintergrund, Form, Farbe, Position, Groesse. */
public final class HudSettings {
	public static final String[] ANCHORS = {
			"Top Left", "Top Center", "Top Right", "Bottom Left", "Bottom Center", "Bottom Right"
	};
	public static final int TOP_LEFT = 0, TOP_CENTER = 1, TOP_RIGHT = 2,
			BOTTOM_LEFT = 3, BOTTOM_CENTER = 4, BOTTOM_RIGHT = 5;

	public Setting background;
	public Setting opacity;
	public Setting shape;
	public Setting radius;
	public Setting bgColor;
	public Setting color;   // nur bei Text-HUDs
	public Setting shadow;  // nur bei Text-HUDs
	public Setting anchor;
	public Setting offX;
	public Setting offY;
	public Setting scale;

	/** Zuletzt gezeichnete Position/Groesse in Bildschirm-Pixeln (fuer HUD-Editor und Klicks). */
	public int bx, by, bw, bh;
	public float bs = 1f;
	public long boundsFrame = -100;

	private HudSettings() {}

	/** Haengt die HUD-Einstellungen an ein Modul an. */
	public static HudSettings attach(ClientModule m, int defAnchor, int defX, int defY, boolean text) {
		return attach(m, defAnchor, defX, defY, text, true);
	}

	/** Wie oben, mit Vorgabe fuer den Hintergrund (z. B. aus fuer die Vanilla-Effekte). */
	public static HudSettings attach(ClientModule m, int defAnchor, int defX, int defY, boolean text, boolean bg) {
		HudSettings h = new HudSettings();
		m.hud = h;
		m.header("Appearance");
		h.background = m.toggle("bg", "Background", bg);
		h.opacity = m.slider("bg_opacity", "Background opacity", 0, 100, 5, 40, Setting.PCT)
				.visibleIf(() -> h.background.bool());
		h.bgColor = m.color("bg_color", "Background colour", 0x000000)
				.visibleIf(() -> h.background.bool());
		h.shape = m.choice("shape", "Shape", 1, "Square", "Rounded")
				.visibleIf(() -> h.background.bool());
		h.radius = m.slider("radius", "Corner radius", 1, 8, 1, 3, Setting.PX)
				.visibleIf(() -> h.background.bool() && h.shape.get() == 1);
		if (text) {
			h.color = m.color("text_color", "Text colour", 0xFFFFFF);
			h.shadow = m.toggle("shadow", "Text shadow", true);
		}
		m.header("Position");
		h.anchor = m.choice("anchor", "Anchor", defAnchor, ANCHORS);
		h.offX = m.slider("off_x", "Offset X", -400, 600, 1, defX, Setting.PX);
		h.offY = m.slider("off_y", "Offset Y", -300, 400, 1, defY, Setting.PX);
		h.scale = m.slider("scale", "Scale", 50, 250, 5, 100, Setting.PCT);
		return h;
	}

	/** Ecken-Radius in Pixeln (0 = eckig). */
	public int cornerRadius() {
		return shape.get() == 1 ? radius.get() : 0;
	}

	public int backgroundColor() {
		int a = Math.round(opacity.get() * 2.55f);
		return (a << 24) | (bgColor.rainbow() ? Draw.rainbowRgb(0.5f) : bgColor.rgb());
	}
}
