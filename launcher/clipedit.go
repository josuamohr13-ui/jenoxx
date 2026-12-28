package main

import (
	"bufio"
	"bytes"
	"context"
	"crypto/sha1"
	"encoding/base64"
	"encoding/binary"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"image"
	"image/color"
	"image/draw"
	"image/jpeg"
	_ "image/png"
	"io"
	"math"
	"net/http"
	"os"
	"path/filepath"
	"runtime"
	"sort"
	"strings"
	"sync"
	"time"
)

// Clip-Editor: Das Fenster schickt eine Schnittliste (Stuecke mit Anfang, Ende und Tempo), die Lautstaerken von
// Spiel und Stimmen und fertig gezeichnete Ebenen (Text, Kasten, Bild als PNG oder "verpixeln"). Bilder ohne Ebene
// werden unveraendert uebernommen, der Rest wird neu gepackt. Die Tonvorschau im Fenster kommt aus derselben
// Funktion wie der Ton im fertigen Clip.

const clipRate = 44100

type editSeg struct {
	A     float64 `json:"a"` // Sekunden im Original
	B     float64 `json:"b"`
	Speed float64 `json:"speed"`
}

type editSound struct {
	Game   float64 `json:"game"`
	Others float64 `json:"others"`
	Me     float64 `json:"me"`
	In     float64 `json:"in"` // Einblenden in Sekunden
	Out    float64 `json:"out"`
}

type editLayer struct {
	Kind string  `json:"kind"` // img | pix
	X    int     `json:"x"`
	Y    int     `json:"y"`
	W    int     `json:"w"`
	H    int     `json:"h"`
	T0   float64 `json:"t0"` // Sekunden im fertigen Clip
	T1   float64 `json:"t1"`
	Fade float64 `json:"fade"`
	PNG  string  `json:"png"`
	img  image.Image
}

type editReq struct {
	ID      string      `json:"id"`
	File    string      `json:"file"`
	Name    string      `json:"name"`
	Replace bool        `json:"replace"`
	Segs    []editSeg   `json:"segs"`
	Sound   editSound   `json:"sound"`
	Layers  []editLayer `json:"layers"`
}

func clamp(v, lo, hi float64) float64 {
	if !(v >= lo) { // auch NaN
		return lo
	}
	if v > hi {
		return hi
	}
	return v
}

// cleanSegs begrenzt die Stuecke auf den Clip; leer = ganzer Clip.
func cleanSegs(segs []editSeg, dur float64) []editSeg {
	var out []editSeg
	for _, s := range segs {
		if s.Speed == 0 {
			s.Speed = 1
		}
		s.Speed = clamp(s.Speed, 0.25, 4)
		s.A = clamp(s.A, 0, dur)
		s.B = clamp(s.B, 0, dur)
		if s.B-s.A >= 0.01 {
			out = append(out, s)
		}
		if len(out) >= 200 {
			break
		}
	}
	if len(segs) == 0 {
		out = []editSeg{{0, dur, 1}}
	}
	return out
}

func (s editSeg) length() float64 { return (s.B - s.A) / s.Speed }

func segsLength(segs []editSeg) (t float64) {
	for _, s := range segs {
		t += s.length()
	}
	return
}

// segFrames: welches Originalbild zu welchem Bild im fertigen Clip gehoert.
func segFrames(segs []editSeg, fps float64, frames int) []int {
	n := int(math.Round(segsLength(segs) * fps))
	out := make([]int, 0, n)
	k, start := 0, 0.0
	for i := 0; i < n; i++ {
		t := (float64(i) + 0.5) / fps
		for k < len(segs)-1 && t >= start+segs[k].length() {
			start += segs[k].length()
			k++
		}
		f := int((segs[k].A + (t-start)*segs[k].Speed) * fps)
		if f >= frames {
			f = frames - 1
		}
		if f < 0 {
			f = 0
		}
		out = append(out, f)
	}
	return out
}

// ---------- Ton ----------

// chunkReader liest die Tonbloecke einer AVI so, als laegen sie am Stueck.
type chunkReader struct {
	r      io.ReaderAt
	chunks []aviChunk
	start  []int64
	size   int64
}

func newChunkReader(r io.ReaderAt, chunks []aviChunk) *chunkReader {
	c := &chunkReader{r: r, chunks: chunks}
	for _, k := range chunks {
		c.start = append(c.start, c.size)
		c.size += k.size
	}
	return c
}

func (c *chunkReader) ReadAt(p []byte, off int64) (int, error) {
	n := 0
	for n < len(p) {
		if off >= c.size {
			return n, io.EOF
		}
		i := sort.Search(len(c.start), func(i int) bool { return c.start[i] > off }) - 1
		in := off - c.start[i]
		want := int64(len(p) - n)
		if left := c.chunks[i].size - in; want > left {
			want = left
		}
		m, err := c.r.ReadAt(p[n:n+int(want)], c.chunks[i].off+in)
		n += m
		off += int64(m)
		if err != nil && int64(m) < want {
			return n, err
		}
	}
	return n, nil
}

type track struct {
	r    *chunkReader
	ch   int
	rate int
	gain float64
}

// clipTracks: Einzelspuren, wenn der Clip welche hat, sonst die fertige Mischung als "Spiel".
func clipTracks(f io.ReaderAt, ix *aviIndex, s editSound) []track {
	var out []track
	add := func(c []aviChunk, ch, rate int, gain float64) {
		if len(c) > 0 && gain > 0.001 {
			out = append(out, track{newChunkReader(f, c), ch, rate, clamp(gain, 0, 3)})
		}
	}
	if len(ix.others) > 0 || len(ix.me) > 0 {
		add(ix.game, 2, clipRate, s.Game)
		add(ix.others, 2, clipRate, s.Others)
		add(ix.me, 2, clipRate, s.Me)
	} else if ix.sound() {
		add(ix.audio, ix.ch, ix.rate, s.Game)
	}
	return out
}

func (ix *aviIndex) sound() bool {
	return len(ix.audio) > 0 && ix.bits == 16 && ix.ch >= 1 && ix.ch <= 2 && ix.rate >= 8000
}

func softLimit(x float64) int16 {
	a := math.Abs(x)
	if a > 0.85 {
		a = 0.85 + 0.15*math.Tanh((a-0.85)/0.15)
	}
	return int16(math.Copysign(a, x) * 32767)
}

// renderAudio schreibt den geschnittenen Ton als 16-Bit-Stereo; genau frames Abtastwerte.
func renderAudio(ctx context.Context, w io.Writer, tracks []track, segs []editSeg, s editSound, frames int64) error {
	const block = 8192
	mix := make([]float64, block*2)
	out := make([]byte, block*4)
	var raw []byte
	total := float64(frames)
	fadeIn, fadeOut := clamp(s.In, 0, 30)*clipRate, clamp(s.Out, 0, 30)*clipRate
	k, segStart := 0, 0.0 // in Abtastwerten des fertigen Tons
	for pos := int64(0); pos < frames; {
		if ctx.Err() != nil {
			return ctx.Err()
		}
		for k < len(segs)-1 && float64(pos) >= segStart+segs[k].length()*clipRate {
			segStart += segs[k].length() * clipRate
			k++
		}
		seg, segLen := segs[k], segs[k].length()*clipRate
		n := int64(block)
		if left := frames - pos; n > left {
			n = left
		}
		if k < len(segs)-1 {
			if left := int64(math.Ceil(segStart + segLen - float64(pos))); n > left {
				n = left
			}
		}
		if n < 1 {
			n = 1
		}
		for i := range mix[:n*2] {
			mix[i] = 0
		}
		for _, t := range tracks {
			step := seg.Speed * float64(t.rate) / clipRate
			from := seg.A*float64(t.rate) + (float64(pos)-segStart)*step
			first := int64(from)
			count := int(float64(n)*step) + 3
			bpf := t.ch * 2
			if need := count * bpf; cap(raw) < need {
				raw = make([]byte, need)
			}
			b := raw[:count*bpf]
			got, _ := t.r.ReadAt(b, first*int64(bpf))
			for i := got; i < len(b); i++ {
				b[i] = 0
			}
			at := func(i, c int) float64 {
				if t.ch == 1 {
					c = 0
				}
				return float64(int16(binary.LittleEndian.Uint16(b[i*bpf+c*2:]))) / 32768
			}
			for i := 0; i < int(n); i++ {
				p := from - float64(first) + float64(i)*step
				a := int(p)
				if a+1 >= count {
					a = count - 2
				}
				f := p - float64(a)
				mix[i*2] += (at(a, 0)*(1-f) + at(a+1, 0)*f) * t.gain
				mix[i*2+1] += (at(a, 1)*(1-f) + at(a+1, 1)*f) * t.gain
			}
		}
		for i := int64(0); i < n; i++ {
			g, q := 1.0, float64(pos+i)
			// kurze Rampe an Schnittstellen, damit es nicht knackt
			if in := q - segStart; k > 0 && in < 200 {
				g = in / 200
			}
			if left := segStart + segLen - q; k < len(segs)-1 && left < 200 {
				g = math.Min(g, math.Max(0, left/200))
			}
			if fadeIn > 0 && q < fadeIn {
				g *= q / fadeIn
			}
			if left := total - q; fadeOut > 0 && left < fadeOut {
				g *= left / fadeOut
			}
			binary.LittleEndian.PutUint16(out[i*4:], uint16(softLimit(mix[i*2]*g)))
			binary.LittleEndian.PutUint16(out[i*4+2:], uint16(softLimit(mix[i*2+1]*g)))
		}
		if _, err := w.Write(out[:n*4]); err != nil {
			return err
		}
		pos += n
	}
	return nil
}

func wavHeader(bytes int64) []byte {
	h := make([]byte, 44)
	copy(h[0:], "RIFF")
	binary.LittleEndian.PutUint32(h[4:], uint32(36+bytes))
	copy(h[8:], "WAVEfmt ")
	binary.LittleEndian.PutUint32(h[16:], 16)
	binary.LittleEndian.PutUint16(h[20:], 1)
	binary.LittleEndian.PutUint16(h[22:], 2)
	binary.LittleEndian.PutUint32(h[24:], clipRate)
	binary.LittleEndian.PutUint32(h[28:], clipRate*4)
	binary.LittleEndian.PutUint16(h[32:], 4)
	binary.LittleEndian.PutUint16(h[34:], 16)
	copy(h[36:], "data")
	binary.LittleEndian.PutUint32(h[40:], uint32(bytes))
	return h
}

var wavMu sync.Mutex

func clipCache() (string, error) {
	wd, err := workDir()
	if err != nil {
		return "", err
	}
	dir := filepath.Join(wd, "cache", "clips")
	return dir, os.MkdirAll(dir, 0o755)
}

// clipWAV mischt den Ton (Schnitt und Lautstaerken) in den Cache und gibt den Dateinamen ohne Endung zurueck.
func clipWAV(ctx context.Context, path string, segs []editSeg, s editSound) (string, error) {
	ix, err := readAVI(path)
	if err != nil {
		return "", err
	}
	segs = cleanSegs(segs, ix.secs())
	if len(segs) == 0 {
		return "", errors.New("Vom Clip ist nichts mehr übrig")
	}
	dir, err := clipCache()
	if err != nil {
		return "", err
	}
	sig, _ := json.Marshal([]any{path, ix.size, ix.mod.UnixNano(), segs, s})
	sum := sha1.Sum(sig)
	key := hex.EncodeToString(sum[:10])
	wav := filepath.Join(dir, key+".wav")
	wavMu.Lock()
	defer wavMu.Unlock()
	if exists(wav) {
		return key, nil
	}
	in, err := os.Open(path)
	if err != nil {
		return "", err
	}
	defer in.Close()
	frames := int64(segsLength(segs) * clipRate)
	out, err := os.Create(wav + ".part")
	if err != nil {
		return "", err
	}
	bw := bufio.NewWriterSize(out, 1<<18)
	_, _ = bw.Write(wavHeader(frames * 4))
	err = renderAudio(ctx, bw, clipTracks(in, ix, s), segs, s, frames)
	if e := bw.Flush(); err == nil {
		err = e
	}
	if e := out.Close(); err == nil {
		err = e
	}
	if err != nil {
		_ = os.Remove(wav + ".part")
		return "", err
	}
	if err := os.Rename(wav+".part", wav); err != nil {
		return "", err
	}
	pruneClipCache(dir, 12)
	return key, nil
}

// clipMix: POST = Ton zum aktuellen Schnitt vorbereiten.
func (s *server) clipMix(w http.ResponseWriter, r *http.Request) {
	var b editReq
	if err := decode(r, &b); err != nil {
		fail(w, 400, err)
		return
	}
	path, err := clipPath(b.ID, b.File)
	if err != nil {
		fail(w, 400, err)
		return
	}
	key, err := clipWAV(r.Context(), path, b.Segs, b.Sound)
	if err != nil {
		fail(w, 500, err)
		return
	}
	writeJSON(w, 200, map[string]string{"key": key})
}

func (s *server) clipMixed(w http.ResponseWriter, r *http.Request) {
	key := r.URL.Query().Get("key")
	if b, err := hex.DecodeString(key); err != nil || len(b) != 10 {
		http.NotFound(w, r)
		return
	}
	dir, err := clipCache()
	if err != nil {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "audio/wav")
	http.ServeFile(w, r, filepath.Join(dir, key+".wav"))
}

// clipPeaks: Lautstaerke-Verlauf je Spur fuer die Zeitleiste (Werte 0 bis 100).
func (s *server) clipPeaks(w http.ResponseWriter, r *http.Request) {
	path, err := clipPath(r.URL.Query().Get("id"), r.URL.Query().Get("f"))
	if err != nil {
		http.NotFound(w, r)
		return
	}
	ix, err := readAVI(path)
	if err != nil {
		http.NotFound(w, r)
		return
	}
	f, err := os.Open(path)
	if err != nil {
		http.NotFound(w, r)
		return
	}
	defer f.Close()
	n := int(clamp(ix.secs()*12, 60, 1200))
	out := map[string]any{}
	add := func(name string, c []aviChunk, bpf int) {
		if len(c) > 0 {
			out[name] = peaks(newChunkReader(f, c), n, bpf)
		}
	}
	if len(ix.others) > 0 || len(ix.me) > 0 {
		add("game", ix.game, 4)
		add("others", ix.others, 4)
		add("me", ix.me, 4)
	} else if ix.sound() {
		add("game", ix.audio, ix.ch*2)
	}
	writeJSON(w, 200, out)
}

func peaks(c *chunkReader, n, bpf int) []int {
	out := make([]int, n)
	buf := make([]byte, 1<<16/bpf*bpf)
	frames := c.size / int64(bpf)
	for pos := int64(0); pos < frames; {
		got, err := c.ReadAt(buf, pos*int64(bpf))
		k := int64(got / bpf)
		for i := int64(0); i < k; i += 4 { // jeder vierte Wert genuegt fuers Bild
			v := int(int16(binary.LittleEndian.Uint16(buf[i*int64(bpf):])))
			if v < 0 {
				v = -v
			}
			if at := (pos + i) * int64(n) / frames; v > out[at] {
				out[at] = v
			}
		}
		pos += k
		if err != nil || k == 0 {
			break
		}
	}
	for i, v := range out {
		out[i] = int(math.Round(math.Sqrt(float64(v)/32768) * 100))
	}
	return out
}

// ---------- Fertigen Clip schreiben ----------

type clipJob struct {
	mu     sync.Mutex
	busy   bool
	done   int
	total  int
	err    string
	file   string
	cancel context.CancelFunc
}

var editJob clipJob

func (s *server) clipEditState(w http.ResponseWriter, r *http.Request) {
	editJob.mu.Lock()
	defer editJob.mu.Unlock()
	writeJSON(w, 200, map[string]any{"busy": editJob.busy, "done": editJob.done, "total": editJob.total, "error": editJob.err, "file": editJob.file})
}

func (s *server) clipEditCancel(w http.ResponseWriter, r *http.Request) {
	editJob.mu.Lock()
	if editJob.cancel != nil {
		editJob.cancel()
	}
	editJob.mu.Unlock()
	writeJSON(w, 200, map[string]bool{"ok": true})
}

func freeClipName(dir, name string) string {
	if !exists(filepath.Join(dir, name+".avi")) {
		return name + ".avi"
	}
	for i := 2; ; i++ {
		if n := fmt.Sprintf("%s (%d).avi", name, i); !exists(filepath.Join(dir, n)) {
			return n
		}
	}
}

func (s *server) clipEdit(w http.ResponseWriter, r *http.Request) {
	r.Body = http.MaxBytesReader(w, r.Body, 80<<20)
	var b editReq
	if err := json.NewDecoder(r.Body).Decode(&b); err != nil {
		fail(w, 400, errors.New("Die Bearbeitung ist zu groß. Nimm kleinere Bilder."))
		return
	}
	src, err := clipPath(b.ID, b.File)
	if err != nil {
		fail(w, 400, err)
		return
	}
	ix, err := readAVI(src)
	if err != nil {
		fail(w, 400, err)
		return
	}
	b.Segs = cleanSegs(b.Segs, ix.secs())
	if len(b.Segs) == 0 || len(segFrames(b.Segs, ix.fps, len(ix.video))) < 2 {
		fail(w, 400, errors.New("Vom Clip ist nichts mehr übrig"))
		return
	}
	if len(b.Layers) > 60 {
		fail(w, 400, errors.New("Zu viele Ebenen"))
		return
	}
	for i := range b.Layers {
		l := &b.Layers[i]
		if l.Kind != "img" {
			continue
		}
		raw, err := base64.StdEncoding.DecodeString(l.PNG[strings.IndexByte(l.PNG, ',')+1:])
		if err == nil {
			var cfg image.Config
			if cfg, _, err = image.DecodeConfig(bytes.NewReader(raw)); err == nil && cfg.Width*cfg.Height > 40_000_000 {
				err = errors.New("zu gross")
			}
		}
		if err == nil {
			l.img, _, err = image.Decode(bytes.NewReader(raw))
		}
		if err != nil {
			fail(w, 400, errors.New("Eine Ebene konnte nicht gelesen werden"))
			return
		}
		l.PNG = ""
	}
	dir := filepath.Dir(src)
	dst := src
	if !b.Replace {
		name := strings.TrimSpace(strings.TrimSuffix(b.Name, ".avi"))
		if name == "" {
			name = strings.TrimSuffix(filepath.Base(src), filepath.Ext(src)) + " (bearbeitet)"
		}
		if _, err := safeChild(name + ".avi"); err != nil {
			fail(w, 400, errors.New("Der Name darf nur Buchstaben, Zahlen, Leerzeichen und - _ . ( ) enthalten"))
			return
		}
		dst = filepath.Join(dir, freeClipName(dir, name))
	}
	editJob.mu.Lock()
	if editJob.busy {
		editJob.mu.Unlock()
		fail(w, 409, errors.New("Es wird gerade schon ein Clip gespeichert"))
		return
	}
	ctx, cancel := context.WithCancel(context.Background())
	editJob.busy, editJob.done, editJob.total, editJob.err, editJob.file, editJob.cancel = true, 0, 1, "", "", cancel
	editJob.mu.Unlock()
	go func() {
		defer cancel()
		err := writeEdited(ctx, src, dst, ix, b, func(d, t int) {
			editJob.mu.Lock()
			editJob.done, editJob.total = d, t
			editJob.mu.Unlock()
		})
		editJob.mu.Lock()
		editJob.busy, editJob.cancel = false, nil
		if errors.Is(err, context.Canceled) {
			editJob.err = "cancel"
		} else if err != nil {
			editJob.err = err.Error()
		} else {
			editJob.file = filepath.Base(dst)
		}
		editJob.mu.Unlock()
	}()
	writeJSON(w, 200, map[string]bool{"ok": true})
}

// aviOut zaehlt mit, wo wir in der Datei sind.
type aviOut struct {
	w   *bufio.Writer
	pos int64
	err error
}

func (o *aviOut) Write(b []byte) (int, error) {
	if o.err != nil {
		return 0, o.err
	}
	n, err := o.w.Write(b)
	o.pos += int64(n)
	o.err = err
	return n, err
}

func (o *aviOut) put(v ...any) {
	for _, x := range v {
		switch t := x.(type) {
		case string:
			_, _ = o.Write([]byte(t))
		case int:
			_, _ = o.Write(binary.LittleEndian.AppendUint32(nil, uint32(t)))
		case int16:
			_, _ = o.Write(binary.LittleEndian.AppendUint16(nil, uint16(t)))
		}
	}
}

func writeEdited(ctx context.Context, src, dst string, ix *aviIndex, b editReq, progress func(done, total int)) (err error) {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	part := dst + ".part"
	f, err := os.Create(part)
	if err != nil {
		return err
	}
	defer func() {
		_ = f.Close()
		if err != nil {
			_ = os.Remove(part)
		}
	}()
	order := segFrames(b.Segs, ix.fps, len(ix.video))
	n := len(order)
	fps := ix.fps
	tracks := clipTracks(in, ix, b.Sound)
	samples := int64(float64(n) / fps * clipRate)
	const perChunk = clipRate / 2

	o := &aviOut{w: bufio.NewWriterSize(f, 1<<20)}
	streams, hdrl := 1, 4+(8+56)+(12+(8+56)+(8+40))
	if len(tracks) > 0 {
		streams, hdrl = 2, hdrl+12+(8+56)+(8+18)
	}
	rate, scale := int(math.Round(fps*1000)), 1000
	if math.Abs(fps-math.Round(fps)) < 1e-6 {
		rate, scale = int(math.Round(fps)), 1
	}
	o.put("RIFF", 0, "AVI ", "LIST", hdrl, "hdrl", "avih", 56, int(1e6/fps), 0, 0, 0x10, n, 0, streams, 1<<20, ix.w, ix.h, 0, 0, 0, 0)
	o.put("LIST", 4+(8+56)+(8+40), "strl", "strh", 56, "vids", "MJPG", 0, 0, 0, scale, rate, 0, n, 1<<20, -1, 0, int16(0), int16(0), int16(ix.w), int16(ix.h))
	o.put("strf", 40, 40, ix.w, ix.h, int16(1), int16(24), "MJPG", ix.w*ix.h*3, 0, 0, 0, 0)
	if len(tracks) > 0 {
		o.put("LIST", 4+(8+56)+(8+18), "strl", "strh", 56, "auds", 0, 0, 0, 0, 4, clipRate*4, 0, int(samples), perChunk*4, -1, 4, 0, 0)
		o.put("strf", 18, int16(1), int16(2), clipRate, clipRate*4, int16(4), int16(16), int16(0))
	}
	o.put("LIST")
	moviSize := o.pos
	o.put(0)
	movi := o.pos
	o.put("movi")

	// Ton laeuft in einem eigenen Faden durch eine Pipe und wird halbsekundenweise vor die Bilder gelegt
	var sound *io.PipeReader
	if len(tracks) > 0 {
		pr, pw := io.Pipe()
		sound = pr
		defer pr.Close()
		go func() { _ = pw.CloseWithError(renderAudio(ctx, pw, tracks, b.Segs, b.Sound, samples)) }()
	}

	// Bilder: mehrere Kerne packen, die Reihenfolge bleibt
	type result struct {
		data []byte
		err  error
	}
	workers := runtime.NumCPU() - 1
	if workers < 1 {
		workers = 1
	}
	if workers > 8 {
		workers = 8
	}
	wctx, stop := context.WithCancel(ctx)
	defer stop()
	queue := make(chan chan result, workers*2)
	slots := make(chan struct{}, workers)
	go func() {
		defer close(queue)
		for i, frame := range order {
			res := make(chan result, 1)
			select {
			case queue <- res:
			case <-wctx.Done():
				return
			}
			slots <- struct{}{}
			go func(i, frame int) {
				defer func() { <-slots }()
				d, err := editedFrame(in, ix.video[frame], float64(i)/fps, b.Layers)
				res <- result{d, err}
			}(i, frame)
		}
	}()

	type entry struct {
		video     bool
		off, size int64
	}
	var index []entry
	var soundPos int64
	buf := make([]byte, perChunk*4)
	i := 0
	for res := range queue {
		for sound != nil && soundPos < samples && float64(soundPos) <= (float64(i)+fps/2)*clipRate/fps {
			k := int64(perChunk)
			if left := samples - soundPos; k > left {
				k = left
			}
			if _, err := io.ReadFull(sound, buf[:k*4]); err != nil {
				return err
			}
			index = append(index, entry{false, o.pos - movi, k * 4})
			o.put("01wb", int(k*4))
			_, _ = o.Write(buf[:k*4])
			soundPos += k
		}
		r := <-res
		if r.err != nil {
			return r.err
		}
		index = append(index, entry{true, o.pos - movi, int64(len(r.data))})
		o.put("00dc", len(r.data))
		_, _ = o.Write(r.data)
		if len(r.data)&1 != 0 {
			_, _ = o.Write([]byte{0})
		}
		if o.err != nil {
			return o.err
		}
		if o.pos > 3900<<20 {
			return errors.New("Der Clip wird größer als 4 GB. Kürze ihn oder nimm eine kleinere Auflösung auf.")
		}
		i++
		if i%5 == 0 || i == n {
			progress(i, n)
		}
	}
	if ctx.Err() != nil {
		return ctx.Err()
	}
	moviEnd := o.pos
	o.put("idx1", len(index)*16)
	for _, e := range index {
		id := "01wb"
		if e.video {
			id = "00dc"
		}
		o.put(id, 0x10, int(e.off), int(e.size))
	}
	// Einzelspuren wieder mitgeben, damit man die Stimmen spaeter nochmal regeln kann
	if len(ix.others) > 0 || len(ix.me) > 0 {
		for _, st := range []struct {
			id string
			c  []aviChunk
			s  editSound
		}{{"jxgm", ix.game, editSound{Game: b.Sound.Game}}, {"jxvo", ix.others, editSound{Others: b.Sound.Others}}, {"jxvm", ix.me, editSound{Me: b.Sound.Me}}} {
			t := clipTracks(in, ix, st.s)
			if len(st.c) == 0 || len(t) == 0 {
				continue
			}
			o.put(st.id, int(samples*4))
			st.s.In, st.s.Out = b.Sound.In, b.Sound.Out
			if err := renderAudio(ctx, o, t, b.Segs, st.s, samples); err != nil {
				return err
			}
		}
	}
	if o.err != nil {
		return o.err
	}
	if err := o.w.Flush(); err != nil {
		return err
	}
	patch := func(at, v int64) error {
		_, err := f.WriteAt(binary.LittleEndian.AppendUint32(nil, uint32(v)), at)
		return err
	}
	if err := patch(4, o.pos-8); err != nil {
		return err
	}
	if err := patch(moviSize, moviEnd-movi); err != nil {
		return err
	}
	if err := f.Close(); err != nil {
		return err
	}
	_ = in.Close() // beim Ersetzen darf das Original nicht mehr offen sein
	for try := 0; ; try++ {
		if err = os.Rename(part, dst); err == nil || try >= 10 {
			return err
		}
		time.Sleep(150 * time.Millisecond)
	}
}

// editedFrame liefert das Bild; ohne aktive Ebene bleibt es Byte fuer Byte gleich.
func editedFrame(in io.ReaderAt, c aviChunk, t float64, layers []editLayer) ([]byte, error) {
	data := make([]byte, c.size)
	if _, err := in.ReadAt(data, c.off); err != nil {
		return nil, err
	}
	active := false
	for i := range layers {
		if t >= layers[i].T0 && t < layers[i].T1 {
			active = true
			break
		}
	}
	if !active {
		return data, nil
	}
	img, err := jpeg.Decode(bytes.NewReader(data))
	if err != nil {
		return nil, err
	}
	cv := image.NewRGBA(img.Bounds())
	draw.Draw(cv, cv.Bounds(), img, img.Bounds().Min, draw.Src)
	for i := range layers {
		l := &layers[i]
		if t < l.T0 || t >= l.T1 {
			continue
		}
		r := image.Rect(l.X, l.Y, l.X+l.W, l.Y+l.H)
		if l.Kind == "pix" {
			pixelate(cv, r)
			continue
		}
		if l.img == nil {
			continue
		}
		a := 1.0
		if l.Fade > 0 {
			a = math.Min(1, math.Min((t-l.T0)/l.Fade, (l.T1-t)/l.Fade))
		}
		r = image.Rectangle{Min: r.Min, Max: r.Min.Add(l.img.Bounds().Size())}
		draw.DrawMask(cv, r, l.img, l.img.Bounds().Min, image.NewUniform(color.Alpha16{A: uint16(clamp(a, 0, 1) * 65535)}), image.Point{}, draw.Over)
	}
	var out bytes.Buffer
	out.Grow(len(data) + len(data)/4)
	if err := jpeg.Encode(&out, cv, &jpeg.Options{Quality: 88}); err != nil {
		return nil, err
	}
	return out.Bytes(), nil
}

func pixelate(cv *image.RGBA, r image.Rectangle) {
	r = r.Intersect(cv.Bounds())
	if r.Empty() {
		return
	}
	size := cv.Bounds().Dy() / 36
	if size < 8 {
		size = 8
	}
	for y0 := r.Min.Y; y0 < r.Max.Y; y0 += size {
		for x0 := r.Min.X; x0 < r.Max.X; x0 += size {
			c := image.Rect(x0, y0, x0+size, y0+size).Intersect(r)
			var sr, sg, sb, k int
			for y := c.Min.Y; y < c.Max.Y; y++ {
				p := cv.Pix[cv.PixOffset(c.Min.X, y):]
				for x := 0; x < c.Dx(); x++ {
					sr, sg, sb, k = sr+int(p[x*4]), sg+int(p[x*4+1]), sb+int(p[x*4+2]), k+1
				}
			}
			draw.Draw(cv, c, image.NewUniform(color.RGBA{uint8(sr / k), uint8(sg / k), uint8(sb / k), 255}), image.Point{}, draw.Src)
		}
	}
}
