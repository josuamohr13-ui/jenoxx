// Erzeugt rsrc_windows_amd64.syso fuer den Launcher: Icon, Versionsinfo (Hersteller, Produkt, Beschreibung)
// und Windows-Manifest - ohne Zusatzpakete.  Aufruf (im Ordner launcher):  go run ./tools/syso
//
// Versionsinfo und Manifest sind wichtig gegen Fehlalarme von Virenscannern: Programme ohne jede Angabe
// zu Hersteller und Zweck stuft z. B. Microsoft Defender per KI schneller als verdaechtig ein.
package main

import (
	"bytes"
	"encoding/binary"
	"fmt"
	"os"
	"unicode/utf16"
)

const (
	product     = "JenoXx Client"
	company     = "JenoXx"
	description = "JenoXx Client Launcher for Minecraft"
	copyright   = "(c) JenoXx"
	fileName    = "JenoXxClient.exe"
	verMajor    = 1
	verMinor    = 0
	verPatch    = 0
	langID      = 0x0409 // Englisch (USA)
	codePage    = 1200   // Unicode
)

const manifest = `<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<assembly xmlns="urn:schemas-microsoft-com:asm.v1" manifestVersion="1.0">
  <assemblyIdentity type="win32" name="JenoXx.Client.Launcher" version="1.0.0.0" processorArchitecture="amd64"/>
  <description>JenoXx Client Launcher for Minecraft</description>
  <trustInfo xmlns="urn:schemas-microsoft-com:asm.v3">
    <security>
      <requestedPrivileges>
        <requestedExecutionLevel level="asInvoker" uiAccess="false"/>
      </requestedPrivileges>
    </security>
  </trustInfo>
  <compatibility xmlns="urn:schemas-microsoft-com:compatibility.v1">
    <application>
      <supportedOS Id="{8e0f7a12-bfb3-4fe8-b9a5-48fd50a15a9a}"/>
    </application>
  </compatibility>
  <application xmlns="urn:schemas-microsoft-com:asm.v3">
    <windowsSettings>
      <dpiAware xmlns="http://schemas.microsoft.com/SMI/2005/WindowsSettings">true/pm</dpiAware>
      <dpiAwareness xmlns="http://schemas.microsoft.com/SMI/2016/WindowsSettings">PerMonitorV2</dpiAwareness>
    </windowsSettings>
  </application>
</assembly>
`

type resource struct {
	typ, name uint32
	data      []byte
}

var le = binary.LittleEndian

func main() {
	icoPath, outPath := "assets/icon.ico", "rsrc_windows_amd64.syso"
	if len(os.Args) > 1 {
		icoPath = os.Args[1]
	}
	if len(os.Args) > 2 {
		outPath = os.Args[2]
	}
	ico, err := os.ReadFile(icoPath)
	if err != nil {
		fail(err)
	}
	var res []resource
	// Icons (RT_ICON = 3, je Groesse eins) und Gruppen-Icon (RT_GROUP_ICON = 14)
	if le.Uint16(ico[2:]) != 1 {
		fail(fmt.Errorf("%s ist keine .ico-Datei", icoPath))
	}
	count := int(le.Uint16(ico[4:]))
	var grp bytes.Buffer
	put(&grp, uint16(0), uint16(1), uint16(count))
	for i := 0; i < count; i++ {
		e := ico[6+16*i:]
		size, off := le.Uint32(e[8:]), le.Uint32(e[12:])
		res = append(res, resource{3, uint32(i + 1), ico[off : off+size]})
		grp.Write(e[:8]) // Breite, Hoehe, Farben, reserviert, Ebenen, Bits
		put(&grp, size, uint16(i+1))
	}
	res = append(res, resource{14, 1, grp.Bytes()})
	res = append(res, resource{16, 1, versionInfo()})       // RT_VERSION
	res = append(res, resource{24, 1, []byte(manifest)})     // RT_MANIFEST (1 = Programm-Manifest)
	if err := os.WriteFile(outPath, coff(res), 0o644); err != nil {
		fail(err)
	}
	fmt.Printf("geschrieben: %s (%d Icon-Groessen, Versionsinfo, Manifest)\n", outPath, count)
}

func fail(err error) {
	fmt.Fprintln(os.Stderr, "Fehler:", err)
	os.Exit(1)
}

func put(b *bytes.Buffer, vals ...any) {
	for _, v := range vals {
		_ = binary.Write(b, le, v)
	}
}

func pad4(b *bytes.Buffer) {
	for b.Len()%4 != 0 {
		b.WriteByte(0)
	}
}

func utf16z(s string) []byte {
	var b bytes.Buffer
	for _, c := range utf16.Encode([]rune(s)) {
		put(&b, c)
	}
	put(&b, uint16(0))
	return b.Bytes()
}

// block baut einen Eintrag der Versionsinfo (wLength, wValueLength, wType, Schluessel, Wert, Kinder).
func block(key string, value []byte, valueLen uint16, text bool, children ...[]byte) []byte {
	var b bytes.Buffer
	typ := uint16(0)
	if text {
		typ = 1
	}
	put(&b, uint16(0), valueLen, typ)
	b.Write(utf16z(key))
	pad4(&b)
	b.Write(value)
	for _, c := range children {
		pad4(&b)
		b.Write(c)
	}
	out := b.Bytes()
	le.PutUint16(out, uint16(len(out)))
	return out
}

func versionInfo() []byte {
	ms := uint32(verMajor)<<16 | verMinor
	ls := uint32(verPatch) << 16
	var fixed bytes.Buffer
	put(&fixed, uint32(0xFEEF04BD), uint32(0x00010000), ms, ls, ms, ls, uint32(0x3F), uint32(0),
		uint32(0x00040004), uint32(1), uint32(0), uint32(0), uint32(0))
	ver := fmt.Sprintf("%d.%d.%d.0", verMajor, verMinor, verPatch)
	strs := [][2]string{
		{"CompanyName", company}, {"FileDescription", description}, {"FileVersion", ver},
		{"InternalName", "JenoXxClient"}, {"LegalCopyright", copyright}, {"OriginalFilename", fileName},
		{"ProductName", product}, {"ProductVersion", ver},
	}
	var table [][]byte
	for _, kv := range strs {
		v := utf16z(kv[1])
		table = append(table, block(kv[0], v, uint16(len(v)/2), true))
	}
	strTable := block(fmt.Sprintf("%04X%04X", langID, codePage), nil, 0, true, table...)
	stringFileInfo := block("StringFileInfo", nil, 0, true, strTable)
	var tr bytes.Buffer
	put(&tr, uint16(langID), uint16(codePage))
	varFileInfo := block("VarFileInfo", nil, 0, true, block("Translation", tr.Bytes(), 4, false))
	return block("VS_VERSION_INFO", fixed.Bytes(), uint16(fixed.Len()), false, stringFileInfo, varFileInfo)
}

// coff baut die Objektdatei mit einem .rsrc-Abschnitt (Typ -> Name -> Sprache -> Daten).
func coff(res []resource) []byte {
	// Typen in aufsteigender Reihenfolge, Namen je Typ ebenso (Ressourcen sind schon so angelegt)
	var types []uint32
	byType := map[uint32][]resource{}
	for _, r := range res {
		if _, ok := byType[r.typ]; !ok {
			types = append(types, r.typ)
		}
		byType[r.typ] = append(byType[r.typ], r)
	}
	const dirSize, entSize, deSize = 16, 8, 16
	rootSize := dirSize + len(types)*entSize
	typeDirsSize := 0
	for _, t := range types {
		typeDirsSize += dirSize + len(byType[t])*entSize
	}
	n := len(res)
	langDirsOff := rootSize + typeDirsSize
	dataEntOff := langDirsOff + n*(dirSize+entSize)
	dataOff := dataEntOff + n*deSize

	var b bytes.Buffer
	dir := func(count int) { put(&b, uint32(0), uint32(0), uint16(0), uint16(0), uint16(0), uint16(count)) }
	dir(len(types))
	typeDirOff := rootSize
	for _, t := range types {
		put(&b, t, uint32(0x80000000|typeDirOff))
		typeDirOff += dirSize + len(byType[t])*entSize
	}
	idx := 0
	for _, t := range types {
		dir(len(byType[t]))
		for _, r := range byType[t] {
			put(&b, r.name, uint32(0x80000000|(langDirsOff+idx*(dirSize+entSize))))
			idx++
		}
	}
	for i := 0; i < n; i++ {
		dir(1)
		put(&b, uint32(langID), uint32(dataEntOff+i*deSize))
	}
	var relocs []int
	cur := dataOff
	ordered := make([]resource, 0, n)
	for _, t := range types {
		ordered = append(ordered, byType[t]...)
	}
	for _, r := range ordered {
		relocs = append(relocs, b.Len())
		put(&b, uint32(cur), uint32(len(r.data)), uint32(0), uint32(0))
		cur += (len(r.data) + 3) &^ 3
	}
	for _, r := range ordered {
		b.Write(r.data)
		pad4(&b)
	}
	sec := b.Bytes()

	var o bytes.Buffer
	const fileHdr, secHdr = 20, 40
	ptrRaw := fileHdr + secHdr
	ptrReloc := ptrRaw + len(sec)
	ptrSym := ptrReloc + len(relocs)*10
	put(&o, uint16(0x8664), uint16(1), uint32(0), uint32(ptrSym), uint32(1), uint16(0), uint16(0))
	o.Write([]byte(".rsrc\x00\x00\x00"))
	put(&o, uint32(0), uint32(0), uint32(len(sec)), uint32(ptrRaw), uint32(ptrReloc), uint32(0), uint16(len(relocs)), uint16(0), uint32(0xC0000040))
	o.Write(sec)
	for _, p := range relocs {
		put(&o, uint32(p), uint32(0), uint16(3)) // IMAGE_REL_AMD64_ADDR32NB auf Symbol 0
	}
	o.Write([]byte(".rsrc\x00\x00\x00"))
	put(&o, uint32(0), int16(1), uint16(0), uint8(3), uint8(0))
	put(&o, uint32(4)) // leere String-Tabelle
	return o.Bytes()
}
