package main

import (
	"bytes"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Direkter Start von Minecraft (ohne den offiziellen Launcher).

type runningGame struct {
	cmd     *exec.Cmd
	started time.Time
	stopped bool // vom Nutzer beendet (kein Absturz)
	profile string
	account string // UUID des Kontos, mit dem gespielt wird
	name    string // Spielername
	server  string // wo gerade gespielt wird (Statistik)
	first   string // erster Server dieser Sitzung
}

// Laufende Spiele: Schluessel = Profil-ID + "|" + Konto-UUID + "#" + Zaehler. Ein Profil kann beliebig oft
// laufen (auch mit demselben Konto; auf Online-Servern geht das aber nur mit verschiedenen Konten).
var games = struct {
	sync.Mutex
	m   map[string]*runningGame
	seq int
}{m: map[string]*runningGame{}}

func gameKey(profile, account string) string { return profile + "|" + account }

func isRunning(id string) bool {
	games.Lock()
	defer games.Unlock()
	for _, g := range games.m {
		if g.profile == id {
			return true
		}
	}
	return false
}

// runningAs: Spielernamen, mit denen das Profil gerade laeuft.
func runningAs(id string) (names, uuids []string) {
	games.Lock()
	defer games.Unlock()
	for _, g := range games.m {
		if g.profile == id {
			names = append(names, g.name)
			uuids = append(uuids, g.account)
		}
	}
	return
}

func runningIDs() []string {
	games.Lock()
	defer games.Unlock()
	seen := map[string]bool{}
	var out []string
	for _, g := range games.m {
		if !seen[g.profile] {
			seen[g.profile] = true
			out = append(out, g.profile)
		}
	}
	return out
}

// stopGame beendet alle Instanzen eines Profils.
func stopGame(id string) error {
	games.Lock()
	var list []*runningGame
	for _, g := range games.m {
		if g.profile == id {
			g.stopped = true
			list = append(list, g)
		}
	}
	games.Unlock()
	if len(list) == 0 {
		return errors.New("Spiel laeuft nicht")
	}
	var last error
	for _, g := range list {
		if g.cmd.Process != nil {
			if err := g.cmd.Process.Kill(); err != nil {
				last = err
			}
		}
	}
	return last
}

// prefixWriter schreibt Prozessausgabe zeilenweise ins Protokoll (ohne Token).
type prefixWriter struct {
	prefix string
	secret string
	buf    []byte
	sink   func(string) // optional: bekommt jede (geschwaerzte) Zeile ohne Praefix
}

func (w *prefixWriter) Write(p []byte) (int, error) {
	w.buf = append(w.buf, p...)
	for {
		i := bytes.IndexByte(w.buf, '\n')
		if i < 0 {
			break
		}
		line := strings.TrimRight(string(w.buf[:i]), "\r")
		w.buf = w.buf[i+1:]
		if w.secret != "" {
			line = strings.ReplaceAll(line, w.secret, "***")
		}
		if strings.TrimSpace(line) != "" {
			if w.sink != nil {
				w.sink(line)
			}
			logln(w.prefix + line)
		}
	}
	return len(p), nil
}

// launchVars baut die Platzhalter fuer die Startargumente.
func launchVars(mcDir, gameDir, versionID, vanillaID string, v *version, s session, classpath string) map[string]string {
	return map[string]string{
		"auth_player_name":    s.Name,
		"version_name":        versionID,
		"game_directory":      gameDir,
		"assets_root":         filepath.Join(mcDir, "assets"),
		"game_assets":         filepath.Join(mcDir, "assets"),
		"assets_index_name":   v.Assets,
		"auth_uuid":           s.UUID,
		"auth_access_token":   s.Token,
		"auth_session":        "token:" + s.Token + ":" + s.UUID,
		"clientid":            "",
		"auth_xuid":           "",
		"user_type":           "msa",
		"user_properties":     "{}",
		"version_type":        orDefault(v.Type, "release"),
		"natives_directory":   filepath.Join(mcDir, "versions", versionID, "natives"),
		"launcher_name":       "JenoXx",
		"launcher_version":    "1.0",
		"classpath":           classpath,
		"library_directory":   filepath.Join(mcDir, "libraries"),
		"classpath_separator": classpathSep(),
	}
}

func orDefault(s, d string) string {
	if s == "" {
		return d
	}
	return s
}

// commandFor setzt Java-Pfad, Profil-JVM-Argumente, Version-JVM-Argumente, Hauptklasse und Spielargumente zusammen.
func commandFor(javaExe string, p Profile, v *version, vars map[string]string) []string {
	jvm, game := buildArgs(v, vars)
	args := append([]string(nil), strings.Fields(p.javaArgs())...)
	args = append(args, jvm...)
	args = append(args, subPackJVM(p)...)        // Mods der Unterpacks zusaetzlich laden
	args = append(args, essentialOrderJVM(p)...) // Essential vor allen anderen preLaunch-Mods starten
	if wd, err := workDir(); err == nil {
		args = append(args, "-Djenoxx.home="+wd) // Launcher-Ordner fuer den Mod (Cloud-Sync-Schalter im Spiel)
	}
	args = append(args, "-Djenoxx.restart=1") // dieser Launcher kann das Spiel nach Hotwire wieder oeffnen (restart.go)
	if runtime.GOOS != "windows" { // dort heisst das Programm anders: fuer den Konto-Wechsel im Spiel
		if exe, err := os.Executable(); err == nil {
			args = append(args, "-Djenoxx.exe="+lastingExe(exe))
		}
	}
	if c := driverFpsCap(); c > 0 {
		args = append(args, fmt.Sprintf("-Djenoxx.fpscap=%d", c)) // FPS Boost zeigt im Spiel, dass der Treiber bremst
	}
	args = append(args, v.MainClass)
	args = append(args, game...)
	args = append(args, extraGameArgs(p)...)
	return append([]string{javaExe}, args...)
}

func launchGame(p Profile, account string) error {
	s, err := auth.sessionFor(account)
	if err != nil {
		return err
	}
	return startGame(p, s)
}

func startGame(p Profile, s session) error {
	mcDir, err := minecraftDir()
	if err != nil {
		return err
	}
	if p.VersionID == "" {
		return errors.New("Profil ist noch nicht installiert")
	}
	v, vanillaID, err := loadMerged(mcDir, p.VersionID)
	if err != nil {
		return fmt.Errorf("Versionsdaten fehlen - bitte Profil installieren/reparieren: %w", err)
	}
	cp, err := classpathOf(v, mcDir, vanillaID)
	if err != nil {
		return err
	}
	gameDir := profileGameDir(mcDir, p)
	if err := os.MkdirAll(gameDir, 0o755); err != nil {
		return err
	}
	_ = os.Remove(restartFile(gameDir)) // Wunsch aus einem frueheren Start
	fixEssentialBreakers(p) // z. B. NotSoEssential: blockiert Essential
	if err := syncThemeToGame(gameDir, settings.get()); err != nil {
		ui.log("Design konnte nicht ins Spiel uebernommen werden: " + err.Error())
	}
	if err := writeGameOptions(gameDir, gameOptions(settings.get())); err != nil {
		ui.log("options.txt konnte nicht angepasst werden: " + err.Error())
	}
	p = windowed(p, settings.get())
	if err := validateJVMArgs(p.JVMArgs); err != nil {
		return err
	}
	if err := validateJavaPath(p.JavaPath); err != nil {
		return err
	}
	javaExe, live := strings.TrimSpace(p.JavaPath), false
	if jx := liveJavaFor(p, v.JavaVersion.MajorVersion); jx != "" {
		javaExe, live = jx, true
	}
	if javaExe == "" {
		if javaExe, err = ensureRuntime(mcDir, v.JavaVersion.Component); err != nil {
			return err
		}
	}
	vars := launchVars(mcDir, gameDir, p.VersionID, vanillaID, v, s, cp)
	argv := commandFor(javaExe, p, v, vars)
	if live {
		argv = append(append([]string{argv[0]}, liveJavaArgs()...), argv[1:]...)
	}

	cmd := exec.Command(argv[0], argv[1:]...)
	cmd.Dir = gameDir
	ring := newRing(300)
	g := &runningGame{cmd: cmd, profile: p.ID, account: s.UUID, name: s.Name}
	shown, ended := make(chan struct{}), make(chan struct{})
	var once sync.Once
	w := &prefixWriter{prefix: "[MC] ", secret: s.Token, sink: func(line string) {
		if strings.Contains(line, "on register of jdk.test.whitebox") { // nur Rauschen vom Hotwire-Java
			return
		}
		ring.add(line)
		noteServerLine(line, p.ID)
		g.noteLine(line)
		if gameShown(line) {
			once.Do(func() { close(shown) })
		}
	}}
	cmd.Stdout, cmd.Stderr = w, w
	hideWindow(cmd)
	if !settings.get().NormalPriority {
		gamePriority(cmd)
	}
	if err := cmd.Start(); err != nil {
		return fmt.Errorf("Java konnte nicht gestartet werden: %w", err)
	}
	games.Lock()
	g.started = time.Now()
	games.seq++
	key := gameKey(p.ID, s.UUID) + "#" + strconv.Itoa(games.seq) // jede Instanz eigen (auch gleiches Konto)
	games.m[key] = g
	games.Unlock()
	beginGameLog(p.ID, ring)
	profiles.update(p.ID, func(q *Profile) { q.LastPlayed = time.Now().Format(time.RFC3339) })
	logln("Minecraft " + p.MC + " gestartet als " + s.Name)
	ui.emit(event{Type: "game", State: "started", Text: p.ID})
	go announceReady(p.ID, shown, ended)

	go func() {
		err := cmd.Wait()
		close(ended)
		elapsed := time.Since(g.started)
		games.Lock()
		stopped := g.stopped
		delete(games.m, key)
		lastGameEnd = time.Now()
		games.Unlock()
		_ = profiles.load() // ein zweites Launcher-Fenster kann inzwischen etwas geaendert haben
		profiles.update(p.ID, func(q *Profile) { q.PlaySeconds += int64(elapsed.Seconds()) })
		code := 0
		if cmd.ProcessState != nil {
			code = normExit(cmd.ProcessState.ExitCode())
		}
		crashed := err != nil && code != 0 && !stopped
		if crashed && live {
			early := true
			select {
			case <-shown:
				early = false
			default:
			}
			if early || javaCrashed(gameDir, g.started) { // dieses Profil vertraegt das Hotwire-Java nicht
				profiles.update(p.ID, func(q *Profile) { q.NoLive = liveJavaVersion })
				logln("Profil startet ab jetzt mit dem normalen Java.")
			}
			if early {
				if q, ok := profiles.get(p.ID); ok {
					q.Server, q.world = p.Server, p.world
					ui.emit(event{Type: "game", State: "stopped", Text: p.ID, OK: true})
					if err := startGame(q, s); err == nil {
						return
					}
				}
			}
		}
		if crashed {
			report := findCrashReport(gameDir, g.started)
			d := analyzeCrash(ring.snapshot(), readHead(report, 96<<10), code)
			if report != "" {
				d.Report = filepath.Base(report)
			}
			d.At = time.Now().Format(time.RFC3339)
			if q, ok := profiles.get(p.ID); ok {
				d.Fix = usefulFix(q, gameDir, d.Fix)
			}
			setCrash(p.ID, d)
			logln(fmt.Sprintf("Minecraft ist abgestuerzt (Code %d): %s", code, d.Title))
		} else {
			logln("Minecraft wurde beendet.")
		}
		endSession(p, g, crashed)
		again, want := restartWish(gameDir, g.started)
		want = want && !stopped && !crashed
		ui.emit(event{Type: "game", State: "stopped", Text: p.ID, OK: !crashed})
		if want {
			restartGame(p.ID, s.UUID, again)
			return
		}
		cloud.srv.afterGame(crashed)
		cloudNow(p.ID) // Aenderungen aus dem Spiel sichern - auf anderen PCs kommen sie dann an
	}()
	return nil
}
