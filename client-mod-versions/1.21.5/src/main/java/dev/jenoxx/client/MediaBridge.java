package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;

/**
 * Liest, was gerade auf dem PC abgespielt wird (Spotify, YouTube im Browser, Amazon Music, Apple Music ...)
 * ueber die Windows-Mediensteuerung und kann Play/Pause, Weiter und Zurueck senden.
 * Dafuer laeuft im Hintergrund ein kleines PowerShell-Skript. Linux und Mac: siehe MediaUnix.
 */
public final class MediaBridge {
	/** Aktueller Stand des Players. */
	public record Info(int status, long posMs, long durMs, String title, String artist, String app,
					   String thumbPath, long receivedAt) {
		/** 4 = Playing laut Windows. */
		public boolean playing() {
			return status == 4;
		}
	}

	private static final Object LOCK = new Object();
	private static Process process;
	private static BufferedWriter out;
	private static volatile Info latest;
	private static volatile String error = "";
	private static volatile long wantedUntil = 0;
	private static long lastStartAttempt = 0;

	private MediaBridge() {}

	public static boolean supported() {
		return WINDOWS || MediaUnix.LINUX || MediaUnix.MAC;
	}

	private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
	private static volatile Thread unix; // fragt auf Linux und Mac ab

	private static void unixLoop() {
		Path dir = FabricLoader.getInstance().getConfigDir().resolve("jenoxx-media");
		while (unix == Thread.currentThread()) {
			try {
				if (wanted()) {
					MediaUnix.Now n = MediaUnix.poll(Settings.musicKeywords(), dir);
					Info i = n == null ? null : new Info(n.status(), n.posMs(), n.durMs(), n.title(), n.artist(), n.app(), n.cover(), System.currentTimeMillis());
					if (unix == Thread.currentThread()) {
						latest = i;
						error = MediaUnix.problem;
					}
				}
				Thread.sleep(MediaUnix.MAC ? 1500 : 1000);
			} catch (InterruptedException e) {
				return;
			} catch (RuntimeException e) { // unerwartete Antwort eines Players
				latest = null;
			}
		}
	}

	public static Info latest() {
		return latest;
	}

	public static String error() {
		return error;
	}

	/** Sagt der Bruecke, dass die Daten gerade gebraucht werden (wird jeden Tick erneuert). */
	public static void want() {
		long now = System.currentTimeMillis();
		wantedUntil = now + 3000;
		if (now >= nextCheck) { // einmal je Sekunde nachsehen reicht; das Starten haelt so auch kein Bild auf
			nextCheck = now + 1000;
			Thread t = new Thread(MediaBridge::ensureRunning, "JenoXx-Media-Start");
			t.setDaemon(true);
			t.start();
		}
	}

	private static long nextCheck;

	/** Hat in den letzten Sekunden jemand die Musik-Daten gebraucht? */
	public static boolean wanted() {
		return System.currentTimeMillis() < wantedUntil;
	}

	public static void ensureRunning() {
		if (!supported()) {
			error = "Music overlay does not work on this system";
			return;
		}
		synchronized (LOCK) {
			if (!WINDOWS) {
				if (unix == null || !unix.isAlive()) {
					Thread t = new Thread(MediaBridge::unixLoop, "JenoXx-Media");
					t.setDaemon(true);
					unix = t;
					t.start();
				}
				return;
			}
			if (process != null && process.isAlive()) {
				return;
			}
			long now = System.currentTimeMillis();
			if (now - lastStartAttempt < 5000) {
				return;
			}
			lastStartAttempt = now;
			try {
				Path dir = FabricLoader.getInstance().getConfigDir().resolve("jenoxx-media");
				Files.createDirectories(dir);
				Path script = dir.resolve("jenoxx_media.ps1");
				Files.writeString(script, SCRIPT, StandardCharsets.UTF_8);

				ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile",
						"-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.toString(),
						"-thumbDir", dir.toString());
				pb.redirectError(ProcessBuilder.Redirect.to(dir.resolve("media_err.log").toFile()));
				process = pb.start();
				out = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
				error = "";
				startThreads(process);
			} catch (IOException e) {
				error = "PowerShell could not be started";
				JenoXxClient.LOGGER.warn("Musik-Bruecke konnte nicht gestartet werden", e);
			}
		}
	}

	private static void startThreads(Process p) {
		Thread reader = new Thread(() -> {
			try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = r.readLine()) != null) {
					parse(line);
				}
			} catch (IOException ignored) {
				// Prozess beendet
			}
		}, "JenoXx-Media-Reader");
		reader.setDaemon(true);
		reader.start();

		Thread poller = new Thread(() -> {
			while (p.isAlive()) {
				try {
					if (System.currentTimeMillis() < wantedUntil) {
						write("poll");
					}
					Thread.sleep(1000);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "JenoXx-Media-Poller");
		poller.setDaemon(true);
		poller.start();
	}

	private static void parse(String line) {
		if (line.startsWith("S|")) {
			String[] f = line.split("\\|", -1);
			if (f.length >= 8) {
				try {
					latest = new Info(Integer.parseInt(f[1]), Long.parseLong(f[2]), Long.parseLong(f[3]),
							b64(f[4]), b64(f[5]), b64(f[6]), b64(f[7]), System.currentTimeMillis());
				} catch (NumberFormatException ignored) {
					// kaputte Zeile ignorieren
				}
			}
		} else {
			latest = null;
		}
	}

	private static String b64(String s) {
		if (s.isEmpty()) {
			return "";
		}
		try {
			return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
		} catch (IllegalArgumentException e) {
			return "";
		}
	}

	/** Schickt einen Befehl: "toggle", "next", "prev" oder "poll". */
	public static void send(String cmd) {
		wantedUntil = System.currentTimeMillis() + 3000;
		if (!WINDOWS && supported()) {
			Thread t = new Thread(() -> MediaUnix.command(cmd, Settings.musicKeywords()), "JenoXx-Media-Command");
			t.setDaemon(true);
			t.start();
			return;
		}
		write(cmd);
	}

	private static void write(String cmd) {
		String kw = Settings.musicKeywords().replace("|", " ").replace("\n", " ").replace("\r", " ");
		synchronized (LOCK) {
			if (out == null || process == null || !process.isAlive()) {
				return;
			}
			try {
				out.write(cmd + "|" + kw + "\n");
				out.flush();
			} catch (IOException e) {
				error = "Media bridge connection lost";
			}
		}
	}

	public static void shutdown() {
		synchronized (LOCK) {
			unix = null;
			if (process != null) {
				process.destroy();
				process = null;
				out = null;
			}
			latest = null;
		}
	}

	/** PowerShell-Skript (Windows PowerShell 5.1), liest die Windows-Mediensitzungen. */
	private static final String SCRIPT = """
param([string]$thumbDir)
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
Add-Type -AssemblyName System.Drawing
$asTaskGeneric = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
  $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
function Await($op, $type) {
  $task = $asTaskGeneric.MakeGenericMethod($type).Invoke($null, @($op))
  [void]$task.Wait(5000)
  return $task.Result
}
[void][Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
[void][Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
$mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]
$mgr = Await ($mgrType::RequestAsync()) $mgrType
$script:lastKey = ''
$script:thumbPath = ''
$script:thumbTries = 0
$script:counter = 0
[void][Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType = WindowsRuntime]
$script:logFile = Join-Path $thumbDir 'media.log'
function Log($m) {
  try { Add-Content -LiteralPath $script:logFile -Value ((Get-Date -Format 'HH:mm:ss') + ' ' + [string]$m) -Encoding UTF8 } catch { }
}
try { Remove-Item -LiteralPath $script:logFile -Force } catch { }
try { Get-ChildItem -LiteralPath $thumbDir -Filter 'cover_*' | ForEach-Object { Remove-Item -LiteralPath $_.FullName -Force } } catch { }
Log 'media bridge started'

function B64($s) {
  if ($null -eq $s) { return '' }
  return [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes([string]$s))
}

function Select-Session($kw) {
  $sessions = @($mgr.GetSessions())
  if ($sessions.Count -eq 0) { return $null }
  $cands = $sessions
  if ($kw -and $kw.Trim().Length -gt 0) {
    $parts = @($kw.ToLower().Split(',') | ForEach-Object { $_.Trim() } | Where-Object { $_.Length -gt 0 })
    $cands = @($sessions | Where-Object {
      $id = ([string]$_.SourceAppUserModelId).ToLower()
      $hit = $false
      foreach ($p in $parts) { if ($id.Contains($p)) { $hit = $true } }
      $hit
    })
  }
  if ($cands.Count -eq 0) { return $null }
  foreach ($s in $cands) { if ([int]$s.GetPlaybackInfo().PlaybackStatus -eq 4) { return $s } }
  if (-not ($kw -and $kw.Trim().Length -gt 0)) {
    $cur = $mgr.GetCurrentSession()
    if ($cur) { return $cur }
  }
  return $cands[0]
}

function Get-Thumb($props) {
  $ref = $props.Thumbnail
  if (-not $ref) { return '' }
  $stream = Await ($ref.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
  if (-not $stream) { Log 'OpenReadAsync returned nothing'; return '' }
  $size = [uint32]$stream.Size
  if ($size -lt 16) { Log ('cover too small: ' + $size); return '' }
  $bytes = $null
  try {
    $reader = [Windows.Storage.Streams.DataReader]::new($stream.GetInputStreamAt(0))
    [void](Await ($reader.LoadAsync($size)) ([uint32]))
    $bytes = New-Object byte[] $size
    $reader.ReadBytes($bytes)
    $reader.Dispose()
  } catch { Log ('DataReader failed: ' + $_.Exception.Message); $bytes = $null }
  if (-not $bytes) {
    try {
      $net = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
      $ms = New-Object System.IO.MemoryStream
      $net.CopyTo($ms)
      $bytes = $ms.ToArray()
    } catch { Log ('AsStreamForRead failed: ' + $_.Exception.Message); $bytes = $null }
  }
  if (-not $bytes -or $bytes.Length -lt 16) { return '' }
  $script:counter++
  $png = Join-Path $thumbDir ('cover_' + $script:counter + '.png')
  try {
    $ms2 = New-Object System.IO.MemoryStream(,$bytes)
    $img = [System.Drawing.Image]::FromStream($ms2)
    $w = $img.Width
    $h = $img.Height
    if ($w -gt 160 -or $h -gt 160) {
      $f = [Math]::Min(160.0 / $w, 160.0 / $h)
      $w = [int][Math]::Max(1, [Math]::Round($w * $f))
      $h = [int][Math]::Max(1, [Math]::Round($h * $f))
    }
    $bmp = New-Object System.Drawing.Bitmap($img, $w, $h)
    $bmp.Save($png, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    $img.Dispose()
    $ms2.Dispose()
    Log ('cover saved ' + $w + 'x' + $h)
    return $png
  } catch {
    Log ('System.Drawing failed: ' + $_.Exception.Message)
    $raw = Join-Path $thumbDir ('cover_' + $script:counter + '.img')
    [System.IO.File]::WriteAllBytes($raw, $bytes)
    Log ('raw cover saved ' + $bytes.Length + ' bytes')
    return $raw
  }
}

function Poll($kw) {
  $s = Select-Session $kw
  if (-not $s) { return 'N' }
  $props = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])
  if (-not $props) { return 'N' }
  $title = [string]$props.Title
  $artist = [string]$props.Artist
  $app = [string]$s.SourceAppUserModelId
  $key = "$app|$title|$artist"
  if ($key -ne $script:lastKey) {
    $script:lastKey = $key
    $script:thumbPath = ''
    $script:thumbTries = 0
    Log ('track: ' + $title + ' / ' + $artist + ' (' + $app + ')')
  }
  # Das Cover liefern manche Player erst kurz nach dem Titelwechsel -> mehrfach versuchen.
  if ($script:thumbPath -eq '' -and $script:thumbTries -lt 15) {
    $script:thumbTries++
    try {
      $res = @(Get-Thumb $props)
      if ($res.Count -gt 0) { $script:thumbPath = [string]$res[$res.Count - 1] }
    } catch { Log ('Get-Thumb error: ' + $_.Exception.Message) }
    if ($script:thumbPath -eq '') { Log ('no cover yet (try ' + $script:thumbTries + ')') }
  }
  $info = $s.GetPlaybackInfo()
  $tl = $s.GetTimelineProperties()
  $status = [int]$info.PlaybackStatus
  $dur = [long]($tl.EndTime.TotalMilliseconds - $tl.StartTime.TotalMilliseconds)
  $pos = [long]$tl.Position.TotalMilliseconds
  if ($status -eq 4) {
    $age = [long]([DateTimeOffset]::UtcNow - $tl.LastUpdatedTime).TotalMilliseconds
    if ($age -gt 0 -and $age -lt 600000) { $pos += $age }
  }
  if ($dur -gt 0 -and $pos -gt $dur) { $pos = $dur }
  if ($pos -lt 0) { $pos = 0 }
  return ('S|' + $status + '|' + $pos + '|' + $dur + '|' + (B64 $title) + '|' + (B64 $artist) + '|' + (B64 $app) + '|' + (B64 $script:thumbPath))
}

while ($true) {
  $line = [Console]::In.ReadLine()
  if ($null -eq $line) { break }
  $parts = $line.Split('|', 2)
  $cmd = $parts[0]
  $kw = ''
  if ($parts.Count -gt 1) { $kw = $parts[1] }
  $result = 'N'
  try {
    if ($cmd -eq 'toggle') { $t = Select-Session $kw; if ($t) { [void]$t.TryTogglePlayPauseAsync() }; Start-Sleep -Milliseconds 200 }
    elseif ($cmd -eq 'next') { $t = Select-Session $kw; if ($t) { [void]$t.TrySkipNextAsync() }; Start-Sleep -Milliseconds 400 }
    elseif ($cmd -eq 'prev') { $t = Select-Session $kw; if ($t) { [void]$t.TrySkipPreviousAsync() }; Start-Sleep -Milliseconds 400 }
    $result = Poll $kw
  } catch { $result = 'N' }
  [Console]::Out.WriteLine($result)
  [Console]::Out.Flush()
}
""";
}
