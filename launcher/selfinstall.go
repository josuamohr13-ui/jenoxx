package main

import (
	"bytes"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
)

// Selbst-Installation: Wer die heruntergeladene JenoXxClient.exe startet, bekommt den Launcher fest
// installiert (%LOCALAPPDATA%\JenoXxClient\JenoXxClient.exe) mit Verknuepfung auf dem Desktop und im
// Startmenue. So muss man nach dem Schliessen nicht wieder die Download-Datei im Browser suchen.
// Updates ersetzen danach die installierte Datei. JENOXX_PORTABLE=1 schaltet das ab.

const installExeName = "JenoXxClient.exe"

func installedExePath() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	return filepath.Join(wd, installExeName), nil
}

// selfInstall installiert bei Bedarf und startet die installierte Kopie.
// true = die installierte Kopie laeuft jetzt, dieser Prozess soll sich beenden.
func selfInstall(args []string) bool {
	if runtime.GOOS != "windows" || os.Getenv("JENOXX_PORTABLE") == "1" {
		return false
	}
	exe, err := os.Executable()
	if err != nil {
		return false
	}
	if r, err := filepath.EvalSymlinks(exe); err == nil {
		exe = r
	}
	target, err := installedExePath()
	if err != nil {
		return false
	}
	if strings.EqualFold(filepath.Clean(exe), filepath.Clean(target)) {
		ensureShortcuts(target) // laeuft schon installiert: nur fehlende Verknuepfungen ergaenzen
		return false
	}
	if !sameFile(exe, target) {
		if err := copyExe(exe, target); err != nil {
			// installierte Kopie laeuft evtl. gerade (Datei gesperrt): dann diese hier normal nutzen,
			// ausser es gibt schon eine installierte Kopie - die wird unten gestartet
			if !exists(target) {
				logln("Installation nicht moeglich, starte direkt: " + err.Error())
				return false
			}
		}
	}
	ensureShortcuts(target)
	cmd := exec.Command(target, args...)
	cmd.Dir = filepath.Dir(target)
	return cmd.Start() == nil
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

// ensureShortcuts legt fehlende "JenoXx Client"-Verknuepfungen an (ueber Windows Script Host).
func ensureShortcuts(target string) {
	var missing []string
	for _, d := range shortcutDirs() {
		if !exists(d) {
			continue
		}
		lnk := filepath.Join(d, appName+".lnk")
		if !exists(lnk) {
			missing = append(missing, lnk)
		}
	}
	if len(missing) == 0 {
		return
	}
	q := func(s string) string { return "'" + strings.ReplaceAll(s, "'", "''") + "'" }
	var script strings.Builder
	script.WriteString("$w = New-Object -ComObject WScript.Shell;")
	for _, lnk := range missing {
		script.WriteString("$s = $w.CreateShortcut(" + q(lnk) + ");")
		script.WriteString("$s.TargetPath = " + q(target) + ";")
		script.WriteString("$s.WorkingDirectory = " + q(filepath.Dir(target)) + ";")
		script.WriteString("$s.IconLocation = " + q(target+",0") + ";")
		script.WriteString("$s.Description = " + q(appName) + ";")
		script.WriteString("$s.Save();")
	}
	cmd := exec.Command("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", script.String())
	hideWindow(cmd)
	if err := cmd.Run(); err != nil {
		logln("Verknuepfung konnte nicht angelegt werden: " + err.Error())
	}
}
