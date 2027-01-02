package dev.jenoxx.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/** Alle Module mit ihren Einstellungen. Gespeichert in config/jenoxxclient.properties. */
public final class Settings {

	// ===================== HUD: Coordinates =====================
	public static final ClientModule COORDINATES = new ClientModule(
			"coordinates", "Coordinates", "Shows your current coordinates.", true, ClientModule.none());
	public static final Setting COORD_DECIMALS = COORDINATES.slider(
			"decimals", "Decimal places", 0, 3, 1, 1, v -> String.valueOf(v));
	public static final Setting COORD_LAYOUT = COORDINATES.choice(
			"layout", "Layout", 0, "Single line", "Three lines");
	public static final Setting COORD_BIOME = COORDINATES.toggle("biome", "Show biome", false);
	public static final Setting COORD_LABELS = COORDINATES.toggle("labels", "Show the letters X, Y and Z", true);
	public static final Setting COORD_OTHER = COORDINATES.toggle("other_dimension", "Also show the matching Nether / Overworld position", false);
	public static final Setting COORD_CHUNK = COORDINATES.toggle("chunk", "Show the chunk", false);
	public static final Setting COORD_COPY = COORDINATES.keyBind("copy_key", "Copy coordinates", HudOverlay::copyCoords);
	public static final HudSettings COORD_HUD = HudSettings.attach(
			COORDINATES, HudSettings.TOP_LEFT, 4, 22, true);

	// ===================== HUD: FPS =====================
	public static final ClientModule FPS = new ClientModule(
			"fps", "FPS", "Shows your current frames per second.", true, ClientModule.none());
	public static final Setting FPS_STYLE = FPS.choice("style", "Text style", 0, "120 FPS", "FPS: 120");
	public static final Setting FPS_COLOR = FPS.toggle("color_by_fps", "Color by performance", false);
	public static final Setting FPS_FRAMETIME = FPS.toggle("frametime", "Show frame time (ms)", false);
	public static final Setting FPS_GOOD = FPS.slider("good_from", "Green from", 30, 300, 10, 60, v -> v + " FPS").visibleIf(() -> Settings.FPS_COLOR.bool());
	public static final Setting FPS_BAD = FPS.slider("bad_below", "Red below", 10, 120, 5, 30, v -> v + " FPS").visibleIf(() -> Settings.FPS_COLOR.bool());
	public static final Setting FPS_EXTRA = FPS.choice("extra", "Also show", 0, "Nothing", "Average (30 s)", "Lowest (30 s)", "Average and lowest");
	public static final HudSettings FPS_HUD = HudSettings.attach(FPS, HudSettings.TOP_LEFT, 4, 4, true);

	// ===================== HUD: Direction =====================
	public static final ClientModule DIRECTION = new ClientModule(
			"direction", "Direction", "Shows the direction you are facing.", true, ClientModule.none());
	public static final Setting DIR_STYLE = DIRECTION.choice("style", "Style", 0, "Compass", "Text");
	public static final Setting DIR_C_DEGREES = DIRECTION.toggle("compass_degrees", "Show degrees", true)
			.visibleIf(() -> Settings.DIR_STYLE.get() == 0);
	public static final Setting DIR_C_WIDTH = DIRECTION.slider("compass_width", "Compass width", 120, 320, 10, 200, Setting.PX)
			.visibleIf(() -> Settings.DIR_STYLE.get() == 0);
	public static final Setting DIR_C_ACCENT = DIRECTION.color("compass_accent", "Marker & North colour", 0xFF5555)
			.visibleIf(() -> Settings.DIR_STYLE.get() == 0);
	public static final Setting DIR_C_WAYPOINTS = DIRECTION.toggle("compass_waypoints", "Show waypoints in the Direction HUD", true)
			.visibleIf(() -> Settings.DIR_STYLE.get() == 0);
	public static final Setting DIR_DEGREES = DIRECTION.toggle("degrees", "Show degrees", false)
			.visibleIf(() -> Settings.DIR_STYLE.get() == 1);
	public static final Setting DIR_AXIS = DIRECTION.toggle("axis", "Show axis (+X / -Z)", false)
			.visibleIf(() -> Settings.DIR_STYLE.get() == 1);
	public static final Setting DIR_C_SPAN = DIRECTION.slider("compass_span", "Visible part", 60, 240, 10, 120, v -> v + "\u00b0").visibleIf(() -> Settings.DIR_STYLE.get() == 0);
	public static final Setting DIR_C_ARROW = DIRECTION.toggle("compass_arrow", "Show the marker in the middle", true).visibleIf(() -> Settings.DIR_STYLE.get() == 0);
	public static final Setting DIR_C_MAIN = DIRECTION.toggle("compass_main_only", "Only N, E, S and W", false).visibleIf(() -> Settings.DIR_STYLE.get() == 0);
	public static final HudSettings DIR_HUD = HudSettings.attach(DIRECTION, HudSettings.TOP_CENTER, 0, 4, true);

	// ===================== HUD: Clock =====================
	public static final ClientModule CLOCK = new ClientModule(
			"clock", "Clock", "Shows the real time of your computer.", false, ClientModule.none());
	public static final Setting CLOCK_FORMAT = CLOCK.choice("format", "Time format", 0, "24-hour", "12-hour");
	public static final Setting CLOCK_SECONDS = CLOCK.toggle("seconds", "Show seconds", false);
	public static final Setting CLOCK_DATE = CLOCK.toggle("date", "Show date", false);
	public static final Setting CLOCK_DATE_FORMAT = CLOCK.choice(
			"date_format", "Date format", 0, "DD.MM.YYYY", "MM/DD/YYYY", "YYYY-MM-DD")
			.visibleIf(() -> CLOCK_DATE.bool());
	public static final Setting CLOCK_GAME = CLOCK.toggle("game_time", "Also show in-game time", false);
	public static final Setting CLOCK_WEEKDAY = CLOCK.toggle("weekday", "Show the day of the week", false);
	public static final Setting CLOCK_BREAK = CLOCK.slider("break", "Remind me to take a break every", 0, 180, 15, 0, v -> v == 0 ? "Never" : v + " min");
	public static final HudSettings CLOCK_HUD = HudSettings.attach(CLOCK, HudSettings.TOP_RIGHT, 4, 4, true);

	// ===================== HUD: Timer =====================
	public static final ClientModule TIMER = new ClientModule(
			"timer", "Timer", "Countdown HUD with start / pause / reset hotkeys.",
			false, ClientModule.none());
	public static final Setting TIMER_HOURS = TIMER.slider("hours", "Hours", 0, 23, 1, 0, v -> v + " h");
	public static final Setting TIMER_MINUTES = TIMER.slider("minutes", "Minutes", 0, 59, 1, 5, v -> v + " min");
	public static final Setting TIMER_SECONDS = TIMER.slider("seconds", "Seconds", 0, 59, 5, 0, v -> v + " s");
	public static final Setting TIMER_LABEL = TIMER.toggle("label", "Show label", true);
	public static final Setting TIMER_DONE = TIMER.choice("when_done", "When finished", 0,
			"Sound + message", "Message only", "Nothing");
	public static final Setting TIMER_FLASH = TIMER.toggle("flash", "Flash when finished", true);
	public static final Setting TIMER_REPEAT = TIMER.toggle("repeat", "Restart automatically", false);
	public static final Setting TIMER_CLICK = TIMER.toggle("click", "Click HUD to control (chat / inventory open)", true);
	public static final Setting TIMER_HEADER = TIMER.header("Timer hotkeys (work in game)");
	public static final Setting TIMER_KEY_START = TIMER.keyBind("key_start", "Start / Pause", TimerHud::toggle);
	public static final Setting TIMER_KEY_RESET = TIMER.keyBind("key_reset", "Reset", TimerHud::reset);
	public static final Setting TIMER_SOUND = TIMER.choice("sound", "Sound", 0, "Pling", "Bell", "Level up", "Anvil").visibleIf(() -> TIMER_DONE.get() == 0);
	public static final Setting TIMER_WARN = TIMER.slider("warn", "Orange in the last", 0, 60, 5, 10, v -> v == 0 ? "Off" : v + " s");
	public static final HudSettings TIMER_HUD = HudSettings.attach(TIMER, HudSettings.TOP_RIGHT, 4, 40, true);

	// ===================== HUD: Stopwatch =====================
	public static final ClientModule STOPWATCH = new ClientModule(
			"stopwatch", "Stopwatch", "Stopwatch HUD with start / pause / lap / reset.",
			false, ClientModule.none());
	public static final Setting SW_PRECISION = STOPWATCH.choice("precision", "Precision", 1,
			"Seconds", "Tenths", "Hundredths");
	public static final Setting SW_LABEL = STOPWATCH.toggle("label", "Show label", true);
	public static final Setting SW_LAPS = STOPWATCH.slider("laps", "Lap times shown", 0, 6, 1, 3, v -> v == 0 ? "Off" : String.valueOf(v));
	public static final Setting SW_CLICK = STOPWATCH.toggle("click", "Click HUD to control (chat / inventory open)", true);
	public static final Setting SW_HEADER = STOPWATCH.header("Stopwatch hotkeys (work in game)");
	public static final Setting SW_KEY_START = STOPWATCH.keyBind("key_start", "Start / Pause", StopwatchHud::toggle);
	public static final Setting SW_KEY_LAP = STOPWATCH.keyBind("key_lap", "Lap", StopwatchHud::lap);
	public static final Setting SW_KEY_RESET = STOPWATCH.keyBind("key_reset", "Reset", StopwatchHud::reset);
	public static final Setting SW_HIDE = STOPWATCH.toggle("hide_zero", "Hide while it is at 0", false);
	public static final Setting SW_BEST = STOPWATCH.toggle("best_lap", "Mark the fastest lap green", true);
	public static final HudSettings SW_HUD = HudSettings.attach(STOPWATCH, HudSettings.TOP_RIGHT, 4, 60, true);

	// ===================== HUD: Potion Status =====================
	public static final ClientModule POTION = new ClientModule(
			"potion_status", "Potion Status", "Shows your active effects with icon, name and timer.",
			false, ClientModule.none())
;
	public static final Setting POTION_HIDE_VANILLA = POTION.toggle(
			"hide_vanilla", "Hide vanilla effect display", true);
	public static final Setting POTION_NAME = POTION.toggle("show_name", "Show effect name", true);
	public static final Setting POTION_LEVEL = POTION.toggle("show_level", "Show level (II, III...)", true)
			.visibleIf(() -> POTION_NAME.bool());
	public static final Setting POTION_TIMER = POTION.toggle("show_timer", "Show timer", true);
	public static final Setting POTION_TYPE_COLOR = POTION.toggle(
			"type_color", "Color by good / bad effect", true);
	public static final Setting POTION_SORT = POTION.choice(
			"sort", "Sort", 0, "Default", "Longest first", "Shortest first");
	public static final Setting POTION_BLINK = POTION.toggle("blink", "Blink when running out", true);
	public static final Setting POTION_BLINK_SEC = POTION.slider(
			"blink_seconds", "Blink below", 1, 30, 1, 10, v -> v + "s")
			.visibleIf(() -> POTION_BLINK.bool());
	public static final Setting POTION_WHICH = POTION.choice("which", "Which effects", 0, "All", "Only good ones", "Only bad ones");
	public static final Setting POTION_ENDLESS = POTION.toggle("hide_endless", "Hide endless effects", false);
	public static final Setting POTION_BEACON = POTION.toggle("hide_beacon", "Hide beacon and conduit effects", false);
	public static final Setting POTION_MAX = POTION.slider("max", "Max effects", 1, 20, 1, 20, v -> String.valueOf(v));
	public static final HudSettings POTION_HUD = HudSettings.attach(
			POTION, HudSettings.TOP_RIGHT, 4, 24, true).own();

	// ===================== Keystrokes =====================
	public static final ClientModule KEYSTROKES = new ClientModule(
			"keystrokes", "Keystrokes", "Visualize your keyboard and mouse inputs.", false, ClientModule.none());
	public static final Setting KS_LAYOUT = KEYSTROKES.choice("layout", "Design", 0, "Classic (WASD)", "Whole keyboard", "Hotbar and important keys", "My own layout").pictures();
	public static final Setting KS_HOTBAR = KEYSTROKES.toggle("hotbar_keys", "Show the hotbar keys (1-9)", true).visibleIf(() -> KS_LAYOUT.get() == 2);
	public static final Setting KS_EXTRA = KEYSTROKES.toggle("extra_keys", "Show drop, inventory and swap hands", true).visibleIf(() -> KS_LAYOUT.get() == 2);
	public static final Setting KS_BUILD = KEYSTROKES.button("Choose the keys and move them", "Build...", KeyLayoutScreen::open).visibleIf(() -> KS_LAYOUT.get() == 3);
	public static final Setting KS_OWN = KEYSTROKES.data("own_layout", KeyBoard.START).maxLength(4000);
	public static final Setting KS_MOUSE = KEYSTROKES.toggle("mouse", "Show mouse buttons", true).visibleIf(() -> KS_LAYOUT.get() != 3);
	public static final Setting KS_CPS = KEYSTROKES.toggle("cps", "Show CPS", true)
			.visibleIf(() -> KS_LAYOUT.get() == 3 || KS_MOUSE.bool());
	public static final Setting KS_SPACE = KEYSTROKES.toggle("space", "Show spacebar", true).visibleIf(() -> KS_LAYOUT.get() == 0);
	public static final Setting KS_PRESSED = KEYSTROKES.color("pressed_colour", "Pressed colour", 0xFFFFFF);
	public static final Setting KS_MOVE = KEYSTROKES.toggle("move_keys", "Show movement keys", true).visibleIf(() -> KS_LAYOUT.get() == 0);
	public static final Setting KS_SNEAK = KEYSTROKES.toggle("sneak_sprint", "Show sneak and sprint", false).visibleIf(() -> KS_LAYOUT.get() == 0);
	public static final Setting KS_LABELS = KEYSTROKES.choice("labels", "Labels", 0, "Letters", "Arrows", "My real keys").visibleIf(() -> KS_LAYOUT.get() == 0);
	public static final Setting KS_SIZE = KEYSTROKES.slider("key_size", "Key size", 14, 36, 1, 22, Setting.PX);
	public static final Setting KS_GAP = KEYSTROKES.slider("key_gap", "Gap between keys", 0, 8, 1, 2, Setting.PX);
	public static final Setting KS_TEXT = KEYSTROKES.color("key_text", "Text colour", 0xFFFFFF);
	public static final Setting KS_TEXT_DOWN = KEYSTROKES.color("key_text_pressed", "Text colour when pressed", 0x101010);
	public static final Setting KS_ALPHA = KEYSTROKES.slider("pressed_opacity", "Strength when pressed", 10, 100, 5, 75, Setting.PCT);
	public static final Setting KS_FADE = KEYSTROKES.slider("fade", "Fade out", 0, 500, 25, 120, v -> v == 0 ? "Off" : v + " ms");
	public static final HudSettings KS_HUD = HudSettings.attach(
			KEYSTROKES, HudSettings.TOP_LEFT, 8, 70, false);

	// ===================== HUD: Armor Status =====================
	public static final ClientModule ARMOR_STATUS = new ClientModule(
			"armor_status", "Armor Status", "Shows your armor pieces with their durability.",
			false, ClientModule.none());
	public static final Setting ARMOR_STATUS_LAYOUT = ARMOR_STATUS.choice(
			"layout", "Layout", 0, "Vertical", "Horizontal");
	public static final Setting ARMOR_STATUS_DURABILITY = ARMOR_STATUS.choice(
			"durability", "Durability", 3, "Off", "Bar", "Number", "Percent");
	public static final Setting ARMOR_STATUS_COLOR = ARMOR_STATUS.toggle(
			"color_by_durability", "Color text by durability", true);
	public static final Setting ARMOR_STATUS_HELD = ARMOR_STATUS.toggle("held", "Also show item in hand", false);
	public static final Setting ARMOR_STATUS_EMPTY = ARMOR_STATUS.toggle("empty", "Show empty slots", false);
	public static final Setting AS_OFFHAND = ARMOR_STATUS.toggle("offhand", "Also show the off hand", false);
	public static final Setting AS_REVERSE = ARMOR_STATUS.toggle("reverse", "Boots first", false);
	public static final Setting AS_ONLY_LOW = ARMOR_STATUS.slider("only_below", "Only show pieces below", 0, 100, 5, 0, v -> v == 0 ? "Show all" : v + "%");
	public static final Setting AS_BLINK = ARMOR_STATUS.slider("blink", "Blink below", 0, 50, 5, 10, v -> v == 0 ? "Off" : v + "%");
	public static final Setting AS_GAP = ARMOR_STATUS.slider("gap", "Space between pieces", 0, 12, 1, 2, Setting.PX);
	public static final HudSettings ARMOR_STATUS_HUD = HudSettings.attach(
			ARMOR_STATUS, HudSettings.BOTTOM_RIGHT, 4, 4, true).own();

	// ===================== HUD: Server IP =====================
	public static final ClientModule SERVER_IP = new ClientModule(
			"server_ip", "Server IP", "Shows the address of the server you are playing on.",
			false, ClientModule.none());
	public static final Setting SERVER_DISPLAY = SERVER_IP.choice("display", "Show", 0, "Address", "Server name");
	public static final Setting SERVER_LABEL = SERVER_IP.toggle("label", "Show \"Server:\" label", true);
	public static final Setting SERVER_ICON = SERVER_IP.toggle("icon", "Show the picture of the server", true);
	public static final Setting SERVER_ICON_SIZE = SERVER_IP.slider("icon_size", "Picture size", 8, 32, 1, 14, v -> v + " px").visibleIf(SERVER_ICON::bool);
	public static final Setting SERVER_PING = SERVER_IP.toggle("ping", "Show ping", true);
	public static final Setting SERVER_HIDE_SP = SERVER_IP.toggle("hide_singleplayer", "Hide in singleplayer", true);
	public static final Setting SERVER_PORT = SERVER_IP.toggle("port", "Show the port", true);
	public static final Setting SERVER_PLAYERS = SERVER_IP.toggle("players", "Show how many players are online", false);
	public static final HudSettings SERVER_HUD = HudSettings.attach(
			SERVER_IP, HudSettings.BOTTOM_LEFT, 4, 4, true);

	// ===================== HUD: Music Overlay =====================
	public static final ClientModule MUSIC = new ClientModule(
			"music_overlay", "Music Overlay",
			"Shows the current song and lets you control it.",
			false, ClientModule.none())
			.withStatus(MusicHud::statusLine);
	public static final Setting MUSIC_STYLE = MUSIC.choice("design", "Design", 0,
			"Player", "Capsule", "Poster", "Classic", "Compact", "Vinyl", "Big cover", "Colour card", "Waveform", "Text only").pictures();
	public static final Setting MUSIC_BACK = MUSIC.toggle("cover_background", "Use the cover as background", true).visibleIf(() -> MUSIC_STYLE.get() != 2);
	public static final Setting MUSIC_BACK_DARK = MUSIC.slider("cover_background_dark", "Darken the cover background", 0, 90, 5, 55, Setting.PCT)
			.visibleIf(() -> MUSIC_BACK.bool() && MUSIC_STYLE.get() != 2);
	public static final Setting MUSIC_TINT = MUSIC.toggle("cover_colour", "Bar and play button in the colour of the cover", true);
	public static final Setting MUSIC_SOURCE = MUSIC.choice("source", "Music source", 0,
			"Auto (any app)", "Spotify", "Browser (YouTube etc.)", "Amazon Music", "Apple Music", "Other (keyword)");
	public static final Setting MUSIC_KEYWORD = MUSIC.text("keyword", "App keyword", "")
			.visibleIf(() -> MUSIC_SOURCE.get() == 5);
	public static final Setting MUSIC_COVER = MUSIC.toggle("cover", "Show cover", true);
	public static final Setting MUSIC_ONLINE = MUSIC.toggle("cover_online", "Find the cover online if the app has none", true)
			.visibleIf(() -> MUSIC_COVER.bool());
	public static final Setting MUSIC_ARTIST = MUSIC.toggle("artist", "Show artist", true);
	public static final Setting MUSIC_TIME = MUSIC.toggle("time", "Show time", true);
	public static final Setting MUSIC_CONTROLS = MUSIC.toggle("controls", "Show buttons (back / pause / next)", true);
	public static final Setting MUSIC_SCROLL = MUSIC.toggle("scroll", "Scroll long titles", true);
	public static final Setting MUSIC_HIDE_IDLE = MUSIC.toggle("hide_idle", "Hide when no player is open", true);
	public static final Setting MUSIC_WIDTH = MUSIC.slider("width", "Width", 150, 320, 5, 210, Setting.PX);
	public static final Setting MUSIC_BAR_COLOR = MUSIC.color("bar_colour", "Bar colour", 0x55FFFF).visibleIf(() -> !MUSIC_TINT.bool());
	public static final Setting MUSIC_HEADER = MUSIC.header("Music hotkeys (work in game)");
	public static final Setting MUSIC_KEY_PLAY = MUSIC.keyBind("key_play", "Play / Pause", () -> MediaBridge.send("toggle"));
	public static final Setting MUSIC_KEY_NEXT = MUSIC.keyBind("key_next", "Next song", () -> MediaBridge.send("next"));
	public static final Setting MUSIC_KEY_PREV = MUSIC.keyBind("key_prev", "Previous song", () -> MediaBridge.send("prev"));
	public static final Setting MUSIC_BAR = MUSIC.toggle("bar", "Progress bar", true);
	public static final Setting MUSIC_HIDE_PAUSED = MUSIC.toggle("only_playing", "Only show while music is playing (and in the chat)", true);
	public static final HudSettings MUSIC_HUD = HudSettings.attach(
			MUSIC, HudSettings.BOTTOM_LEFT, 4, 22, true).own();

	// ===================== HUD: Watch Together =====================
	public static final ClientModule TV = new ClientModule(
			"watch_together", "Watch Together", "YouTube, Twitch, Spotify and more inside the game: on your screen or as a big screen in the world, alone or together with friends.",
			false, ClientModule.none())
			.withStatus(Tv::moduleStatus);
	public static final Setting TV_OPEN = TV.button("Pick a video, stream or song", "Open...", TvScreen::open);
	public static final Setting TV_KEY = TV.keyBind("open_key", "Hotkey: open", TvScreen::open);
	public static final Setting TV_PAUSE = TV.keyBind("pause_key", "Hotkey: play / pause", Tv::pause);
	public static final Setting TV_WHERE = TV.choice("where", "Where", 0, "On the screen (HUD)", "In the world");
	public static final Setting TV_WIDTH = TV.slider("width", "Width on the screen", 100, 480, 10, 200, Setting.PX).visibleIf(() -> TV_WHERE.get() == 0);
	public static final Setting TV_TITLE = TV.toggle("title", "Title and progress below", true).visibleIf(() -> TV_WHERE.get() == 0);
	public static final Setting TV_SIZE = TV.slider("size_world", "Width in the world", TvWindow.MIN * 10, TvWindow.MAX * 10, 1, 50, v -> v == 10 ? "1 block" : (v % 10 == 0 ? String.valueOf(v / 10) : String.valueOf(v / 10f)) + " blocks").visibleIf(() -> TV_WHERE.get() == 1);
	public static final Setting TV_ONLY = TV.toggle("only_video", "Show only the video, not the whole page", true);
	public static final Setting TV_H_SOUND = TV.header("Sound");
	public static final Setting TV_VOLUME = TV.slider("volume", "Volume", 0, 100, 5, 60, Setting.PCT);
	public static final Setting TV_DISTANCE = TV.toggle("distance", "Quieter when I walk away", true).visibleIf(() -> TV_WHERE.get() == 1);
	public static final Setting TV_H_PICTURE = TV.header("Picture");
	public static final Setting TV_QUALITY = TV.choice("sharp", "Sharpness", 0, "Automatic", "Low (most FPS)", "HD", "Full HD", "1440p");
	public static final Setting TV_FPS = TV.choice("smooth", "Movement", 0, "30 pictures / s", "60 pictures / s");
	public static final Setting TV_BROWSER = TV.data("browser", "");
	public static final Setting TV_BROWSERS = TV.button("Browser", "Choose", TvBrowserScreen::open);
	public static final Setting TV_H_FRIENDS = TV.header("Friends");
	public static final Setting TV_INVITES = TV.toggle("invites", "Others can invite me to watch together", true);
	public static final Setting TV_FORGET = TV.button("Sign out of all sites", "Sign out", Tv::signOut);
	public static final HudSettings TV_HUD = HudSettings.attach(
			TV, HudSettings.TOP_RIGHT, 8, 60, true);

	// ===================== HUD: Text & Picture =====================
	public static final ClientModule TEXT_BOX = new ClientModule(
			"text_box", "Text & Picture", "A box on your screen with your own text, a picture, a GIF or a text file.",
			false, ClientModule.none())
			.withStatus(BoxHud::status);
	public static final Setting BX_KIND = TEXT_BOX.choice("kind", "Show", 0, "My own text", "A picture or file");
	public static final Setting BX_TEXT = TEXT_BOX.text("text1", "Line 1", "My text").maxLength(100).visibleIf(() -> BX_KIND.get() == 0);
	public static final Setting BX_TEXT2 = TEXT_BOX.text("text2", "Line 2", "").maxLength(100).visibleIf(() -> BX_KIND.get() == 0);
	public static final Setting BX_TEXT3 = TEXT_BOX.text("text3", "Line 3", "").maxLength(100).visibleIf(() -> BX_KIND.get() == 0);
	public static final Setting BX_TEXT4 = TEXT_BOX.text("text4", "Line 4", "").maxLength(100).visibleIf(() -> BX_KIND.get() == 0);
	public static final Setting BX_FILE = TEXT_BOX.data("file", "").maxLength(80);
	public static final Setting BX_CHOOSE = TEXT_BOX.button("Picture, GIF or text file", "Choose...", BoxHud::choose).visibleIf(() -> BX_KIND.get() == 1);
	public static final Setting BX_WIDTH = TEXT_BOX.slider("width", "Width of the picture", 16, 400, 4, 120, Setting.PX).visibleIf(() -> BX_KIND.get() == 1);
	public static final Setting BX_ALPHA = TEXT_BOX.slider("opacity", "Opacity of the picture", 10, 100, 5, 100, Setting.PCT).visibleIf(() -> BX_KIND.get() == 1);
	public static final HudSettings BX_HUD = HudSettings.attach(
			TEXT_BOX, HudSettings.TOP_LEFT, 8, 150, true);

	// ===================== Zoom =====================
	public static final ClientModule ZOOM = new ClientModule(
			"zoom", "Zoom", "Zooms your view in with a hotkey.", true,
			ClientModule.keyboard(GLFW.GLFW_KEY_C))
			.needsHook(() -> Hooks.fov, "join a world");
	public static final Setting ZOOM_MODE = ZOOM.holdMode(true);
	public static final Setting ZOOM_FACTOR = ZOOM.slider(
			"factor", "Zoom factor", 15, 100, 5, 40, v -> String.format(Locale.ROOT, "%.1fx", v / 10.0));
	public static final Setting ZOOM_SMOOTH = ZOOM.toggle("smooth", "Smooth zoom", true);
	public static final Setting ZOOM_SPEED = ZOOM.slider("speed", "Smooth speed", 1, 10, 1, 5, v -> String.valueOf(v))
			.visibleIf(() -> ZOOM_SMOOTH.bool());
	public static final Setting ZOOM_CINEMATIC = ZOOM.toggle("cinematic", "Cinematic camera while zooming", false);
	public static final Setting ZOOM_SCROLL = ZOOM.toggle("scroll", "Scroll to zoom (mouse wheel while zooming)", true);
	public static final Setting ZOOM_SCROLL_STEP = ZOOM.slider("scroll_step", "Scroll step", 1, 10, 1, 5,
			v -> String.format(Locale.ROOT, "%.1fx", v / 10.0)).visibleIf(() -> ZOOM_SCROLL.bool());
	public static final Setting ZOOM_MAX = ZOOM.slider("max_zoom", "Max zoom (scrolling)", 20, 300, 10, 100,
			v -> String.format(Locale.ROOT, "%.0fx", v / 10.0)).visibleIf(() -> ZOOM_SCROLL.bool());

	public static final Setting ZOOM_KEEP = ZOOM.toggle("keep_scroll", "Remember the scrolled zoom", false).visibleIf(() -> ZOOM_SCROLL.bool());
	public static final Setting ZOOM_SENS = ZOOM.slider("mouse", "Mouse speed while zooming", 10, 100, 5, 100, v -> v == 100 ? "Normal" : v + "%");

	// ===================== Freelook =====================
	public static final ClientModule FREELOOK = new ClientModule(
			"freelook", "Freelook", "Look around freely while your character stays put.",
			false, ClientModule.keyboard(GLFW.GLFW_KEY_LEFT_ALT))
			.needsHook(() -> Hooks.freelook, "move the mouse in a world once");
	public static final Setting FREELOOK_MODE = FREELOOK.holdMode(true);
	public static final Setting FREELOOK_THIRD = FREELOOK.toggle("third_person", "Switch to 3rd person while active", true);
	public static final Setting FREELOOK_SPEED = FREELOOK.slider("speed", "Camera speed", 20, 200, 5, 100, Setting.PCT);
	public static final Setting FREELOOK_INVERT = FREELOOK.toggle("invert", "Invert vertical movement", false);

	public static final Setting FREELOOK_INVERT_X = FREELOOK.toggle("invert_x", "Invert sideways movement", false);
	public static final Setting FREELOOK_VIEW = FREELOOK.choice("view", "3rd person view", 0, "From behind", "From the front").visibleIf(() -> FREELOOK_THIRD.bool());

	// ===================== Fullbright =====================
	public static final ClientModule FULLBRIGHT = new ClientModule(
			"fullbright", "Fullbright", "Removes darkness and improves visibility.", false,
			ClientModule.keyboard(GLFW.GLFW_KEY_G));
	public static final Setting FB_STRENGTH = FULLBRIGHT.slider("strength", "Brightness", 200, 1600, 100, 1200, Setting.PCT);

	public static final Setting FB_WHERE = FULLBRIGHT.choice("where", "Use it", 0, "Always", "Only where it is dark", "Only under the ground");
	public static final Setting FB_FADE = FULLBRIGHT.toggle("soft", "Fade in and out", false);

	// ===================== Time Changer =====================
	public static final ClientModule TIME = new ClientModule(
			"time_changer", "Time Changer", "Changes the time of day - only visually, only for you.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.dayTime, "join a world");
	private static final int[] TIME_PRESETS = {0, 23000, 1000, 6000, 12000, 13000, 18000};
	public static final Setting TIME_PRESET = TIME.choice(
			"preset", "Preset", 3, "Custom", "Sunrise", "Day", "Noon", "Sunset", "Night", "Midnight");
	public static final Setting TIME_VALUE = TIME.slider("time", "Time", 0, 23900, 100, 6000, Settings::formatDayTime)
			.visibleIf(() -> TIME_PRESET.get() == 0);
	public static final Setting TIME_FREEZE = TIME.toggle("freeze", "Freeze time", true);
	public static final Setting TIME_SPEED = TIME.slider(
			"speed", "Time speed", 1, 100, 1, 10, v -> String.format(Locale.ROOT, "%.1fx", v / 10.0))
			.visibleIf(() -> !TIME_FREEZE.bool());

	public static final Setting TIME_KEY_LATER = TIME.keyBind("key_later", "One hour later", () -> Features.shiftTime(1000));
	public static final Setting TIME_KEY_EARLIER = TIME.keyBind("key_earlier", "One hour earlier", () -> Features.shiftTime(-1000));

	// ===================== Weather Changer =====================
	public static final ClientModule WEATHER = new ClientModule(
			"weather_changer", "Weather Changer", "Changes the weather - only visually, only for you.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.rain, "join a world");
	public static final Setting WEATHER_TYPE = WEATHER.choice(
			"type", "Weather", 0, "Clear", "Rain", "Thunderstorm");
	public static final Setting WEATHER_INTENSITY = WEATHER.slider(
			"intensity", "Intensity", 10, 100, 5, 100, Setting.PCT)
			.visibleIf(() -> WEATHER_TYPE.get() != 0);

	public static final Setting WEATHER_THUNDER = WEATHER.slider("dark", "How dark the storm is", 10, 100, 5, 100, Setting.PCT)
			.visibleIf(() -> WEATHER_TYPE.get() == 2);
	public static final Setting WEATHER_SMOOTH = WEATHER.toggle("smooth", "Change slowly", true);
	public static final Setting WEATHER_KEY = WEATHER.keyBind("key_next", "Next weather", Features::nextWeather);

	// ===================== TNT Timer =====================
	public static final ClientModule TNT_TIMER = new ClientModule(
			"tnt_timer", "TNT Timer", "Shows the fuse time above primed TNT.", false, ClientModule.none());
	public static final Setting TNT_RANGE = TNT_TIMER.slider("range", "Max distance", 8, 128, 4, 64, v -> v + " blocks");
	public static final Setting TNT_DECIMALS = TNT_TIMER.toggle("decimals", "Show tenths of a second", true);
	public static final Setting TNT_COLOR_MODE = TNT_TIMER.choice("color_mode", "Color", 0, "By time left", "Own colour");
	public static final Setting TNT_SCALE = TNT_TIMER.slider("scale", "Size", 50, 250, 5, 100, Setting.PCT);
	public static final Setting TNT_BG = TNT_TIMER.toggle("background", "Background", true);
	public static final Setting TNT_SHADOW = TNT_TIMER.toggle("shadow", "Text shadow", true);

	public static final Setting TNT_COLOR = TNT_TIMER.color("own_color", "Text colour", 0xFFFFFF).visibleIf(() -> TNT_COLOR_MODE.get() == 1);
	public static final Setting TNT_DISTANCE = TNT_TIMER.toggle("distance", "Show how far away it is", false);
	public static final Setting TNT_LAST = TNT_TIMER.slider("last", "Only show the last", 0, 4, 1, 0, v -> v == 0 ? "Always" : v + " s");

	// ===================== Low Fire =====================
	public static final ClientModule LOW_FIRE = new ClientModule(
			"low_fire", "Low Fire", "Lowers the fire overlay on your screen.", false, ClientModule.none())
			.needsHook(() -> Hooks.fire, "set yourself on fire once");
	public static final Setting LOW_FIRE_HEIGHT = LOW_FIRE.slider(
			"height", "Fire height (0 = hidden, 100 = vanilla)", 0, 100, 5, 40,
			v -> v == 0 ? "Hidden" : v == 100 ? "Normal" : v + "%");

	public static final Setting LOW_FIRE_RESIST = LOW_FIRE.toggle("resistance", "No fire at all with Fire Resistance", true);
	public static final Setting LOW_FIRE_CREATIVE = LOW_FIRE.toggle("creative", "No fire at all in creative mode", true);

	// ===================== Low Shield =====================
	public static final ClientModule LOW_SHIELD = new ClientModule(
			"low_shield", "Low Shield", "Makes your shield smaller and lower in first person.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.shield, "hold a shield in first person");
	public static final Setting SHIELD_SIZE = LOW_SHIELD.slider(
			"size", "Shield size", 20, 100, 5, 60, v -> v == 100 ? "Normal" : v + "%");
	public static final Setting SHIELD_LOWER = LOW_SHIELD.slider(
			"lower", "Move down", 0, 60, 1, 15, v -> v == 0 ? "Off" : v + "%");
	public static final Setting SHIELD_SIDE = LOW_SHIELD.slider(
			"side", "Move to the side", -30, 60, 1, 0, v -> v == 0 ? "Off" : (v > 0 ? "out " : "in ") + Math.abs(v) + "%");

	public static final Setting SHIELD_HAND = LOW_SHIELD.choice("hand", "Which hand", 0, "Both", "Only the off hand", "Only the main hand");
	public static final Setting SHIELD_BLOCK = LOW_SHIELD.toggle("normal_blocking", "Normal size while blocking", false);

	// ===================== Nametags =====================
	public static final ClientModule NAMETAGS = new ClientModule(
			"nametags", "Nametags", "Makes the normal nametags smaller and cleaner.", false, ClientModule.none())
			.needsHook(() -> Hooks.nametag, "look at a player or named mob");
	public static final Setting NAME_SIZE = NAMETAGS.slider("size", "Size", 40, 150, 5, 75, Setting.PCT);
	public static final Setting NAME_BG = NAMETAGS.slider("background", "Background", 0, 100, 5, 25, Setting.PCT);
	public static final Setting NAME_ICON = NAMETAGS.choice("icon", "JenoXx icon before the name", 2, "Off", "Only me", "All JenoXx players");
	public static final Setting NAME_OWN = NAMETAGS.toggle("own", "Show own nametag in 3rd person", false);

	public static final Setting NAME_HIDE = NAMETAGS.choice("hide", "Hide nametags", 0, "None", "Of mobs", "Of players", "All");
	public static final Setting NAME_RANGE = NAMETAGS.slider("range", "Show them up to", 0, 64, 4, 0, v -> v == 0 ? "Normal" : v + " blocks");

	// ===================== Hide Armor =====================
	public static final ClientModule HIDE_ARMOR = new ClientModule(
			"hide_armor", "Hide Armor", "Hides your armor visually while you still wear it.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.armor, "look at a player in 3rd person (F5)");
	public static final Setting ARMOR_TARGET = HIDE_ARMOR.choice(
			"target", "Apply to", 0, "Only me", "Only others", "Everyone");
	public static final Setting ARMOR_TRANSPARENCY = HIDE_ARMOR.slider(
			"transparency", "Transparency", 0, 100, 5, 100, Setting.PCT);
	public static final Setting ARMOR_HEADER = HIDE_ARMOR.header("Armor pieces");
	public static final Setting ARMOR_HELMET = HIDE_ARMOR.toggle("helmet", "Helmet", true);
	public static final Setting ARMOR_CHEST = HIDE_ARMOR.toggle("chestplate", "Chestplate", true);
	public static final Setting ARMOR_LEGS = HIDE_ARMOR.toggle("leggings", "Leggings", true);
	public static final Setting ARMOR_BOOTS = HIDE_ARMOR.toggle("boots", "Boots", true);

	// ===================== HUD: Item Counter =====================
	public static final ClientModule ITEM_COUNTER = new ClientModule(
			"item_counter", "Item Counter", "Shows an item and how many of it you carry.", false, ClientModule.none());
	public static final Setting IC_MODE = ITEM_COUNTER.choice("mode", "Which item", 0, "Item in my hand", "Chosen item");
	public static final Setting IC_ITEM = ITEM_COUNTER.text("item", "Chosen item", "minecraft:diamond").itemPicker(false)
			.visibleIf(() -> IC_MODE.get() == 1);
	public static final Setting IC_OFFHAND = ITEM_COUNTER.toggle("offhand", "Count offhand slot", true);
	public static final Setting IC_ARMOR = ITEM_COUNTER.toggle("armor", "Count armor slots", false);
	public static final Setting IC_FORMAT = ITEM_COUNTER.choice("format", "Number format", 0, "64", "x64", "2 stacks + 5");
	public static final Setting IC_NAME = ITEM_COUNTER.toggle("name", "Show item name", false);
	public static final Setting IC_HIDE_ZERO = ITEM_COUNTER.toggle("hide_zero", "Hide when you have none", false);
	public static final Setting IC_LOW = ITEM_COUNTER.toggle("low_warning", "Turn red when running low", true);
	public static final Setting IC_LOW_AT = ITEM_COUNTER.slider("low_at", "Low at", 1, 64, 1, 8, v -> v + " or less")
			.visibleIf(() -> IC_LOW.bool());
	public static final Setting IC_SHULKER = ITEM_COUNTER.toggle("shulkers", "Also count inside shulker boxes", true);
	public static final Setting IC_ICON = ITEM_COUNTER.toggle("icon", "Show the item picture", true);
	public static final HudSettings IC_HUD = HudSettings.attach(
			ITEM_COUNTER, HudSettings.BOTTOM_RIGHT, 4, 4, true).own();

	// ===================== HUD: Day Counter =====================
	public static final ClientModule AFK = new ClientModule(
			"afk_timer", "AFK Timer", "Shows how long you have not moved.", false, ClientModule.none());
	public static final Setting AFK_AFTER = AFK.slider("after", "Start after", 10, 600, 10, 60, v -> v < 60 ? v + " s" : v % 60 == 0 ? v / 60 + " min" : v / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", v % 60) + " min");
	public static final Setting AFK_BACK = AFK.toggle("back", "Tell me how long I was away when I am back", true);
	public static final HudSettings AFK_HUD = HudSettings.attach(
			AFK, HudSettings.TOP_CENTER, 0, 24, true);

	public static final ClientModule DAY_COUNTER = new ClientModule(
			"day_counter", "Day Counter", "Shows how many days you have spent in this world.",
			false, ClientModule.none());
	public static final Setting DC_MODE = DAY_COUNTER.choice("mode", "Count", 0, "Days played", "World clock day");
	public static final Setting DC_FORMAT = DAY_COUNTER.choice("format", "Format", 0, "Day 12", "12 days", "Day: 12");
	public static final Setting DC_TIME = DAY_COUNTER.toggle("time", "Also show time of day", false);
	public static final Setting DC_PHASE = DAY_COUNTER.toggle("phase", "Show Day / Night", false);
	public static final Setting DC_NEXT = DAY_COUNTER.toggle("next", "Time until it gets dark / light", false);
	public static final Setting DC_MOON = DAY_COUNTER.toggle("moon", "Show the moon phase", false);
	public static final HudSettings DC_HUD = HudSettings.attach(
			DAY_COUNTER, HudSettings.TOP_CENTER, 0, 4, true);

	// ===================== HUD: Horse Stats =====================
	public static final ClientModule HORSE_STATS = new ClientModule(
			"horse_stats", "Horse Stats", "Speed, jump height and health of the horse you look at or ride. Compares it with your own horse.",
			false, ClientModule.none());
	public static final Setting HS_WHEN = HORSE_STATS.choice("when", "Show when", 0, "Looking at or riding", "Only looking at", "Only riding");
	public static final Setting HS_RANGE = HORSE_STATS.slider("range", "How far away", 3, 24, 1, 8, v -> v + " blocks")
			.visibleIf(() -> HS_WHEN.get() != 2);
	public static final Setting HS_STYLE = HORSE_STATS.choice("style", "Look", 0, "Bars", "Compact");
	public static final Setting HS_COMPARE = HORSE_STATS.toggle("compare", "Compare with the horse I rode last", true);
	public static final Setting HS_COLORS = HORSE_STATS.toggle("colors", "Colour good and bad values", true);
	public static final Setting HS_RATING = HORSE_STATS.toggle("rating", "Show the total rating", true);
	public static final Setting HS_SPEED = HORSE_STATS.toggle("speed", "Show the speed", true);
	public static final Setting HS_UNIT = HORSE_STATS.choice("unit", "Speed in", 0, "Blocks/s", "km/h")
			.visibleIf(() -> HS_SPEED.bool());
	public static final Setting HS_JUMP = HORSE_STATS.toggle("jump", "Show the jump height", true);
	public static final Setting HS_HEALTH = HORSE_STATS.toggle("health", "Show the health", true);
	public static final HudSettings HS_HUD = HudSettings.attach(HORSE_STATS, HudSettings.BOTTOM_CENTER, 150, 40, true).own();

	// ===================== HUD: Height Limit =====================
	public static final ClientModule HEIGHT_LIMIT = new ClientModule(
			"height_limit", "Sky Limit", "A small altimeter: how many blocks you can still build up.",
			false, ClientModule.none());
	public static final Setting HL_MODE = HEIGHT_LIMIT.choice("mode", "Limit", 0, "World build limit", "Custom limit");
	public static final Setting HL_CUSTOM = HEIGHT_LIMIT.slider("custom", "Custom limit (Y)", -64, 512, 1, 100, String::valueOf)
			.visibleIf(() -> HL_MODE.get() == 1);
	public static final Setting HL_TITLE = HEIGHT_LIMIT.toggle("title", "Show title", false);
	public static final Setting HL_NEAR = HEIGHT_LIMIT.toggle("only_near", "Only show near the limit", false);
	public static final Setting HL_NEAR_AT = HEIGHT_LIMIT.slider("near_at", "Show when closer than", 1, 64, 1, 12, v -> v + " blocks")
			.visibleIf(() -> HL_NEAR.bool());
	public static final Setting HL_RED = HEIGHT_LIMIT.slider("red_at", "Red at", 0, 32, 1, 3, v -> v + " blocks or less");
	public static final Setting HL_METER = HEIGHT_LIMIT.toggle("meter", "Show the meter on the left", true);
	public static final Setting HL_Y = HEIGHT_LIMIT.toggle("own_y", "Show my own height too", false);
	public static final Setting HL_SOUND = HEIGHT_LIMIT.toggle("sound", "Sound when I reach the limit", false);
	public static final HudSettings HL_HUD = HudSettings.attach(HEIGHT_LIMIT, HudSettings.TOP_LEFT, 4, 104, true).own();

	// ===================== Skin Totem =====================
	public static final ClientModule SKIN_TOTEM = new ClientModule(
			"skin_totem", "Skin Totem", "Your totem of undying becomes a little figure of a skin - yours or any player's. Works like a texture pack, made by the client.",
			false, ClientModule.none())
			.withStatus(SkinTotem::status);
	public static final Setting TT_NAME = SKIN_TOTEM.text("name", "Player name (empty = your own skin)", "").maxLength(16);

	public static final Setting TT_OUTER = SKIN_TOTEM.toggle("outer", "Hat, jacket and sleeves (second skin layer)", true);
	public static final Setting TT_OUTLINE = SKIN_TOTEM.toggle("outline", "Dark outline", false);

	// ===================== Texture Studio =====================
	public static final ClientModule TEXTURES = new ClientModule(
			"textures", "Texture Studio", "Your own texture pack: repaint any item pixel by pixel - pen, eraser, fill, colour picker, mirror and undo. Works on top of every other texture pack.",
			true, ClientModule.none())
			.withStatus(TexturePack::status);
	public static final Setting TX_EDIT = TEXTURES.button("Item textures", "Open the studio...", TextureStudioScreen::open);

	// ===================== Live Preview =====================
	public static final ClientModule LIVE_PREVIEW = new ClientModule(
			"live_preview", "Live Preview", "Shows how a mod looks right next to its settings. Pick the landscape behind it.",
			true, ClientModule.none());
	public static final Setting LP_SCENE = LIVE_PREVIEW.choice("scene", "Background", 0, SceneArt.names()).pictures();
	public static final Setting LP_RANDOM = LIVE_PREVIEW.toggle("random", "Another background for every mod", false);
	public static final Setting LP_MOVE = LIVE_PREVIEW.toggle("move", "Snow, petals, sparks and stars", true);
	public static final Setting LP_FPS = LIVE_PREVIEW.toggle("fps", "Show how many FPS a mod costs or gives", true);
	public static final Setting LP_BRIGHT = LIVE_PREVIEW.slider("bright", "Brightness", 40, 140, 5, 100, Setting.PCT);

	// ===================== Custom Sky =====================
	public static final ClientModule CUSTOM_SKY = new ClientModule(
			"custom_sky", "Custom Sky", "Whole new skies around you: a galaxy, northern lights, planets with rings, a black hole, a neon nebula or painted clouds - or just new colours for day, night and sunset.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.sky, "join a world");
	public static final Setting SKY_SCENE = CUSTOM_SKY.choice("scene", "Sky", 1, SkyScenes.names()).pictures();
	public static final Setting SKY_EDIT = CUSTOM_SKY.button("Make your own", "Edit this sky", SkyEditorScreen::open);
	/** Kennung des gewaehlten eigenen Himmels: so findet ihn ein Profil wieder, auch wenn sich die Liste geaendert hat. */
	public static final Setting SKY_OWN = CUSTOM_SKY.data("own", "");
	public static final Setting SKY_WHEN = CUSTOM_SKY.choice("when", "Show it", 0, "Day and night", "Only at night")
			.visibleIf(() -> SKY_SCENE.get() > 0);
	public static final Setting SKY_PRESET = CUSTOM_SKY.choice("preset", "Colours", 1, CustomSky.NAMES)
			.visibleIf(() -> SKY_SCENE.get() == 0 || SKY_WHEN.get() == 1);
	public static final Setting SKY_STRENGTH = CUSTOM_SKY.slider("strength", "Colour strength", 10, 100, 5, 100, Setting.PCT)
			.visibleIf(() -> SKY_SCENE.get() == 0 || SKY_WHEN.get() == 1);
	public static final Setting SKY_BOX = CUSTOM_SKY.toggle("skybox", "Realistic night sky", true).visibleIf(() -> SKY_SCENE.get() == 0);
	public static final Setting SKY_BOX_BRIGHTNESS = CUSTOM_SKY.slider("skyboxBright", "Sky brightness", 20, 200, 10, 100, Setting.PCT)
			.visibleIf(() -> SKY_SCENE.get() > 0 || SKY_BOX.bool());
	public static final Setting SKY_TURN = CUSTOM_SKY.slider("turn", "Turn the sky", 0, 355, 5, 0, v -> v + "\u00B0").visibleIf(() -> SKY_SCENE.get() > 0);
	public static final Setting SKY_SPIN = CUSTOM_SKY.slider("spin", "Slow movement", 0, 20, 1, 3, v -> v == 0 ? "Off" : v * 2 + "\u00B0/min")
			.visibleIf(() -> SKY_SCENE.get() > 0);
	public static final Setting SKY_END = CUSTOM_SKY.toggle("end", "Also in the End", false);
	public static final Setting SKY_FOG = CUSTOM_SKY.toggle("fog", "Tint fog and horizon too", true);
	public static final Setting SKY_CLOUDS = CUSTOM_SKY.toggle("clouds", "Tint clouds", true);
	public static final Setting SKY_SUN = CUSTOM_SKY.toggle("sun", "Show the sun", true);
	public static final Setting SKY_MOON = CUSTOM_SKY.toggle("moon", "Show the moon", true);
	public static final Setting SKY_DAY = CUSTOM_SKY.color("day", "Day sky", 0x5AA0FF).visibleIf(() -> SKY_SCENE.get() == 0 && SKY_PRESET.get() == 0);
	public static final Setting SKY_NIGHT = CUSTOM_SKY.color("night", "Night sky", 0x070B1C).visibleIf(() -> SKY_SCENE.get() == 0 && SKY_PRESET.get() == 0);
	public static final Setting SKY_SUNSET = CUSTOM_SKY.color("sunset", "Sunrise / sunset", 0xFF8A4C).visibleIf(() -> SKY_SCENE.get() == 0 && SKY_PRESET.get() == 0);
	public static final Setting SKY_HAZE = CUSTOM_SKY.slider("haze", "Horizon haze", 0, 90, 5, 55, Setting.PCT).visibleIf(() -> SKY_SCENE.get() == 0 && SKY_PRESET.get() == 0);
	public static final Setting SKY_STARS = CUSTOM_SKY.slider("stars", "Stars", 0, 300, 10, 150, Setting.PCT).visibleIf(() -> SKY_SCENE.get() == 0 && SKY_PRESET.get() == 0);

	// ===================== Custom Inventory =====================
	public static final ClientModule CUSTOM_INV = new ClientModule(
			"custom_inventory", "Custom Inventory", "A new look for your inventory, chests, furnaces, the hotbar and the buttons in the pause menu - pick a theme or mix your own colours. Works on top of every texture pack.",
			false, ClientModule.none())
			.withStatus(CustomInventory::status);
	public static final Setting CI_THEME = CUSTOM_INV.choice("theme", "Theme", 1, CustomInventory.NAMES);
	public static final Setting CI_OPACITY = CUSTOM_INV.slider("opacity", "Opacity", 40, 100, 5, 100, Setting.PCT);
	public static final Setting CI_HOTBAR = CUSTOM_INV.toggle("hotbar", "Hotbar too", true);
	public static final Setting CI_BUTTONS = CUSTOM_INV.toggle("buttons", "Buttons too (pause menu, settings ...)", true);
	public static final Setting CI_BG = CUSTOM_INV.color("background", "Background", 0x1E2431).visibleIf(() -> CI_THEME.get() == 0);
	public static final Setting CI_SLOT = CUSTOM_INV.color("slot", "Slots", 0x141922).visibleIf(() -> CI_THEME.get() == 0);
	public static final Setting CI_ACCENT = CUSTOM_INV.color("accent", "Accent (selected slot, hovered button)", 0x3D8BFF).visibleIf(() -> CI_THEME.get() == 0);
	public static final Setting CI_APPLY = CUSTOM_INV.button("Apply", "Apply now", CustomInventory::applyNow);

	// ===================== Clips =====================
	public static final ClientModule CLIPS = new ClientModule(
			"clips", "Clips", "Keeps the last moments of your game ready all the time. Press the clip key and the last 5 seconds to 5 minutes are saved with game sound and voice chat - watch and edit them in the JenoXx Launcher under Clips.",
			true, ClientModule.none());
	public static final Setting CLIP_KEY = CLIPS.keyBind("key_save", "Save clip", Clips::save)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_F8));
	public static final Setting CLIP_LENGTH = CLIPS.slider("length", "Clip length", 5, 300, 5, 30, Clips::fmtLength);
	public static final Setting CLIP_QUALITY = CLIPS.choice("quality", "Resolution", 1, "480p (light)", "720p", "1080p (sharp)");
	public static final Setting CLIP_FPS = CLIPS.choice("fps", "Frame rate", 1, "20 FPS", "30 FPS", "60 FPS");
	public static final Setting CLIP_SOUND = CLIPS.toggle("sound", "Game sound in clips", true);
	public static final Setting CLIP_VOICE = CLIPS.choice("voice", "Simple Voice Chat in clips", 0, "Everyone", "Only me", "Only others", "Off");
	public static final Setting CLIP_VOICE_VOL = CLIPS.slider("voice_volume", "Voice volume in clips", 20, 200, 10, 100, v -> v + "%").visibleIf(() -> CLIP_VOICE.get() != 3);

	public static final Setting CLIP_MESSAGE = CLIPS.toggle("message", "Show messages above the hotbar", true);

	// ===================== HD Screenshots =====================
	public static final ClientModule HD_SHOTS = new ClientModule(
			"hd_screenshots", "HD Screenshots", "F2 takes the world in 2x to 4x your screen resolution - razor sharp pictures of the world (without HUD and hand). MCStory uploads keep much more detail too.",
			false, ClientModule.none());
	public static final Setting HD_SCALE = HD_SHOTS.slider("scale", "Resolution", 2, 4, 1, 2, v -> v + "x screen");

	public static final Setting HD_SHIFT = HD_SHOTS.toggle("shift", "Only with Shift + F2 (F2 alone stays normal)", false);
	public static final Setting HD_SOUND = HD_SHOTS.toggle("sound", "Camera sound", true);

	// ===================== Cloud Sync =====================
	public static final ClientModule CLOUD_SYNC = new ClientModule(
			"cloud_sync", "Cloud Sync", "Your profiles, mods, resource packs, shaders and settings follow your Minecraft account to every PC with the JenoXx Launcher. Changes upload when you close the game.",
			true, ClientModule.none())
			.withStatus(CloudSync::status);

	// ===================== Chest Item Search =====================
	public static final ClientModule CHEST_SEARCH = new ClientModule(
			"chest_search", "Item Radar", "Find items: chests, barrels and shulkers nearby that hold them get marked with brackets and a light beam.",
			false, ClientModule.none())
			.withStatus(ChestSearch::status);
	public static final Setting CS_ITEMS = CHEST_SEARCH.text("items", "Items to find", "diamond").maxLength(400).itemPicker(true);
	public static final Setting CS_ADD = CHEST_SEARCH.button("Item in your hand", "Add / remove", ChestSearch::toggleHeld);
	public static final Setting CS_EXACT = CHEST_SEARCH.toggle("exact", "Exact names only (diamond = not diamond sword)", false);
	public static final Setting CS_RANGE = CHEST_SEARCH.slider("range", "Range", 8, 96, 4, 32, v -> v + " blocks");
	public static final Setting CS_COLOR = CHEST_SEARCH.color("color", "Colour", 0x3DFF6E);
	public static final Setting CS_SHULKER = CHEST_SEARCH.toggle("in_shulkers", "Also look inside shulker boxes and bundles in chests", true);
	public static final Setting CS_H_SERVER = CHEST_SEARCH.header("On servers");
	public static final Setting CS_INFO = CHEST_SEARCH.header("Servers do not send chest contents: open a chest once and it is remembered.");
	public static final Setting CS_FORGET = CHEST_SEARCH.button("Remembered chests", "Forget all", ChestSearch::forget);

	// ===================== Quiet Zones =====================
	public static final ClientModule SOUND_MUFFLER = new ClientModule(
			"sound_muffler", "Sound Muffler", "Mute chosen mobs and sounds, in an area (e.g. your farm) or everywhere.",
			false, ClientModule.none())
			.withStatus(SoundMuffler::status);
	public static final Setting SM_EDIT = SOUND_MUFFLER.button("Areas and sounds", "Open", SoundMufflerScreen::open);
	public static final Setting SM_KEY = SOUND_MUFFLER.keyBind("key_menu", "Open the Sound Muffler", SoundMufflerScreen::open);
	public static final Setting SM_SHOW = SOUND_MUFFLER.toggle("show", "Show areas in the world", true);
	public static final Setting SM_DATA = SOUND_MUFFLER.data("zones", "");

	// ===================== Hotwire =====================
	public static final ClientModule HOTWIRE = new ClientModule(
			"hotwire", "Hotwire", "Add mods, resource packs and shaders from Modrinth while you play. Packs start right away, mods as soon as you rejoin your world.",
			false, ClientModule.none()).withAction(HotwireScreen::open)
			.withStatus(Hotwire::status);
	public static final Setting HW_OPEN = HOTWIRE.button("Add mods", "Open", HotwireScreen::open);
	public static final Setting HW_KEY = HOTWIRE.keyBind("key_menu", "Open Hotwire", HotwireScreen::open);
	public static final Setting HW_LIVE = HOTWIRE.toggle("live", "Start mods right away if possible", true);
	public static final Setting HW_PACKS = HOTWIRE.toggle("packs", "Turn on new packs and shaders right away", true);

	// ===================== Skill Trainer =====================
	public static final ClientModule SKILLS = new ClientModule(
			"skill_trainer", "Skill Trainer", "Learn stun slams, spear swaps, bridging, jumps and more: watch it in slow motion, then practise it in the game.",
			false, ClientModule.none());
	public static final Setting SK_OPEN = SKILLS.button("Lessons", "Open", SkillScreen::open);
	public static final Setting SK_KEY = SKILLS.keyBind("open_key", "Hotkey: open", SkillScreen::open);
	public static final Setting SK_STOP = SKILLS.keyBind("stop_key", "Hotkey: stop practising", SkillPractice::stop);
	public static final Setting SK_DONE = SKILLS.data("done", "");
	public static final HudSettings SK_HUD = HudSettings.attach(
			SKILLS, HudSettings.TOP_CENTER, 0, 48, true).own();

	// ===================== Mini Games =====================
	public static final ClientModule GAMES = new ClientModule(
			"mini_games", "Mini Games", "Chess, Connect Four, Memory and more with other JenoXx players: open the chat, click on a player and pick Games.",
			true, ClientModule.none());
	public static final Setting MG_OPEN = GAMES.button("Play against the computer", "Open", GamePickScreen::open);
	public static final Setting MG_KEY = GAMES.keyBind("open_key", "Hotkey: open", GamePickScreen::open);
	public static final Setting MG_LEVEL = GAMES.choice("level", "Computer", 1, "Easy", "Normal", "Hard");
	public static final Setting MG_INVITES = GAMES.toggle("invites", "Others can invite me to play", true);
	public static final Setting MG_SOUND = GAMES.toggle("sound", "Sounds", true);

	// ===================== Kill Chime =====================
	public static final ClientModule KILL_SOUND = new ClientModule(
			"kill_sound", "Kill Chime", "A short chime when you take someone out.", false, ClientModule.none());
	public static final Setting KS_SOUND = KILL_SOUND.slider("sound", "Sound", 0, KillSound.SOUNDS.length - 1, 1, 0,
			v -> KillSound.SOUNDS[Math.max(0, Math.min(KillSound.SOUNDS.length - 1, v))].name());
	public static final Setting KS_PICK = KILL_SOUND.button("All sounds", "Choose & listen...", KillSoundScreen::open);
	public static final Setting KS_TEST = KILL_SOUND.button("Selected sound", "Play", KillSound::test);
	public static final Setting KS_VOLUME = KILL_SOUND.slider("volume", "Volume", 5, 100, 5, 80, Setting.PCT);
	public static final Setting KS_PITCH = KILL_SOUND.slider("pitch", "Pitch", 50, 200, 5, 100, Setting.PCT);
	public static final Setting KS_WHO = KILL_SOUND.choice("who", "Play for", 0, "Only my kills", "My kills + kills near me");
	public static final Setting KS_RANGE = KILL_SOUND.slider("range", "Near me = within", 4, 64, 2, 16, v -> v + " blocks")
			.visibleIf(() -> KS_WHO.get() == 1);
	public static final Setting KS_MOBS = KILL_SOUND.toggle("mobs", "Also for mobs (not only players)", false);
	public static final Setting KS_CUSTOM = KILL_SOUND.text("custom", "Own sound id (resource packs, optional)", "").maxLength(120);

	public static final Setting KS_STREAK = KILL_SOUND.toggle("streak", "Higher sound for several kills in a row", true);
	public static final Setting KS_STREAK_TIME = KILL_SOUND.slider("streak_time", "In a row = within", 3, 60, 1, 15, v -> v + " s").visibleIf(() -> KS_STREAK.bool());

	// ===================== Calculator =====================
	public static final ClientModule CALCULATOR = new ClientModule(
			"calculator", "Calculator", "A pocket calculator - as a window and as a HUD you can click while the chat is open.",
			false, ClientModule.none());
	public static final Setting CALC_OPEN = CALCULATOR.button("Calculator window", "Open", CalculatorScreen::open);
	public static final Setting CALC_KEY = CALCULATOR.keyBind("key_open", "Open the calculator window", CalculatorScreen::open);
	public static final Setting CALC_SHOW_HUD = CALCULATOR.toggle("hud", "Show as HUD (click it with the chat open)", true);
	public static final HudSettings CALC_HUD = HudSettings.attach(CALCULATOR, HudSettings.BOTTOM_RIGHT, 4, 40, false);

	// ===================== Toggle Sneak / Sprint =====================
	public static final ClientModule TOGGLE_SNEAK = new ClientModule(
			"toggle_sneak", "Toggle Sneak / Sprint",
			"Press once to sneak or sprint - no need to hold the key.", false, ClientModule.none());
	public static final Setting TS_SNEAK = TOGGLE_SNEAK.toggle("toggle_sneak", "Toggle sneak", true);
	public static final Setting TS_SPRINT = TOGGLE_SNEAK.toggle("toggle_sprint", "Toggle sprint", true);
	public static final Setting TS_SPRINT_MODE = TOGGLE_SNEAK.choice("sprint_mode", "Sprint mode", 0,
			"Toggle with sprint key", "Always sprint while moving forward")
			.visibleIf(() -> TS_SPRINT.bool());
	public static final Setting TS_STATUS = TOGGLE_SNEAK.toggle("status", "Show status on screen", true);
	public static final Setting TS_STYLE = TOGGLE_SNEAK.choice("status_style", "Status style", 0,
			"Sneaking (Toggled)", "[Sneaking]", "Icon letters (S / R)")
			.visibleIf(() -> TS_STATUS.bool());
	public static final Setting TS_FLY = TOGGLE_SNEAK.toggle("not_flying", "No toggle while flying", true);
	public static final Setting TS_CONTAINER = TOGGLE_SNEAK.toggle("off_in_menus", "Turn sneak off when I open a chest or menu", false).visibleIf(() -> TS_SNEAK.bool());
	public static final Setting TS_COLOR = TOGGLE_SNEAK.color("status_color", "Colour while toggled on", 0xFFFFFF).visibleIf(() -> TS_STATUS.bool());
	public static final HudSettings TS_HUD = HudSettings.attach(
			TOGGLE_SNEAK, HudSettings.BOTTOM_LEFT, 4, 44, true);

	// ===================== Connected Textures =====================
	public static final ClientModule CONNECTED = new ClientModule(
			"connected_textures", "Connected Textures", "Glass without frames between the blocks and grass down to the ground. Works with every texture pack.",
			false, ClientModule.none());
	public static final Setting CT_GLASS = CONNECTED.toggle("glass", "Connect glass and glass panes", true);
	public static final Setting CT_GRASS = CONNECTED.choice("grass", "Better grass", 1, "Off", "Where it connects", "On every side");
	public static final Setting CT_METAL = CONNECTED.toggle("metal", "Connect iron, gold, diamond and other ore blocks", false);

	// ===================== Motion Blur =====================
	public static final ClientModule MOTION_BLUR = new ClientModule(
			"motion_blur", "Motion Blur", "Smooth motion trails when you move or turn.", false, ClientModule.none())
			.needsHook(() -> Hooks.motionBlur, "join a world");
	public static final Setting MB_STRENGTH = MOTION_BLUR.slider(
			"strength", "Strength", 5, 90, 5, 40, Setting.PCT);
	public static final Setting MB_TURN_ONLY = MOTION_BLUR.toggle(
			"turn_only", "Only blur while turning the camera", false);
	public static final Setting MB_MIN_FPS = MOTION_BLUR.slider(
			"min_fps", "Pause below FPS", 0, 60, 5, 20, v -> v == 0 ? "Never" : v + " FPS");
	public static final Setting MB_ZOOM = MOTION_BLUR.toggle("not_zoom", "Pause while zooming", false);

	public static final Setting MB_FIRST = MOTION_BLUR.toggle("first_person", "Only in first person", false);

	// ===================== Item Physics =====================
	public static final ClientModule ITEM_PHYSICS = new ClientModule(
			"item_physics", "Item Physics", "Items lie flat on the ground and tumble when dropped.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.itemPhysics, "look at a dropped item");
	public static final Setting IP_FLAT = ITEM_PHYSICS.toggle("flat", "Items lie flat on the ground", true);
	public static final Setting IP_BLOCKS = ITEM_PHYSICS.toggle("blocks_sit", "Blocks sit on the ground (no hovering)", true);
	public static final Setting IP_TUMBLE = ITEM_PHYSICS.toggle("tumble", "Tumble while falling / flying", true);
	public static final Setting IP_TUMBLE_SPEED = ITEM_PHYSICS.slider(
			"tumble_speed", "Tumble speed", 20, 300, 10, 100, Setting.PCT).visibleIf(() -> IP_TUMBLE.bool());
	public static final Setting IP_RANDOM = ITEM_PHYSICS.toggle("random_angle", "Random angle on the ground", true);
	public static final Setting IP_WATER = ITEM_PHYSICS.toggle("water_flat", "Items float flat in water", true);

	// ===================== Hitbox =====================
	public static final ClientModule HITBOX = new ClientModule(
			"hitbox", "Hitbox", "Shows entity hitboxes - like F3+B, but configurable.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.hitbox, "join a world");
	public static final Setting HB_HEADER_WHO = HITBOX.header("Which entities");
	public static final Setting HB_PLAYERS = HITBOX.toggle("players", "Players", true);
	public static final Setting HB_HOSTILE = HITBOX.toggle("hostile", "Hostile mobs", true);
	public static final Setting HB_PASSIVE = HITBOX.toggle("passive", "Passive mobs / animals", true);
	public static final Setting HB_ITEMS = HITBOX.toggle("items", "Items and XP orbs", false);
	public static final Setting HB_PROJECTILES = HITBOX.toggle("projectiles", "Projectiles", true);
	public static final Setting HB_OTHER = HITBOX.toggle("other", "Everything else (boats, armor stands...)", false);
	public static final Setting HB_SELF = HITBOX.toggle("self", "My own hitbox (3rd person)", false);
	public static final Setting HB_RANGE = HITBOX.slider("range_v2", "Max distance", 0, 512, 16, 0, v -> v == 0 ? "Unlimited" : v + " blocks");
	public static final Setting HB_HIDE_VANILLA = HITBOX.toggle("hide_vanilla", "Replace the vanilla hitboxes (F3+B)", true);
	public static final Setting HB_HEADER_LOOK = HITBOX.header("Look");
	public static final Setting HB_STYLE = HITBOX.choice("style", "Style", 0, "Outline", "Filled", "Outline + filled");
	public static final Setting HB_COLOR_MODE = HITBOX.choice("color_mode", "Colors", 0, "By entity type", "One color");
	public static final Setting HB_COLOR = HITBOX.color("colour", "Colour", 0x5599FF)
			.visibleIf(() -> HB_COLOR_MODE.get() == 1);
	public static final Setting HB_PLAYER_COLOR = HITBOX.color("player_colour", "Player colour", 0x4DA6FF)
			.visibleIf(() -> HB_COLOR_MODE.get() == 0);
	public static final Setting HB_ALPHA = HITBOX.slider("opacity", "Opacity", 20, 100, 5, 90, Setting.PCT);
	public static final Setting HB_FILL_ALPHA = HITBOX.slider("fill_opacity", "Fill opacity", 5, 60, 5, 20, Setting.PCT)
			.visibleIf(() -> HB_STYLE.get() != 0);
	public static final Setting HB_TARGET = HITBOX.toggle("highlight", "Highlight the entity you aim at", true);
	public static final Setting HB_TARGET_COLOR = HITBOX.color("highlight_colour", "Highlight colour", 0xFFFFFF)
			.visibleIf(() -> HB_TARGET.bool());
	public static final Setting HB_EYE = HITBOX.toggle("eye_line", "Eye height line", false);
	public static final Setting HB_LOOK = HITBOX.toggle("look_line", "Look direction line", false);
	public static final Setting HB_H_TEAMS = HITBOX.header("Teams");
	public static final Setting HB_TEAMS_ON = HITBOX.toggle("teams", "Team colours (players in a team get its colour)", true);
	public static final Setting HB_TEAMS_EDIT = HITBOX.button("Teams", "Edit teams...", HitboxTeamsScreen::open)
			.visibleIf(() -> HB_TEAMS_ON.bool());
	public static final Setting HB_TEAMS = HITBOX.data("team_list", "").maxLength(20000);

	// ===================== Light Overlay =====================
	public static final ClientModule LIGHT_OVERLAY = new ClientModule(
			"light_overlay", "Light Overlay",
			"Green: no monster spawn. Red: monsters can spawn.", false,
			ClientModule.keyboard(GLFW.GLFW_KEY_F7))
			.needsHook(() -> LightOverlay.ran, "join a world");
	public static final Setting LO_RADIUS = LIGHT_OVERLAY.slider("radius", "Radius", 3, 16, 1, 8, v -> v + " blocks");
	public static final Setting LO_HEIGHT = LIGHT_OVERLAY.slider("height", "Height range", 1, 6, 1, 3, v -> "+/- " + v);
	public static final Setting LO_STYLE = LIGHT_OVERLAY.choice("style", "Style", 0, "Cross (X)", "Filled", "Cross + filled");
	public static final Setting LO_ALPHA = LIGHT_OVERLAY.slider("opacity", "Opacity", 20, 100, 5, 70, Setting.PCT);
	public static final Setting LO_NIGHT = LIGHT_OVERLAY.toggle("night", "Yellow: spawn possible at night", true);
	public static final Setting LO_COLORS = LIGHT_OVERLAY.choice("colors", "Colors", 0,
			"Green / red", "Blue / orange (colorblind friendly)");
	public static final Setting LO_UPDATE = LIGHT_OVERLAY.slider("update", "Update every", 2, 20, 1, 5, v -> v + " ticks");

	// ===================== No Hurtcam =====================
	public static final ClientModule NO_HURTCAM = new ClientModule(
			"no_hurtcam", "No Hurtcam", "Reduces or removes the camera shake when you take damage.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.hurtcam, "take damage once");
	public static final Setting NH_STRENGTH = NO_HURTCAM.slider("strength", "Shake strength", 0, 100, 5, 0,
			v -> v == 0 ? "None" : v + "%");
	public static final Setting NH_DEATH = NO_HURTCAM.toggle("death_tilt", "Remove the tilt when you die", false);

	public static final Setting NH_LOW = NO_HURTCAM.slider("low_health", "Full shake when I have less than", 0, 10, 1, 0,
			v -> v == 0 ? "Never" : v + (v == 1 ? " heart" : " hearts"));

	// ===================== Saturation =====================
	public static final ClientModule SATURATION = new ClientModule(
			"saturation", "Saturation", "Shows your saturation as a golden outline on the hunger bar.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.saturation, "join a world");
	public static final Setting SAT_STYLE = SATURATION.choice("style_v2", "Style", 0, "Golden outline", "Thin bar").visibleIf(() -> !PartnerMods.APPLESKIN);
	public static final Setting SAT_COLOR = SATURATION.color("colour_v2", "Colour", 0xFFC433).visibleIf(() -> !PartnerMods.APPLESKIN);
	public static final Setting SAT_OPACITY = SATURATION.slider("opacity_v2", "Opacity", 20, 100, 5, 100, Setting.PCT).visibleIf(() -> !PartnerMods.APPLESKIN);
	public static final Setting SAT_PREVIEW = SATURATION.toggle("preview", "Preview when holding food", true);
	public static final Setting SAT_VALUE = SATURATION.toggle("value", "Show the number next to the bar", false);
	public static final Setting SAT_HIDE_ZERO = SATURATION.toggle("hide_empty", "Hide when saturation is 0", true).visibleIf(() -> !PartnerMods.APPLESKIN);

	public static final Setting SAT_TOOLTIP = SATURATION.choice("tooltip", "Food values in the item tooltip", 1, "Off", "Always", "While holding Shift").visibleIf(() -> PartnerMods.APPLESKIN);
	public static final Setting SAT_OFFHAND = SATURATION.toggle("offhand", "Preview for food in the off hand", true).visibleIf(() -> PartnerMods.APPLESKIN && SAT_PREVIEW.bool());
	public static final Setting SAT_HEALTH = SATURATION.toggle("health", "Show how much health the food gives", true).visibleIf(() -> PartnerMods.APPLESKIN);
	public static final Setting SAT_EXHAUSTION = SATURATION.toggle("exhaustion", "Show exhaustion behind the hunger bar", true).visibleIf(() -> PartnerMods.APPLESKIN);
	public static final Setting SAT_FLASH = SATURATION.slider("flash", "Strength of the preview", 20, 100, 5, 65, Setting.PCT).visibleIf(() -> PartnerMods.APPLESKIN);
	public static final Setting SAT_LINKED = SATURATION.data("linked", "");

	// ===================== Block Overlay =====================
	public static final ClientModule BLOCK_OVERLAY = new ClientModule(
			"block_overlay", "Block Overlay", "Customizes the outline and overlay of the block you look at.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.blockOverlay, "look at a block");
	public static final Setting BO_H_OUTLINE = BLOCK_OVERLAY.header("Outline");
	public static final Setting BO_OUTLINE = BLOCK_OVERLAY.toggle("outline", "Show outline", true);
	public static final Setting BO_OUTLINE_COLOR = BLOCK_OVERLAY.color("outline_colour", "Outline colour", 0xFFFFFF)
			.visibleIf(() -> BO_OUTLINE.bool());
	public static final Setting BO_OUTLINE_ALPHA = BLOCK_OVERLAY.slider("outline_opacity", "Outline opacity", 10, 100, 5, 90, Setting.PCT)
			.visibleIf(() -> BO_OUTLINE.bool());
	public static final Setting BO_WIDTH = BLOCK_OVERLAY.slider("outline_width", "Outline thickness", 1, 10, 1, 2, Setting.PX)
			.visibleIf(() -> BO_OUTLINE.bool());
	public static final Setting BO_H_FILL = BLOCK_OVERLAY.header("Overlay");
	public static final Setting BO_FILL = BLOCK_OVERLAY.toggle("fill", "Show overlay", true);
	public static final Setting BO_FILL_COLOR = BLOCK_OVERLAY.color("overlay_colour", "Overlay colour", 0x5AB4FF)
			.visibleIf(() -> BO_FILL.bool());
	public static final Setting BO_FILL_ALPHA = BLOCK_OVERLAY.slider("overlay_opacity", "Overlay opacity", 5, 80, 5, 25, Setting.PCT)
			.visibleIf(() -> BO_FILL.bool());
	public static final Setting BO_FACE = BLOCK_OVERLAY.toggle("face_only", "Only the side you look at", false)
			.visibleIf(() -> BO_FILL.bool());
	public static final Setting BO_PULSE = BLOCK_OVERLAY.toggle("pulse", "Pulse animation", false)
			.visibleIf(() -> BO_FILL.bool());


	// ===================== Scoreboard =====================
	public static final ClientModule SCOREBOARD = new ClientModule(
			"scoreboard", "Scoreboard", "Move and restyle the sidebar scoreboard.", false, ClientModule.none())
			.needsHook(() -> Hooks.scoreboard, "join a world with a scoreboard");
	public static final Setting SB_NUMBERS = SCOREBOARD.toggle("numbers", "Show the red numbers", true);
	public static final Setting SB_TITLE = SCOREBOARD.toggle("title", "Show the title", true);
	public static final Setting SB_TITLE_BG = SCOREBOARD.toggle("title_bg", "Darker title row", true)
			.visibleIf(() -> SB_TITLE.bool());
	public static final Setting SB_SHADOW = SCOREBOARD.toggle("text_shadow", "Text shadow", false);
	public static final Setting SB_HIDE = SCOREBOARD.toggle("hide", "Hide the scoreboard completely", false);
	public static final Setting SB_MAX = SCOREBOARD.slider("max", "Max lines", 1, 15, 1, 15, v -> String.valueOf(v));
	public static final Setting SB_LINE = SCOREBOARD.slider("line", "Space between lines", 0, 6, 1, 0, Setting.PX);
	public static final Setting SB_NUM_COLOR = SCOREBOARD.color("number_color", "Colour of the numbers", 0xFF5555).visibleIf(() -> SB_NUMBERS.bool());
	public static final Setting SB_KEY = SCOREBOARD.keyBind("hide_key", "Hide / show the scoreboard", () -> { Settings.SB_HIDE.set(Settings.SB_HIDE.bool() ? 0 : 1); save(); });
	public static final HudSettings SB_HUD = HudSettings.attach(SCOREBOARD, HudSettings.TOP_RIGHT, 2, 90, false);

	// ===================== CPS =====================
	public static final ClientModule CPS = new ClientModule(
			"cps", "CPS", "Shows your clicks per second.", false, ClientModule.none())
			.needsHook(() -> Hooks.clicks, "click once in a world");
	public static final Setting CPS_MODE = CPS.choice("show", "Show", 0, "Left | Right", "Left", "Right", "Both added");
	public static final Setting CPS_LABEL = CPS.toggle("label", "Show \"CPS\"", true);
	public static final Setting CPS_BEST = CPS.toggle("best", "Also show my record", false);
	public static final Setting CPS_FAST = CPS.slider("fast", "Colour from", 0, 20, 1, 0, v -> v == 0 ? "Off" : v + " CPS");
	public static final Setting CPS_FAST_COLOR = CPS.color("fast_color", "Colour for fast clicking", 0xFFD166).visibleIf(() -> CPS_FAST.get() > 0);
	public static final HudSettings CPS_HUD = HudSettings.attach(CPS, HudSettings.TOP_LEFT, 4, 58, true);

	// ===================== Mouse Tracker =====================
	public static final ClientModule MOUSE_TRACKER = new ClientModule(
			"mouse_tracker", "Mouse Tracker", "Shows how you move your mouse and which buttons you press.", false, ClientModule.none());
	public static final Setting MT_STYLE = MOUSE_TRACKER.choice("design", "Design", 0, "Pad", "Mouse", "Only the trail", "Joystick").pictures();
	public static final Setting MT_SIZE = MOUSE_TRACKER.slider("size", "Size", 30, 120, 2, 56, Setting.PX);
	public static final Setting MT_SENS = MOUSE_TRACKER.slider("strength", "How far it moves", 20, 300, 10, 100, Setting.PCT);
	public static final Setting MT_BACK = MOUSE_TRACKER.slider("back", "Back to the middle", 10, 200, 10, 80, v -> v < 50 ? "Slow" : v < 120 ? "Normal" : "Fast")
			.visibleIf(() -> MT_STYLE.get() != 2);
	public static final Setting MT_TRAIL = MOUSE_TRACKER.slider("trail", "Trail", 0, 1200, 50, 450, v -> v == 0 ? "Off" : v + " ms");
	public static final Setting MT_COLOR = MOUSE_TRACKER.color("colour", "Colour", 0x4FA8FF).visibleIf(() -> !Settings.MT_RAINBOW.bool());
	public static final Setting MT_RAINBOW = MOUSE_TRACKER.toggle("rainbow", "Rainbow", false);
	public static final Setting MT_KEYS = MOUSE_TRACKER.toggle("buttons", "Show mouse buttons", true).visibleIf(() -> MT_STYLE.get() != 1);
	public static final Setting MT_SPEED = MOUSE_TRACKER.toggle("speed", "Show speed", false);
	public static final HudSettings MT_HUD = HudSettings.attach(MOUSE_TRACKER, HudSettings.TOP_LEFT, 84, 70, false);

	// ===================== No Fog =====================
	public static final ClientModule NO_FOG = new ClientModule(
			"no_fog", "No Fog", "Removes the fog for a clear view.", false, ClientModule.none())
			.needsHook(() -> Hooks.fog, "join a world");
	public static final Setting NF_AMOUNT = NO_FOG.slider("amount", "Distance fog", 0, 100, 5, 0,
			v -> v == 0 ? "None" : v == 100 ? "Normal" : v + "%");
	public static final Setting NF_SKY = NO_FOG.toggle("sky", "Also remove the sky fog", false);
	public static final Setting NF_WATER = NO_FOG.toggle("water", "Under water", false);
	public static final Setting NF_LAVA = NO_FOG.toggle("lava", "In lava", false);
	public static final Setting NF_SNOW = NO_FOG.toggle("snow", "In powder snow", false);
	public static final Setting NF_EFFECTS = NO_FOG.toggle("effects", "Blindness / Darkness", false);

	// ===================== Clear Water / Clear Lava =====================
	private static String fluidView(int v) {
		return v >= ClearFluids.FREE ? "Everything" : v + " blocks";
	}

	public static final ClientModule CLEAR_WATER = new ClientModule(
			"clear_water", "Clear Water", "See through water from above and under water.", false, ClientModule.none())
			.needsHook(() -> Hooks.fluids, "restart Minecraft");
	public static final Setting CW_INSIDE = CLEAR_WATER.toggle("inside", "Clear when you are in it", true);
	public static final Setting CW_ABOVE = CLEAR_WATER.toggle("above", "Clear from above", false);
	public static final Setting CW_SURFACE = CLEAR_WATER.slider("surface", "Water surface", 5, 100, 5, 35, v -> v >= 100 ? "Normal" : v + "%").visibleIf(() -> CW_INSIDE.bool() || CW_ABOVE.bool());
	public static final Setting CW_VIEW = CLEAR_WATER.slider("view", "View distance", 16, ClearFluids.FREE, 8, ClearFluids.FREE, Settings::fluidView).visibleIf(() -> CW_INSIDE.bool());
	public static final Setting CW_OVERLAY = CLEAR_WATER.toggle("overlay", "Remove the blue layer under water", true).visibleIf(() -> CW_INSIDE.bool());
	public static final Setting CW_EYES = CLEAR_WATER.toggle("eyes", "See clearly at once", true).visibleIf(() -> CW_INSIDE.bool());
	public static final Setting CW_TINT = CLEAR_WATER.toggle("tint", "Own water colour", false);
	public static final Setting CW_COLOR = CLEAR_WATER.color("color", "Water colour", 0x3FC8E4).visibleIf(() -> CW_TINT.bool());
	public static final ClientModule CLEAR_LAVA = new ClientModule(
			"clear_lava", "Clear Lava", "See through lava from above and inside it.", false, ClientModule.none())
			.needsHook(() -> Hooks.fluids, "restart Minecraft");
	public static final Setting CL_INSIDE = CLEAR_LAVA.toggle("inside", "Clear when you are in it", true);
	public static final Setting CL_ABOVE = CLEAR_LAVA.toggle("above", "Clear from above", false);
	public static final Setting CL_SURFACE = CLEAR_LAVA.slider("surface", "Lava surface", 5, 100, 5, 45, v -> v >= 100 ? "Normal" : v + "%").visibleIf(() -> CL_INSIDE.bool() || CL_ABOVE.bool());
	public static final Setting CL_VIEW = CLEAR_LAVA.slider("view", "View distance", 8, ClearFluids.FREE, 8, 64, Settings::fluidView).visibleIf(() -> CL_INSIDE.bool());
	public static final Setting CL_FIRE = CLEAR_LAVA.toggle("fire", "Hide the fire on screen in lava", true).visibleIf(() -> CL_INSIDE.bool());

	// ===================== Crosshair =====================
	public static final ClientModule CROSSHAIR = new ClientModule(
			"crosshair", "Crosshair", "Your own crosshair: presets or draw one yourself.", false, ClientModule.none())
			.needsHook(() -> Hooks.crosshair, "join a world in first person");
	public static final Setting CH_PRESET = CROSSHAIR.choice("preset", "Style", 0,
			"Cross", "Cross + dot", "Dot", "Circle", "Circle + dot", "T-shape", "Square", "Arrow", "Custom (drawn)", "Vanilla").pictures();
	public static final Setting CH_EDIT = CROSSHAIR.button("Custom crosshair", "Draw...", CrosshairEditorScreen::open);
	public static final Setting CH_COLOR = CROSSHAIR.color("colour", "Colour", 0xFFFFFF);
	public static final Setting CH_SIZE = CROSSHAIR.slider("size", "Size", 1, 12, 1, 5, Setting.PX)
			.visibleIf(() -> CH_PRESET.get() != 8 && CH_PRESET.get() != 2 && CH_PRESET.get() != 9);
	public static final Setting CH_GAP = CROSSHAIR.slider("gap", "Gap", 0, 8, 1, 2, Setting.PX)
			.visibleIf(() -> CH_PRESET.get() <= 1 || CH_PRESET.get() == 5);
	public static final Setting CH_THICK = CROSSHAIR.slider("thickness", "Thickness", 1, 4, 1, 1, Setting.PX)
			.visibleIf(() -> CH_PRESET.get() != 8 && CH_PRESET.get() != 9);
	public static final Setting CH_OUTLINE = CROSSHAIR.toggle("outline", "Dark outline", true)
			.visibleIf(() -> CH_PRESET.get() != 9);
	public static final Setting CH_INVERT = CROSSHAIR.toggle("invert", "Invert colours (like vanilla)", false);
	public static final Setting CH_SCALE = CROSSHAIR.slider("scale", "Scale", 50, 300, 10, 100, Setting.PCT);
	public static final Setting CH_H_IND = CROSSHAIR.header("Indicator");
	public static final Setting CH_IND = CROSSHAIR.toggle("indicator", "Show when I can hit someone", true);
	public static final Setting CH_IND_STYLE = CROSSHAIR.choice("indicator_style", "Look", 0,
			"Corners", "Ring", "Hit marks", "Arrows", "Only colour", "Own shape").pictures().visibleIf(() -> CH_IND.bool());
	public static final Setting CH_IND_SHAPE = CROSSHAIR.choice("indicator_shape", "Target shape", 0,
			"X", "Corners", "Circle", "Circle + dot", "Square", "Cross + dot", "Vanilla + corners", "Custom (drawn)").pictures()
			.visibleIf(() -> CH_IND.bool() && CH_IND_STYLE.get() == CrosshairMarks.SHAPE);
	public static final Setting CH_IND_EDIT = CROSSHAIR.button("Custom target shape", "Draw...", CrosshairEditorScreen::openIndicator)
			.visibleIf(() -> CH_IND.bool() && CH_IND_STYLE.get() == CrosshairMarks.SHAPE);
	public static final Setting CH_IND_COLOR = CROSSHAIR.color("indicator_colour", "Indicator colour", 0xFF4040)
			.visibleIf(() -> CH_IND.bool());
	public static final Setting CH_IND_TINT = CROSSHAIR.toggle("indicator_tint", "Crosshair changes its colour too", true)
			.visibleIf(() -> CH_IND.bool() && CH_IND_STYLE.get() != CrosshairMarks.COLOUR);
	public static final Setting CH_IND_WHO = CROSSHAIR.choice("indicator_who", "Show for", 0, "Players and mobs", "Only players")
			.visibleIf(() -> CH_IND.bool());
	public static final Setting CH_IND_READY = CROSSHAIR.toggle("indicator_ready", "Only when my hit is fully charged", false)
			.visibleIf(() -> CH_IND.bool());
	public static final Setting CH_H_ATTACK = CROSSHAIR.header("Attack cooldown");
	public static final Setting CH_ATTACK = CROSSHAIR.toggle("attack_indicator", "Show how charged my next hit is", true);
	public static final Setting CH_ATTACK_STYLE = CROSSHAIR.choice("attack_style", "Look", 0, "Minecraft", "Bar", "Ring").pictures()
			.visibleIf(() -> CH_ATTACK.bool());
	public static final Setting CH_ATTACK_SIZE = CROSSHAIR.slider("attack_size", "Size", 25, 200, 5, 100, Setting.PCT)
			.visibleIf(() -> CH_ATTACK.bool());
	public static final Setting CH_H_MORE = CROSSHAIR.header("More");
	public static final Setting CH_THIRD = CROSSHAIR.toggle("third_person", "Show in third person", false);
	public static final Setting CH_DATA = CROSSHAIR.data("pattern", "");
	public static final Setting CH_IND_DATA = CROSSHAIR.data("indicator_pattern", "");

	// ===================== Glint Colorizer =====================
	public static final ClientModule GLINT = new ClientModule(
			"glint", "Glint Colorizer", "Colour, strength and speed of the enchantment glint.", false, ClientModule.none())
			.needsHook(() -> Hooks.glint, "look at an enchanted item");
	public static final Setting GL_COLOR = GLINT.color("item_colour", "Glint colour", 0x9B5CFF);
	public static final Setting GL_SAME = GLINT.toggle("same", "Armor uses the same colour", true);
	public static final Setting GL_ARMOR = GLINT.color("armor_colour", "Armor glint colour", 0x9B5CFF)
			.visibleIf(() -> !GL_SAME.bool());
	public static final Setting GL_STRENGTH = GLINT.slider("strength", "Strength", 0, 100, 5, 75, Setting.PCT);
	public static final Setting GL_SPEED = GLINT.slider("speed", "Speed", 0, 400, 10, 100, v -> v == 0 ? "Stopped" : v + "%");
	public static final Setting GL_SCALE = GLINT.slider("pattern", "Pattern size", 25, 400, 25, 100, Setting.PCT);
	public static final Setting GL_ARMOR_BOOST = GLINT.slider("armor_boost", "Strength on worn armor", 100, 500, 25, 300, Setting.PCT);

	// ===================== Particles =====================
	public static final ClientModule PARTICLES = new ClientModule(
			"particles", "Particles", "Every particle: on / off, amount and size.", false, ClientModule.none())
			.needsHook(() -> Hooks.particles, "see a particle");
	public static final Setting PT_AMOUNT = PARTICLES.slider("amount", "Amount (all particles)", 0, 500, 10, 100,
			v -> v == 0 ? "None" : v + "%");
	public static final Setting PT_SIZE = PARTICLES.slider("size", "Size (all particles)", 25, 300, 5, 100, Setting.PCT);
	public static final Setting PT_EDIT = PARTICLES.button("Every particle type", "Edit list...", ParticlesScreen::open);
	public static final Setting PT_H_HIT = PARTICLES.header("Hit effects");
	public static final Setting PT_CRIT = PARTICLES.toggle("always_crit", "Critical particles on every hit", false);
	public static final Setting PT_SHARP = PARTICLES.toggle("always_sharp", "Enchanted-hit particles on every hit", false);
	public static final Setting PT_HIT_MULT = PARTICLES.slider("hit_multiplier", "Hit particles", 1, 10, 1, 1, v -> v + "x");
	public static final Setting PT_H_MORE = PARTICLES.header("More");
	public static final Setting PT_OWN_POTION = PARTICLES.toggle("hide_own_potion", "Hide your own potion swirls (1st person)", false);
	public static final Setting PT_DATA = PARTICLES.data("types", "");

	// ===================== Shulker Preview =====================
	public static final ClientModule SHULKER = new ClientModule(
			"shulker_tooltip", "Shulker Preview", "Look into shulker boxes while they are in your inventory.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.shulker, "hover a shulker box in your inventory");
	public static final Setting SH_MODE = SHULKER.choice("mode", "Show", 0, "Always", "While holding Shift");
	public static final Setting SH_COLOR = SHULKER.toggle("colour", "Box colour as background", true);
	public static final Setting SH_COMPACT = SHULKER.toggle("compact", "Group the same items", false);
	public static final Setting SH_HIDE_TEXT = SHULKER.toggle("hide_text_v2", "Hide the vanilla text list", true);

	public static final Setting SH_THEME = SHULKER.choice("theme", "Look", 0, "Shulker Box Tooltip", "Like a chest").visibleIf(() -> PartnerMods.SHULKERBOX);
	public static final Setting SH_POSITION = SHULKER.choice("position", "Position", 0, "In the tooltip", "Next to it", "Above", "Below").visibleIf(() -> PartnerMods.SHULKERBOX);
	public static final Setting SH_SHORT = SHULKER.toggle("short_counts", "Short numbers (1.2k)", true).visibleIf(() -> PartnerMods.SHULKERBOX);
	public static final Setting SH_HINTS = SHULKER.toggle("hints", "Show which key does what", true).visibleIf(() -> PartnerMods.SHULKERBOX);
	public static final Setting SH_LINKED = SHULKER.data("linked", "");

	// ===================== Wavy Capes =====================
	public static final ClientModule WAVY_CAPES = new ClientModule(
			"wavy_capes", "Wavy Capes", "Capes are real cloth and wave in the wind. Off: they are stiff like in Minecraft.", false, ClientModule.none())
			.needsHook(() -> Hooks.cape, "look at a player with a cape (F5)");
	public static final Setting WC_STRENGTH = WAVY_CAPES.slider("strength", "Wave strength", 0, 200, 10, 100, Setting.PCT);
	public static final Setting WC_SPEED = WAVY_CAPES.slider("speed", "Wave speed", 20, 300, 10, 100, Setting.PCT);
	public static final Setting WC_IDLE = WAVY_CAPES.toggle("idle_wind", "Capes also wave while standing still", false);
	public static final Setting WC_PARTS = WAVY_CAPES.slider("segments", "Smoothness", 4, 16, 1, 16, v -> v + " parts");

	// ===================== 3D Skin Layers =====================
	public static final ClientModule SKIN_LAYERS = new ClientModule(
			"skin_layers", "3D Skin Layers", "The outer skin layer (hat, jacket, sleeves) becomes real 3D.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.skinLayers, "look at a player (F5)");
	public static final Setting SL_RANGE = SKIN_LAYERS.slider("range", "Max distance", 4, 64, 4, 16, v -> v + " blocks");
	public static final Setting SL_DEPTH = SKIN_LAYERS.slider("thickness", "Thickness", 50, 150, 10, 100, Setting.PCT);
	public static final Setting SL_H_PARTS = SKIN_LAYERS.header("Parts");
	public static final Setting SL_HEAD = SKIN_LAYERS.toggle("head", "Hat", true);
	public static final Setting SL_BODY = SKIN_LAYERS.toggle("body", "Jacket", true);
	public static final Setting SL_ARMS = SKIN_LAYERS.toggle("arms", "Sleeves", true);
	public static final Setting SL_LEGS = SKIN_LAYERS.toggle("legs", "Pants", true);
	public static final Setting SL_FIRST_PERSON = SKIN_LAYERS.toggle("first_person", "Sleeves in first person (your hand)", true)
			.visibleIf(() -> SL_ARMS.bool());

	// ===================== Inventory =====================
	public static final ClientModule INVENTORY = new ClientModule(
			"inventory", "Inventory", "Search in inventories, an inventory HUD and locked slots.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.inventory, "open your inventory");
	public static final Setting INV_H_SEARCH = INVENTORY.header("Search");
	public static final Setting INV_SEARCH = INVENTORY.toggle("search", "Search bar under inventories and chests", true);
	public static final Setting INV_KEEP = INVENTORY.toggle("keep", "Keep the search text", false)
			.visibleIf(() -> INV_SEARCH.bool());
	public static final Setting INV_DIM = INVENTORY.slider("dim", "Darken other items", 30, 95, 5, 75, Setting.PCT)
			.visibleIf(() -> INV_SEARCH.bool());
	public static final Setting INV_H_LOCK = INVENTORY.header("Lock slots");
	public static final Setting INV_LOCK = INVENTORY.toggle("lock", "Lock slots (no dropping or moving)", true);
	public static final Setting INV_LOCK_KEY = INVENTORY.keyBind("lock_key", "Lock key (press over a slot)", null)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_L)).visibleIf(() -> INV_LOCK.bool());
	public static final Setting INV_LOCK_CLEAR = INVENTORY.button("Locked slots", "Unlock all", InventoryTools::unlockAll)
			.visibleIf(() -> INV_LOCK.bool());
	public static final Setting INV_LOCKED = INVENTORY.data("locked", "");
	public static final Setting INV_H_HUD = INVENTORY.header("Inventory HUD");
	public static final Setting INV_HUD = INVENTORY.toggle("hud", "Show your inventory on screen", false);
	public static final Setting INV_HUD_HOTBAR = INVENTORY.toggle("hud_hotbar", "Include the hotbar", false)
			.visibleIf(() -> INV_HUD.bool());
	public static final HudSettings INV_HUD_SET = HudSettings.attach(INVENTORY, HudSettings.BOTTOM_LEFT, 4, 70, false);


	// ===================== Clear Background =====================
	public static final ClientModule CLEAR_BG = new ClientModule(
			"clear_background", "Clear Background", "No dark or blurry background behind inventories and menus.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.clearBg, "open your inventory");
	public static final Setting CB_DIM = CLEAR_BG.slider("dim", "Darkness in inventories", 0, 100, 5, 0,
			v -> v == 0 ? "None" : v + "%");
	public static final Setting CB_BLUR = CLEAR_BG.toggle("no_blur", "Remove the blur in other menus", true);
	public static final Setting CB_MENU_DIM = CLEAR_BG.slider("menu_dim", "Darkness in other menus", 0, 100, 5, 20,
			v -> v == 0 ? "None" : v + "%");

	public static final Setting CB_COLOR = CLEAR_BG.color("color", "Colour of the background", 0x000000)
			.visibleIf(() -> CB_DIM.get() > 0 || CB_MENU_DIM.get() > 0);

	// ===================== Item Model =====================
	public static final ClientModule ITEM_MODEL = new ClientModule(
			"item_model", "Item Model", "Position, size and rotation of the item in your hand - and how big items on the ground are.", false, ClientModule.none())
			.needsHook(() -> Hooks.itemModel, "look at your hand in first person");
	private static final java.util.function.IntFunction<String> OFF = v -> String.format(java.util.Locale.ROOT, "%+.2f", v / 100.0);
	private static final java.util.function.IntFunction<String> DEG = v -> v + "\u00b0";
	public static final Setting IM_H_ITEMS = ITEM_MODEL.header("Which items");
	public static final Setting IM_FILTER = ITEM_MODEL.choice("filter", "Apply to", 0, "All items", "Only these items", "All except these");
	public static final Setting IM_ITEMS = ITEM_MODEL.text("items", "Items", "").maxLength(600).itemPicker(true)
			.visibleIf(() -> IM_FILTER.get() != 0);
	public static final Setting IM_ADD = ITEM_MODEL.button("Item in your hand", "Add / remove", ItemModel::toggleHeld)
			.visibleIf(() -> IM_FILTER.get() != 0);
	public static final Setting IM_H_POS = ITEM_MODEL.header("Position");
	public static final Setting IM_X = ITEM_MODEL.slider("x", "Left / right", -60, 60, 2, 0, OFF);
	public static final Setting IM_Y = ITEM_MODEL.slider("y", "Up / down", -60, 60, 2, 0, OFF);
	public static final Setting IM_Z = ITEM_MODEL.slider("z", "Forward / back", -60, 60, 2, 0, OFF);
	public static final Setting IM_SCALE = ITEM_MODEL.slider("scale", "Size", 25, 200, 5, 100, Setting.PCT);
	public static final Setting IM_H_ROT = ITEM_MODEL.header("Rotation");
	public static final Setting IM_RX = ITEM_MODEL.slider("rot_x", "Tilt", -180, 180, 5, 0, DEG);
	public static final Setting IM_RY = ITEM_MODEL.slider("rot_y", "Turn", -180, 180, 5, 0, DEG);
	public static final Setting IM_RZ = ITEM_MODEL.slider("rot_z", "Roll", -180, 180, 5, 0, DEG);
	public static final Setting IM_H_MORE = ITEM_MODEL.header("More");
	public static final Setting IM_OFFHAND = ITEM_MODEL.toggle("offhand", "Also for the off hand (mirrored)", true);
	public static final Setting IM_NO_EQUIP = ITEM_MODEL.toggle("no_equip", "No dip when switching items", false);
	public static final Setting IM_H_GROUND = ITEM_MODEL.header("Items on the ground");
	public static final Setting IM_GROUND = ITEM_MODEL.toggle("ground", "Bigger items on the ground (easier to find)", false);
	public static final Setting IM_GROUND_ITEMS = ITEM_MODEL.text("ground_items", "Item = size (e.g. totem_of_undying = 250)",
			"totem_of_undying = 250").maxLength(600).visibleIf(() -> IM_GROUND.bool());
	public static final Setting IM_GROUND_SIZE = ITEM_MODEL.slider("ground_size", "Size when adding", 50, 400, 10, 200, Setting.PCT)
			.visibleIf(() -> IM_GROUND.bool());
	public static final Setting IM_GROUND_ADD = ITEM_MODEL.button("Item in your hand", "Add / remove", ItemModel::toggleGround)
			.visibleIf(() -> IM_GROUND.bool());
	public static final Setting IM_GROUND_ALL = ITEM_MODEL.slider("ground_all", "All other items", 50, 400, 10, 100, Setting.PCT)
			.visibleIf(() -> IM_GROUND.bool());
	public static final Setting IM_RESET = ITEM_MODEL.button("Everything", "Reset", () -> {
		for (Setting x : new Setting[]{IM_X, IM_Y, IM_Z, IM_RX, IM_RY, IM_RZ}) {
			x.set(0);
		}
		IM_SCALE.set(100);
		Settings.save();
	});

	// ===================== Ping =====================
	public static final ClientModule PING = new ClientModule(
			"ping", "Ping", "Shows your ping to the server.", false, ClientModule.none());
	public static final Setting PING_FORMAT = PING.choice("format", "Format", 0, "42 ms", "Ping: 42", "42");
	public static final Setting PING_COLOR = PING.toggle("colour_by_ping", "Green / yellow / red by ping", true);
	public static final Setting PING_GOOD = PING.slider("good", "Green below", 20, 200, 10, 80, v -> v + " ms").visibleIf(() -> PING_COLOR.bool());
	public static final Setting PING_BAD = PING.slider("bad", "Red from", 100, 600, 10, 300, v -> v + " ms").visibleIf(() -> PING_COLOR.bool());
	public static final Setting PING_SMOOTH = PING.toggle("average", "Average of the last minute", false);
	public static final Setting PING_HIDE_SP = PING.toggle("hide_singleplayer", "Hide in singleplayer", false);
	public static final HudSettings PING_HUD = HudSettings.attach(PING, HudSettings.TOP_LEFT, 4, 72, true);

	// ===================== Uptime =====================
	public static final ClientModule UPTIME = new ClientModule(
			"uptime", "Uptime", "How long you have been playing since the game started.", false, ClientModule.none());
	public static final Setting UP_MODE = UPTIME.choice("mode", "Count", 0, "Since game start", "Since joining the world");
	public static final Setting UP_LABEL = UPTIME.toggle("label", "Show \"Online\"", true);
	public static final Setting UP_SECONDS = UPTIME.toggle("seconds", "Show seconds", true);
	public static final Setting UP_START = UPTIME.toggle("start", "Also show when I started", false);
	public static final HudSettings UP_HUD = HudSettings.attach(UPTIME, HudSettings.TOP_LEFT, 4, 86, true);

	// ===================== Player Preview =====================
	public static final ClientModule PLAYER_PREVIEW = new ClientModule(
			"player_preview", "Player Preview",
			"Your own player as a live 3D model on the HUD: skin, cosmetics, armour, held item and every move you make.",
			false, ClientModule.none());
	public static final Setting PP_SIZE = PLAYER_PREVIEW.slider("size", "Size", 20, 70, 2, 36, Setting.PX);
	public static final Setting PP_TURN = PLAYER_PREVIEW.slider("turn", "Turn", -30, 30, 5, 15, v -> v + "°");
	public static final Setting PP_LOOK = PLAYER_PREVIEW.toggle("look", "Head follows where you look (up / down)", true);
	public static final Setting PP_HIDE_SCREENS = PLAYER_PREVIEW.toggle("hide_f5", "Hide in third person", true);
	public static final HudSettings PP_HUD = HudSettings.attach(PLAYER_PREVIEW, HudSettings.BOTTOM_RIGHT, 8, 34, false, false);

	// ===================== Item Tracker =====================
	public static final ClientModule ITEM_TRACKER = new ClientModule(
			"item_tracker", "Item Tracker",
			"Shows which items just came into your inventory (green) and which are gone (red).",
			false, ClientModule.none());
	public static final Setting IT_SHOW = ITEM_TRACKER.choice("show", "Show", 0, "New and gone", "Only new", "Only gone");
	public static final Setting IT_TIME = ITEM_TRACKER.slider("time", "Show each change for", 2, 15, 1, 5, v -> v + " s");
	public static final Setting IT_MAX = ITEM_TRACKER.slider("max", "Max lines", 3, 12, 1, 6, v -> String.valueOf(v));
	public static final Setting IT_NAMES = ITEM_TRACKER.toggle("names", "Show item names", true);
	public static final Setting IT_NEW_COLOR = ITEM_TRACKER.color("new_color", "Colour of new items", 0x5DE37A);
	public static final Setting IT_GONE_COLOR = ITEM_TRACKER.color("gone_color", "Colour of gone items", 0xFF6B6B);
	public static final Setting IT_MIN = ITEM_TRACKER.slider("min", "Only from this many", 1, 64, 1, 1, v -> String.valueOf(v));
	public static final HudSettings IT_HUD = HudSettings.attach(ITEM_TRACKER, HudSettings.TOP_RIGHT, 4, 40, true).own();

	// ===================== Reach Display =====================
	public static final ClientModule REACH = new ClientModule(
			"reach", "Reach Display",
			"Shows how far away the last player or mob you hit was (in blocks). Only shows - it never changes your reach.",
			false, ClientModule.none());
	public static final Setting RD_DECIMALS = REACH.slider("decimals", "Decimals", 1, 3, 1, 2, v -> String.valueOf(v));
	public static final Setting RD_LABEL = REACH.toggle("label", "Show \"Reach:\" label", true);
	public static final Setting RD_RESET = REACH.slider("reset", "Hide after", 1, 10, 1, 3, v -> v + " s");
	public static final Setting RD_COLOR = REACH.toggle("colour", "Colour by distance", false);
	public static final Setting RD_UNIT = REACH.toggle("unit", "Show \"blocks\"", true);
	public static final Setting RD_AVERAGE = REACH.toggle("average", "Also show the average of the last 10 hits", false);
	public static final HudSettings RD_HUD = HudSettings.attach(REACH, HudSettings.TOP_LEFT, 4, 100, true);

	// ===================== Shader HUD =====================
	public static final ClientModule SHADER_HUD = new ClientModule(
			"shader_hud", "Shader Display", "Shows which shader pack is active right now, with its picture (Iris / Oculus).",
			false, ClientModule.none());
	public static final Setting SH_LABEL = SHADER_HUD.toggle("label", "Show \"Shader:\" label", true);
	public static final Setting SH_ICONS = SHADER_HUD.toggle("icons", "Picture in front of the name", true);
	public static final Setting SH_ICON_SIZE = SHADER_HUD.slider("icon_size", "Picture size", 8, 32, 1, 14, Setting.PX).visibleIf(() -> SH_ICONS.bool());
	public static final Setting SH_WIDTH = SHADER_HUD.slider("name_width", "Longest name", 40, 300, 10, 200, Setting.PX);
	public static final Setting SH_HIDE_OFF = SHADER_HUD.toggle("hide_off", "Hide when no shader is on", false);
	public static final HudSettings SH_HUD = HudSettings.attach(SHADER_HUD, HudSettings.TOP_LEFT, 4, 114, true);

	// ===================== Resource Pack HUD =====================
	public static final ClientModule PACK_HUD = new ClientModule(
			"pack_hud", "Resource Pack Display", "Shows which resource pack you are using, with its picture - in one line or as a list of all packs.",
			false, ClientModule.none());
	public static final Setting PK_STYLE = PACK_HUD.choice("style", "Look", 0, "One line", "All packs");
	public static final Setting PK_LABEL = PACK_HUD.toggle("label", "Show \"Resource Pack:\" label", true).visibleIf(() -> PK_STYLE.get() == 0);
	public static final Setting PK_HIDE_OFF = PACK_HUD.toggle("hide_off", "Hide when no pack is on", false).visibleIf(() -> PK_STYLE.get() == 0);
	public static final Setting PK_BUILTIN = PACK_HUD.toggle("builtin", "Also show built-in packs", false);
	public static final Setting PK_TITLE = PACK_HUD.toggle("title", "Show title", true).visibleIf(() -> PK_STYLE.get() == 1);
	public static final Setting PK_TITLE_COLOR = PACK_HUD.color("title_color", "Title colour", 0xAAAAAA).visibleIf(() -> PK_STYLE.get() == 1 && PK_TITLE.bool());
	public static final Setting PK_ICONS = PACK_HUD.toggle("icons", "Picture in front of the name", true);
	public static final Setting PK_ICON_SIZE = PACK_HUD.slider("icon_size", "Picture size", 8, 32, 1, 14, Setting.PX).visibleIf(() -> PK_ICONS.bool());
	public static final Setting PK_WIDTH = PACK_HUD.slider("name_width", "Longest name", 40, 300, 10, 160, Setting.PX);
	public static final Setting PK_MORE = PACK_HUD.toggle("more", "Show how many more packs are on", true);
	public static final Setting PK_MAX = PACK_HUD.slider("max", "Max packs", 1, 20, 1, 8, v -> String.valueOf(v)).visibleIf(() -> PK_STYLE.get() == 1);
	public static final HudSettings PK_HUD = HudSettings.attach(PACK_HUD, HudSettings.TOP_LEFT, 4, 138, true);

	// ===================== No Clouds =====================
	public static final ClientModule NO_CLOUDS = new ClientModule(
			"no_clouds", "No Clouds", "Removes the clouds from the sky (more FPS, clearer view). Turn it off and they come back.",
			false, ClientModule.none());
	public static final Setting NC_PREV = NO_CLOUDS.data("prev", "");

	public static final Setting NCL_MODE = NO_CLOUDS.choice("mode", "Clouds", 0, "None", "Flat (faster than normal)");

	// ===================== Lyrics =====================
	public static final ClientModule LYRICS = new ClientModule(
			"lyrics", "Lyrics", "The lyrics of the song you are listening to (when timed lyrics exist).",
			false, ClientModule.none())
			.withStatus(LyricsHud::status);
	public static final Setting LY_PLACE = LYRICS.choice("place", "Where", 0, "On the screen (HUD)", "In the air", "Both");
	public static final Setting LY_AIR_MOVE = LYRICS.choice("air_follow", "In the air: movement", 0, "New lines appear where I am", "Stays where it is", "Floats along with me").visibleIf(() -> LY_PLACE.get() > 0);
	public static final Setting LY_AIR_LINES = LYRICS.slider("air_lines", "In the air: lines at once", 1, 4, 1, 2, v -> v == 1 ? "1 line" : v + " lines").visibleIf(() -> LY_PLACE.get() > 0 && LY_AIR_MOVE.get() == 0);
	public static final Setting LY_AIR_OLD = LYRICS.slider("air_old", "In the air: old lines stay behind", 0, 15, 1, 4, v -> v == 0 ? "No" : v + " s").visibleIf(() -> LY_PLACE.get() > 0 && LY_AIR_MOVE.get() == 0);
	public static final Setting LY_AIR_DIST = LYRICS.slider("air_distance", "In the air: distance", 2, 12, 1, 5, v -> v + " blocks").visibleIf(() -> LY_PLACE.get() > 0);
	public static final Setting LY_AIR_HEIGHT = LYRICS.slider("air_height", "In the air: height", -10, 40, 5, 10, v -> v == 0 ? "Eye level" : (v > 0 ? "+" : "") + v / 10f + " blocks").visibleIf(() -> LY_PLACE.get() > 0);
	public static final Setting LY_AIR_SIZE = LYRICS.slider("air_size", "In the air: size", 50, 250, 10, 100, Setting.PCT).visibleIf(() -> LY_PLACE.get() > 0);
	public static final Setting LY_AIR_WAVE = LYRICS.toggle("air_wave", "In the air: gently wave", true).visibleIf(() -> LY_PLACE.get() > 0);
	public static final Setting LY_H_TEXT = LYRICS.header("Text");
	public static final Setting LY_SHOW = LYRICS.choice("show", "Show", 1, "Whole line", "Karaoke", "Sung word only", "Words so far");
	public static final Setting LY_SUNG = LYRICS.color("sung", "Sung words colour", 0x7CC4FF)
			.visibleIf(() -> LY_SHOW.get() == 1);
	public static final Setting LY_BEFORE = LYRICS.slider("before", "Lines before", 0, 6, 1, 1, v -> v == 0 ? "None" : String.valueOf(v))
			.visibleIf(() -> LY_SHOW.get() != 2);
	public static final Setting LY_AFTER = LYRICS.slider("after", "Lines after", 0, 6, 1, 2, v -> v == 0 ? "None" : String.valueOf(v))
			.visibleIf(() -> LY_SHOW.get() != 2);
	public static final Setting LY_FADE = LYRICS.toggle("fade", "Fade lines further away", true)
			.visibleIf(() -> LY_SHOW.get() != 2);
	public static final Setting LY_SMOOTH = LYRICS.toggle("smooth", "Smooth scrolling", true);
	public static final Setting LY_WRAP = LYRICS.toggle("wrap", "Wrap long lines (instead of cutting)", true);
	public static final Setting LY_BIG = LYRICS.slider("current_size", "Size of the current line", 100, 200, 10, 100, Setting.PCT);
	public static final Setting LY_H_LAYOUT = LYRICS.header("Layout");
	public static final Setting LY_ALIGN = LYRICS.choice("align", "Align", 1, "Left", "Center", "Right");
	public static final Setting LY_WIDTH = LYRICS.slider("width", "Max width", 120, 480, 10, 260, Setting.PX);
	public static final Setting LY_OFFSET = LYRICS.slider("offset", "Timing", -3000, 3000, 100, 0,
			v -> String.format(java.util.Locale.ROOT, "%+.1f s", v / 1000.0));
	public static final HudSettings LY_HUD = HudSettings.attach(LYRICS, HudSettings.BOTTOM_CENTER, 0, 72, true).own();

	// ===================== Tab Editor =====================
	public static final ClientModule TAB = new ClientModule(
			"tab_editor", "Tab Editor", "Your own tab list, custom or vanilla: highlight yourself, friends and anyone you choose.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.tab, "hold Tab");
	public static final Setting TB_DESIGN = TAB.choice("design", "Design", 0, "Custom", "Vanilla");
	public static final Setting TB_PING = TAB.choice("ping", "Ping", 0, "Number", "Bars", "Hidden").visibleIf(() -> TB_DESIGN.get() == 0);
	public static final Setting TB_PING_COLOR = TAB.toggle("ping_colour", "Colour the ping number", true)
			.visibleIf(() -> TB_DESIGN.get() == 0 && TB_PING.get() == 0);
	public static final Setting TB_HEADS = TAB.toggle("heads", "Player heads", true).visibleIf(() -> TB_DESIGN.get() == 0);
	public static final Setting TB_HEADER = TAB.toggle("header", "Show header and footer", true);
	public static final Setting TB_SORT = TAB.choice("sort", "Sort", 0, "Server", "Name", "Ping");
	public static final Setting TB_ROWS = TAB.slider("rows", "Players per column", 5, 30, 1, 20, v -> String.valueOf(v)).visibleIf(() -> TB_DESIGN.get() == 0);
	public static final Setting TB_SCALE = TAB.slider("size", "Size", 50, 150, 5, 100, Setting.PCT);
	public static final Setting TB_BG_COLOR = TAB.color("bg_colour", "Background colour", 0x0A0D14).visibleIf(() -> TB_DESIGN.get() == 0);
	public static final Setting TB_BG = TAB.slider("opacity", "Background", 0, 100, 5, 70, Setting.PCT).visibleIf(() -> TB_DESIGN.get() == 0);
	public static final Setting TB_ROW = TAB.slider("row_opacity", "Rows", 0, 50, 1, 12, Setting.PCT).visibleIf(() -> TB_DESIGN.get() == 0);
	public static final Setting TB_ROUND = TAB.slider("round", "Rounded corners", 0, 12, 1, 6, Setting.PX).visibleIf(() -> TB_DESIGN.get() == 0);
	public static final Setting TB_SPECTATORS = TAB.toggle("spectators", "Grey out spectators", true);
	public static final Setting TB_H_HIGHLIGHT = TAB.header("Highlight");
	public static final Setting TB_SELF = TAB.toggle("self", "Highlight yourself", true);
	public static final Setting TB_SELF_COLOR = TAB.color("self_colour", "Your colour", 0xFFFFFF)
			.visibleIf(() -> TB_SELF.bool());
	public static final Setting TB_JENO = TAB.toggle("jenoxx_friends", "Highlight JenoXx friends", true);
	public static final Setting TB_FRIEND_COLOR = TAB.color("friend_colour", "Friend colour", 0x2FBF71);
	/** Selbst ausgesuchte Leute: "Name:RRGGBB, Name" (ohne Farbe gilt die der Freunde). */
	public static final Setting TB_FRIENDS = TAB.data("friends", "");
	public static final Setting TB_PEOPLE = TAB.button("Other people", "Choose", TabPeopleScreen::open);
	public static final Setting TB_MARK = TAB.choice("mark", "Highlight style", 0, "Whole row", "Fade out", "Bar on the left", "Outline");
	public static final Setting TB_MARK_ALPHA = TAB.slider("mark_opacity", "Highlight strength", 10, 100, 5, 45, Setting.PCT);

	// ===================== Vanilla Potion Status =====================
	public static final ClientModule VANILLA_POTIONS = new ClientModule(
			"vanilla_potions", "Vanilla Potion Status", "The normal effect icons with level and time left - movable in the HUD editor.",
			false, ClientModule.none())
;
	public static final Setting VP_LEVEL = VANILLA_POTIONS.toggle("level", "Level (roman number)", true);
	public static final Setting VP_LEVEL_ONE = VANILLA_POTIONS.toggle("level_one", "Also show level I", false)
			.visibleIf(() -> VP_LEVEL.bool());
	public static final Setting VP_TIME = VANILLA_POTIONS.toggle("time", "Time left", true);
	public static final Setting VP_COLOR = VANILLA_POTIONS.color("colour", "Text colour", 0xFFFFFF);
	public static final HudSettings VP_HUD = HudSettings.attach(
			VANILLA_POTIONS, HudSettings.TOP_RIGHT, 0, 1, false, false);

	// ===================== Nick Name =====================
	public static final ClientModule NICK = new ClientModule(
			"nick", "Nick Name", "Other names for yourself and other players (only you see them).",
			false, ClientModule.none());
	public static final Setting NK_SELF = NICK.text("self", "Your nick", "").maxLength(32);
	public static final Setting NK_OTHERS = NICK.text("others", "Others: Name=Nick, Name2=Nick2", "").maxLength(600);
	public static final Setting NK_H_WHERE = NICK.header("Where");
	public static final Setting NK_TAGS = NICK.toggle("nametags", "Nametags", true);
	public static final Setting NK_TAB = NICK.toggle("tab", "Tab list", true);
	public static final Setting NK_CHAT = NICK.toggle("chat", "Chat", true);
	public static final Setting NK_SCOREBOARD = NICK.toggle("scoreboard", "Scoreboard", true);


	// ===================== Client-Einstellungen (Seite "Settings") =====================
	public static final ClientModule CLIENT = new ClientModule(
			"client", "Settings", "General settings of JenoXx Client.", true, ClientModule.none())
			.settingsPage();
	/** Alle selbst gemachten Himmel (gelten fuer jedes Profil), siehe MySkies. */
	/** Echte FPS-Grenze, solange das Spiel im Hintergrund gebremst ist ("" = nicht gebremst). */
	public static final Setting CL_REAL_FPS = CLIENT.data("real_fps", "");
	public static final Setting MY_SKIES = CLIENT.data("my_skies", "").maxLength(20000).onText(MySkies::refresh);
	public static final Setting CL_H_GENERAL = CLIENT.header("General");
	public static final Setting CL_MENU_KEY = CLIENT.keyBind("menu_key", "Key to open the menu", null)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_RIGHT_SHIFT));
	public static final Setting CL_SIZE = CLIENT.choice("menu_size", "Menu size", 1, "Small", "Normal", "Large");
	public static final Setting CL_SOUNDS = CLIENT.toggle("click_sounds", "Click sounds in menus", true);
	public static final Setting CL_VOLUME = CLIENT.slider("click_volume", "Volume of the click sounds", 10, 100, 10, 100, Setting.PCT).visibleIf(() -> CL_SOUNDS.bool());
	public static final Setting CL_START = CLIENT.choice("start_page", "The menu opens with", 0, "The last page", "All mods", "Enabled mods", "Favorites");
	public static final Setting CL_SORT = CLIENT.choice("tile_sort", "Order of the mods", 0, "Normal", "A to Z", "Enabled first", "Favorites first");
	public static final Setting CL_TILES = CLIENT.choice("tiles", "Mods in a row", 0, "3", "4 (small)");
	public static final Setting CL_TILE_TEXT = CLIENT.toggle("tile_text", "Description on the mod tiles", true);
	public static final Setting CL_SHOW_ICON = CLIENT.toggle("show_icon", "Show the JenoXx icon (nametags, tab list, menus)", true);
	public static final Setting FR_PICK = CLIENT.toggle("chat_pick", "Chat open + click a player or message: small menu (add friend, message, copy)", true);
	public static final Setting CL_SERVER_PREVIEW = CLIENT.toggle("server_preview", "Show which server it is when adding one", true);
	public static final Setting CL_FRIEND_GAMES = CLIENT.toggle("friend_games", "Show servers and worlds of friends in the server list", true);
	public static final Setting CL_SERVERS = CLIENT.toggle("server_button", "Multiplayer button in the pause menu (switch servers right from the game)", true);
	public static final Setting CL_BUG = CLIENT.button("Something is broken?", "Report a bug", BugScreen::open);
	public static final Setting CL_CRASH = CLIENT.choice("crash_reports", "Send errors with log and mod list to the JenoXx team", 0, "Ask me", "Always", "Never");
	public static final Setting CL_H_REPORT = CLIENT.header("Also send to the JenoXx team with a bug report (all off until you turn it on)");
	public static final Setting REP_PC = CLIENT.toggle("report_pc", "Computer parts: processor, graphics card, memory, screen", false);
	public static final Setting REP_GAME = CLIENT.toggle("report_game", "Game settings: render distance, graphics, VSync ...", false);
	public static final Setting REP_JENOXX = CLIENT.toggle("report_jenoxx", "Which JenoXx mods are on", false);
	public static final Setting REP_FPS = CLIENT.toggle("report_fps", "My FPS while playing", false);
	public static final Setting CL_H_MORE = CLIENT.header("More");
	public static final Setting CL_LAST_MOD = CLIENT.toggle("shift_shortcut", "Left Shift + menu key opens the last mod", true);
	public static final Setting CL_PROFILE_KEY = CLIENT.keyBind("profile_key", "Key to switch to the next profile", Profiles::next);
	public static final Setting CL_PROFILE = CLIENT.data("profile", "Default");
	public static final Setting CL_COSMETICS_KEY = CLIENT.keyBind("cosmetics_key", "Key to open cosmetics", CosmeticsScreen::openKey);
	public static final Setting CL_NAME_ICON = CLIENT.toggle("name_icon", "JenoXx icon on nametags", true)
			.visibleIf(() -> CL_SHOW_ICON.bool());
	public static final Setting CL_OWN_STAR = CLIENT.toggle("own_star", "See my own name and star in 3rd person (roles and JenoXx+)", true)
			.visibleIf(() -> CL_SHOW_ICON.bool());
	public static final Setting CL_CTRL_K = CLIENT.toggle("ctrl_k", "Ctrl + K opens the quick search", true);
	public static final Setting CL_CREATOR_ICON = CLIENT.toggle("creator_icon", "Creator icons next to names", true)
			.visibleIf(() -> CL_SHOW_ICON.bool());
	public static final Setting CL_TAB_ICON = CLIENT.toggle("tab_icon", "JenoXx icon and name style in the tab list", true)
			.visibleIf(() -> CL_SHOW_ICON.bool());
	public static final Setting CL_MCSTORY_CHAT = CLIENT.toggle("mcstory_chat", "MCStory buttons under new screenshots (F2)", true);
	public static final Setting CL_H_HUD = CLIENT.header("HUD");
	public static final Setting CL_HUD_KEY = CLIENT.keyBind("hud_key", "Hide / show the whole JenoXx HUD", HudOverlay::toggleHidden);
	public static final Setting CL_HUD_F3 = CLIENT.toggle("hud_f3", "Hide the HUD while F3 is open", false);
	public static final Setting CL_HUD_CHAT = CLIENT.toggle("hud_chat", "Hide the HUD while the chat is open", false);
	public static final Setting CL_H_COSMETICS = CLIENT.header("Cosmetics & Emotes");
	public static final Setting CL_EMOTE_KEY = CLIENT.keyBind("emote_key", "Key for the emote wheel (hold)", EmoteWheelScreen::open)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_B));
	public static final Setting CO_BENCH_KEY = CLIENT.keyBind("bench_key", "Key to sit down on a bench", Bench::key)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_G));
	public static final Setting CO_OTHERS = CLIENT.toggle("cosmetics_others", "Show cosmetics of other JenoXx players", true);
	public static final Setting CO_LIVE_TILES = CLIENT.toggle("live_tiles", "Moving cosmetics in the menu", true);
	public static final Setting CO_WING = CLIENT.slider("wing_swing", "How far wings swing", 40, 160, 10, 100, Setting.PCT);
	public static final Setting CO_PET_MODE = CLIENT.choice("pet_mode", "Pet position", 0, "Automatic", "Fly", "Walk", "Shoulder");
	public static final Setting CO_PET_FP = CLIENT.toggle("pet_first_person", "Show my pet in first person", true);
	public static final Setting CO_RANGE = CLIENT.slider("cosmetics_range", "Show them up to", 5, 35, 5, 35, v -> v + " blocks").visibleIf(() -> CO_OTHERS.bool());
	public static final Setting CO_COMMUNITY = CLIENT.toggle("community_capes", "Show community capes (choose yours in the launcher)", true);
	public static final Setting CO_MINE = CLIENT.toggle("cosmetics_mine", "Show my own cosmetics", true);
	public static final Setting CO_PARTICLES = CLIENT.toggle("cosmetics_particles", "Cosmetic particles (petals, sparks, smoke)", true);
	public static final Setting CO_ARM_FP = CLIENT.toggle("armband_first_person", "Show my armband in first person", true);
	public static final Setting CO_CAPE_FIRST = CLIENT.choice("cape_first", "If a player has two capes, show", 0, "JenoXx cape", "The other cape");
	/** Community-Cape, das man zuletzt trug ("?" = noch nie nachgesehen) - ein neu gewaehltes loest den Cosmetic-Umhang ab. */
	public static final Setting CO_COMMUNITY_LAST = CLIENT.data("community_last", "?");
	public static final Setting CO_ELYTRA = CLIENT.toggle("hide_with_elytra", "Hide wings and cape while wearing an Elytra", true);
	public static final Setting CO_EMOTES_OTHERS = CLIENT.toggle("emotes_others", "Show emotes of other players", true);
	public static final Setting CO_EMOTE_FX = CLIENT.toggle("emote_fx", "Emote effects (hearts, confetti, props)", true);
	public static final Setting CO_EMOTE_SOUND = CLIENT.choice("emote_sound", "Sound of emotes (players near you hear yours too)", 0, "Mine and others", "Only mine", "Only others", "Off");
	public static final Setting CO_EMOTE_VOLUME = CLIENT.slider("emote_volume", "Volume of the emotes", 10, 100, 10, 70, Setting.PCT).visibleIf(() -> CO_EMOTE_SOUND.get() < 3);
	public static final Setting CO_EMOTE_VIEW = CLIENT.choice("emote_view", "How you see your own emote", 0, "First person", "3rd person");
	public static final Setting CO_LOADOUT = CLIENT.data("cosmetics", "");
	public static final Setting CO_OUTFITS = CLIENT.data("cosmetic_outfits", "");
	public static final Setting CO_MINIME_NAME = CLIENT.data("minime_name", "");
	public static final Setting CL_MENU_VIEW = CLIENT.data("menu_view", "grid");
	public static final Setting CL_FAVORITES = CLIENT.data("favorites", "").maxLength(4000);
	public static final Setting CO_SKIN_FAVS = CLIENT.data("skin_favourites", "");
	public static final Setting CO_SKIN_RECENT = CLIENT.data("skin_recent", "");
	public static final Setting CO_WHEEL = CLIENT.data("emote_wheel", "wave,clap,dab,floss,cheer,facepalm,heart,dance");
	public static final Setting CL_H_FRIENDS = CLIENT.header("Friends");
	public static final Setting FR_ON = CLIENT.toggle("friends", "Use friends and groups", true);
	public static final Setting FR_SERVER = CLIENT.text("friend_server", "Friend server (auto = JenoXx server)", "auto").maxLength(100)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_SHOW_SERVER = CLIENT.toggle("share_server", "Friends can see where I play", true)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_INVITES = CLIENT.toggle("allow_invites", "Friends can invite me to worlds", true)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_MESSAGES = CLIENT.toggle("allow_messages", "Friends can write to me", true)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_MSG_ALL = CLIENT.toggle("allow_messages_all", "Anyone can write to me (not only friends)", false)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_REQUESTS = CLIENT.toggle("allow_requests", "Anyone can send me friend requests", true)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_SHARE = CLIENT.choice("share_who", "Who can share hotkeys and packs with me", 0, "Everyone", "Friends", "Nobody")
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_SHARE_YES = CLIENT.keyBind("share_yes_key", "Someone shares something: take a look", SharePopup::yes)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_Y)).visibleIf(() -> FR_ON.bool() && FR_SHARE.get() < 2);
	public static final Setting FR_SHARE_NO = CLIENT.keyBind("share_no_key", "Someone shares something: no thanks", SharePopup::no)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_N)).visibleIf(() -> FR_ON.bool() && FR_SHARE.get() < 2);
	public static final Setting FR_GROUPS = CLIENT.toggle("allow_groups", "Friends can invite me to groups", true)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_INVISIBLE = CLIENT.toggle("appear_offline", "Appear offline", false)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_TOASTS = CLIENT.toggle("popups", "Pop-ups top right (friends online, invites, servers)", true)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_CHAT = CLIENT.choice("notify_where", "Friend notifications", 0, "Pop-up top right", "In the chat", "Both")
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_SOUND = CLIENT.toggle("notify_sound", "Sound for messages and invites", true)
			.visibleIf(() -> FR_ON.bool());
	public static final Setting FR_TIME = CLIENT.slider("popup_time", "Pop-ups stay for", 2, 15, 1, 5, v -> v + " s").visibleIf(() -> FR_ON.bool() && FR_TOASTS.bool());
	public static final Setting CL_H_DISCORD = CLIENT.header("Discord");
	public static final Setting CL_DISCORD = CLIENT.toggle("discord_status", "Show on Discord that I play with JenoXx Client", true);
	public static final Setting CL_H_DISCORD_OTHER = CLIENT.header("Discord is open in another Windows account").visibleIf(DiscordStatus::foreign);
	public static final Setting CL_DISCORD_SERVER = CLIENT.toggle("discord_server", "Show the name of the server too", false).visibleIf(() -> CL_DISCORD.bool());
	public static final Setting CL_DISCORD_ONLY = CLIENT.toggle("discord_only", "Hide the status of the Essential mod, so only JenoXx Client is shown", true).visibleIf(() -> CL_DISCORD.bool());
	public static final Setting CL_DISCORD_ESSENTIAL = CLIENT.data("discord_essential", "");
	public static final Setting CL_DISCORD_APP = CLIENT.data("discord_app", "");
	public static final Setting CL_H_PLUS = CLIENT.header("JenoXx+");
	public static final Setting PLUS_OPEN = CLIENT.button("JenoXx+ menu", "Open", () -> PlusScreen.open(null));
	public static final Setting WEB_LOGIN = CLIENT.toggle("web_login", "Ask me here when someone signs in as me on the website", true);
	public static final Setting PLUS_DISCORD = CLIENT.toggle("plus_discord", "Get the JenoXx+ role on Discord by itself (uses your open Discord app)", true);
	public static final Setting PLUS_MUSIC = CLIENT.toggle("plus_music", "Others see what I am listening to (JenoXx+)", false);
	public static final Setting PLUS_MUSIC_COVER = CLIENT.toggle("plus_music_cover", "Album cover on music signs", true);
	public static final Setting PLUS_MUSIC_OTHERS = CLIENT.toggle("plus_music_others", "Show the music signs of other players", true);
	public static final Setting PLUS_MUSIC_OWN = CLIENT.toggle("plus_music_own", "Show my own music sign in 3rd person", true);
	public static final Setting PLUS_MUSIC_SIZE = CLIENT.slider("plus_music_size", "Size of the music signs", 50, 150, 5, 100, Setting.PCT);
	public static final Setting PLUS_MUSIC_RANGE = CLIENT.slider("plus_music_range", "Show music signs up to", 8, 64, 4, 32, v -> v + " blocks");
	public static final Setting CL_BRAND = CLIENT.toggle("brand_corner", "JenoXx logo bottom right in menus", true)
			.visibleIf(() -> CL_SHOW_ICON.bool());
	public static final Setting CL_H_HOST = CLIENT.header("World hosting");
	public static final Setting HO_UPNP = CLIENT.toggle("upnp", "Open the port on the router automatically (UPnP)", true);
	public static final Setting HO_RELAY = CLIENT.toggle("relay", "JenoXx friends can join without an open port (relay)", true);
	public static final Setting HO_PORT = CLIENT.text("host_port", "Port", "25565").maxLength(5);

	// ===================== To-Do =====================
	public static final ClientModule TODO = new ClientModule(
			"todo", "To-Do List", "Up to 10 tasks on your screen. Edit them on the To-Do page.", false, ClientModule.none());
	public static final Setting TD_TITLE = TODO.toggle("title", "Show the title", true);
	public static final Setting TD_HIDE_DONE = TODO.toggle("hide_done", "Hide done tasks", false);
	public static final Setting TD_STRIKE = TODO.toggle("strike", "Cross out done tasks", true);
	public static final Setting TD_DATA = TODO.data("items", "");
	public static final HudSettings TD_HUD = HudSettings.attach(TODO, HudSettings.TOP_RIGHT, 4, 40, true).own();

	// ===================== Better F3 =====================
	public static final ClientModule BETTER_F3 = new ClientModule(
			"better_f3", "Better F3", "Hide, move and restyle the lines of the F3 screen.", false, ClientModule.none())
			.needsHook(() -> Hooks.f3, "press F3 in a world");
	public static final Setting BF_EDIT = BETTER_F3.button("Lines and order", "Edit...", F3EditorScreen::open);
	public static final Setting BF_BG = BETTER_F3.slider("background", "Background", 0, 100, 5, 35, Setting.PCT);
	public static final Setting BF_COLOR = BETTER_F3.color("text_colour", "Text colour", 0xE0E0E0);
	public static final Setting BF_SHADOW = BETTER_F3.toggle("shadow", "Text shadow", true);
	public static final Setting BF_ROUND = BETTER_F3.toggle("rounded", "Rounded line backgrounds", true);
	public static final Setting BF_BLANK = BETTER_F3.toggle("blank_lines", "Keep empty lines between blocks", true);
	public static final Setting BF_DATA = BETTER_F3.data("layout", "");

	// ===================== Speed =====================
	public static final ClientModule SPEED = new ClientModule(
			"speed", "Speed", "Shows how fast you are moving.", false, ClientModule.none());
	public static final Setting SP_UNIT = SPEED.choice("unit", "Unit", 0, "Blocks/s", "km/h", "mph");
	public static final Setting SP_VERTICAL = SPEED.toggle("vertical", "Count up / down too", false);
	public static final Setting SP_DECIMALS = SPEED.slider("decimals", "Decimals", 0, 2, 1, 1, v -> String.valueOf(v));
	public static final Setting SP_LABEL = SPEED.toggle("label", "Show \"Speed:\"", false);
	public static final Setting SP_TOP = SPEED.toggle("top", "Also show my top speed", false);
	public static final Setting SP_SMOOTH = SPEED.slider("smooth", "Average over", 1, 20, 1, 10, v -> v * 50 + " ms");
	public static final HudSettings SP_HUD = HudSettings.attach(SPEED, HudSettings.TOP_LEFT, 4, 100, true);

	// ===================== FOV Changer =====================
	public static final ClientModule FOV_CHANGER = new ClientModule(
			"fov_changer", "FOV Changer", "Field of view and how much speed and sprinting change it.", false, ClientModule.none());
	public static final Setting FV_BASE = FOV_CHANGER.slider("fov", "Field of view", 30, 130, 1, 90, v -> v + "\u00b0");
	public static final Setting FV_EFFECTS = FOV_CHANGER.slider("effects", "Speed / sprint effect", 0, 200, 10, 100,
			v -> v == 0 ? "Off" : v + "%");

	public static final Setting FV_BOW = FOV_CHANGER.slider("bow", "Zoom while drawing a bow", 0, 200, 10, 100, v -> v == 0 ? "Off" : v + "%");
	public static final Setting FV_FLY = FOV_CHANGER.toggle("flying", "Keep the view still while flying", false);

	// ===================== Drop Stack =====================
	public static final ClientModule DROP_STACK = new ClientModule(
			"drop_stack", "Drop Stack", "One key drops the whole stack (hotbar and inventories).", false, ClientModule.none());
	public static final Setting DS_KEY = DROP_STACK.keyBind("drop_key", "Drop key", DropStack::inGame)
			.defaultKey(ClientModule.keyboard(GLFW.GLFW_KEY_Z));
	public static final Setting DS_INV = DROP_STACK.toggle("inventory", "Also in inventories (over a slot)", true);

	public static final Setting DS_SAFE = DROP_STACK.toggle("safe", "Tools, weapons and armour: press twice", true);
	public static final Setting DS_SWING = DROP_STACK.toggle("swing", "Swing the arm", true);

	// ===================== Borderless Fullscreen =====================
	public static final ClientModule BORDERLESS = new ClientModule(
			"borderless", "Borderless Fullscreen", "Fullscreen without a border: tabbing out keeps the game visible.",
			false, ClientModule.none());
	public static final Setting BL_F11 = BORDERLESS.toggle("f11", "F11 switches between window and borderless", true);

	public static final Setting BL_SIZE = BORDERLESS.data("size", "0");
	public static final Setting BL_TOP = BORDERLESS.toggle("on_top", "Always on top of other windows", false);

	// ===================== Pings =====================
	public static final ClientModule PINGS = new ClientModule(
			"pings", "Pings", "Mark blocks or mobs for you and JenoXx players near you.", true, ClientModule.none());
	public static final Setting PG_H_KEY = PINGS.header("Key");
	public static final Setting PG_KEY = PINGS.keyBind("ping_key", "Ping key", null)
			.defaultKey(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(GLFW.GLFW_MOUSE_BUTTON_MIDDLE));
	public static final Setting PG_DOUBLE = PINGS.toggle("double", "Press twice quickly (double click)", true);
	public static final Setting PG_H_PING = PINGS.header("Pings");
	public static final Setting PG_LIFETIME = PINGS.slider("lifetime", "How long a ping stays", 1, 90, 1, 10, v -> v + " s");
	public static final Setting PG_VOLUME = PINGS.slider("volume", "Ping sound", 0, 100, 5, 70, Setting.PCT);
	public static final Setting PG_COLOR = PINGS.color("color", "Colour of my pings", 0x5CB8FF);
	public static final Setting PG_DETAILS = PINGS.toggle("details", "Show what was pinged (and by whom)", true);
	public static final Setting PG_SEND = PINGS.choice("send", "Who sees my pings", 0, "JenoXx players near me", "Only friends");
	public static final Setting PG_RECEIVE = PINGS.choice("receive", "Show pings from", 0, "Everyone near me", "Only friends", "Nobody");

	// ===================== Hit Colour =====================
	public static final ClientModule HIT_COLOR = new ClientModule(
			"hit_color", "Hit Colour", "Colour players and mobs flash in when they take damage.", false, ClientModule.none());
	public static final Setting HC_COLOR = HIT_COLOR.color("color", "Colour", 0xFF0000);
	public static final Setting HC_STRENGTH = HIT_COLOR.slider("strength", "Strength", 10, 100, 5, 50, Setting.PCT);
	public static final Setting HC_ARMOR = HIT_COLOR.toggle("armor", "Colour the armor too", true);

	// ===================== Smooth Hotbar =====================
	public static final ClientModule SMOOTH_HOTBAR = new ClientModule(
			"smooth_hotbar", "Smooth Hotbar", "The frame in your hotbar glides to the next slot instead of jumping.", false, ClientModule.none());
	public static final Setting SMH_MOTION = SMOOTH_HOTBAR.choice("motion", "Movement", 0, "Smooth", "Bouncy");
	public static final Setting SMH_SPEED = SMOOTH_HOTBAR.slider("speed", "Speed", 30, 250, 10, 100, Setting.PCT);
	public static final Setting SMH_WRAP = SMOOTH_HOTBAR.toggle("wrap", "From slot 9 to 1 around the edge", true);

	// ===================== Armor HUD =====================
	public static final ClientModule ARMOR_HUD = new ClientModule(
			"armor_hud", "Armor HUD", "Your armor in a bar next to the hotbar, with a warning before it breaks (uses your texture pack).",
			true, ClientModule.none());
	public static final Setting AH_H_LOOK = ARMOR_HUD.header("Display");
	public static final Setting AH_POS = ARMOR_HUD.choice("position", "Position", 0,
			"Left of the hotbar", "Right of the hotbar", "Free (move in HUD editor)");
	public static final Setting AH_FRAME = ARMOR_HUD.choice("frame", "Look", 0, "One bar", "Single slots", "No frame");
	public static final Setting AH_ORIENT = ARMOR_HUD.choice("orientation", "Layout", 0, "Horizontal", "Vertical");
	public static final Setting AH_SHOW = ARMOR_HUD.choice("show", "Slots", 2, "Only worn pieces", "Always all", "All while I wear armor");
	public static final Setting AH_DURABILITY = ARMOR_HUD.choice("durability", "Durability", 0, "Minecraft bar", "Percent", "Number", "Off");
	public static final Setting AH_COLOR = ARMOR_HUD.toggle("color", "Colour the number by durability", true)
			.visibleIf(() -> AH_DURABILITY.get() == 1 || AH_DURABILITY.get() == 2);
	public static final Setting AH_REVERSED = ARMOR_HUD.toggle("reversed", "Reversed order", false);
	public static final Setting AH_OFFHAND = ARMOR_HUD.toggle("offhand", "Include off hand", false);
	public static final Setting AH_MAINHAND = ARMOR_HUD.toggle("mainhand", "Include held item", false);
	public static final Setting AH_PLOP = ARMOR_HUD.toggle("plop", "Plop animation when a piece changes", true);
	public static final Setting AH_H_WARN = ARMOR_HUD.header("Warning");
	public static final Setting AH_WARN = ARMOR_HUD.toggle("warn", "Warn when durability is low", true);
	public static final Setting AH_WARN_PCT = ARMOR_HUD.slider("warn_pct", "Warn below", 5, 50, 5, 15, Setting.PCT)
			.visibleIf(() -> AH_WARN.bool());
	public static final Setting AH_WARN_LOOK = ARMOR_HUD.choice("warn_look", "Show the warning as", 0, "Red sign", "Red slot", "Both")
			.visibleIf(() -> AH_WARN.bool());
	public static final Setting AH_BOB = ARMOR_HUD.slider("bob", "Wobble strength", 0, 8, 1, 3, v -> String.valueOf(v))
			.visibleIf(() -> AH_WARN.bool() && AH_WARN_LOOK.get() != 1);
	public static final Setting AH_SOUND = ARMOR_HUD.toggle("sound", "Play a sound", true)
			.visibleIf(() -> AH_WARN.bool());
	/** 1 = der Client hat das neue Armor HUD schon einmal eingeschaltet (es ersetzt die Mod, die der Launcher frueher mitbrachte). */
	public static final Setting AH_SEEN = ARMOR_HUD.data("seen", "");
	public static final HudSettings AH_HUD = HudSettings.attach(ARMOR_HUD, HudSettings.BOTTOM_CENTER, -150, 30, false);

	// ===================== Shield Status =====================
	public static final ClientModule SHIELD_STATUS = new ClientModule(
			"shield_status", "Shield Status", "Shields turn green when ready and red while an axe has disabled them.",
			false, ClientModule.none());
	public static final Setting SS_SELF = SHIELD_STATUS.toggle("self", "Colour my shield", true);
	public static final Setting SS_OTHERS = SHIELD_STATUS.toggle("others", "Colour other players' shields", true);
	public static final Setting SS_H_COLORS = SHIELD_STATUS.header("Colours");
	public static final Setting SS_READY = SHIELD_STATUS.color("ready", "Ready", 0x55FF55);
	public static final Setting SS_DISABLED = SHIELD_STATUS.color("disabled", "Disabled by an axe", 0xFF5555);

	// ===================== Confirm Disconnect =====================
	public static final ClientModule CONFIRM_DC = new ClientModule(
			"confirm_disconnect", "Confirm Disconnect", "Leaving a world needs a second click on the button.", true, ClientModule.none());
	public static final Setting CD_RED = CONFIRM_DC.toggle("red", "Show \"Now\" in red", true);

	public static final Setting CD_WHERE = CONFIRM_DC.choice("where", "Ask", 0, "Everywhere", "Only on servers", "Only in my own worlds");
	public static final Setting CD_TIME = CONFIRM_DC.slider("reset", "Forget the first click after", 0, 15, 1, 5, v -> v == 0 ? "Never" : v + " s");

	// ===================== Streamer Utils =====================
	public static final ClientModule STREAMER = new ClientModule(
			"streamer", "Streamer Utils", "LIVE badge, Twitch chat and alerts in game, streamer mode.", false, ClientModule.none());
	public static final Setting ST_H_MODE = STREAMER.header("Streamer mode");
	public static final Setting ST_MODE = STREAMER.choice("mode", "Streamer mode", 1, "Off", "When OBS is running", "Always");
	public static final Setting ST_HIDE_COORDS = STREAMER.toggle("hide_coords", "Hide coordinates", true)
			.visibleIf(() -> ST_MODE.get() != 0);
	public static final Setting ST_HIDE_IP = STREAMER.toggle("hide_ip", "Hide server IP", true)
			.visibleIf(() -> ST_MODE.get() != 0);
	public static final Setting ST_H_STREAM = STREAMER.header("Stream");
	public static final Setting ST_PLATFORM = STREAMER.choice("platform", "Platform", 0, "Auto (from OBS)", "Twitch", "YouTube", "Kick");
	public static final Setting ST_TIMER = STREAMER.toggle("timer", "Show stream time", true);
	public static final Setting ST_RESET = STREAMER.button("Stream time", "Reset", Streamer::resetTimer);
	public static final Setting ST_H_TWITCH = STREAMER.header("Twitch chat & alerts");
	public static final Setting ST_CHANNEL = STREAMER.text("channel", "Twitch channel name", "").maxLength(25);
	public static final Setting ST_CHAT = STREAMER.toggle("chat", "Show Twitch chat", true);
	public static final Setting ST_LINES = STREAMER.slider("lines", "Chat lines", 1, 12, 1, 5, v -> String.valueOf(v));
	public static final Setting ST_ALERTS = STREAMER.toggle("alerts", "Alerts: subs, gift subs, raids, bits, new chatters", true);
	public static final Setting ST_SOUND = STREAMER.toggle("alert_sound", "Sound for alerts", true);
	public static final Setting ST_WIDTH = STREAMER.slider("width", "Width", 120, 320, 10, 200, Setting.PX);
	public static final HudSettings ST_HUD = HudSettings.attach(STREAMER, HudSettings.TOP_LEFT, 4, 80, true).own();

	// ===================== Chat =====================
	public static final ClientModule CHAT = new ClientModule(
			"chat", "Chat", "Chat windows with tabs and filters, aliases, heads, history & more.",
			false, ClientModule.none())
			.needsHook(() -> Hooks.chat, "receive a chat message");
	public static final Setting CHAT_H_WINDOWS = CHAT.header("Chat Windows");
	public static final Setting CHAT_WINDOWS = CHAT.toggle("windows", "Own chat windows with tabs and filters", true);
	public static final Setting CHAT_WINDOWS_EDIT = CHAT.button("Your chat windows", "Set up...", () -> ChatWindowScreen.openFirst())
			.visibleIf(() -> CHAT_WINDOWS.bool());
	public static final Setting CHAT_WINDOW_DATA = CHAT.data("window_list", "").maxLength(20000);
	public static final Setting CHAT_H_ALIAS = CHAT.header("Command Alias");
	public static final Setting CHAT_ALIAS = CHAT.toggle("alias", "Command aliases", true);
	public static final Setting CHAT_ALIAS_EDIT = CHAT.button("Your aliases", "Edit aliases...", () -> ChatAliases.openEditor())
			.visibleIf(() -> CHAT_ALIAS.bool());
	public static final Setting CHAT_H_STACK = CHAT.header("Stack Duplicates");
	public static final Setting CHAT_STACK = CHAT.toggle("stack", "Stack identical messages", true);
	public static final Setting CHAT_STACK_LOOK = CHAT.slider("stack_look", "Look back", 1, 15, 1, 3, v -> v == 1 ? "last message" : v + " messages")
			.visibleIf(() -> CHAT_STACK.bool());
	public static final Setting CHAT_STACK_STYLE = CHAT.choice("stack_style", "Counter style", 0, " x5", " (x5)", " [5]")
			.visibleIf(() -> CHAT_STACK.bool());
	public static final Setting CHAT_STACK_COLOR = CHAT.color("stack_colour", "Counter colour", 0xAAAAAA)
			.visibleIf(() -> CHAT_STACK.bool());
	public static final Setting CHAT_H_TIME = CHAT.header("Time");
	public static final Setting CHAT_TIME = CHAT.choice("time", "Time in front of messages", 0, "Off", "12:34", "12:34:56");
	public static final Setting CHAT_TIME_COLOR = CHAT.color("time_color", "Colour of the time", 0x808890).visibleIf(() -> CHAT_TIME.get() > 0);
	public static final Setting CHAT_H_HEADS = CHAT.header("Chat Heads");
	public static final Setting CHAT_HEADS = CHAT.toggle("heads", "Show player heads before names", true);
	public static final Setting CHAT_H_SMOOTH = CHAT.header("Smooth Chat");
	public static final Setting CHAT_SMOOTH = CHAT.toggle("smooth", "Smooth chat animation", true);
	public static final Setting CHAT_SMOOTH_MS = CHAT.slider("smooth_ms", "Animation time", 80, 600, 20, 240, v -> v + " ms")
			.visibleIf(() -> CHAT_SMOOTH.bool());
	public static final Setting CHAT_H_HISTORY = CHAT.header("Keep Chat History");
	public static final Setting CHAT_HISTORY = CHAT.toggle("history", "Keep chat after leaving / joining", true);
	public static final Setting CHAT_HISTORY_LINES = CHAT.slider("history_lines", "Messages to keep", 20, 500, 10, 150, v -> String.valueOf(v))
			.visibleIf(() -> CHAT_HISTORY.bool());
	public static final Setting CHAT_HISTORY_MARK = CHAT.toggle("history_mark", "Show a divider after old messages", true)
			.visibleIf(() -> CHAT_HISTORY.bool());
	public static final Setting CHAT_HISTORY_CLEAR = CHAT.button("Saved history", "Clear", () -> ChatHistory.clear())
			.visibleIf(() -> CHAT_HISTORY.bool());
	public static final Setting CHAT_H_UTILS = CHAT.header("Chat Utils (right-click a message)");
	public static final Setting CHAT_UTILS = CHAT.toggle("utils", "Right-click menu", true);
	public static final Setting CHAT_UTILS_MSG = CHAT.toggle("utils_msg", "Entry: Message player", true)
			.visibleIf(() -> CHAT_UTILS.bool());
	public static final Setting CHAT_UTILS_CMD = CHAT.text("utils_cmd", "Private message command", "/msg")
			.visibleIf(() -> CHAT_UTILS.bool() && CHAT_UTILS_MSG.bool());
	public static final Setting CHAT_UTILS_COPY = CHAT.toggle("utils_copy", "Entry: Copy message", true)
			.visibleIf(() -> CHAT_UTILS.bool());
	public static final Setting CHAT_UTILS_NAME = CHAT.toggle("utils_name", "Entry: Copy name", true)
			.visibleIf(() -> CHAT_UTILS.bool());

	public static final Setting CHAT_H_CMD = CHAT.header("Command hotkeys");
	public static final Setting[] CHAT_CMDS = new Setting[5];
	public static final Setting[] CHAT_CMD_KEYS = new Setting[5];
	static {
		for (int i = 0; i < 5; i++) {
			final int n = i;
			CHAT_CMDS[i] = CHAT.text("cmd_" + (i + 1), "Command " + (i + 1) + " (e.g. /home)", "").maxLength(120);
			CHAT_CMD_KEYS[i] = CHAT.keyBind("cmd_key_" + (i + 1), "Key for command " + (i + 1), () -> ChatCommands.run(n));
		}
	}

	// ===================== JenoXx 2.0 (beta.75): neue Mods =====================
	public static final ClientModule FPS_BOOST = new ClientModule(
			"fps_boost", "FPS Boost",
			"More FPS: leaves out what you cannot see anyway - sign text, far chests, frames, particles - and calculates cosmetics and the HUD less often.",
			true, ClientModule.none()).hiddenInMenu();
	public static final Setting FB_H_BG = FPS_BOOST.header("Background");
	public static final Setting FB_BACKGROUND = FPS_BOOST.toggle("background", "Lower FPS when the game is not focused", true);
	public static final Setting FB_BG_FPS = FPS_BOOST.slider("background_fps", "FPS in the background", 10, 60, 10, 20, v -> v + " FPS")
			.visibleIf(() -> FB_BACKGROUND.bool());
	public static final Setting FB_MENU = FPS_BOOST.slider("menu_fps", "FPS while I am idle in a menu", 0, 120, 10, 0, v -> v == 0 ? "No limit" : v + " FPS");
	public static final Setting FB_H_HUD = FPS_BOOST.header("HUD");
	public static final Setting FB_HUD_DRAW = FPS_BOOST.choice("hud_draw", "Draw the HUD", 1, "Every frame", "Only when needed (60x / s)", "Only when needed (30x / s)").visibleIf(() -> HudCanvas.WORKS);
	public static final Setting FB_HUD_RATE = FPS_BOOST.slider("hud_rate", "Refresh HUD values", 0, 60, 5, 20, v -> v == 0 ? "Every frame" : v + "x / s");
	public static final Setting FB_H_SIGNS = FPS_BOOST.header("Signs, frames and hitboxes");
	public static final Setting FB_SIGNS = FPS_BOOST.choice("signs", "Text on signs", 1, "Always", "Only on signs near me", "Only on the sign I look at");
	public static final Setting FB_SIGN_DIST = FPS_BOOST.slider("sign_distance", "Near = within", 4, 64, 4, 20, v -> v + " blocks").visibleIf(() -> FB_SIGNS.get() == 1);
	public static final Setting FB_FRAMES = FPS_BOOST.choice("frames", "Items and maps in item frames", 1, "Always", "Only in frames near me", "Only in the frame I look at")
			.visibleIf(() -> FarCull.STATES);
	public static final Setting FB_FRAME_DIST = FPS_BOOST.slider("frame_distance", "Near = within ", 4, 64, 4, 32, v -> v + " blocks").visibleIf(() -> FarCull.STATES && FB_FRAMES.get() == 1);
	public static final Setting FB_HITBOX = FPS_BOOST.choice("hitboxes", "Hitboxes (Hitbox mod)", 0, "All", "Only near me (24 blocks)", "Only what I look at");
	public static final Setting FB_H_COS = FPS_BOOST.header("Cosmetics");
	public static final Setting FB_COS = FPS_BOOST.choice("cosmetics", "Recalculate cosmetics", 1, "Every frame", "60x / s", "30x / s");
	public static final Setting FB_H_VIEW = FPS_BOOST.header("Do not draw what I cannot see");
	public static final Setting FB_BEHIND = FPS_BOOST.toggle("behind", "Skip animals, monsters and items behind me", true);
	public static final Setting FB_WALLS = FPS_BOOST.toggle("walls", "Skip animals, monsters and items behind walls", true);
	public static final Setting FB_TERRAIN = FPS_BOOST.toggle("terrain", "Search visible chunks less often (with Sodium)", true);
	public static final Setting FB_HOLD = FPS_BOOST.toggle("hold", "Reuse the shapes of animals, monsters and players further away when there are many", true);
	public static final Setting FB_STEADY = FPS_BOOST.toggle("steady", "Show small things less far away while the FPS stay below 60", true);
	public static final Setting FB_PRIO = FPS_BOOST.toggle("priority", "Drawing goes first when the processor is busy (fewer stutters)", true);
	public static final Setting FB_AMBIENT = FPS_BOOST.choice("ambient", "Particles of torches, leaves and water drops", 0, "All", "Half", "Few");
	public static final Setting FB_H_FAR = FPS_BOOST.header("Do not draw things that are far away");
	public static final Setting FB_FAR_ITEMS = FPS_BOOST.slider("far_items", "Dropped items", 0, 128, 8, 48, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	public static final Setting FB_FAR_ORBS = FPS_BOOST.slider("far_orbs", "Experience orbs", 0, 128, 8, 32, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	public static final Setting FB_FAR_FRAMES = FPS_BOOST.slider("far_frames", "Item frames and paintings", 0, 128, 8, 64, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	public static final Setting FB_FAR_STANDS = FPS_BOOST.slider("far_stands", "Armor stands", 0, 128, 8, 64, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	public static final Setting FB_FAR_BLOCKS = FPS_BOOST.slider("far_blocks", "Chests, heads, banners and signs", 0, 64, 4, 48, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	public static final Setting FB_FAR_MOBS = FPS_BOOST.slider("far_mobs", "Animals and monsters", 0, 128, 8, 0, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	public static final Setting FB_FAR_SHADOWS = FPS_BOOST.slider("far_shadows", "Shader shadows of animals, monsters and items", 0, 128, 8, 40, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	public static final Setting FB_FAR_NAMES = FPS_BOOST.slider("far_names", "Name tags", 0, 64, 4, 0, v -> v == 0 ? "Always draw" : "from " + v + " blocks").visibleIf(() -> FarCull.STATES);
	public static final Setting FB_FAR_PARTICLES = FPS_BOOST.slider("far_particles", "Particles", 0, 64, 4, 32, v -> v == 0 ? "Always draw" : "from " + v + " blocks");
	static {
		// keine Mod mehr: nicht im Menue, nicht in der Suche, nicht abschaltbar - laeuft immer mit den Werten von oben
		ClientModule.ALL.remove(FPS_BOOST);
	}

	public static final ClientModule HOST_WORLD = new ClientModule(
			"host_world", "Host World",
			"Opens your singleplayer world for friends over the internet - no port forwarding. Same as Host World in the pause menu.",
			false, ClientModule.none()).withAction(ExtraMods::openHost);

	public static final ClientModule LOW_HP = new ClientModule(
			"low_health", "Low Health Warning",
			"Red, pulsing screen edges and a warning sound when your health gets low.", false, ClientModule.none());
	public static final Setting LH_AT = LOW_HP.slider("at", "Warn at", 1, 10, 1, 4, v -> v + (v == 1 ? " heart" : " hearts"));
	public static final Setting LH_STRENGTH = LOW_HP.slider("strength", "Strength", 10, 100, 5, 80, Setting.PCT);
	public static final Setting LH_PULSE = LOW_HP.toggle("pulse", "Pulse", true);
	public static final Setting LH_SOUND = LOW_HP.toggle("sound", "Warning sound", true);

	public static final Setting LH_COLOR = LOW_HP.color("color", "Colour", 0xC81E24);
	public static final Setting LH_SIZE = LOW_HP.slider("size", "Size of the edge", 50, 250, 10, 100, Setting.PCT);
	public static final Setting LH_REPEAT = LOW_HP.slider("repeat", "Repeat the sound every", 0, 10, 1, 0, v -> v == 0 ? "Only once" : v + " s").visibleIf(() -> LH_SOUND.bool());

	public static final ClientModule MEMORY = new ClientModule(
			"memory", "Memory", "Shows how much RAM Minecraft is using right now.", false, ClientModule.none());
	public static final Setting MEM_FORMAT = MEMORY.choice("format", "Format", 0, "RAM 45%", "1.8 / 4.0 GB", "45%");
	public static final Setting MEM_COLOR = MEMORY.toggle("colour", "Colour by usage", true);
	public static final Setting MEM_WARN = MEMORY.slider("warn", "Red from", 50, 100, 5, 85, Setting.PCT).visibleIf(() -> MEM_COLOR.bool());
	public static final Setting MEM_LABEL = MEMORY.toggle("allocated", "Also show the reserved memory", false);
	public static final HudSettings MEM_HUD = HudSettings.attach(MEMORY, HudSettings.TOP_LEFT, 4, 170, true);

	public static final ClientModule DURABILITY = new ClientModule(
			"durability_alert", "Durability Alert",
			"Warns you with a sound and a HUD line before your tool, weapon or armour breaks.", false, ClientModule.none());
	public static final Setting DA_AT = DURABILITY.slider("at", "Warn at", 5, 50, 5, 10, v -> v + "% left");
	public static final Setting DA_ARMOR = DURABILITY.toggle("armor", "Also check armour", true);
	public static final Setting DA_SOUND = DURABILITY.toggle("sound", "Warning sound", true);
	public static final Setting DA_FORMAT = DURABILITY.choice("format", "Show", 0, "12 left", "5%", "12 left (5%)");
	public static final Setting DA_HUD_ON = DURABILITY.toggle("hud", "Show it on screen (off = only the sound)", true);
	public static final Setting DA_VOLUME = DURABILITY.slider("volume", "Volume", 10, 100, 10, 100, Setting.PCT).visibleIf(() -> DA_SOUND.bool());
	public static final HudSettings DA_HUD = HudSettings.attach(DURABILITY, HudSettings.TOP_CENTER, 0, 44, true);

	public static final ClientModule COMBO = new ClientModule(
			"combo", "Combo Counter", "Counts your hits in a row. Resets when you get hit or stop hitting.",
			false, ClientModule.none());
	public static final Setting CO_RESET = COMBO.slider("reset", "Reset after", 1, 10, 1, 3, v -> v + " s");
	public static final Setting CO_FORMAT = COMBO.choice("format", "Format", 0, "Combo: 5", "5 Combo", "5");
	public static final Setting CO_ZERO = COMBO.toggle("zero", "Show when 0", false);
	public static final Setting CO_BEST = COMBO.toggle("best", "Also show my best combo", false);
	public static final Setting CO_GOLD = COMBO.slider("gold", "Gold from", 2, 30, 1, 5, v -> v + " hits");
	public static final Setting CO_HIT_RESET = COMBO.toggle("hit_reset", "Reset when I get hit", true);
	public static final HudSettings CO_HUD = HudSettings.attach(COMBO, HudSettings.TOP_LEFT, 4, 184, true);

	// ===================== beta.79: Locator Bar, Voice Chat, Action Bar, Shiny Pots =====================
	public static final ClientModule LOCATOR = new ClientModule(
			"locator_bar", "Locator Bar",
			"A bar with the heads of the other players: it shows in which direction they are.",
			false, ClientModule.none());
	public static final Setting LB_STYLE = LOCATOR.choice("style", "Style", 0, "On the XP bar (like Minecraft)", "Compass bar at the top");
	public static final Setting LB_POS = LOCATOR.choice("position", "Position (XP bar look)", 0, "Normal: on the XP bar", "Custom: move it in the HUD editor");
	public static final Setting LB_HEAD = LOCATOR.slider("head_size", "Size of the heads", 5, 12, 1, 8, Setting.PX);
	public static final Setting LB_NAMES = LOCATOR.choice("names", "Names", 0, "When in the middle", "Always", "Never").visibleIf(() -> LB_STYLE.get() == 1);
	public static final Setting LB_DISTANCE = LOCATOR.toggle("distance", "Distance under the name", true).visibleIf(() -> LB_STYLE.get() == 1 && LB_NAMES.get() != 2);
	public static final Setting LB_ARROWS = LOCATOR.toggle("arrows_2", "Arrows when above or below you", false);
	public static final Setting LB_RANGE = LOCATOR.slider("range", "Range", 16, 1000, 16, 512, v -> v + " blocks");
	public static final Setting LB_FOV = LOCATOR.slider("fov", "Field of view", 60, 180, 10, 120, v -> v + "\u00B0");
	public static final Setting LB_WIDTH = LOCATOR.slider("width", "Width", 120, 360, 10, 182, Setting.PX);
	public static final HudSettings LB_HUD = HudSettings.attach(LOCATOR, HudSettings.TOP_CENTER, 0, 40, false, false);

	public static final ClientModule TIER_TAGGER = new ClientModule(
			"tier_tagger", "Tier Tagger",
			"Shows the PvP tier of other players (HT1 to LT5) next to their name. From MCTiers, PvPTiers or SubTiers.",
			false, ClientModule.none())
			.withStatus(TierTagger::status);
	public static final Setting TT_LIST = TIER_TAGGER.choice("list", "Tier list", 0, TierTagger.LISTS);
	public static final Setting TT_MODE = TIER_TAGGER.choice("mode", "Mode", 0, TierTagger.names(0)).visibleIf(() -> TT_LIST.get() == 0);
	public static final Setting TT_MODE_PVP = TIER_TAGGER.choice("mode_pvptiers", "Mode", 0, TierTagger.names(1)).visibleIf(() -> TT_LIST.get() == 1);
	public static final Setting TT_MODE_SUB = TIER_TAGGER.choice("mode_subtiers", "Mode", 0, TierTagger.names(2)).visibleIf(() -> TT_LIST.get() == 2);
	public static final Setting TT_BEST = TIER_TAGGER.toggle("best", "No tier in this mode: show the best one", true)
			.visibleIf(() -> (TT_LIST.get() == 0 ? TT_MODE : TT_LIST.get() == 1 ? TT_MODE_PVP : TT_MODE_SUB).get() != 0);
	public static final Setting TT_H_WHERE = TIER_TAGGER.header("Where");
	public static final Setting TT_TAG = TIER_TAGGER.toggle("nametag", "Above the head", true);
	public static final Setting TT_TAB = TIER_TAGGER.toggle("tab", "In the player list (Tab)", true);
	public static final Setting TT_SELF = TIER_TAGGER.toggle("self", "Also my own tier", true);
	public static final Setting TT_SIDE = TIER_TAGGER.choice("side", "Side", 0, "Before the name", "After the name");
	public static final Setting TT_H_LOOK = TIER_TAGGER.header("Look");
	public static final Setting TT_ICON = TIER_TAGGER.toggle("icon", "Picture of the mode", true);
	public static final Setting TT_BRACKETS = TIER_TAGGER.toggle("brackets", "Brackets: [HT3]", false);
	public static final Setting TT_COLOURS = TIER_TAGGER.choice("colours", "Colours", 0, "By tier", "One colour");
	public static final Setting TT_COLOUR = TIER_TAGGER.color("colour", "Colour", 0xFFFFFF).visibleIf(() -> TT_COLOURS.get() == 1);
	public static final Setting TT_PEAK = TIER_TAGGER.toggle("peak", "Show the highest tier ever reached", false);
	public static final Setting TT_RETIRED = TIER_TAGGER.toggle("retired", "Show retired tiers (RHT1)", true);
	public static final Setting TT_H_KEYS = TIER_TAGGER.header("Hotkeys");
	public static final Setting TT_KEY_LOOK = TIER_TAGGER.keyBind("key_look", "All tiers of the player I look at", TierTagger::inspect);
	public static final Setting TT_KEY_NEXT = TIER_TAGGER.keyBind("key_next", "Next mode", TierTagger::next);

	public static final ClientModule VOICE = new ClientModule(
			"voice_overlay", "Voice Chat Overlay",
			"A cleaner group HUD for Simple Voice Chat: small heads, names and a glow on everyone who is talking. Needs the Simple Voice Chat mod.",
			false, ClientModule.none());
	public static final Setting VC_LAYOUT = VOICE.choice("layout", "Layout", 0, "List", "Heads in a row");
	public static final Setting VC_SELF = VOICE.toggle("self", "Show myself", true);
	public static final Setting VC_ONLY_TALKING = VOICE.toggle("only_talking", "Only who is talking", false);
	public static final Setting VC_GROUP = VOICE.toggle("group", "Group name on top", true);
	public static final Setting VC_NEARBY = VOICE.toggle("nearby", "Also players talking nearby (not in my group)", true);
	public static final Setting VC_STATUS = VOICE.toggle("status", "My microphone status", true);
	public static final Setting VC_TALK_COLOR = VOICE.color("talk_color", "Talking colour", 0x5DE37A);
	public static final Setting VC_HIDE_SVC = VOICE.toggle("hide_svc", "Hide the old group icons of Simple Voice Chat", true);
	public static final HudSettings VC_HUD = HudSettings.attach(VOICE, HudSettings.TOP_LEFT, 6, 40, false, true);

	public static final ClientModule ACTION_BAR = new ClientModule(
			"action_bar", "Action Bar",
			"Move, resize and restyle the message above your hotbar (for example server info or \"Now playing\").",
			false, ClientModule.none());
	public static final Setting AB_HIDE = ACTION_BAR.toggle("hide", "Hide it completely", false);
	public static final Setting AB_TIME = ACTION_BAR.slider("time", "Show time", 50, 300, 25, 100, Setting.PCT);
	public static final Setting AB_FADE = ACTION_BAR.toggle("fade", "Fade in and out", true);
	public static final Setting AB_SLIDE = ACTION_BAR.toggle("slide", "Slide in", true);
	public static final Setting AB_COLORS = ACTION_BAR.toggle("colors", "Keep the colors from the server", true);
	public static final Setting AB_NO_MUSIC = ACTION_BAR.toggle("no_music", "Hide \"Now playing\" from music discs", false);
	public static final Setting AB_HISTORY = ACTION_BAR.slider("history", "Earlier messages above it", 0, 3, 1, 0, v -> v == 0 ? "Off" : v + (v == 1 ? " line" : " lines"));
	public static final HudSettings AB_HUD = HudSettings.attach(ACTION_BAR, HudSettings.BOTTOM_CENTER, 0, 62, true, false).own();

	public static final ClientModule SHINY_POTS = new ClientModule(
			"shiny_pots", "Shiny Pots",
			"Potions shine like enchanted items and get a background in their colour - in your inventory, chests and the hotbar.",
			false, ClientModule.none());
	public static final Setting SHP_GLINT = SHINY_POTS.toggle("glint", "Enchantment shine", true);
	public static final Setting SHP_SLOT = SHINY_POTS.toggle("slot", "Slot background in the potion colour", true);
	public static final Setting SHP_HOTBAR = SHINY_POTS.toggle("hotbar", "Also in the hotbar", true);
	public static final Setting SHP_ALPHA = SHINY_POTS.slider("strength", "Background strength", 10, 100, 5, 50, Setting.PCT);
	public static final Setting SHP_ARROWS = SHINY_POTS.toggle("arrows", "Also tipped arrows", true);

	// ===================== Waypoints (eigener Tab im Menue) =====================
	public static final ClientModule WAYPOINTS = new ClientModule(
			"waypoints", "Waypoints", "Shows your waypoints in the world.", true, ClientModule.none())
			.hiddenInMenu();
	public static final Setting WP_DISTANCE = WAYPOINTS.toggle("show_distance", "Show distance", true);
	public static final Setting WP_COORDS = WAYPOINTS.toggle("show_coords", "Show coordinates", false);
	public static final Setting WP_MARKER = WAYPOINTS.toggle("marker", "Show the marker", true);
	public static final Setting WP_STYLE = WAYPOINTS.choice("look", "Marker", 0, "Crystal", "Map pin", "Arrow", "Badge with letters", "Small diamond");
	public static final Setting WP_BEAM = WAYPOINTS.toggle("beam", "Light beam into the sky", true);
	public static final Setting WP_MOVE = WAYPOINTS.toggle("animated", "Marker turns and floats", true);
	public static final Setting WP_NAME = WAYPOINTS.choice("name", "Show the name", 0, "Always", "When I look at it", "Never");
	public static final Setting WP_BG = WAYPOINTS.toggle("background", "Label background", true);
	public static final Setting WP_FADE = WAYPOINTS.toggle("fade", "Fade near crosshair", true);
	public static final Setting WP_SCALE = WAYPOINTS.slider("scale", "Label size", 50, 200, 5, 100, Setting.PCT);
	public static final Setting WP_SHRINK = WAYPOINTS.toggle("shrink", "Smaller when far away", true);
	public static final Setting WP_MAX_DIST = WAYPOINTS.slider("max_distance", "Max distance", 0, 5000, 50, 0,
			v -> v == 0 ? "Unlimited" : v + " blocks");
	public static final Setting WP_DEATH = WAYPOINTS.toggle("death", "Create a waypoint where you die", false);
	public static final Setting WP_HEADER = WAYPOINTS.header("Waypoint hotkeys (work in game)");
	public static final Setting WP_KEY_ADD = WAYPOINTS.keyBind("key_add", "Add waypoint at my position", Waypoints::addHere);

	private Settings() {}

	/** Anzeige der Tageszeit: 0 Ticks = 06:00 Uhr. */
	public static String formatDayTime(int ticks) {
		int hour = (ticks / 1000 + 6) % 24;
		int minute = (ticks % 1000) * 60 / 1000;
		return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
	}

	/** Gewaehlte Tageszeit in Ticks (Preset oder eigener Wert). */
	public static int selectedDayTime() {
		int p = TIME_PRESET.get();
		return p == 0 ? TIME_VALUE.get() : TIME_PRESETS[p];
	}

	/** Suchbegriffe fuer die Musik-App (leer = jede App). */
	public static String musicKeywords() {
		switch (MUSIC_SOURCE.get()) {
			case 1:
				return "spotify";
			case 2:
				return "chrome,msedge,firefox,brave,opera,vivaldi,arc,yandex";
			case 3:
				return "amazon";
			case 4:
				return "apple,itunes";
			case 5:
				return MUSIC_KEYWORD.getText().trim();
			default:
				return "";
		}
	}

	// ===================== Design (Seite "Design") =====================
	public static final ClientModule DESIGN = new ClientModule(
			"design", "Design", "Light or dark, colours and corners of the JenoXx menus.", true, ClientModule.none())
			.settingsPage();
	public static final Setting TH_H_LOOK = DESIGN.header("Appearance");
	public static final Setting TH_MODE = DESIGN.choice("mode", "Mode", 0, "Dark", "Light")
			.visibleIf(() -> Settings.TH_PRESET.get() != Look.CUSTOM);
	public static final Setting TH_PRESET = DESIGN.choice("preset", "Colour", 0, Look.PRESET_NAMES);
	public static final Setting TH_ACCENT = DESIGN.color("accent", "Button colour", 0xFFFFFF)
			.visibleIf(() -> Settings.TH_PRESET.get() == Look.CUSTOM);
	public static final Setting TH_BG = DESIGN.color("background", "Background colour", 0x101014)
			.visibleIf(() -> Settings.TH_PRESET.get() == Look.CUSTOM);
	public static final Setting TH_H_SHAPE = DESIGN.header("Shape");
	public static final Setting TH_CORNERS = DESIGN.choice("corners", "Corners", 0, "Rounded", "Square");
	public static final Setting TH_LIQUID = DESIGN.toggle("liquid", "Liquid glass (light bends at the edges)", true);
	public static final Setting TH_GLASS = DESIGN.slider("glass", "How clear the glass is", 0, 100, 5, 50, v -> v == 50 ? "Normal" : v + "%");
	public static final Setting TH_DIM = DESIGN.slider("dim", "Darken the world behind menus", 0, 80, 5, 0, v -> v == 0 ? "Off" : v + "%");
	public static final Setting TH_H_MENUS = DESIGN.header("Menus");
	public static final Setting TH_ANIM = DESIGN.toggle("animations", "Smooth menu animations", true);
	public static final Setting TH_MENUS = DESIGN.toggle("custom_menus", "JenoXx title screen and pause menu", false);
	public static final Setting TH_BUTTONS = DESIGN.toggle("restyle_buttons", "All Minecraft buttons in the JenoXx style", false);

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("jenoxxclient.properties");
	}

	public static void load() {
		Properties props = new Properties();
		try (InputStream in = Files.newInputStream(file())) {
			props.load(in);
		} catch (NoSuchFileException e) {
			return; // erster Start: Standardwerte
		} catch (IOException | IllegalArgumentException e) { // IllegalArgument = kaputte Datei, darf den Start nicht verhindern
			JenoXxClient.LOGGER.warn("Einstellungen konnten nicht geladen werden", e);
			return;
		}
		apply(props, m -> true);
		// Update: mit Bildern ist die Shader-Anzeige hoeher - die Pack-Anzeige am alten Standardplatz rutscht darunter
		if (props.getProperty(PACK_HUD.id + "." + PK_STYLE.id) == null && PK_HUD.anchor.get() == HudSettings.TOP_LEFT && PK_HUD.offX.get() == 4 && PK_HUD.offY.get() == 128) {
			PK_HUD.offY.set(138);
		}
		// Update: neue Zeichen fuer "kann treffen" - wer sich selbst etwas eingestellt hatte, behaelt es
		if (props.getProperty(CROSSHAIR.id + "." + CH_IND_STYLE.id) == null) {
			if ("1".equals(props.getProperty(CROSSHAIR.id + ".indicator_mode"))) {
				CH_IND_STYLE.set(CrosshairMarks.COLOUR);
			} else if (CH_IND_SHAPE.get() != 0) {
				CH_IND_STYLE.set(CrosshairMarks.SHAPE);
			}
		}
		// Update: Direction ist jetzt ein Kompass oben in der Mitte - alte Position (Text oben links) nicht uebernehmen
		if (props.getProperty(DIRECTION.id + "." + DIR_STYLE.id) == null) {
			HudRenderer.resetPosition(DIR_HUD);
		}
	}

	/** Werte aus props uebernehmen (nur Module, fuer die include true ist - z. B. fuer Profile). */
	public static void apply(Properties props, java.util.function.Predicate<ClientModule> include) {
		String skies = props.getProperty(CLIENT.id + "." + MY_SKIES.id);
		if (skies != null && include.test(CLIENT)) {
			MY_SKIES.setText(skies); // zuerst: die Himmel-Auswahl braucht die Liste
		}
		SKY_OWN.setText("");
		read(props, include);
		MySkies.restore();
	}

	private static void read(Properties props, java.util.function.Predicate<ClientModule> include) {
		for (ClientModule m : ClientModule.ALL) {
			if (!include.test(m)) {
				continue;
			}
			m.enabled = Boolean.parseBoolean(props.getProperty(m.id, String.valueOf(m.enabled)));
			String keyName = props.getProperty(m.id + ".key");
			if (m == DROP_STACK && keyName != null && props.getProperty(m.id + ".drop_key") == null) {
				// frueher lagen hier beide Tasten: es war die Wurf-Taste, nicht die zum Ein- und Ausschalten
				props = (Properties) props.clone();
				props.setProperty(m.id + ".drop_key", keyName);
				keyName = null;
			}
			if (keyName != null) {
				try {
					m.key = InputConstants.getKey(keyName);
				} catch (RuntimeException e) {
					JenoXxClient.LOGGER.warn("Unbekannte Taste '{}' fuer {}", keyName, m.id);
				}
			}
			for (Setting s : m.persistent()) {
				String v = props.getProperty(m.id + "." + s.id);
				if (v == null) {
					continue;
				}
				switch (s.type) {
					case TEXT -> s.setText(v);
					case KEY -> {
						try {
							s.setKey(InputConstants.getKey(v));
						} catch (RuntimeException ignored) {
							// unbekannte Taste: ignorieren
						}
					}
					default -> {
						try {
							s.set(Integer.parseInt(v.trim()));
						} catch (NumberFormatException ignored) {
							// ungueltiger Wert: Standard behalten
						}
					}
				}
			}
		}
	}

	public static void save() {
		Properties props = collect(m -> true);
		try {
			java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
			props.store(out, "JenoXx Client");
			SafeFile.write(file(), out.toByteArray());
		} catch (IOException e) {
			JenoXxClient.LOGGER.warn("Einstellungen konnten nicht gespeichert werden", e);
		}
	}

	/** Alle Werte als Properties (nur Module, fuer die include true ist). */
	public static Properties collect(java.util.function.Predicate<ClientModule> include) {
		MySkies.remember();
		Properties props = new Properties();
		for (ClientModule m : ClientModule.ALL) {
			if (!include.test(m)) {
				continue;
			}
			props.setProperty(m.id, String.valueOf(FpsCheck.on(m)));
			props.setProperty(m.id + ".key", m.key.getName());
			for (Setting s : m.persistent()) {
				String v = switch (s.type) {
					case TEXT -> s.getText();
					case KEY -> s.getKey().getName();
					default -> String.valueOf(s.get());
				};
				props.setProperty(m.id + "." + s.id, v);
			}
		}
		return props;
	}
}
