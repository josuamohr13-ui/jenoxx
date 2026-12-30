// Dev JenoXx: das Programm fuer den Besitzer und sein Team. Es ist nur ein Fenster fuer die Seite website/dev/ -
// alles Wichtige (Anmeldung, wer was sehen darf) prueft der Server (friend-server/src/dev.js). Hier stecken keine
// Schluessel. Das Fenster ist dasselbe wie im Launcher (build.sh holt die Dateien von dort).
package main

import (
	_ "embed"
	"os"
	"os/exec"
	"path/filepath"
	"sync/atomic"
)

const appName = "Dev JenoXx"

//go:embed icon.ico
var icon []byte

var mainWindow atomic.Uintptr

func workDir() (string, error) {
	base, err := os.UserCacheDir()
	if err != nil {
		return "", err
	}
	d := filepath.Join(base, "JenoXxDev")
	return d, os.MkdirAll(d, 0o755)
}

func shortcutIcon(dir string) string {
	p := filepath.Join(dir, "icon.ico")
	if _, err := os.Stat(p); err != nil && os.WriteFile(p, icon, 0o644) != nil {
		return ""
	}
	return p
}

func launcherVersion() string { return "1" }

func logln(a ...any) {}

// openAppWindow: ohne WebView2 als App-Fenster von Edge, sonst im normalen Browser.
func openAppWindow(u string, _, _ int, _ string, _ bool) {
	edge := filepath.Join(os.Getenv("ProgramFiles(x86)"), "Microsoft", "Edge", "Application", "msedge.exe")
	if exec.Command(edge, "--app="+u).Start() != nil {
		openLink(u)
	}
}

func main() {
	u := "https://client.jenoxx-client.workers.dev/dev/"
	if t := os.Getenv("JENOXX_DEV_URL"); t != "" { // zum Testen
		u = t
	}
	if !openOwnWindow(u, 1280, 820) {
		openAppWindow(u, 1280, 820, "", false)
		return
	}
	<-windowClosed
}

func exists(p string) bool { _, err := os.Stat(p); return err == nil }
