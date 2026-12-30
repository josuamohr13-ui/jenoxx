// Eigenes Fenster unter Linux: GTK 3 und WebKitGTK 4.1 (auf den meisten Desktops schon da). Der Launcher startet es mit
//   jenoxx-window <adresse> <titel> <symbol> <merkdatei> <breite> <hoehe>
// Ausgabe: "ready" (Seite steht), "link <adresse>" (im Browser oeffnen). Eingabe: "front"; Ende der Eingabe = Launcher ist weg.
// Fehlt eine der Bibliotheken, startet es gar nicht erst und der Launcher nimmt den Browser.
// Befehle der Oberflaeche wie im Windows-Fenster: siehe "Eigenes Fenster" in ui/index.html.
#include <gtk/gtk.h>
#include <webkit2/webkit2.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#pragma GCC diagnostic ignored "-Wdeprecated-declarations"

static GtkWindow *win;
static WebKitWebView *view;
static char *base, *state_file;
static GdkEventButton press;
static gboolean maximized;
static int width = 1280, height = 800;

static const char *BRIDGE =
	"(function(){var l=[];window.chrome=window.chrome||{};window.chrome.webview={"
	"postMessage:function(m){window.webkit.messageHandlers.jx.postMessage(String(m))},"
	"addEventListener:function(t,f){if(t==='message')l.push(f)}};"
	"window.__jxSay=function(m){l.forEach(function(f){f({data:m})})}})()";

static void say(const char *what, const char *arg) {
	printf(arg ? "%s %s\n" : "%s\n", what, arg);
	fflush(stdout);
}

static void tell_state(void) {
	webkit_web_view_run_javascript(view, maximized ? "window.__jxSay&&__jxSay('max')" : "window.__jxSay&&__jxSay('normal')", NULL, NULL, NULL);
}

static void on_message(WebKitUserContentManager *m, WebKitJavascriptResult *r, gpointer d) {
	char *s = jsc_value_to_string(webkit_javascript_result_get_js_value(r));
	int edge = !strcmp(s, "size-top") ? GDK_WINDOW_EDGE_NORTH : !strcmp(s, "size-topleft") ? GDK_WINDOW_EDGE_NORTH_WEST
		: !strcmp(s, "size-topright") ? GDK_WINDOW_EDGE_NORTH_EAST : -1;
	if (!strcmp(s, "drag")) gtk_window_begin_move_drag(win, press.button, press.x_root, press.y_root, press.time);
	else if (edge >= 0) gtk_window_begin_resize_drag(win, edge, press.button, press.x_root, press.y_root, press.time);
	else if (!strcmp(s, "min")) gtk_window_iconify(win);
	else if (!strcmp(s, "max")) maximized ? gtk_window_unmaximize(win) : gtk_window_maximize(win);
	else if (!strcmp(s, "close")) gtk_window_close(win);
	g_free(s);
}

static gboolean on_press(GtkWidget *w, GdkEventButton *e, gpointer d) {
	press = *e; // zum Verschieben braucht GTK den echten Klick
	return FALSE;
}

static gboolean on_state(GtkWidget *w, GdkEventWindowState *e, gpointer d) {
	gboolean m = (e->new_window_state & GDK_WINDOW_STATE_MAXIMIZED) != 0;
	if (m != maximized) { maximized = m; tell_state(); }
	return FALSE;
}

static gboolean on_configure(GtkWidget *w, GdkEventConfigure *e, gpointer d) {
	if (!maximized && !(gdk_window_get_state(gtk_widget_get_window(w)) & GDK_WINDOW_STATE_FULLSCREEN)) gtk_window_get_size(win, &width, &height);
	return FALSE;
}

static void on_destroy(GtkWidget *w, gpointer d) {
	FILE *f = fopen(state_file, "w");
	if (f) { fprintf(f, "%d %d %d\n", width, height, maximized); fclose(f); }
	gtk_main_quit();
}

static void on_load(WebKitWebView *v, WebKitLoadEvent e, gpointer d) {
	static gboolean told;
	if (e != WEBKIT_LOAD_FINISHED) return;
	tell_state();
	if (!told) { told = TRUE; say("ready", NULL); }
}

static gboolean on_fail(WebKitWebView *v, WebKitLoadEvent e, char *uri, GError *err, gpointer d) {
	if (e == WEBKIT_LOAD_STARTED && !g_error_matches(err, WEBKIT_NETWORK_ERROR, WEBKIT_NETWORK_ERROR_CANCELLED) && !strcmp(uri, base)) exit(3);
	return FALSE;
}

static void on_crash(WebKitWebView *v, WebKitWebProcessTerminationReason r, gpointer d) {
	static int n;
	if (++n > 3) exit(4);
	webkit_web_view_reload(v);
}

// Nur unsere Seite im Fenster, alles andere im normalen Browser
static gboolean on_policy(WebKitWebView *v, WebKitPolicyDecision *p, WebKitPolicyDecisionType t, gpointer d) {
	if (t == WEBKIT_POLICY_DECISION_TYPE_RESPONSE) return FALSE;
	WebKitNavigationAction *a = webkit_navigation_policy_decision_get_navigation_action(WEBKIT_NAVIGATION_POLICY_DECISION(p));
	const char *u = webkit_uri_request_get_uri(webkit_navigation_action_get_request(a));
	if (t == WEBKIT_POLICY_DECISION_TYPE_NAVIGATION_ACTION && (g_str_has_prefix(u, base) || g_str_has_prefix(u, "blob:") || g_str_has_prefix(u, "about:"))) return FALSE;
	if (!strpbrk(u, "\r\n")) say("link", u);
	webkit_policy_decision_ignore(p);
	return TRUE;
}

static gboolean on_input(GIOChannel *c, GIOCondition cond, gpointer d) {
	char *line = NULL;
	GIOStatus s = g_io_channel_read_line(c, &line, NULL, NULL, NULL);
	if (s == G_IO_STATUS_EOF || s == G_IO_STATUS_ERROR) { gtk_widget_destroy(GTK_WIDGET(win)); return FALSE; }
	if (line && g_str_has_prefix(line, "front")) gtk_window_present(win);
	g_free(line);
	return TRUE;
}

int main(int argc, char **argv) {
	if (argc < 7) return 2;
	base = argv[1]; state_file = argv[4];
	width = g_ascii_strtoll(argv[5], NULL, 10); height = g_ascii_strtoll(argv[6], NULL, 10);
	if (!access("/proc/driver/nvidia/version", F_OK)) setenv("WEBKIT_DISABLE_DMABUF_RENDERER", "1", 0); // sonst bleibt das Fenster dort oft leer
	g_set_prgname("jenoxx-client"); // gleicher Name wie der Eintrag im Startmenue: ein Symbol in der Leiste
	g_set_application_name(argv[2]);
	if (!gtk_init_check(&argc, &argv)) return 2;
	gdk_set_program_class("jenoxx-client");
	// ohne atoi und scanf: die verlangen sonst ein sehr neues Linux (glibc 2.38)
	int m = 0;
	char *old = NULL, *p;
	if (g_file_get_contents(state_file, &old, NULL, NULL)) {
		gint64 w = g_ascii_strtoll(old, &p, 10), h = g_ascii_strtoll(p, &p, 10), x = g_ascii_strtoll(p, &p, 10);
		if (w >= 700 && h >= 450 && w < 10000 && h < 10000) { width = w; height = h; m = x == 1; }
		g_free(old);
	}
	// Desktops ohne Transparenz zeigen sonst einen weissen Rand
	GtkCssProvider *css = gtk_css_provider_new();
	gtk_css_provider_load_from_data(css, "window { background: #0b0b0d; } window decoration { border-radius: 0; } window.solid-csd decoration { background: #0b0b0d; border: 0; box-shadow: none; }", -1, NULL);
	gtk_style_context_add_provider_for_screen(gdk_screen_get_default(), GTK_STYLE_PROVIDER(css), GTK_STYLE_PROVIDER_PRIORITY_APPLICATION);

	win = GTK_WINDOW(gtk_window_new(GTK_WINDOW_TOPLEVEL));
	gtk_window_set_title(win, argv[2]);
	gtk_window_set_icon_from_file(win, argv[3], NULL);
	gtk_window_set_default_size(win, width, height);
	gtk_window_set_position(win, GTK_WIN_POS_CENTER);
	// Leere, unsichtbare Titelleiste: GTK zeichnet dann Schatten und Raender zum Vergroessern, die Knoepfe hat die Oberflaeche
	GtkWidget *bar = gtk_fixed_new();
	gtk_widget_set_no_show_all(bar, TRUE);
	gtk_window_set_titlebar(win, bar);

	WebKitUserContentManager *ucm = webkit_user_content_manager_new();
	g_signal_connect(ucm, "script-message-received::jx", G_CALLBACK(on_message), NULL);
	webkit_user_content_manager_register_script_message_handler(ucm, "jx");
	webkit_user_content_manager_add_script(ucm, webkit_user_script_new(BRIDGE, WEBKIT_USER_CONTENT_INJECT_TOP_FRAME, WEBKIT_USER_SCRIPT_INJECT_AT_DOCUMENT_START, NULL, NULL));
	view = WEBKIT_WEB_VIEW(webkit_web_view_new_with_user_content_manager(ucm));
	WebKitSettings *st = webkit_web_view_get_settings(view);
	webkit_settings_set_javascript_can_access_clipboard(st, TRUE);
	webkit_settings_set_media_playback_requires_user_gesture(st, FALSE);
	GdkRGBA bg = { 0.043, 0.043, 0.051, 1 };
	webkit_web_view_set_background_color(view, &bg);
	g_signal_connect(view, "button-press-event", G_CALLBACK(on_press), NULL);
	g_signal_connect(view, "load-changed", G_CALLBACK(on_load), NULL);
	g_signal_connect(view, "load-failed", G_CALLBACK(on_fail), NULL);
	g_signal_connect(view, "web-process-terminated", G_CALLBACK(on_crash), NULL);
	g_signal_connect(view, "decide-policy", G_CALLBACK(on_policy), NULL);
	g_signal_connect(win, "window-state-event", G_CALLBACK(on_state), NULL);
	g_signal_connect(win, "configure-event", G_CALLBACK(on_configure), NULL);
	g_signal_connect(win, "destroy", G_CALLBACK(on_destroy), NULL);
	gtk_container_add(GTK_CONTAINER(win), GTK_WIDGET(view));
	if (m) gtk_window_maximize(win);
	webkit_web_view_load_uri(view, base);
	gtk_widget_show_all(GTK_WIDGET(win));
	g_io_add_watch(g_io_channel_unix_new(0), G_IO_IN | G_IO_HUP | G_IO_ERR, on_input, NULL);
	gtk_main();
	return 0;
}
