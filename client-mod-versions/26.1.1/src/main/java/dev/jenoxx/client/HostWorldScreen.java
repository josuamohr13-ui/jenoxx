package dev.jenoxx.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;

import java.util.List;

/** "Host World" statt "Open to LAN": Einstellungen, Start, danach IP kopieren und Freunde einladen. */
public class HostWorldScreen extends Screen {
	private static final String[] MODES = {"Survival", "Creative", "Adventure", "Spectator"};
	private static final GameType[] TYPES = {GameType.SURVIVAL, GameType.CREATIVE, GameType.ADVENTURE, GameType.SPECTATOR};
	private static final String[] WHO = {"Public", "Invite only"};

	private final Screen parent;
	private int px, py, pw = 380, ph = 270;
	/** Kleines Fenster (z. B. 854x480 mit GUI-Groesse 2): Zeilen enger, damit alles inkl. Knoepfen sichtbar ist. */
	private boolean compact;

	/** Etwas Abstand unter dem Statustext, damit er im kompakten Modus nicht an "Who can join" klebt. */
	private int statusGap() {
		return compact ? 4 : 0;
	}

	private int step(int n) {
		return compact ? Math.round(n * 0.78f) : n;
	}
	private boolean commands;
	private int mode;
	private int slots = 8;
	private int who = 0;
	private boolean dragSlots;
	private EditBox portBox;
	private String message = "";
	private long messageUntil;

	public HostWorldScreen(Screen parent) {
		super(Component.literal("Host World"));
		this.parent = parent;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && mc.gameMode != null) {
			GameType t = mc.gameMode.getPlayerMode();
			for (int i = 0; i < TYPES.length; i++) {
				if (TYPES[i] == t) {
					mode = i;
				}
			}
		}
		if (mc.getSingleplayerServer() != null) {
			commands = mc.getSingleplayerServer().getWorldData().isAllowCommands();
		}
		slots = HostWorld.active() ? HostWorld.slots() : 8;
		who = HostWorld.publicMode() ? 0 : 1;
	}

	@Override
	protected void init() {
		compact = height < 278;
		ph = compact ? Math.max(200, Math.min(270, height - 8)) : 270;
		px = (width - pw) / 2;
		py = Math.max(4, (height - ph) / 2);
		if (!HostWorld.active()) {
			portBox = new FlatEditBox(font, px + 150, py + 44 + step(26) * 3 + step(30) - 2, 80, 18, Component.literal("Port"));
			portBox.setMaxLength(5);
			portBox.setValue(Settings.HO_PORT.getText());
			EditBoxFilter.apply(portBox, s -> s.matches("\\d{0,5}"));
			addRenderableWidget(portBox);
			addRenderableWidget(new GlassButton(px + pw - 16 - 120, py + ph - 32, 120, 20, "Start hosting", 1, b -> start()));
			addRenderableWidget(new GlassButton(px + pw - 16 - 120 - 86, py + ph - 32, 80, 20, "Cancel", 0, b -> onClose()));
		} else {
			addRenderableWidget(new GlassButton(px + pw - 16 - 80, py + ph - 32, 80, 20, "Done", 1, b -> onClose()));
			addRenderableWidget(new GlassButton(px + pw - 16 - 80 - 106, py + ph - 32, 100, 20, "Stop hosting", 0, b -> {
				HostWorld.stop();
				onClose();
			}));
			// OP-Rechte der Mitspieler (auch waehrend die Welt laeuft)
			addRenderableWidget(new GlassButton(px + 16, py + ph - 32, 90, 20, "Operators", 0,
					b -> minecraft.setScreen(new HostOpsScreen(this))));
		}
	}

	private void start() {
		int port;
		try {
			port = Integer.parseInt(portBox.getValue());
		} catch (NumberFormatException e) {
			port = 25565;
		}
		port = Mth.clamp(port, 1024, 65535);
		Settings.HO_PORT.setText(String.valueOf(port));
		Settings.save();
		if (HostWorld.start(TYPES[mode], commands, port, slots, who == 0)) {
			rebuildWidgets();
		} else {
			flash("Could not open the world on port " + port + ". Try another port.");
		}
	}

	private void flash(String m) {
		message = m;
		messageUntil = System.currentTimeMillis() + 4000;
	}

	private int labelX() { return px + 18; }
	private int ctrlX() { return px + 150; }
	private int ctrlW() { return pw - 168; }

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		Ui.shadow(g, px, py, pw, ph, 14);
		Ui.box(g, px, py, pw, ph, 14, Ui.BG, 0x22FFFFFF);
		g.enableScissor(px + 2, py + 2, px + pw - 2, py + ph - 2);
		Ui.glow(g, px + 50, py, 130, Ui.blue(0x28));
		g.disableScissor();
		Ui.icon(g, "globe", px + 16, py + 13, 13, Ui.BLUE_TEXT);
		Ui.textScaled(g, font, HostWorld.active() ? "Your world is online" : "Host World", Ui.BOLD, px + 36, py + 13, 0xFFFFFFFF, 1.2f);
		g.fill(px + 16, py + 30, px + pw - 16, py + 31, Ui.LINE);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		if (!HostWorld.active()) {
			renderSetup(g, mouseX, mouseY);
		} else {
			renderHosting(g, mouseX, mouseY);
		}
		if (System.currentTimeMillis() < messageUntil) {
			Ui.text(g, font, Ui.fit(font, message, HostWorld.active() ? pw - 36 : pw - 160), px + 18,
					HostWorld.active() ? py + ph - 44 : py + ph - 26, Ui.BLUE_TEXT);
		}
	}

	private void renderSetup(GuiGraphicsExtractor g, int mx, int my) {
		int y = py + 44;
		Ui.text(g, font, "Allow commands", labelX(), y + 3, Ui.TEXT);
		Ui.toggle(g, ctrlX(), y + 1, 26, 14, commands, Ui.in(mx, my, ctrlX(), y + 1, 26, 14));
		y += step(26);
		Ui.text(g, font, "Game mode", labelX(), y + 4, Ui.TEXT);
		Ui.segmented(g, font, ctrlX(), y, ctrlW(), 18, MODES, mode, mx, my);
		y += step(26);
		Ui.text(g, font, "Slots", labelX(), y + 4, Ui.TEXT);
		slider(g, ctrlX(), y, mx, my);
		y += step(26);
		Ui.text(g, font, "Who can join", labelX(), y + 4, Ui.TEXT);
		Ui.segmented(g, font, ctrlX(), y, ctrlW(), 18, WHO, who, mx, my);
		y += step(30);
		Ui.text(g, font, "Port", labelX(), y + 5, Ui.TEXT);
		Ui.textScaled(g, font, "25565 = normal Minecraft port", Ui.LIGHT, ctrlX() + 90, y + 5, Ui.MUTE, 0.8f);
		y += step(26);
		Ui.text(g, font, "Open port on router (UPnP)", labelX(), y + 3, Ui.TEXT);
		Ui.toggle(g, ctrlX() + ctrlW() - 26, y + 1, 26, 14, Settings.HO_UPNP.bool(), Ui.in(mx, my, ctrlX() + ctrlW() - 26, y + 1, 26, 14));
		y += step(20);
		Ui.textScaled(g, font, who == 0 ? "Public: friends see \"Join\" and anyone with the IP can join."
				: "Invite only: only friends you invite can join.", Ui.REG, labelX(), y, Ui.MUTE, 0.8f);
	}

	private void slider(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		int w = ctrlW() - 60;
		double f = (slots - 2) / 13.0;
		Ui.fill(g, x, y + 7, w, 4, 2, 0x30FFFFFF);
		Ui.fill(g, x, y + 7, Math.max(4, (int) (w * f)), 4, 2, Ui.BLUE);
		Ui.fill(g, x + (int) (w * f) - 5, y + 3, 10, 12, 5, 0xFFE8ECF4);
		Ui.text(g, font, slots + " players", x + w + 8, y + 5, Ui.DIM);
	}

	private boolean slotsHit(double mx, double my, int y) {
		return Ui.in(mx, my, ctrlX() - 4, y, ctrlW() - 52, 18);
	}

	private void setSlotsFrom(double mx) {
		int w = ctrlW() - 60;
		slots = 2 + (int) Math.round(Mth.clamp((mx - ctrlX()) / w, 0, 1) * 13);
		if (HostWorld.active()) {
			HostWorld.setSlots(slots);
		}
	}

	private void renderHosting(GuiGraphicsExtractor g, int mx, int my) {
		int y = py + 42;
		String ext = HostWorld.externalIp();
		Ui.text(g, font, "Address for friends", labelX(), y + 4, Ui.DIM);
		String addr = HostWorld.address().startsWith(RelayTunnel.PREFIX) ? "JenoXx relay (Join / Invite)"
				: ext != null ? ext + ":" + HostWorld.port() : "finding your public IP...";
		Ui.text(g, font, addr, Ui.BOLD, ctrlX(), y + 4, 0xFFFFFFFF);
		copyButton(g, px + pw - 16 - 70, y, mx, my, "Copy IP");
		y += step(24);
		Ui.text(g, font, "Home network", labelX(), y + 4, Ui.DIM);
		Ui.text(g, font, HostWorld.lanAddress(), ctrlX(), y + 4, Ui.TEXT);
		copyButton(g, px + pw - 16 - 70, y, mx, my, "Copy");
		y += step(24);
		List<net.minecraft.util.FormattedCharSequence> lines = font.split(Component.literal(HostWorld.upnpStatus()), pw - 36);
		for (int i = 0; i < Math.min(2, lines.size()); i++) {
			Txt.drawString(g, font, lines.get(i), labelX(), y + i * 10, Ui.MUTE, false);
		}
		y += step(24) + statusGap();
		Ui.text(g, font, "Who can join", labelX(), y + 4, Ui.TEXT);
		Ui.segmented(g, font, ctrlX(), y, ctrlW(), 18, WHO, HostWorld.publicMode() ? 0 : 1, mx, my);
		y += step(24);
		Ui.text(g, font, "Slots", labelX(), y + 4, Ui.TEXT);
		slider(g, ctrlX(), y, mx, my);
		y += step(26);
		Ui.textScaled(g, font, "INVITE FRIENDS", Ui.BOLD, labelX(), y, Ui.BLUE_TEXT, 0.75f);
		y += 10;
		if (!FriendClient.connected()) {
			Ui.textScaled(g, font, FriendClient.status(), Ui.REG, labelX(), y + 2, Ui.MUTE, 0.8f);
			return;
		}
		int shown = 0;
		for (FriendClient.Friend f : FriendClient.state().friends) {
			if (!f.online || shown >= (compact ? 2 : 3)) {
				continue;
			}
			int ry = y + shown * 20;
			Ui.fill(g, labelX(), ry, pw - 36, 18, 7, Ui.TILE);
			Ui.text(g, font, f.name, labelX() + 8, ry + 5, Ui.TEXT);
			boolean done = HostWorld.invited(f.name);
			int bx = px + pw - 18 - 64;
			boolean h = !done && Ui.in(mx, my, bx, ry + 1, 60, 16);
			Ui.fill(g, bx, ry + 1, 60, 16, 8, done ? 0x20FFFFFF : (h ? Ui.BLUE_HI : Ui.BLUE));
			Ui.center(g, font, done ? "Invited" : "Invite", bx + 30, ry + 5, 0xFFFFFFFF);
			shown++;
		}
		if (shown == 0) {
			Ui.textScaled(g, font, "None of your friends is online right now.", Ui.REG, labelX(), y + 2, Ui.MUTE, 0.8f);
		}
	}

	private void copyButton(GuiGraphicsExtractor g, int x, int y, int mx, int my, String label) {
		boolean h = Ui.in(mx, my, x, y, 70, 18);
		Ui.box(g, x, y, 70, 18, 9, h ? 0x34FFFFFF : 0x1CFFFFFF, 0x18FFFFFF);
		Ui.center(g, font, label, x + 35, y + 5, 0xFFFFFFFF);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (super.mouseClicked(In.mb(mx, my, button), In.dbl)) {
			return true;
		}
		if (button != 0) {
			return false;
		}
		if (!HostWorld.active()) {
			int y = py + 44;
			if (Ui.in(mx, my, ctrlX(), y, 30, 16)) {
				commands = !commands;
				MenuFrame.click();
				return true;
			}
			y += step(26);
			int m = Ui.segmentAt(font, ctrlX(), y, ctrlW(), 18, MODES, mx, my);
			if (m >= 0) {
				mode = m;
				return true;
			}
			y += step(26);
			if (slotsHit(mx, my, y)) {
				dragSlots = true;
				setSlotsFrom(mx);
				return true;
			}
			y += step(26);
			int w = Ui.segmentAt(font, ctrlX(), y, ctrlW(), 18, WHO, mx, my);
			if (w >= 0) {
				who = w;
				return true;
			}
			y += step(30) + step(26);
			if (Ui.in(mx, my, ctrlX() + ctrlW() - 28, y, 30, 16)) {
				Settings.HO_UPNP.set(Settings.HO_UPNP.bool() ? 0 : 1);
				Settings.save();
				MenuFrame.click();
				return true;
			}
			return false;
		}
		int y = py + 42;
		if (Ui.in(mx, my, px + pw - 16 - 70, y, 70, 18)) {
			if (HostWorld.externalIp() != null) {
				minecraft.keyboardHandler.setClipboard(HostWorld.externalIp() + ":" + HostWorld.port());
				flash("IP copied. Others join with Multiplayer -> Direct Connection.");
			}
			return true;
		}
		y += step(24);
		if (Ui.in(mx, my, px + pw - 16 - 70, y, 70, 18)) {
			minecraft.keyboardHandler.setClipboard(HostWorld.lanAddress());
			flash("Home network address copied.");
			return true;
		}
		y += step(24) + statusGap() + step(24);
		int w = Ui.segmentAt(font, ctrlX(), y, ctrlW(), 18, WHO, mx, my);
		if (w >= 0) {
			HostWorld.setPublic(w == 0);
			return true;
		}
		y += step(24);
		if (slotsHit(mx, my, y)) {
			dragSlots = true;
			setSlotsFrom(mx);
			return true;
		}
		y += step(26) + 10;
		int shown = 0;
		for (FriendClient.Friend f : FriendClient.state().friends) {
			if (!f.online || shown >= (compact ? 2 : 3)) {
				continue;
			}
			int ry = y + shown * 20;
			if (Ui.in(mx, my, px + pw - 18 - 64, ry + 1, 60, 16) && !HostWorld.invited(f.name)) {
				HostWorld.invite(f.name);
				MenuFrame.click();
				flash("Invite sent to " + f.name + ".");
				return true;
			}
			shown++;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		if (dragSlots) {
			setSlotsFrom(mx);
			return true;
		}
		return super.mouseDragged(In.mb(mx, my, button), dx, dy);
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		dragSlots = false;
		return super.mouseReleased(In.mb(mx, my, button));
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}
}
