package main

import (
	"bytes"
	"context"
	"encoding/binary"
	"image"
	"image/color"
	"image/draw"
	"image/jpeg"
	"math"
	"os"
	"path/filepath"
	"testing"
)

// testClip schreibt einen kleinen Clip mit 60 Bildern (Bildnummer als Grauwert) und drei Tonspuren.
func testClip(t *testing.T, path string) {
	t.Helper()
	var o bytes.Buffer
	put := func(v ...any) {
		for _, x := range v {
			switch y := x.(type) {
			case string:
				o.WriteString(y)
			case int:
				o.Write(binary.LittleEndian.AppendUint32(nil, uint32(y)))
			case int16:
				o.Write(binary.LittleEndian.AppendUint16(nil, uint16(y)))
			}
		}
	}
	const w, h, n, fps = 64, 48, 60, 30
	put("RIFF", 0, "AVI ", "LIST", 4+64+12+64+48, "hdrl", "avih", 56, 33333, 0, 0, 16, n, 0, 1, 0, w, h, 0, 0, 0, 0)
	put("LIST", 4+64+48, "strl", "strh", 56, "vids", "MJPG", 0, 0, 0, 1, fps, 0, n, 0, -1, 0, 0, 0)
	put("strf", 40, 40, w, h, int16(1), int16(24), "MJPG", w*h*3, 0, 0, 0, 0)
	var movi, idx bytes.Buffer
	movi.WriteString("movi")
	for i := 0; i < n; i++ {
		img := image.NewGray(image.Rect(0, 0, w, h))
		draw.Draw(img, img.Bounds(), image.NewUniform(color.Gray{uint8(i * 4)}), image.Point{}, draw.Src)
		var j bytes.Buffer
		_ = jpeg.Encode(&j, img, nil)
		idx.WriteString("00dc")
		for _, v := range []int{16, movi.Len(), j.Len()} {
			idx.Write(binary.LittleEndian.AppendUint32(nil, uint32(v)))
		}
		movi.WriteString("00dc")
		movi.Write(binary.LittleEndian.AppendUint32(nil, uint32(j.Len())))
		movi.Write(j.Bytes())
		if j.Len()&1 != 0 {
			movi.WriteByte(0)
		}
	}
	put("LIST", movi.Len())
	o.Write(movi.Bytes())
	put("idx1", idx.Len())
	o.Write(idx.Bytes())
	for k, id := range []string{"jxgm", "jxvo", "jxvm"} {
		put(id, 2*clipRate*4)
		for i := 0; i < 2*clipRate; i++ {
			v := int16((k + 1) * 2000)
			put(v, v)
		}
	}
	b := o.Bytes()
	binary.LittleEndian.PutUint32(b[4:], uint32(len(b)-8))
	if err := os.WriteFile(path, b, 0o644); err != nil {
		t.Fatal(err)
	}
}

func gray(t *testing.T, path string, ix *aviIndex, n, x, y int) int {
	t.Helper()
	f, err := os.Open(path)
	if err != nil {
		t.Fatal(err)
	}
	defer f.Close()
	b := make([]byte, ix.video[n].size)
	_, _ = f.ReadAt(b, ix.video[n].off)
	img, err := jpeg.Decode(bytes.NewReader(b))
	if err != nil {
		t.Fatal(err)
	}
	r, _, _, _ := img.At(x, y).RGBA()
	return int(r >> 8)
}

func TestClipEdit(t *testing.T) {
	src, dst := filepath.Join(t.TempDir(), "a.avi"), filepath.Join(t.TempDir(), "b.avi")
	testClip(t, src)
	ix, err := readAVI(src)
	if err != nil || len(ix.video) != 60 || len(ix.me) != 1 || len(ix.others) != 1 || len(ix.game) != 1 {
		t.Fatalf("lesen: %v %+v", err, ix)
	}
	white := image.NewRGBA(image.Rect(0, 0, 10, 10))
	draw.Draw(white, white.Bounds(), image.White, image.Point{}, draw.Src)
	// Stueck 0,5-1,0 s normal, dann 1,5-2,0 s halb so schnell: 0,5 + 1,0 = 1,5 s = 45 Bilder
	req := editReq{Segs: cleanSegs([]editSeg{{0.5, 1, 1}, {1.5, 2, 0.5}}, ix.secs()), Sound: editSound{Game: 1, Me: 0.5},
		Layers: []editLayer{{Kind: "img", X: 0, Y: 0, W: 10, H: 10, T0: 0, T1: 0.5, img: white}, {Kind: "pix", X: 20, Y: 20, W: 20, H: 20, T0: 0, T1: 9}}}
	if err := writeEdited(context.Background(), src, dst, ix, req, func(int, int) {}); err != nil {
		t.Fatal(err)
	}
	out, err := readAVI(dst)
	if err != nil {
		t.Fatal(err)
	}
	if len(out.video) != 45 || out.fps != 30 || out.w != 64 || !out.sound() || len(out.others) != 0 || len(out.me) != 1 || len(out.game) != 1 {
		t.Fatalf("ergebnis: %d Bilder, %v fps, %+v", len(out.video), out.fps, out)
	}
	for n, want := range map[int]int{0: 15 * 4, 14: 29 * 4, 15: 45 * 4, 44: 59 * 4} {
		if g := gray(t, dst, out, n, 55, 40); math.Abs(float64(g-want)) > 5 {
			t.Errorf("Bild %d: %d statt %d", n, g, want)
		}
	}
	if gray(t, dst, out, 3, 4, 4) < 240 || gray(t, dst, out, 20, 4, 4) > 235 {
		t.Error("Ebene liegt falsch")
	}
	f, _ := os.Open(dst)
	defer f.Close()
	r := newChunkReader(f, out.audio)
	if want := int64(1.5 * clipRate * 4); r.size != want {
		t.Errorf("Ton: %d statt %d Bytes", r.size, want)
	}
	b := make([]byte, 2)
	_, _ = r.ReadAt(b, clipRate*4)
	if v := int16(binary.LittleEndian.Uint16(b)); v < 4950 || v > 5050 { // Spiel 2000 + ich 6000 * 0,5
		t.Errorf("Mischung: %d", v)
	}
}

func TestClipEditCancel(t *testing.T) {
	src, dst := filepath.Join(t.TempDir(), "a.avi"), filepath.Join(t.TempDir(), "b.avi")
	testClip(t, src)
	ix, _ := readAVI(src)
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	err := writeEdited(ctx, src, dst, ix, editReq{Segs: cleanSegs(nil, ix.secs()), Sound: editSound{Game: 1}}, func(int, int) {})
	if err == nil || exists(dst) || exists(dst+".part") {
		t.Fatalf("Abbruch: %v", err)
	}
}
