package main

import (
	"bytes"
	"compress/gzip"
	"encoding/base64"
	"encoding/json"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestBugReportIsClean(t *testing.T) {
	mc := t.TempDir()
	t.Setenv("USERPROFILE", `C:\Users\Max Muster`)
	t.Setenv("HOME", `C:\Users\Max Muster`)
	p := Profile{ID: "x", Name: "Test", MC: "1.21.11", RAM: 4096}
	dir := profileGameDir(mc, p)
	os.MkdirAll(filepath.Join(dir, "logs"), 0o755)
	nbt := "\x0a\x00\x00\x09\x00\x07servers\x0a\x00\x00\x00\x01\x08\x00\x02ip\x00\x15play.geheim.example:25\x08\x00\x04name\x00\x0dMein Freundsv\x00\x00"
	os.WriteFile(filepath.Join(dir, "servers.dat"), []byte(nbt), 0o644)
	secret := strings.Repeat("aB3_", 20)
	log := "[12:00:00] [Render thread/INFO]: Setting user: Spieler_1\n" +
		"[12:00:01] [Render thread/INFO]: [CHAT] <Freund> meine Adresse\n" +
		"[12:00:01] [Render thread/INFO]: Connecting to mc.andere.net, 25565\n" +
		"[12:00:02] [Render thread/ERROR]: C:\\Users\\Max Muster\\x C:/Users/mustermann/AppData/a.jar Spieler_1 85.12.4.9:25565 a@b.de\n" +
		"[12:00:02] [main/INFO]: play.geheim.example MEIN freundsv 127.0.0.1 token=abcdef123456 " + secret + " 069a79f4-44e9-4726-a5be-fca90e38aaf5\n" +
		"\tat net.minecraft.client.renderer.GameRenderer.renderLevelWithAVeryLongMethodNameForTesting(GameRenderer.java:12)\n"
	os.WriteFile(filepath.Join(dir, "logs", "latest.log"), []byte(log), 0o644)
	msg, d := buildBug(mc, p, "Spieler_1", "Bei Spieler_1 geht nichts", false, true, true)
	for _, bad := range []string{"Spieler_1", "Freund", "freundsv", "andere.net", "geheim", "mustermann", "Muster\\", "85.12", "a@b.de", "abcdef123456", secret, "069a79f4"} {
		if strings.Contains(d.Log, bad) {
			t.Errorf("%q steht noch im Log:\n%s", bad, d.Log)
		}
	}
	for _, good := range []string{"GameRenderer.java:12", "127.0.0.1", "ERROR"} {
		if !strings.Contains(d.Log, good) {
			t.Errorf("%q fehlt", good)
		}
	}
	if msg["t"] != "Bei <player> geht nichts" {
		t.Errorf("Text: %v", msg["t"])
	}
	parts, err := d.pack()
	if err != nil || len(parts) == 0 {
		t.Fatal(err)
	}
	raw, _ := base64.RawURLEncoding.DecodeString(strings.Join(parts, ""))
	z, err := gzip.NewReader(bytes.NewReader(raw))
	if err != nil {
		t.Fatal(err)
	}
	var back bugData
	if json.NewDecoder(z).Decode(&back) != nil || back.Log != d.Log {
		t.Error("Bericht kommt nicht heil an")
	}
	if bugID("A", "crash-1.txt") != bugID("a", "crash-1.txt") || bugID("a", "") == bugID("a", "") {
		t.Error("Nummer")
	}
}
