package main

import (
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"io"
	"os"
	"path/filepath"
	"runtime"
	"strings"
)

// Selbst-Installation: Die heruntergeladene JenoXxClient.exe legt eine feste Kopie unter
// %LOCALAPPDATA%\JenoXxClient\JenoXxClient.exe an und dazu eine Verknuepfung auf dem Desktop und im
// Startmenue. So muss man nach dem Schliessen nicht wieder die Download-Datei im Browser suchen.
//
// Bewusst schlicht, damit Virenscanner das nicht fuer Schadsoftware halten: keine Skripte, kein PowerShell,
// kein versteckter Neustart. Der Launcher laeuft einfach weiter; ab dem naechsten Mal startet man ihn ueber
// die Verknuepfung. Updates ersetzen danach die installierte Datei. JENOXX_PORTABLE=1 schaltet das ab.

const installExeName = "JenoXxClient.exe"

func installedExePath() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(wd, installExeName), nil
}

// selfInstall richtet Kopie und Verknuepfungen ein (laeuft im Hintergrund, Fehler sind nicht schlimm).
func selfInstall() {
	if runtime.GOOS != "windows" || os.Getenv("JENOXX_PORTABLE") == "1" {
		return
	}
	// Lokale Test-Builds (ohne Update-Adresse) duerfen nie den echten Launcher ersetzen oder Verknuepfungen
	// umbiegen - sonst startet man ueber den Desktop einen Build, der sich nie mehr aktualisiert.
	if strings.TrimSpace(updateURLTxt) == "" {
		return
	}
	exe, err := os.Executable()
	if err != nil {
		return
	}
	if r, err := filepath.EvalSymlinks(exe); err == nil {
		exe = r
	}
	target, err := installedExePath()
	if err != nil {
		return
	}
	if !strings.EqualFold(filepath.Clean(exe), filepath.Clean(target)) && !sameFile(exe, target) {
		if err := copyExe(exe, target); err != nil {
			logln("Launcher konnte nicht installiert werden: " + err.Error())
			if !exists(target) {
				return
			}
		}
	}
	ensureShortcuts(target)
}

func sameFile(a, b string) bool {
	x, err := os.ReadFile(a)
	if err != nil {
		return false
	}
	y, err := os.ReadFile(b)
	return err == nil && bytes.Equal(x, y)
}

func copyExe(src, dst string) error {
	if err := os.MkdirAll(filepath.Dir(dst), 0o755); err != nil {
		return err
	}
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	tmp := dst + ".new"
	out, err := os.Create(tmp)
	if err != nil {
		return err
	}
	if _, err := io.Copy(out, in); err != nil {
		out.Close()
		os.Remove(tmp)
		return err
	}
	if err := out.Close(); err != nil {
		os.Remove(tmp)
		return err
	}
	if exists(dst) {
		old := dst + ".old"
		_ = os.Remove(old)
		if err := os.Rename(dst, old); err != nil {
			os.Remove(tmp)
			return err
		}
	}
	return os.Rename(tmp, dst)
}

// shortcutDirs: Desktop und Startmenue des Benutzers.
func shortcutDirs() []string {
	var dirs []string
	if home, err := os.UserHomeDir(); err == nil {
		dirs = append(dirs, filepath.Join(home, "Desktop"))
	}
	if ad := os.Getenv("APPDATA"); ad != "" {
		dirs = append(dirs, filepath.Join(ad, "Microsoft", "Windows", "Start Menu", "Programs"))
	}
	return dirs
}

// shortcutIcon schreibt das aktuelle Symbol als eigene Datei (Name enthaelt eine Pruefsumme). Aendert sich das
// Symbol, aendert sich auch der Pfad - Windows kann dann kein altes Bild aus seinem Zwischenspeicher zeigen.
func shortcutIcon(dir string) string {
	sum := sha256.Sum256(iconICO)
	name := "icon-" + hex.EncodeToString(sum[:4]) + ".ico"
	p := filepath.Join(dir, name)
	if !exists(p) {
		if err := os.WriteFile(p, iconICO, 0o644); err != nil {
			return ""
		}
	}
	if old, err := filepath.Glob(filepath.Join(dir, "icon-*.ico")); err == nil {
		for _, o := range old {
			if filepath.Base(o) != name {
				_ = os.Remove(o)
			}
		}
	}
	return p
}

// ensureShortcuts legt fehlende "JenoXx Client"-Verknuepfungen an (ueber IShellLink, siehe shortcut_windows.go)
// und erneuert vorhandene, wenn sich das Symbol geaendert hat (sonst zeigt der Desktop noch das alte).
func ensureShortcuts(target string) {
	if inTempDir(target) {
		return // nie auf eine Datei im Temp-Ordner zeigen (wird irgendwann geloescht)
	}
	icon := shortcutIcon(filepath.Dir(target))
	if icon == "" {
		icon = target
	}
	stamp := filepath.Join(filepath.Dir(target), "shortcut-icon.txt")
	old, _ := os.ReadFile(stamp)
	renew := string(old) != filepath.Base(icon)
	var changed []string
	for _, d := range shortcutDirs() {
		if !exists(d) {
			continue
		}
		lnk := filepath.Join(d, appName+".lnk")
		if exists(lnk) && !renew {
			continue
		}
		if err := createShortcut(lnk, target, filepath.Dir(target), icon, appName); err != nil {
			logln("Verknuepfung konnte nicht angelegt werden: " + err.Error())
			continue
		}
		changed = append(changed, lnk)
	}
	if renew {
		_ = os.WriteFile(stamp, []byte(filepath.Base(icon)), 0o644)
	}
	if len(changed) > 0 {
		refreshShellIcons(changed)
	}
}

// inTempDir: liegt p im Temp-Ordner des Benutzers?
func inTempDir(p string) bool {
	tmp := filepath.Clean(os.TempDir())
	rel, err := filepath.Rel(tmp, filepath.Clean(p))
	return err == nil && rel != ".." && !strings.HasPrefix(rel, ".."+string(filepath.Separator)) && !filepath.IsAbs(rel)
}
