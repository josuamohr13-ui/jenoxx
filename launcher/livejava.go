package main

import (
	"archive/tar"
	"archive/zip"
	"compress/gzip"
	"crypto/sha512"
	"encoding/hex"
	"errors"
	"io"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// Java fuer Hotwire: das freie JetBrains Runtime (GPLv2 mit Classpath-Ausnahme, github.com/JetBrains/JetBrainsRuntime) kann
// laufende Klassen ganz neu aufbauen. Nur damit lassen sich Mods, die Minecraft umbauen, ohne Neustart einbauen. Es kommt direkt
// von JetBrains, mit fester Version und Pruefsumme, und wird im Hintergrund geholt: bis es da ist, startet Minecraft wie immer mit
// dem Java von Mojang.

const (
	liveJavaVersion = "25.0.5.1"
	liveJavaBuild   = "b635.117"
	liveJavaURL     = "https://cache-redirector.jetbrains.com/intellij-jbr/"
)

// liveJavaSum: amtliche SHA-512-Summen von JetBrains (Adresse + ".checksum").
var liveJavaSum = map[string]string{
	"windows/amd64": "8a655a7e9e2bf4c9f36321256582e44282c699ddd3ae66cb0f113ceec70eeba912a9e1b6433796837e11ac97de32f27ab567e1badbe54ee60266eb902a4cce4d",
	"linux/amd64":   "ded03b3348312b8e0007c7cb8b5155b7126f3882486af637be58824adce60b3b43aca73e5bcbd922bfce1a32103415fa86dbb77d7a587dfc65e88366b504c549",
	"darwin/amd64":  "ae93fccb822b449ea84a68d2fcb3537699e54b7a6736adc1c45559fb67ccdb00fda152d7aa384f5001459c1b7aea5bcdf6195557b60a5734a5641139ea347d62",
	"darwin/arm64":  "8f405933c326fc254874c599517a21f91848c2d2bcd9097b7b408d8b0b88702dcb2f7d80fcf1963a8ec3f6900d833eb763dfc67e70fabdf85f994f6d80ae6262",
}

func liveJavaFile() string {
	plat := map[string]string{"windows/amd64": "windows-x64", "linux/amd64": "linux-x64", "darwin/amd64": "osx-x64", "darwin/arm64": "osx-aarch64"}[runtime.GOOS+"/"+runtime.GOARCH]
	if plat == "" {
		return ""
	}
	ext := ".tar.gz"
	if runtime.GOOS == "windows" {
		ext = ".zip"
	}
	return "jbr-" + liveJavaVersion + "-" + plat + "-" + liveJavaBuild + ext
}

func liveJavaDir() (string, error) {
	wd, err := workDir()
	return filepath.Join(wd, "live-java"), err
}

func liveJavaHome() (string, error) {
	d, err := liveJavaDir()
	return filepath.Join(d, liveJavaVersion+"-"+liveJavaBuild), err
}

func liveJavaExe(home string) string {
	switch runtime.GOOS {
	case "windows":
		return filepath.Join(home, "bin", "java.exe")
	case "darwin":
		return filepath.Join(home, "Contents", "Home", "bin", "java")
	}
	return filepath.Join(home, "bin", "java")
}

// liveJavaFor: das Hotwire-Java fuer dieses Profil, oder "" wenn es fehlt oder nicht passt.
func liveJavaFor(p Profile, major int) string {
	if settings.get().NoLiveJava || p.NoLive == liveJavaVersion || p.isVanilla() || strings.TrimSpace(p.JavaPath) != "" || major < 21 || major > 25 {
		return ""
	}
	low := strings.ToLower(p.javaArgs())
	for _, no := range []string{"usezgc", "useshenandoah", "useparallel", "useepsilon", "usejvmci", "graal"} { // das geht nur mit G1
		if strings.Contains(low, no) {
			return ""
		}
	}
	home, err := liveJavaHome()
	if err != nil || !exists(liveJavaExe(home)) {
		return ""
	}
	return liveJavaExe(home)
}

func liveJavaArgs() []string {
	return []string{"-XX:+UseG1GC", "-XX:+AllowEnhancedClassRedefinition", "-XX:+UnlockDiagnosticVMOptions", "-XX:+WhiteBoxAPI",
		"-XX:+EnableDynamicAgentLoading", "-Djdk.attach.allowAttachSelf=true", "--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow", "-Djenoxx.live=1"}
}

var (
	liveJavaLock sync.Mutex
	liveJavaBusy atomic.Bool
)

// wantLiveJava: nur laden, wenn es ueberhaupt ein Profil gibt, das etwas davon hat.
func wantLiveJava() bool {
	if settings.get().NoLiveJava || liveJavaFile() == "" {
		return false
	}
	for _, p := range profiles.all() {
		if !p.isVanilla() && strings.TrimSpace(p.JavaPath) == "" && p.LastPlayed != "" && p.NoLive != liveJavaVersion && (strings.HasPrefix(p.MC, "1.21") || strings.HasPrefix(p.MC, "26.")) {
			return true
		}
	}
	return false
}

// loadLiveJava holt das Java im Hintergrund. Waehrend gespielt wird, wartet es, damit nichts ruckelt.
func loadLiveJava() {
	time.Sleep(3 * time.Second)
	for gamesRunning() {
		time.Sleep(20 * time.Second)
	}
	if !wantLiveJava() {
		return
	}
	liveJavaBusy.Store(true) // Fenster zu: erst fertig laden, dann enden (stillNeeded)
	defer liveJavaBusy.Store(false)
	if err := ensureLiveJava(); err != nil {
		logln("Java fuer Hotwire: " + err.Error() + " (Mods brauchen so lange einen Schnell-Neustart)")
	}
}

func ensureLiveJava() error {
	liveJavaLock.Lock()
	defer liveJavaLock.Unlock()
	home, err := liveJavaHome()
	if err != nil {
		return err
	}
	if exists(liveJavaExe(home)) {
		return nil
	}
	name, sum := liveJavaFile(), liveJavaSum[runtime.GOOS+"/"+runtime.GOARCH]
	if name == "" || sum == "" {
		return errors.New("gibt es fuer dieses System nicht")
	}
	dir := filepath.Dir(home)
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return err
	}
	pack, tmp := filepath.Join(dir, "download.part"), filepath.Join(dir, "unpack.part")
	defer os.Remove(pack)
	defer os.RemoveAll(tmp)
	if err := getParts(liveJavaURL+name, pack, false); err != nil {
		if err = getParts(liveJavaURL+name, pack, true); err != nil {
			return err
		}
	}
	if got, err := fileSHA512(pack); err != nil || !strings.EqualFold(got, sum) {
		return errors.New("Pruefsumme stimmt nicht")
	}
	_ = os.RemoveAll(tmp)
	if strings.HasSuffix(name, ".zip") {
		err = unzipJava(pack, tmp)
	} else {
		err = untarJava(pack, tmp)
	}
	if err != nil {
		return err
	}
	if !exists(liveJavaExe(tmp)) {
		return errors.New("das Programm java fehlt")
	}
	if err := os.Rename(tmp, home); err != nil {
		return err
	}
	entries, _ := os.ReadDir(dir) // aeltere Versionen; laeuft eine noch, bleibt sie bis zum naechsten Mal
	for _, e := range entries {
		if e.IsDir() && e.Name() != filepath.Base(home) {
			_ = os.RemoveAll(filepath.Join(dir, e.Name()))
		}
	}
	logln("Java fuer Hotwire ist bereit: Mods starten jetzt ohne Neustart.")
	ui.emit(event{Type: "live", OK: true})
	return nil
}

func fileSHA512(path string) (string, error) {
	f, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer f.Close()
	h := sha512.New()
	_, err = io.Copy(h, f)
	return hex.EncodeToString(h.Sum(nil)), err
}

// javaTarget: Platz einer Datei aus dem Archiv ohne den obersten Ordner; "" = nicht noetig.
func javaTarget(dest, name string) (string, error) {
	_, rest, _ := strings.Cut(strings.TrimPrefix(filepath.ToSlash(name), "./"), "/")
	if rest == "" || strings.HasSuffix(rest, "/src.zip") || strings.HasPrefix(rest, "jmods/") || strings.Contains(rest, "/jmods/") || strings.HasSuffix(rest, ".pdb") {
		return "", nil
	}
	if !filepath.IsLocal(filepath.FromSlash(rest)) {
		return "", errors.New("unsicherer Pfad im Java-Archiv")
	}
	return filepath.Join(dest, filepath.FromSlash(rest)), nil
}

func writeJavaFile(to string, r io.Reader, mode os.FileMode) error {
	if err := os.MkdirAll(filepath.Dir(to), 0o755); err != nil {
		return err
	}
	f, err := os.OpenFile(to, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o644|mode&0o111)
	if err != nil {
		return err
	}
	_, err = io.Copy(f, r)
	if e := f.Close(); err == nil {
		err = e
	}
	return err
}

func unzipJava(pack, dest string) error {
	z, err := zip.OpenReader(pack)
	if err != nil {
		return err
	}
	defer z.Close()
	for _, f := range z.File {
		to, err := javaTarget(dest, f.Name)
		if err != nil {
			return err
		}
		if to == "" || f.FileInfo().IsDir() {
			continue
		}
		r, err := f.Open()
		if err != nil {
			return err
		}
		err = writeJavaFile(to, r, f.Mode())
		r.Close()
		if err != nil {
			return err
		}
	}
	return nil
}

func untarJava(pack, dest string) error {
	f, err := os.Open(pack)
	if err != nil {
		return err
	}
	defer f.Close()
	g, err := gzip.NewReader(f)
	if err != nil {
		return err
	}
	t := tar.NewReader(g)
	for {
		h, err := t.Next()
		if err == io.EOF {
			return nil
		}
		if err != nil {
			return err
		}
		to, err := javaTarget(dest, h.Name)
		if err != nil {
			return err
		}
		if to == "" {
			continue
		}
		switch h.Typeflag {
		case tar.TypeReg:
			err = writeJavaFile(to, t, h.FileInfo().Mode())
		case tar.TypeSymlink:
			rel, e := filepath.Rel(dest, filepath.Join(filepath.Dir(to), filepath.FromSlash(h.Linkname)))
			if e != nil || filepath.IsAbs(h.Linkname) || !filepath.IsLocal(rel) {
				return errors.New("unsicherer Pfad im Java-Archiv")
			}
			if err = os.MkdirAll(filepath.Dir(to), 0o755); err == nil {
				err = os.Symlink(h.Linkname, to)
			}
		}
		if err != nil {
			return err
		}
	}
}

// javaCrashed: ist Java selbst abgestuerzt (nicht nur das Spiel)?
func javaCrashed(gameDir string, since time.Time) bool {
	files, _ := filepath.Glob(filepath.Join(gameDir, "hs_err_pid*.log"))
	for _, f := range files {
		if i, err := os.Stat(f); err == nil && i.ModTime().After(since) {
			return true
		}
	}
	return false
}
