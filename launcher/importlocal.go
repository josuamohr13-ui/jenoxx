package main

import (
	"archive/zip"
	"bufio"
	"crypto/sha1"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"sort"
	"strings"
	"time"
)

// Import aus anderen Launchern/Clients auf dem PC: OneClient, NoRisk, CurseForge, Modrinth App, Prism/MultiMC,
// ATLauncher, GDLauncher, Feather, Lunar, Ender Client und der offizielle Launcher. Gefunden werden die Instanzen
// (Version, Loader, Mods), importiert wird in ein neues JenoXx-Profil: Mods, Konfiguration, Pakete, Welten, Optionen.
// Der Browser bekommt nur IDs - Pfade kommen nie von aussen, es wird immer neu gesucht.

type localInst struct {
	ID         string `json:"id"`
	Launcher   string `json:"launcher"`
	Name       string `json:"name"`
	MC         string `json:"mc"`
	Loader     string `json:"loader"`
	Mods       int    `json:"mods"`
	Packs      int    `json:"packs"`
	Worlds     int    `json:"worlds"`
	HasConfig  bool   `json:"hasConfig"`
	HasOptions bool   `json:"hasOptions"`
	LastPlayed string `json:"lastPlayed,omitempty"`
	Supported  bool   `json:"supported"`
	Note       string `json:"note,omitempty"`

	dir       string   // Spielordner der Instanz
	shared    string   // zweiter Ordner fuer config/options (z. B. OneClient: gemeinsames .minecraft)
	modsDir   string   // Ordner mit den Mod-Jars
	extraMods []string // Jars ausserhalb des Mod-Ordners (z. B. NoRisk-Cache)
	worldDirs []string
	last      time.Time
}

var (
	reLogMC     = regexp.MustCompile(`Loading Minecraft (\S+) with (Fabric|Quilt) Loader`)
	reVerPrefix = regexp.MustCompile(`(?:^|[^0-9.])((?:1\.\d{1,2}(?:\.\d{1,2})?)|(?:2\d\.\d{1,2}(?:\.\d{1,2})?))(?:[^0-9.]|$)`)
)

// ---------- Suche ----------

// appDataDirs: Ordner, in denen andere Launcher ihre Daten ablegen.
func appDataDirs() []string {
	if d := os.Getenv("APPDATA"); d != "" {
		return []string{d}
	}
	home, _ := os.UserHomeDir()
	if runtime.GOOS == "darwin" {
		return []string{filepath.Join(home, "Library", "Application Support")}
	}
	out := []string{filepath.Join(home, ".local", "share"), filepath.Join(home, ".config")}
	flat, _ := filepath.Glob(filepath.Join(home, ".var", "app", "*", "data")) // Flatpak
	return append(out, flat...)
}

func scanLocalInstances() []localInst {
	var out []localInst
	seen := map[string]bool{}
	for _, d := range appDataDirs() {
		for _, in := range scanInstancesIn(d) {
			if !seen[in.dir] {
				seen[in.dir] = true
				out = append(out, in)
			}
		}
	}
	return out
}

func scanInstancesIn(appData string) []localInst {
	home, _ := os.UserHomeDir()
	mcDir, _ := minecraftDir()
	var out []localInst
	add := func(in localInst) {
		if in.dir == "" {
			return
		}
		if in.modsDir == "" {
			in.modsDir = filepath.Join(in.dir, "mods")
		}
		if mcDir != "" && strings.HasPrefix(strings.ToLower(filepath.Base(in.dir)), "jenoxx-") &&
			strings.EqualFold(filepath.Dir(in.dir), mcDir) {
			return // eigene Profile
		}
		finishInst(&in)
		if in.Mods == 0 && (in.shared != "" || in.Worlds == 0) {
			return // leere Instanz (bei OneClient zaehlen die gemeinsamen Ordner nicht)
		}
		out = append(out, in)
	}

	// OneClient (Polyfrost / OneLauncher): clusters/<Name>/.instance.json, Einstellungen im gemeinsamen .minecraft
	oc := filepath.Join(appData, "Polyfrost", "OneClient")
	for _, d := range subDirs(filepath.Join(oc, "clusters")) {
		var j struct {
			Name   string `json:"name"`
			MC     string `json:"mc_version"`
			Loader string `json:"mc_loader"`
		}
		readJSONFile(filepath.Join(d, ".instance.json"), &j)
		add(localInst{Launcher: "OneClient", Name: orDefault(j.Name, filepath.Base(d)), MC: j.MC, Loader: strings.ToLower(j.Loader),
			dir: d, shared: filepath.Join(oc, ".minecraft"), worldDirs: []string{filepath.Join(d, "worlds"), filepath.Join(d, "saves"), filepath.Join(oc, ".minecraft", "saves")}})
	}

	// NoRisk Client (V3): data/profiles/<Name>; Mods liegen teils im Cache und werden ueber das Spiel-Log gefunden
	nr := filepath.Join(appData, "norisk", "NoRiskClientV3")
	nrMeta := noriskProfiles(filepath.Join(nr, "profiles.json.migrated"))
	for _, d := range subDirs(filepath.Join(nr, "data", "profiles")) {
		if strings.EqualFold(filepath.Base(d), "noriskclient") {
			// eingebaute NoRisk-Profile (Hypixel, Bedwars ...): je ein Unterordner, Mods aus dem Cache laut Log
			for _, sub := range subDirs(d) {
				in := localInst{Launcher: "NoRisk Client", Name: "NoRisk " + filepath.Base(sub), dir: sub}
				in.extraMods = noriskCacheMods(sub, filepath.Join(nr, "meta", "mod_cache"))
				in.extraMods = append(in.extraMods, jarsIn(filepath.Join(sub, "custom_mods"))...)
				add(in)
			}
			continue
		}
		in := localInst{Launcher: "NoRisk Client", Name: filepath.Base(d), dir: d}
		if m, ok := nrMeta[strings.ToLower(filepath.Base(d))]; ok {
			in.MC, in.Loader = m[0], m[1]
		}
		in.extraMods = noriskCacheMods(d, filepath.Join(nr, "meta", "mod_cache"))
		for _, f := range jarsIn(filepath.Join(d, "custom_mods")) {
			in.extraMods = append(in.extraMods, f)
		}
		add(in)
	}

	// CurseForge: ~/curseforge/minecraft/Instances/<Name>/minecraftinstance.json
	for _, d := range subDirs(filepath.Join(home, "curseforge", "minecraft", "Instances")) {
		var j struct {
			Name   string `json:"name"`
			MC     string `json:"gameVersion"`
			Loader struct {
				Name string `json:"name"`
			} `json:"baseModLoader"`
		}
		readJSONFile(filepath.Join(d, "minecraftinstance.json"), &j)
		loader := ""
		if j.Loader.Name != "" {
			loader = strings.ToLower(strings.SplitN(j.Loader.Name, "-", 2)[0])
		}
		add(localInst{Launcher: "CurseForge", Name: orDefault(j.Name, filepath.Base(d)), MC: j.MC, Loader: loader, dir: d})
	}

	// Modrinth App (neu: ModrinthApp, alt: com.modrinth.theseus mit profile.json)
	for _, root := range []string{filepath.Join(appData, "ModrinthApp", "profiles"), filepath.Join(appData, "com.modrinth.theseus", "profiles")} {
		for _, d := range subDirs(root) {
			var j struct {
				Metadata struct {
					Name   string `json:"name"`
					MC     string `json:"game_version"`
					Loader string `json:"loader"`
				} `json:"metadata"`
			}
			readJSONFile(filepath.Join(d, "profile.json"), &j)
			add(localInst{Launcher: "Modrinth App", Name: orDefault(j.Metadata.Name, filepath.Base(d)), MC: j.Metadata.MC,
				Loader: strings.ToLower(j.Metadata.Loader), dir: d})
		}
	}

	// Prism Launcher / PolyMC / MultiMC: instances/<Name>/mmc-pack.json, Spielordner .minecraft oder minecraft
	for _, l := range []struct{ name, root string }{{"Prism Launcher", filepath.Join(appData, "PrismLauncher", "instances")},
		{"PolyMC", filepath.Join(appData, "PolyMC", "instances")}, {"MultiMC", filepath.Join(home, "MultiMC", "instances")}} {
		for _, d := range subDirs(l.root) {
			mc, loader := mmcPack(filepath.Join(d, "mmc-pack.json"))
			game := filepath.Join(d, ".minecraft")
			if !exists(game) {
				game = filepath.Join(d, "minecraft")
			}
			add(localInst{Launcher: l.name, Name: orDefault(cfgValue(filepath.Join(d, "instance.cfg"), "name"), filepath.Base(d)), MC: mc, Loader: loader, dir: game})
		}
	}

	// ATLauncher
	for _, d := range subDirs(filepath.Join(appData, "ATLauncher", "instances")) {
		var j struct {
			Launcher struct {
				Name          string `json:"name"`
				LoaderVersion struct {
					Type string `json:"type"`
				} `json:"loaderVersion"`
			} `json:"launcher"`
			ID string `json:"id"`
		}
		readJSONFile(filepath.Join(d, "instance.json"), &j)
		add(localInst{Launcher: "ATLauncher", Name: orDefault(j.Launcher.Name, filepath.Base(d)), MC: j.ID, Loader: strings.ToLower(j.Launcher.LoaderVersion.Type), dir: d})
	}

	// GDLauncher (neu: gdlauncher_carbon/data/instances/<Name>/instance, alt: gdlauncher_next/instances/<Name>)
	for _, d := range subDirs(filepath.Join(appData, "gdlauncher_carbon", "data", "instances")) {
		add(localInst{Launcher: "GDLauncher", Name: filepath.Base(d), dir: filepath.Join(d, "instance")})
	}
	for _, d := range subDirs(filepath.Join(appData, "gdlauncher_next", "instances")) {
		add(localInst{Launcher: "GDLauncher", Name: filepath.Base(d), dir: d})
	}

	// Feather: .feather/user-mods/<Version>/*.jar (eigene Mods neben den Feather-Mods)
	for _, d := range subDirs(filepath.Join(appData, ".feather", "user-mods")) {
		add(localInst{Launcher: "Feather", Name: "Feather " + filepath.Base(d), MC: versionIn(filepath.Base(d)), Loader: "fabric", dir: d, modsDir: d})
	}

	// Lunar Client: eigene Fabric-Mods in ~/.lunarclient/profiles/.../mods/fabric-<Version>
	lunar := filepath.Join(home, ".lunarclient", "profiles")
	for _, d := range subDirs(lunar) {
		if len(jarsIn(filepath.Join(d, "mods"))) == 0 {
			continue // altes Layout (mods/fabric-<Version>) - siehe unten
		}
		add(localInst{Launcher: "Lunar Client", Name: "Lunar " + filepath.Base(d), MC: versionIn(filepath.Base(d)), dir: d})
	}
	_ = filepath.WalkDir(lunar, func(p string, d os.DirEntry, err error) error {
		if err != nil || !d.IsDir() {
			return nil
		}
		rel, _ := filepath.Rel(lunar, p)
		if strings.Count(rel, string(filepath.Separator)) > 4 {
			return filepath.SkipDir
		}
		if strings.HasPrefix(strings.ToLower(d.Name()), "fabric-") && len(jarsIn(p)) > 0 {
			v := versionIn(d.Name())
			add(localInst{Launcher: "Lunar Client", Name: "Lunar " + v, MC: v, Loader: "fabric", dir: p, modsDir: p})
			return filepath.SkipDir
		}
		return nil
	})

	// X Minecraft Launcher (XMCL): %APPDATA%/xmcl/instances/<Name>/instance.json
	for _, root := range []string{filepath.Join(appData, "xmcl", "instances"), filepath.Join(home, ".xmcl", "instances")} {
		for _, d := range subDirs(root) {
			var j struct {
				Name    string `json:"name"`
				Runtime struct {
					MC     string `json:"minecraft"`
					Fabric string `json:"fabricLoader"`
					Quilt  string `json:"quiltLoader"`
					Forge  string `json:"forge"`
					Neo    string `json:"neoForged"`
				} `json:"runtime"`
			}
			readJSONFile(filepath.Join(d, "instance.json"), &j)
			loader := ""
			switch {
			case j.Runtime.Fabric != "":
				loader = "fabric"
			case j.Runtime.Quilt != "":
				loader = "quilt"
			case j.Runtime.Forge != "":
				loader = "forge"
			case j.Runtime.Neo != "":
				loader = "neoforge"
			}
			add(localInst{Launcher: "XMCL", Name: orDefault(j.Name, filepath.Base(d)), MC: j.Runtime.MC, Loader: loader, dir: d})
		}
	}

	// FTB App: ~/.ftba/instances/<uuid>/instance.json (aeltere Versionen unter %LOCALAPPDATA%)
	for _, root := range []string{filepath.Join(home, ".ftba", "instances"), filepath.Join(os.Getenv("LOCALAPPDATA"), ".ftba", "instances")} {
		for _, d := range subDirs(root) {
			var j struct {
				Name      string `json:"name"`
				MC        string `json:"mcVersion"`
				ModLoader string `json:"modLoader"`
			}
			readJSONFile(filepath.Join(d, "instance.json"), &j)
			add(localInst{Launcher: "FTB App", Name: orDefault(j.Name, filepath.Base(d)), MC: j.MC, Loader: loaderFromName(j.ModLoader), dir: d})
		}
	}

	// Technic Launcher: %APPDATA%/.technic/modpacks/<Name>
	for _, d := range subDirs(filepath.Join(appData, ".technic", "modpacks")) {
		add(localInst{Launcher: "Technic", Name: filepath.Base(d), dir: d})
	}

	// Ender Client
	for _, d := range subDirs(filepath.Join(appData, "enderclient-launcher", "minecraft", "profiles")) {
		add(localInst{Launcher: "Ender Client", Name: filepath.Base(d), dir: d})
	}

	// Offizieller Launcher: .minecraft selbst und eigene Spielordner aus launcher_profiles.json
	if mcDir != "" {
		add(localInst{Launcher: "Minecraft Launcher", Name: ".minecraft", dir: mcDir})
		var lp struct {
			Profiles map[string]struct {
				Name    string `json:"name"`
				GameDir string `json:"gameDir"`
				Version string `json:"lastVersionId"`
			} `json:"profiles"`
		}
		readJSONFile(filepath.Join(mcDir, "launcher_profiles.json"), &lp)
		for _, p := range lp.Profiles {
			if p.GameDir == "" || strings.EqualFold(filepath.Clean(p.GameDir), filepath.Clean(mcDir)) {
				continue
			}
			loader := ""
			if strings.Contains(strings.ToLower(p.Version), "fabric") {
				loader = "fabric"
			}
			add(localInst{Launcher: "Minecraft Launcher", Name: orDefault(p.Name, filepath.Base(p.GameDir)), MC: versionIn(p.Version), Loader: loader, dir: p.GameDir})
		}
	}

	// doppelte Ordner entfernen, zuletzt gespielte zuerst
	seen := map[string]bool{}
	uniq := out[:0]
	for _, in := range out {
		k := strings.ToLower(filepath.Clean(in.modsDir))
		if seen[k] {
			continue
		}
		seen[k] = true
		uniq = append(uniq, in)
	}
	sort.SliceStable(uniq, func(i, j int) bool {
		if uniq[i].Supported != uniq[j].Supported {
			return uniq[i].Supported
		}
		return uniq[i].last.After(uniq[j].last)
	})
	return uniq
}

// finishInst ergaenzt Version/Loader (aus dem Spiel-Log und den Jars), zaehlt Inhalte und prueft, ob JenoXx es kann.
func finishInst(in *localInst) {
	sum := sha1.Sum([]byte(strings.ToLower(filepath.Clean(in.modsDir)) + "|" + in.Launcher))
	in.ID = hex.EncodeToString(sum[:8])
	logPath := filepath.Join(in.dir, "logs", "latest.log")
	if st, err := os.Stat(logPath); err == nil {
		in.last = st.ModTime()
		if mc, loader := mcFromLog(logPath); mc != "" {
			if in.MC == "" {
				in.MC = mc
			}
			if in.Loader == "" {
				in.Loader = loader
			}
		}
	} else if st, err := os.Stat(in.modsDir); err == nil {
		in.last = st.ModTime()
	}
	if !in.last.IsZero() {
		in.LastPlayed = in.last.Format(time.RFC3339)
	}

	jars := append(jarsIn(in.modsDir), in.extraMods...)
	fabric, forge := 0, 0
	for _, j := range jars {
		switch jarLoader(j) {
		case "fabric":
			fabric++
		case "forge":
			forge++
		}
	}
	in.Mods = len(jars)
	if in.Loader == "" {
		switch {
		case fabric > 0 && fabric >= forge:
			in.Loader = "fabric"
		case forge > 0:
			in.Loader = "forge"
		case len(jars) == 0:
			in.Loader = "vanilla"
		}
	}
	for _, base := range []string{in.dir, in.shared} {
		if base == "" {
			continue
		}
		in.Packs += countEntries(filepath.Join(base, "resourcepacks")) + countEntries(filepath.Join(base, "shaderpacks"))
		in.HasConfig = in.HasConfig || countEntries(filepath.Join(base, "config")) > 0
		in.HasOptions = in.HasOptions || exists(filepath.Join(base, "options.txt"))
	}
	if len(in.worldDirs) == 0 {
		in.worldDirs = []string{filepath.Join(in.dir, "saves")}
		if in.shared != "" {
			in.worldDirs = append(in.worldDirs, filepath.Join(in.shared, "saves"))
		}
	}
	for _, w := range in.worldDirs {
		in.Worlds += countEntries(w)
	}

	switch {
	case (in.Loader == "forge" || in.Loader == "neoforge") && in.MC != "" && fabricSupported(in.MC):
		in.Supported = true
		in.Note = "Forge-Mods werden beim Import gegen ihre Fabric-Versionen getauscht (soweit es sie gibt)"
	case in.Loader == "forge" || in.Loader == "neoforge":
		in.Note = "Forge/NeoForge-Mods laufen nicht mit Fabric"
	case in.MC == "":
		in.Note = "Version unbekannt - einmal im anderen Launcher starten"
	case !supportedMC(in.MC):
		in.Note = "Minecraft " + in.MC + " gibt es im JenoXx Launcher nicht"
	case in.Loader == "quilt":
		in.Supported = true
		in.Note = "Quilt-Mods laufen nur teilweise mit Fabric"
	case !fabricSupported(in.MC) && in.Mods > 0:
		in.Note = "Für " + in.MC + " gibt es keine Mods"
	default:
		in.Supported = true
	}
}

// loaderFromName: "fabric-loader-0.16", "neoforge-21.1", "forge-47" ... -> Loader.
func loaderFromName(s string) string {
	s = strings.ToLower(s)
	switch {
	case strings.Contains(s, "neoforge"):
		return "neoforge"
	case strings.Contains(s, "forge"):
		return "forge"
	case strings.Contains(s, "quilt"):
		return "quilt"
	case strings.Contains(s, "fabric"):
		return "fabric"
	}
	return ""
}

func mcFromLog(path string) (string, string) {
	f, err := os.Open(path)
	if err != nil {
		return "", ""
	}
	defer f.Close()
	sc := bufio.NewScanner(f)
	sc.Buffer(make([]byte, 64<<10), 1<<20)
	for n := 0; sc.Scan() && n < 400; n++ {
		if m := reLogMC.FindStringSubmatch(sc.Text()); m != nil {
			return m[1], strings.ToLower(m[2])
		}
	}
	return "", ""
}

// jarLoader: "fabric" (fabric.mod.json / quilt.mod.json), "forge" (mods.toml) oder "".
func jarLoader(path string) string {
	zr, err := zip.OpenReader(path)
	if err != nil {
		return ""
	}
	defer zr.Close()
	res := ""
	for _, f := range zr.File {
		switch f.Name {
		case "fabric.mod.json", "quilt.mod.json":
			return "fabric"
		case "META-INF/mods.toml", "META-INF/neoforge.mods.toml":
			res = "forge"
		}
	}
	return res
}

// noriskCacheMods: Mods einer NoRisk-Instanz aus dem gemeinsamen Cache (passend zu ID+Version im letzten Spiel-Log).
func noriskCacheMods(profileDir, cacheDir string) []string {
	g := readLoadLog(profileDir)
	if g == nil {
		return nil
	}
	want := map[string]string{} // id -> version aus dem Log
	f, err := os.Open(filepath.Join(profileDir, "logs", "latest.log"))
	if err == nil {
		sc := bufio.NewScanner(f)
		sc.Buffer(make([]byte, 64<<10), 4<<20)
		reTop := regexp.MustCompile(`^\s+- ([a-zA-Z0-9_.\-]+) (\S+)`)
		for n := 0; sc.Scan() && n < 20000; n++ {
			if m := reTop.FindStringSubmatch(sc.Text()); m != nil {
				want[m[1]] = m[2]
			}
		}
		f.Close()
	}
	var out []string
	taken := map[string]bool{}
	for _, jar := range jarsIn(cacheDir) {
		m := readModMeta(jar)
		if m.ID == "" || taken[m.ID] || skipImportID(m.ID) {
			continue
		}
		if v, ok := want[m.ID]; ok && v == m.Version {
			out = append(out, jar)
			taken[m.ID] = true
		}
	}
	return out
}

// skipImportID: Mods, die nicht mitkommen (Client-eigene Mods der anderen Launcher, unser eigener Mod).
func skipImportID(id string) bool {
	id = strings.ToLower(id)
	return id == "jenoxxclient" || strings.HasPrefix(id, "nrc") || strings.HasPrefix(id, "norisk") ||
		id == "minecraft" || id == "java" || id == "fabricloader"
}

func noriskProfiles(path string) map[string][2]string {
	var list []struct {
		Path   string `json:"path"`
		Name   string `json:"name"`
		MC     string `json:"game_version"`
		Loader string `json:"loader"`
	}
	readJSONFile(path, &list)
	out := map[string][2]string{}
	for _, p := range list {
		out[strings.ToLower(filepath.Base(filepath.FromSlash(p.Path)))] = [2]string{p.MC, strings.ToLower(p.Loader)}
	}
	return out
}

func mmcPack(path string) (string, string) {
	var j struct {
		Components []struct {
			UID     string `json:"uid"`
			Version string `json:"version"`
		} `json:"components"`
	}
	readJSONFile(path, &j)
	mc, loader := "", ""
	for _, c := range j.Components {
		switch c.UID {
		case "net.minecraft":
			mc = c.Version
		case "net.fabricmc.fabric-loader":
			loader = "fabric"
		case "org.quiltmc.quilt-loader":
			loader = "quilt"
		case "net.minecraftforge":
			loader = "forge"
		case "net.neoforged":
			loader = "neoforge"
		}
	}
	return mc, loader
}

func cfgValue(path, key string) string {
	data, err := os.ReadFile(path)
	if err != nil || len(data) > 1<<20 {
		return ""
	}
	for _, l := range strings.Split(string(data), "\n") {
		if k, v, ok := strings.Cut(strings.TrimSpace(l), "="); ok && k == key {
			return strings.TrimSpace(v)
		}
	}
	return ""
}

func versionIn(s string) string {
	if m := reVerPrefix.FindStringSubmatch(s); m != nil {
		return m[1]
	}
	return ""
}

func readJSONFile(path string, v any) {
	data, err := os.ReadFile(path)
	if err != nil || len(data) > 32<<20 {
		return
	}
	_ = json.Unmarshal(data, v)
}

func subDirs(root string) []string {
	es, err := os.ReadDir(root)
	if err != nil {
		return nil
	}
	var out []string
	for _, e := range es {
		if e.IsDir() && e.Type()&os.ModeSymlink == 0 {
			out = append(out, filepath.Join(root, e.Name()))
		}
	}
	return out
}

func jarsIn(dir string) []string {
	es, err := os.ReadDir(dir)
	if err != nil {
		return nil
	}
	var out []string
	for _, e := range es {
		n := strings.ToLower(e.Name())
		if !e.IsDir() && (strings.HasSuffix(n, ".jar") || strings.HasSuffix(n, ".jar.disabled")) {
			out = append(out, filepath.Join(dir, e.Name()))
		}
	}
	return out
}

func countEntries(dir string) int {
	es, err := os.ReadDir(dir)
	if err != nil {
		return 0
	}
	n := 0
	for _, e := range es {
		if !strings.HasPrefix(e.Name(), ".") {
			n++
		}
	}
	return n
}

// ---------- Import ----------

type importParts struct {
	Mods    bool `json:"mods"`
	Config  bool `json:"config"`
	Packs   bool `json:"packs"`
	Worlds  bool `json:"worlds"`
	Options bool `json:"options"`
}

// importLocal legt aus einer gefundenen Instanz ein neues Profil an und kopiert die gewaehlten Teile hinein.
func importLocal(mcDir string, in localInst, parts importParts, name string) (Profile, int, error) {
	if !in.Supported {
		return Profile{}, 0, errors.New(orDefault(in.Note, "kann nicht importiert werden"))
	}
	name = strings.TrimSpace(name)
	if name == "" {
		name = in.Name
	}
	if r := []rune(name); len(r) > 40 {
		name = string(r[:40])
	}
	name, err := validateName(name)
	if err != nil {
		name = "Import"
	}
	ram := settings.get().DefaultRAM
	if ram < 1024 {
		ram = 4096
	}
	if in.Mods > 120 && ram < 6144 && (totalRAMMB() == 0 || totalRAMMB() >= 12288) {
		ram = 6144 // grosse Modpacks brauchen mehr Speicher
	}
	kind := ""
	if !fabricSupported(in.MC) {
		kind = "vanilla"
	}
	p := Profile{ID: newProfileID(name), Name: name, MC: in.MC, RAM: ram, Kind: kind, Created: time.Now().Format(time.RFC3339),
		Fullscreen: settings.get().DefaultFullscreen, Origin: in.Launcher}
	dst := profileGameDir(mcDir, p)
	budget := int64(maxCopyBytes)
	copied := 0
	fail := func(err error) (Profile, int, error) {
		_ = os.RemoveAll(dst)
		return Profile{}, 0, err
	}

	if parts.Mods && kind == "" && (in.Loader == "forge" || in.Loader == "neoforge") {
		mods := filepath.Join(dst, "mods")
		got, missing, err := convertToFabric(append(jarsIn(in.modsDir), in.extraMods...), in.MC, mods)
		if err != nil {
			return fail(err)
		}
		copied = got
		if missing > 0 {
			logln(fmt.Sprintf("Import: %d Forge-Mods gibt es nicht fuer Fabric - sie fehlen im neuen Profil", missing))
		}
	} else if parts.Mods && kind == "" {
		mods := filepath.Join(dst, "mods")
		if err := os.MkdirAll(mods, 0o755); err != nil {
			return fail(err)
		}
		for _, j := range append(jarsIn(in.modsDir), in.extraMods...) {
			base := filepath.Base(j)
			if strings.HasPrefix(strings.ToLower(base), "jenoxx-client") || skipImportID(readModMeta(j).ID) {
				continue
			}
			st, err := os.Stat(j)
			if err != nil {
				continue
			}
			if budget -= st.Size(); budget < 0 {
				return fail(errors.New("zu viele Daten zum Kopieren"))
			}
			if err := copyFile(j, filepath.Join(mods, base)); err != nil {
				return fail(err)
			}
			copied++
		}
	}
	// gemeinsamer Ordner zuerst, die Instanz ueberschreibt
	for _, base := range []string{in.shared, in.dir} {
		if base == "" {
			continue
		}
		var items []string
		if parts.Config {
			items = append(items, "config", "defaultconfigs")
		}
		if parts.Packs {
			items = append(items, "resourcepacks", "shaderpacks")
		}
		if parts.Options {
			items = append(items, "options.txt", "optionsof.txt", "optionsshaders.txt", "servers.dat")
		}
		for _, it := range items {
			if err := copyTree(filepath.Join(base, it), filepath.Join(dst, it), &budget); err != nil {
				return fail(err)
			}
		}
	}
	if parts.Worlds {
		wb := int64(maxCopyBytes)
		for _, w := range in.worldDirs {
			if err := copyTree(w, filepath.Join(dst, "saves"), &wb); err != nil {
				return fail(fmt.Errorf("Welten: %w", err))
			}
		}
	}
	if err := profiles.add(p); err != nil {
		return fail(err)
	}
	return p, copied, nil
}

// ---------- HTTP ----------

func (s *server) importLocalList(w http.ResponseWriter, r *http.Request) {
	list := scanLocalInstances()
	if list == nil {
		list = []localInst{}
	}
	writeJSON(w, 200, map[string]any{"items": list})
}

func (s *server) importLocalRun(w http.ResponseWriter, r *http.Request) {
	var b struct {
		ID    string      `json:"id"`
		Name  string      `json:"name"`
		Parts importParts `json:"parts"`
	}
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	var found *localInst
	for _, in := range scanLocalInstances() {
		if in.ID == b.ID {
			in := in
			found = &in
			break
		}
	}
	if found == nil {
		fail(w, 404, errors.New("Instanz nicht mehr gefunden - Liste neu laden"))
		return
	}
	mcDir, err := minecraftDir()
	if err != nil {
		fail(w, 500, err)
		return
	}
	logln("Importiere \"" + found.Name + "\" aus " + found.Launcher + " (Minecraft " + found.MC + ")...")
	p, n, err := importLocal(mcDir, *found, b.Parts, b.Name)
	if err != nil {
		fail(w, 400, err)
		return
	}
	logln(fmt.Sprintf("Import fertig: %s (%d Mods kopiert)", p.Name, n))
	writeJSON(w, 200, viewOf(mcDir, p))
}
