//go:build !windows

package main

// Linux und macOS: Browser, Ordner, Arbeitsspeicher, Menue-Eintrag. Das eigene Fenster steht in window_linux.go und
// window_darwin.go. Geht es nicht, laeuft die Oberflaeche in Chrome, Edge, Brave oder Chromium, sonst im normalen Browser.

import (
	"errors"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
)

// start fuehrt ein Programm aus und wartet im Hintergrund (sonst bliebe es als Zombie stehen).
func start(name string, args ...string) error {
	cmd := exec.Command(name, args...)
	if err := cmd.Start(); err != nil {
		return err
	}
	go func() { _ = cmd.Wait() }()
	return nil
}

func opener() string {
	if runtime.GOOS == "darwin" {
		return "/usr/bin/open"
	}
	return "xdg-open"
}

func openLink(u string)     { _ = start(opener(), u) }
func openFolder(dir string) { _ = start(opener(), dir) }

func openExternal(u string) {
	if strings.HasPrefix(u, "https://") || strings.HasPrefix(u, "http://") {
		openLink(u)
	}
}

func showFile(path string) {
	if runtime.GOOS == "darwin" {
		_ = start(opener(), "-R", path)
		return
	}
	openFolder(filepath.Dir(path))
}

// browserPaths: Browser, die eine Seite als eigenes Fenster ohne Adressleiste zeigen koennen.
func browserPaths() []string {
	var out []string
	if runtime.GOOS == "darwin" {
		home, _ := os.UserHomeDir()
		for _, n := range []string{"Google Chrome", "Microsoft Edge", "Brave Browser", "Chromium", "Vivaldi"} {
			for _, d := range []string{"/Applications", filepath.Join(home, "Applications")} {
				out = append(out, filepath.Join(d, n+".app", "Contents", "MacOS", n))
			}
		}
		return out
	}
	for _, n := range []string{"google-chrome-stable", "google-chrome", "microsoft-edge-stable", "microsoft-edge", "brave-browser", "chromium", "chromium-browser", "vivaldi-stable"} {
		if p, err := exec.LookPath(n); err == nil {
			out = append(out, p)
		}
	}
	return out
}

func registerLinks(string)       {}
func allowForeground()           {}
func driverFpsCap() int          { return 0 }
func amdSoftware() string        { return "" }
func hideWindow(*exec.Cmd)       {}
func gamePriority(*exec.Cmd)     {}
func refreshShellIcons([]string) {}

func createShortcut(lnkPath, target, workDir, iconPath, description string) error {
	return errors.New("Verknuepfungen gibt es nur unter Windows")
}

// Hier gibt es keinen Schutz wie unter Windows (DPAPI). Die Konto-Dateien sind nur fuer den eigenen Benutzer lesbar (0600).
func protectData(plain []byte) ([]byte, error) { return plain, nil }
func unprotectData(enc []byte) ([]byte, error) { return enc, nil }

func totalRAMMB() int {
	if runtime.GOOS == "darwin" {
		b, err := exec.Command("/usr/sbin/sysctl", "-n", "hw.memsize").Output()
		if err != nil {
			return 0
		}
		n, _ := strconv.ParseInt(strings.TrimSpace(string(b)), 10, 64)
		return int(n >> 20)
	}
	b, _ := os.ReadFile("/proc/meminfo")
	for _, l := range strings.Split(string(b), "\n") {
		if f := strings.Fields(l); len(f) >= 2 && f[0] == "MemTotal:" {
			n, _ := strconv.Atoi(f[1])
			return n >> 10
		}
	}
	return 0
}

// lastingExe: Programm fuer den Konto-Wechsel im Spiel. Aus einem AppImage heraus ist das die feste Kopie, denn der eigene
// Pfad verschwindet, sobald der Launcher zu ist.
func lastingExe(exe string) string {
	if appImage() != "" {
		if wd, err := workDir(); err == nil && exists(filepath.Join(wd, "JenoXxClient")) {
			return filepath.Join(wd, "JenoXxClient")
		}
	}
	return exe
}

// installUnix (Linux): feste Kopie in den Launcher-Daten und ein Eintrag im Startmenue, auch fuer jenoxx://-Links der Website.
// Auf dem Mac liegt das Programm als App dort, wo der Benutzer sie hinzieht.
func installUnix() {
	if runtime.GOOS != "linux" || os.Getenv("JENOXX_PORTABLE") == "1" || strings.TrimSpace(updateURLTxt) == "" {
		return
	}
	exe, err := os.Executable()
	if err != nil {
		return
	}
	if r, err := filepath.EvalSymlinks(exe); err == nil {
		exe = r
	}
	wd, err := workDir()
	if err != nil {
		return
	}
	target := filepath.Join(wd, "JenoXxClient")
	// Eine aeltere Datei (z. B. ein altes AppImage in Downloads) darf die inzwischen aktualisierte Kopie nicht ersetzen
	mark := filepath.Join(wd, "installed-version")
	b, _ := os.ReadFile(mark)
	have := strings.TrimSpace(string(b))
	if exe != target && (!exists(target) || have == "" || compareVersions(launcherVersion(), have) > 0) {
		if err := copyExe(exe, target); err != nil {
			logln("Launcher konnte nicht installiert werden: " + err.Error())
			return
		}
		have = ""
	}
	if exe == target || have == "" {
		_ = os.WriteFile(mark, []byte(launcherVersion()+"\n"), 0o644)
	}
	_ = os.Chmod(target, 0o755)
	icon := filepath.Join(wd, "icon.png")
	_ = os.WriteFile(icon, iconPNG, 0o644)
	data := os.Getenv("XDG_DATA_HOME")
	if data == "" {
		home, err := os.UserHomeDir()
		if err != nil {
			return
		}
		data = filepath.Join(home, ".local", "share")
	}
	dir := filepath.Join(data, "applications")
	entry := "[Desktop Entry]\nType=Application\nName=" + appName + "\nComment=Minecraft Launcher\nExec=\"" + target + "\" %u\nIcon=" + icon +
		"\nTerminal=false\nStartupWMClass=jenoxx-client\nCategories=Game;\nMimeType=x-scheme-handler/jenoxx;\n"
	file := filepath.Join(dir, "jenoxx-client.desktop")
	if old, _ := os.ReadFile(file); string(old) == entry {
		return
	}
	if os.MkdirAll(dir, 0o755) == nil && os.WriteFile(file, []byte(entry), 0o644) == nil {
		_ = start("update-desktop-database", dir)
		_ = start("xdg-mime", "default", "jenoxx-client.desktop", "x-scheme-handler/jenoxx")
	}
}
