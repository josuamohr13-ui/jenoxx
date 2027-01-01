package main

import (
	"os"
	"testing"
)

// Der Schalter gehoert dem Launcher und dem Spiel: ohne Datei an, sonst gilt, was zuletzt in der Datei steht.
func TestDiscordSwitch(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	t.Setenv("HOME", t.TempDir())
	if !discordShown() {
		t.Error("ohne Datei soll er an sein")
	}
	for _, on := range []bool{false, true, false} {
		if err := setDiscordShown(on); err != nil || discordShown() != on {
			t.Errorf("umschalten auf %v: %v, zeigt %v", on, err, discordShown())
		}
	}
	if err := os.WriteFile(discordPath(), []byte("on\r\n"), 0o644); err != nil || !discordShown() {
		t.Error("im Spiel eingeschaltet, der Launcher zeigt es nicht")
	}
}
