package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"testing"
	"time"
)

// Echter Start auf Linux und Mac (nur in ci/unix-test): Minecraft, Java, Fabric und Mod laden, das Spiel bis zum Titelbild
// starten. Laeuft mit erfundenem Offline-Namen; an Mojang geht dabei nichts.
func TestRealStart(t *testing.T) {
	if os.Getenv("JENOXX_RUN_TEST") != "1" {
		t.Skip("nur in ci/unix-test")
	}
	os.Setenv("JENOXX_PORTABLE", "1")
	p := Profile{ID: "ci", Name: "CI", MC: mcVersion, RAM: 2048, Loader: ""}
	profiles.mu.Lock()
	profiles.list = append(profiles.list, p)
	profiles.mu.Unlock()
	if err := runInstall("ci", false); err != nil {
		t.Fatal("Installation: ", err)
	}
	p, _ = profiles.get("ci")
	if err := startGame(p, session{Name: "JxTest", UUID: strings.Repeat("0", 31) + "1", Token: "0"}); err != nil {
		t.Fatal("Start: ", err)
	}
	mc, _ := minecraftDir()
	log := filepath.Join(profileGameDir(mc, p), "logs", "latest.log")
	want := []string{"Loading Minecraft", "JenoXx Client geladen", "Game took"} // Ton gibt es auf den Testrechnern nicht
	for i := 0; i < 50; i++ {
		time.Sleep(2 * time.Second)
		b, _ := os.ReadFile(log)
		ok := true
		for _, w := range want {
			ok = ok && strings.Contains(string(b), w)
		}
		if ok {
			t.Logf("Spiel laeuft nach %d s", i*2)
			time.Sleep(15 * time.Second)
			b, _ = os.ReadFile(log)
			for _, l := range strings.Split(string(b), "\n") {
				if strings.Contains(l, "ERROR") || strings.Contains(l, "jenoxx") || strings.Contains(l, "OpenGL") {
					t.Log(l)
				}
			}
			stopAll()
			return
		}
		if len(runningIDs()) == 0 && i > 3 {
			break
		}
	}
	shown := ""
	ps, _ := exec.Command("ps", "ax", "-o", "args").Output()
	for _, l := range strings.Split(string(ps), "\n") {
		if strings.Contains(l, "osascript") || strings.Contains(l, "GLFW") {
			shown += "\nMELDUNG: " + l
		}
	}
	b, _ := os.ReadFile(log)
	t.Fatalf("Spiel kam nicht hoch. Log:\n%s\n--- Ausgabe:\n%s\n%s", b, strings.Join(lastGameLog("ci"), "\n"), shown)
}

func stopAll() {
	games.Lock()
	defer games.Unlock()
	for _, g := range games.m {
		g.stopped = true
		_ = g.cmd.Process.Kill()
	}
}
