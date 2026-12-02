package main

import (
	"bytes"
	"encoding/binary"
	"encoding/json"
	"os"
	"path/filepath"
	"testing"
)

func nbtStr(b *bytes.Buffer, s string) {
	_ = binary.Write(b, binary.BigEndian, uint16(len(s)))
	b.WriteString(s)
}

// servers.dat wie vom Spiel: Compound "" { List "servers" of Compound { name, ip, icon, hidden:byte } }
func TestReadServersDat(t *testing.T) {
	var b bytes.Buffer
	b.WriteByte(10)
	nbtStr(&b, "")
	b.WriteByte(9)
	nbtStr(&b, "servers")
	b.WriteByte(10)
	_ = binary.Write(&b, binary.BigEndian, int32(2))
	for _, s := range [][2]string{{"Hypixel", "mc.hypixel.net"}, {"Mein Server", "play.example.org:25570"}} {
		b.WriteByte(1)
		nbtStr(&b, "hidden")
		b.WriteByte(0)
		b.WriteByte(8)
		nbtStr(&b, "name")
		nbtStr(&b, s[0])
		b.WriteByte(8)
		nbtStr(&b, "ip")
		nbtStr(&b, s[1])
		b.WriteByte(8)
		nbtStr(&b, "icon")
		nbtStr(&b, "iVBORw0KGgo=")
		b.WriteByte(0)
	}
	b.WriteByte(0)
	p := filepath.Join(t.TempDir(), "servers.dat")
	if err := os.WriteFile(p, b.Bytes(), 0o644); err != nil {
		t.Fatal(err)
	}
	list := readServersDat(p)
	if len(list) != 2 || list[0].Name != "Hypixel" || list[1].IP != "play.example.org:25570" || list[0].Icon != "iVBORw0KGgo=" {
		t.Fatalf("falsch gelesen: %+v", list)
	}
}

func TestNoteServerLine(t *testing.T) {
	t.Setenv("LOCALAPPDATA", t.TempDir())
	noteServerLine("[12:00:01] [Render thread/INFO]: Connecting to Mc.Hypixel.net, 25565", "p1")
	noteServerLine("[12:00:02] [Render thread/INFO]: Connecting to play.example.org, 25570", "p1")
	noteServerLine("[12:00:03] [Render thread/INFO]: Connecting to 127.0.0.1, 51234", "p1") // Welt-Hosting
	noteServerLine("[12:00:04] [Render thread/INFO]: Connecting to mc.hypixel.net, 25565", "p2")
	list := loadRecentServers()
	if len(list) != 2 || list[0].Address != "mc.hypixel.net" || list[0].Profile != "p2" || list[1].Address != "play.example.org:25570" {
		t.Fatalf("Liste falsch: %+v", list)
	}
}

func TestChatText(t *testing.T) {
	for raw, want := range map[string]string{
		`"§aHallo §lWelt"`:                        "Hallo Welt",
		`{"text":"A","extra":[{"text":"B"},"C"]}`: "ABC",
		`[{"text":"X"},{"text":"Y"}]`:             "XY",
	} {
		if got := chatText(json.RawMessage(raw)); got != want {
			t.Errorf("%s -> %q, erwartet %q", raw, got, want)
		}
	}
}

func TestMultiInstanceKeys(t *testing.T) {
	games.Lock()
	games.m[gameKey("prof", "a")] = &runningGame{profile: "prof", account: "a", name: "Anna"}
	games.m[gameKey("prof", "b")] = &runningGame{profile: "prof", account: "b", name: "Ben"}
	games.Unlock()
	defer func() {
		games.Lock()
		games.m = map[string]*runningGame{}
		games.Unlock()
	}()
	if !isRunning("prof") || isRunning("other") {
		t.Fatal("isRunning falsch")
	}
	names, _ := runningAs("prof")
	if len(names) != 2 || len(runningIDs()) != 1 {
		t.Fatalf("runningAs/runningIDs falsch: %v %v", names, runningIDs())
	}
}
