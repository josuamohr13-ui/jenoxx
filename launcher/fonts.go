package main

import (
	"encoding/binary"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"sort"
	"strings"
	"sync"
	"unicode/utf16"
)

// Schriften, die auf diesem PC installiert sind (fuer die Schriftauswahl wie in Word). Gelesen wird nur die
// Namenstabelle der Schriftdateien; in den Einstellungen steht eine solche Schrift als "sys:<Name>".

var sysFontRe = regexp.MustCompile(`^sys:[\p{L}\p{N}][\p{L}\p{N} .&+_-]{0,59}$`)

func validFont(id string) bool { return uiFontNames[id] || sysFontRe.MatchString(id) }

var fontList struct {
	once  sync.Once
	names []string
}

func (s *server) fontsList(w http.ResponseWriter, r *http.Request) {
	fontList.once.Do(func() { fontList.names = systemFonts(fontDirs()) })
	writeJSON(w, 200, fontList.names)
}

func fontDirs() []string {
	home, _ := os.UserHomeDir()
	switch runtime.GOOS {
	case "darwin":
		return []string{"/System/Library/Fonts", "/System/Library/Fonts/Supplemental", "/Library/Fonts", filepath.Join(home, "Library", "Fonts")}
	case "linux":
		var out []string
		for _, root := range []string{"/usr/share/fonts", "/usr/local/share/fonts", filepath.Join(home, ".local", "share", "fonts"), filepath.Join(home, ".fonts")} {
			_ = filepath.WalkDir(root, func(p string, d os.DirEntry, err error) error {
				if err == nil && d.IsDir() && len(out) < 400 {
					out = append(out, p)
				}
				return nil
			})
		}
		return out
	}
	win := os.Getenv("WINDIR")
	if win == "" {
		win = `C:\Windows`
	}
	return []string{filepath.Join(win, "Fonts"), filepath.Join(os.Getenv("LOCALAPPDATA"), "Microsoft", "Windows", "Fonts")}
}

func systemFonts(dirs []string) []string {
	seen := map[string]string{}
	for _, dir := range dirs {
		entries, err := os.ReadDir(dir)
		if err != nil {
			continue
		}
		for _, e := range entries {
			switch strings.ToLower(filepath.Ext(e.Name())) {
			case ".ttf", ".otf", ".ttc":
				if n := fontFamily(filepath.Join(dir, e.Name())); n != "" && n != "Berlin Sans FB Demi" && // dieser Schnitt laesst sich im Browser nicht ansprechen
					sysFontRe.MatchString("sys:"+n) {
					seen[strings.ToLower(n)] = n
				}
			}
		}
	}
	out := make([]string, 0, len(seen))
	for _, n := range seen {
		out = append(out, n)
	}
	sort.Slice(out, func(i, j int) bool { return strings.ToLower(out[i]) < strings.ToLower(out[j]) })
	return out
}

// fontFamily liest den Familiennamen einer TrueType-/OpenType-Schrift ("" = nicht lesbar oder reine Symbolschrift).
func fontFamily(path string) string {
	f, err := os.Open(path)
	if err != nil {
		return ""
	}
	defer f.Close()
	be := binary.BigEndian
	read := func(off int64, n int) []byte {
		b := make([]byte, n)
		if _, err := io.ReadFull(io.NewSectionReader(f, off, int64(n)), b); err != nil {
			return nil
		}
		return b
	}
	var start int64
	head := read(0, 16)
	if head == nil {
		return ""
	}
	if string(head[:4]) == "ttcf" { // Sammlung: die erste Schrift reicht
		start = int64(be.Uint32(head[12:]))
		if head = read(start, 16); head == nil {
			return ""
		}
	}
	n := int(be.Uint16(head[4:]))
	if n == 0 || n > 128 {
		return ""
	}
	dir := read(start+12, n*16)
	if dir == nil {
		return ""
	}
	table := func(tag string, max int) []byte {
		for i := 0; i < n; i++ {
			if t := dir[i*16:]; string(t[:4]) == tag {
				size := int(be.Uint32(t[12:]))
				if size > max {
					size = max
				}
				return read(int64(be.Uint32(t[8:])), size)
			}
		}
		return nil
	}
	if o := table("OS/2", 64); len(o) >= 34 && o[32] == 5 { // PANOSE "Latin Symbol": Wingdings und Co.
		return ""
	}
	if c := table("cmap", 1024); len(c) >= 4 {
		plain := false
		for i, k := 0, int(be.Uint16(c[2:])); i < k && 4+i*8+4 <= len(c); i++ {
			p, e := be.Uint16(c[4+i*8:]), be.Uint16(c[6+i*8:])
			plain = plain || p == 0 || p == 3 && (e == 1 || e == 10)
		}
		if !plain {
			return ""
		}
	}
	t := table("name", 256<<10)
	if len(t) < 6 {
		return ""
	}
	count, store := int(be.Uint16(t[2:])), int(be.Uint16(t[4:]))
	best, score := "", 0
	for i := 0; i < count && 6+i*12+12 <= len(t); i++ {
		r := t[6+i*12:]
		id, size, off := be.Uint16(r[6:]), int(be.Uint16(r[8:])), store+int(be.Uint16(r[10:]))
		if be.Uint16(r) != 3 || id != 1 && id != 16 || off+size > len(t) {
			continue
		}
		sc := 1
		if id == 16 { // Familie ohne Schnitt ("Segoe UI" statt "Segoe UI Light")
			sc += 2
		}
		if be.Uint16(r[4:]) == 0x409 { // englischer Name: den kennt der Browser immer
			sc += 4
		}
		if sc > score {
			u := make([]uint16, size/2)
			for k := range u {
				u[k] = be.Uint16(t[off+k*2:])
			}
			best, score = strings.TrimSpace(string(utf16.Decode(u))), sc
		}
	}
	return best
}
