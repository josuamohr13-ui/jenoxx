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
	public Setting border;
	public Setting borderColor;
	public Setting when;
	public Setting textOpacity; // ab hier nur bei Text-HUDs
	public Setting padding;
	public Setting spacing;
	public Setting align;
	public Setting before;
	public Setting after;
	/** Zeilen beim letzten Zeichnen (Text davor/danach gibt es nur bei einzeiligen HUDs). */
	int lines = 1;
	/** Gemerkte Zeilen (HudRenderer.cached). */
	java.util.List<HudRenderer.Line> kept;
	long keptAt;

	/** Zuletzt gezeichnete Position/Groesse in Bildschirm-Pixeln (fuer HUD-Editor und Klicks). */
	public int bx, by, bw, bh;
	public float bs = 1f;
	public long boundsFrame = -100;

	/** false = das HUD ordnet seinen Text selbst an (dann gibt es Ausrichtung, Abstaende und Zusatztext nicht). */
	boolean plain = true;

	/** Fuer HUDs, die nicht ueber HudRenderer.drawLines zeichnen. */
	HudSettings own() {
		plain = false;
		return this;
	}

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
		h.border = m.toggle("border", "Border", false).visibleIf(() -> h.background.bool());
		h.borderColor = m.color("border_color", "Border colour", 0xFFFFFF).visibleIf(() -> h.background.bool() && h.border.bool());
		if (text) {
			h.color = m.color("text_color", "Text colour", 0xFFFFFF);
			h.textOpacity = m.slider("text_opacity", "Text opacity", 20, 100, 5, 100, Setting.PCT).visibleIf(() -> h.plain);
			h.shadow = m.toggle("shadow", "Text shadow", true);
			h.align = m.choice("align", "Text alignment", 0, "Left", "Centre", "Right").visibleIf(() -> h.plain && h.lines > 1);
			h.padding = m.slider("padding", "Space around the text", 0, 10, 1, 3, Setting.PX).visibleIf(() -> h.plain);
			h.spacing = m.slider("spacing", "Space between lines", 0, 8, 1, 2, Setting.PX).visibleIf(() -> h.plain && h.lines > 1);
			h.before = m.text("before", "Text in front", "").maxLength(24).visibleIf(() -> h.plain && h.lines <= 1);
			h.after = m.text("after", "Text behind", "").maxLength(24).visibleIf(() -> h.plain && h.lines <= 1);
		}
		m.header("Position");
		h.when = m.choice("when_shown", "Show it", 0, "Always", "Only while playing (no menu or chat)", "Only while the player list (Tab) is open");
		h.anchor = m.choice("anchor", "Anchor", defAnchor, ANCHORS);
		h.offX = m.slider("off_x", "Offset X", -400, 600, 1, defX, Setting.PX);
		h.offY = m.slider("off_y", "Offset Y", -300, 400, 1, defY, Setting.PX);
		h.scale = m.slider("scale", "Scale", 50, 250, 5, 100, Setting.PCT);
		return h;
	}

	/** Soll dieses HUD gerade zu sehen sein? (im HUD-Editor immer) */
	boolean shown() {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		return HudEditorScreen.active || when.get() == 0 || (when.get() == 1 ? mc.gui.screen() == null : mc.options.keyPlayerList.isDown());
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
