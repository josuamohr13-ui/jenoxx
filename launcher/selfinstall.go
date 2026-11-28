package main

import (
	"bytes"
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

// ensureShortcuts legt fehlende "JenoXx Client"-Verknuepfungen an (ueber IShellLink, siehe shortcut_windows.go).
func ensureShortcuts(target string) {
	for _, d := range shortcutDirs() {
		if !exists(d) {
			continue
		}
		lnk := filepath.Join(d, appName+".lnk")
		if exists(lnk) {
			continue
		}
		if err := createShortcut(lnk, target, filepath.Dir(target), target, appName); err != nil {
			logln("Verknuepfung konnte nicht angelegt werden: " + err.Error())
		}
	}
}
