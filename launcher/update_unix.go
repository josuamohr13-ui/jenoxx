//go:build !windows

package main

// Selbst-Update unter Linux (AppImage oder tar.gz mit dem Programm) und auf dem Mac (zip mit der App).

import (
	"archive/tar"
	"compress/gzip"
	"errors"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
)

// replaceUnix laedt das Paket, ersetzt den Launcher und liefert, wie er neu startet.
func replaceUnix(exe, url, sha string) (func() error, error) {
	if img := appImage(); img != "" {
		tmp := img + ".new"
		defer os.Remove(tmp)
		if err := downloadChecked(url, tmp, sha, 300<<20); err != nil {
			return nil, fmt.Errorf("AppImage kann nicht ersetzt werden (liegt es in einem geschuetzten Ordner?): %w", err)
		}
		if err := os.Chmod(tmp, 0o755); err != nil {
			return nil, err
		}
		return func() error { return start(img, "-updated") }, os.Rename(tmp, img)
	}
	wd, err := workDir()
	if err != nil {
		return nil, err
	}
	pack := filepath.Join(wd, "update.pack")
	defer os.Remove(pack)
	if err := downloadChecked(url, pack, sha, 300<<20); err != nil {
		return nil, err
	}
	if runtime.GOOS == "darwin" {
		app, err := swapApp(exe, pack)
		return func() error { return start("/usr/bin/open", "-n", app, "--args", "-updated") }, err
	}
	if err := untarProgram(pack, exe); err != nil {
		return nil, err
	}
	return func() error { return start(exe, "-updated") }, nil
}

// untarProgram holt die Datei "JenoXxClient" aus dem Paket und setzt sie an die Stelle des laufenden Programms.
func untarProgram(pack, exe string) error {
	f, err := os.Open(pack)
	if err != nil {
		return err
	}
	defer f.Close()
	z, err := gzip.NewReader(f)
	if err != nil {
		return err
	}
	t := tar.NewReader(z)
	for {
		h, err := t.Next()
		if err == io.EOF {
			return errors.New("im Update fehlt das Programm")
		}
		if err != nil {
			return err
		}
		if h.Typeflag != tar.TypeReg || filepath.Base(h.Name) != "JenoXxClient" {
			continue
		}
		tmp := exe + ".new"
		out, err := os.OpenFile(tmp, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o755)
		if err != nil {
			return fmt.Errorf("Launcher-Datei kann nicht ersetzt werden (liegt sie in einem geschuetzten Ordner?): %w", err)
		}
		_, err = io.Copy(out, io.LimitReader(t, 300<<20))
		if e := out.Close(); err == nil {
			err = e
		}
		if err == nil {
			err = os.Rename(tmp, exe)
		}
		if err != nil {
			os.Remove(tmp)
		}
		return err
	}
}

// swapApp tauscht die ganze App aus: ".../JenoXx Client.app/Contents/MacOS/JenoXxClient".
func swapApp(exe, pack string) (string, error) {
	app := filepath.Dir(filepath.Dir(filepath.Dir(exe)))
	if !strings.HasSuffix(app, ".app") {
		return "", errors.New("der Launcher laeuft nicht als App")
	}
	if strings.Contains(app, "/AppTranslocation/") {
		return "", errors.New("Bitte zieh die App \"JenoXx Client\" zuerst in den Ordner Programme.")
	}
	tmp, err := os.MkdirTemp(filepath.Dir(app), ".jenoxx-update-")
	if err != nil {
		return "", fmt.Errorf("App kann nicht ersetzt werden (keine Rechte fuer den Ordner?): %w", err)
	}
	defer os.RemoveAll(tmp)
	if out, err := exec.Command("/usr/bin/ditto", "-x", "-k", pack, tmp).CombinedOutput(); err != nil {
		return "", fmt.Errorf("Update laesst sich nicht auspacken: %s", strings.TrimSpace(string(out)))
	}
	apps, _ := filepath.Glob(filepath.Join(tmp, "*.app"))
	if len(apps) != 1 || !exists(filepath.Join(apps[0], "Contents", "MacOS", "JenoXxClient")) {
		return "", errors.New("im Update fehlt die App")
	}
	old := filepath.Join(tmp, "alt")
	if err := os.Rename(app, old); err != nil {
		return "", err
	}
	if err := os.Rename(apps[0], app); err != nil {
		_ = os.Rename(old, app)
		return "", err
	}
	return app, nil
}
