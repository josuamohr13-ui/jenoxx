package main

import (
	"bufio"
	"bytes"
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

// Eigenes Fenster unter Linux: das kleine Programm native/window_linux.c steckt in payload/ (ci/unix-launcher.sh).
// Startet es nicht (WebKitGTK fehlt), nimmt openWindow das App-Fenster im Browser.

var ownHelper struct {
	sync.Mutex
	in io.WriteCloser
}

func windowHelper() (string, error) {
	b, err := payload.ReadFile("payload/jenoxx-window")
	if err != nil {
		return "", err
	}
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	f := filepath.Join(wd, "jenoxx-window")
	if old, err := os.ReadFile(f); err != nil || !bytes.Equal(old, b) {
		if err := os.WriteFile(f+".new", b, 0o755); err != nil {
			return "", err
		}
		if err := os.Rename(f+".new", f); err != nil {
			return "", err
		}
	}
	return f, os.Chmod(f, 0o755)
}

func openOwnWindow(u string, width, height int) bool {
	mode := os.Getenv("JENOXX_WINDOW")
	if mode == "browser" {
		return false
	}
	if mode != "own" && exists("/proc/driver/nvidia/version") && len(browserPaths()) > 0 {
		return false // mit dem NVIDIA-Treiber laeuft WebKitGTK oft ruckelig, Chrome nicht
	}
	exe, err := windowHelper()
	if err != nil {
		return false
	}
	wd := filepath.Dir(exe)
	icon := filepath.Join(wd, "icon.png")
	_ = os.WriteFile(icon, iconPNG, 0o644)
	cmd := exec.Command(exe, u, appName, icon, filepath.Join(wd, "window.txt"), fmt.Sprint(width), fmt.Sprint(height))
	in, err := cmd.StdinPipe()
	if err != nil {
		return false
	}
	out, err := cmd.StdoutPipe()
	if err != nil || cmd.Start() != nil {
		return false
	}
	ready := make(chan bool, 2)
	go func() {
		sc := bufio.NewScanner(out)
		for sc.Scan() {
			if l := sc.Text(); l == "ready" {
				ready <- true
			} else if link, ok := strings.CutPrefix(l, "link "); ok && strings.HasPrefix(link, "https://") {
				openLink(link)
			}
		}
		_ = cmd.Wait()
		ready <- false
	}()
	ok := false
	select {
	case ok = <-ready:
	case <-time.After(20 * time.Second):
	}
	if !ok {
		_ = cmd.Process.Kill()
		logln("Eigenes Fenster nicht moeglich - nehme das Browser-Fenster.")
		return false
	}
	ownHelper.Lock()
	ownHelper.in = in
	ownHelper.Unlock()
	return true
}

func frontWindow() {
	ownHelper.Lock()
	defer ownHelper.Unlock()
	if ownHelper.in != nil {
		_, _ = io.WriteString(ownHelper.in, "front\n")
	}
}
