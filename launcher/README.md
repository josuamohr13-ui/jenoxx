# JenoXx Client Launcher (Beta 1.0)

Windows-Launcher für den JenoXx Client. Go-Programm ohne Fremdbibliotheken; die
Oberfläche ist eine eingebettete Webseite (`ui/index.html`), die in einem
Edge-/Chrome-App-Fenster läuft.

## Funktionen

- **Start**: großer Spielen-Knopf, Profilauswahl, News und empfohlene Server vom Update-Server
- **Profile**: beliebig viele Installationen mit Symbol, RAM, Fenstergröße, Direkt-Server, Java/JVM-Argumenten
  - Fabric-Profile für 1.17 bis 26.x, Vanilla-Profile zusätzlich für 1.8.9
  - JenoXx-Mod automatisch, wenn es ihn für die Version gibt (eingebaut: 1.21.4, weitere über den Update-Server)
  - Duplizieren, Reparieren, Löschen, im offiziellen Launcher öffnen, Modpacks (.mrpack) importieren
- **Mods**: Modrinth-Browser mit Kategorien und Sortierung, CurseForge (eigener API-Schlüssel), Abhängigkeiten,
  Update-Prüfung, Ein/Aus-Schalter, Drag & Drop von .jar-Dateien
- **Ressourcenpakete & Shader**: suchen, installieren, aktivieren (options.txt bzw. Iris), Iris mit einem Klick
- **Screenshots** mit Vollbildansicht, **Welten**-Liste, **Zustandsprüfung** und **Absturzhilfe**
- **Skins**: 3D-Vorschau (drehbar), Skin hochladen, klassisch/schmal, Umhänge wählen, Garderobe mit gespeicherten Skins
- **Konten**: mehrere Microsoft-Konten, Wechsel mit einem Klick (Tokens per Windows-DPAPI verschlüsselt).
  Anmeldung ohne eigene Azure-App per Code (login.live.com, öffentliche Minecraft-Client-ID);
  mit eingetragener Azure-App (`client_id.txt`) wie bisher über login.microsoftonline.com
- **Konsole**: Launcher- und Spielausgabe mit Filter und Suche
- **Updates**: Launcher und JenoXx-Mod aktualisieren sich selbst (signiert, siehe unten)
- **Einstellungen**: Akzentfarbe, Animationen, Standard-RAM, Update-Kanal Beta/Stabil

## Update-System

Veröffentlicht wird automatisch von GitHub Actions (`.github/workflows/release.yml`, Skripte in `ci/`):
jeder Push baut alle Mod-Versionen und diesen Launcher und lädt Webseite + Update-Dateien zum
Cloudflare Worker (`friend-server/`) hoch.

`updater.go` lädt `update.json` von der Adresse in `update_url.txt` (setzt `tools/release prepare`;
`{channel}` wird durch `beta` bzw. `stable` ersetzt). Jede Datei (EXE, Mod-Jar) wird per SHA-256 geprüft.
Optional wird die update.json mit Ed25519 signiert (GitHub-Secret `JENOXX_UPDATE_KEY`, erzeugen mit
`go run ./tools/release keygen`); dann ist der öffentliche Schlüssel in `update_pubkey.txt` eingebaut
und unsignierte Manifeste werden abgelehnt.

- Launcher-Update: neue .exe herunterladen → prüfen → alte .exe umbenennen → neue starten
- Mod-Update: vor jedem Spielstart (abschaltbar) bzw. über „Mod in allen Profilen aktualisieren“
- Ohne Internet wird die zuletzt geprüfte update.json aus dem Zwischenspeicher genutzt

## Wichtige Dateien

| Datei | Inhalt |
|---|---|
| `version.txt` | Versions-Anfang, z. B. `1.0.0-beta` – GitHub hängt die laufende Nummer an (`1.0.0-beta.7`) |
| `client_id.txt` | Azure-Client-ID für die Microsoft-Anmeldung (optional, siehe Anleitung) |
| `ui/index.html` | gesamte Oberfläche |
| `main.go`, `install.go`, `versions.go`, `run.go` | Minecraft/Fabric/Java laden und starten |
| `auth.go` | Microsoft → Xbox → Minecraft-Anmeldung, mehrere Konten |
| `updater.go`, `settings.go` | Update-System, Einstellungen |
| `skins.go`, `content.go`, `versionlist.go` | Skins, Ressourcen/Shader/Screenshots/Welten, Versionsliste |

Daten liegen unter `%LOCALAPPDATA%\JenoXxClient\` (Profile, Konten, Einstellungen, Skins),
Spieldateien unter `%APPDATA%\.minecraft\jenoxx-<profil>\`.

## Entwickeln

```
go test ./...          # Tests (laufen auch unter Linux/macOS)
go run . -no-open      # startet nur den Server und gibt die Adresse aus
```

Der Launcher-Kern (Anmeldung, Downloads, Profile, Modrinth/CurseForge, Absturzhilfe) stammt
aus dem ursprünglichen JenoXx-Launcher und wurde für die Beta erweitert.
