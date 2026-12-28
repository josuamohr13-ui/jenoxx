package dev.jenoxx.client;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;

/**
 * Schreibt einen Clip als AVI: Motion-JPEG-Video + 16-Bit-Stereo-PCM. Laeuft in VLC, im Windows-Medienplayer
 * und im JenoXx Launcher (Seite "Clips"). Keine MC-Klassen - in allen Versionen gleich.
 */
final class ClipAvi {
	private ClipAvi() {}

	static final int RATE = 44100;

	private static final class Out {
		final OutputStream os;
		long pos;

		Out(OutputStream os) {
			this.os = os;
		}

		void bytes(byte[] b, int off, int len) throws IOException {
			os.write(b, off, len);
			pos += len;
		}

		void fourcc(String s) throws IOException {
			for (int i = 0; i < 4; i++) {
				os.write(s.charAt(i));
			}
			pos += 4;
		}

		void i32(long v) throws IOException {
			os.write((int) v);
			os.write((int) (v >>> 8));
			os.write((int) (v >>> 16));
			os.write((int) (v >>> 24));
			pos += 4;
		}

		void i16(int v) throws IOException {
			os.write(v);
			os.write(v >>> 8);
			pos += 2;
		}
	}

	/**
	 * frames: JPEG je Bild in Ausgabereihenfolge (Wiederholungen erlaubt), audio: interleaved L/R (darf null sein).
	 * stems: Einzelspuren (Spiel, andere, ich) fuer den Editor im Launcher - eigene Bloecke am Ende der Datei, die
	 * jeder andere Player einfach ueberspringt.
	 */
	static void write(File file, List<byte[]> frames, int fps, int w, int h, short[] audio, Map<String, short[]> stems) throws IOException {
		int n = frames.size();
		boolean hasAudio = audio != null && audio.length > 0;
		int maxFrame = 0;
		for (byte[] f : frames) {
			maxFrame = Math.max(maxFrame, f.length);
		}
		long[] idxOff = new long[n + (hasAudio ? n / Math.max(1, fps / 2) + 2 : 0)];
		long[] idxSize = new long[idxOff.length];
		boolean[] idxVideo = new boolean[idxOff.length];
		int idxN = 0;

		File part = new File(file.getPath() + ".part");
		long moviStart;
		long riffSizePos = 4;
		long moviSizePos;
		long total;
		long moviLen;
		try (FileOutputStream fos = new FileOutputStream(part)) {
			Out o = new Out(new BufferedOutputStream(fos, 1 << 20));
			int samplesPerChunk = RATE / 2; // Ton alle halbe Sekunde
			int audioFrames = hasAudio ? audio.length / 2 : 0;
			int hdrlSize = 4 + (8 + 56) + (12 + (8 + 56) + (8 + 40)) + (hasAudio ? 12 + (8 + 56) + (8 + 18) : 0);

			o.fourcc("RIFF");
			o.i32(0); // wird gepatcht
			o.fourcc("AVI ");
			o.fourcc("LIST");
			o.i32(hdrlSize);
			o.fourcc("hdrl");
			o.fourcc("avih");
			o.i32(56);
			o.i32(1_000_000 / fps);
			o.i32((long) maxFrame * fps + (hasAudio ? RATE * 4 : 0));
			o.i32(0);
			o.i32(0x10); // AVIF_HASINDEX
			o.i32(n);
			o.i32(0);
			o.i32(hasAudio ? 2 : 1);
			o.i32(maxFrame + 8);
			o.i32(w);
			o.i32(h);
			o.i32(0);
			o.i32(0);
			o.i32(0);
			o.i32(0);
			// Video-Stream
			o.fourcc("LIST");
			o.i32(4 + (8 + 56) + (8 + 40));
			o.fourcc("strl");
			o.fourcc("strh");
			o.i32(56);
			o.fourcc("vids");
			o.fourcc("MJPG");
			o.i32(0);
			o.i16(0);
			o.i16(0);
			o.i32(0);
			o.i32(1);
			o.i32(fps);
			o.i32(0);
			o.i32(n);
			o.i32(maxFrame + 8);
			o.i32(-1);
			o.i32(0);
			o.i16(0);
			o.i16(0);
			o.i16(w);
			o.i16(h);
			o.fourcc("strf");
			o.i32(40);
			o.i32(40);
			o.i32(w);
			o.i32(h);
			o.i16(1);
			o.i16(24);
			o.fourcc("MJPG");
			o.i32((long) w * h * 3);
			o.i32(0);
			o.i32(0);
			o.i32(0);
			o.i32(0);
			if (hasAudio) {
				o.fourcc("LIST");
				o.i32(4 + (8 + 56) + (8 + 18));
				o.fourcc("strl");
				o.fourcc("strh");
				o.i32(56);
				o.fourcc("auds");
				o.i32(0);
				o.i32(0);
				o.i16(0);
				o.i16(0);
				o.i32(0);
				o.i32(4); // scale = Blockgroesse
				o.i32(RATE * 4); // rate = Bytes/s -> 44100 Bloecke/s
				o.i32(0);
				o.i32(audioFrames);
				o.i32(samplesPerChunk * 4);
				o.i32(-1);
				o.i32(4);
				o.i16(0);
				o.i16(0);
				o.i16(0);
				o.i16(0);
				o.fourcc("strf");
				o.i32(18);
				o.i16(1);
				o.i16(2);
				o.i32(RATE);
				o.i32(RATE * 4);
				o.i16(4);
				o.i16(16);
				o.i16(0);
			}
			o.fourcc("LIST");
			moviSizePos = o.pos;
			o.i32(0); // wird gepatcht
			moviStart = o.pos;
			o.fourcc("movi");

			byte[] pcm = hasAudio ? new byte[samplesPerChunk * 4] : null;
			int audioPos = 0;
			for (int i = 0; i < n; i++) {
				// Ton vor dem Bild, damit er nie hinterherhinkt
				while (hasAudio && audioPos < audioFrames && audioPos <= (long) (i + fps / 2) * RATE / fps) {
					int cnt = Math.min(samplesPerChunk, audioFrames - audioPos);
					ByteBuffer bb = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
					for (int k = 0; k < cnt * 2; k++) {
						bb.putShort(audio[audioPos * 2 + k]);
					}
					if (idxN >= idxOff.length) {
						idxOff = java.util.Arrays.copyOf(idxOff, idxN * 2);
						idxSize = java.util.Arrays.copyOf(idxSize, idxN * 2);
						idxVideo = java.util.Arrays.copyOf(idxVideo, idxN * 2);
					}
					idxOff[idxN] = o.pos - moviStart;
					idxSize[idxN] = cnt * 4L;
					idxVideo[idxN++] = false;
					o.fourcc("01wb");
					o.i32(cnt * 4L);
					o.bytes(pcm, 0, cnt * 4);
					audioPos += cnt;
				}
				byte[] f = frames.get(i);
				if (idxN >= idxOff.length) {
					idxOff = java.util.Arrays.copyOf(idxOff, idxN * 2);
					idxSize = java.util.Arrays.copyOf(idxSize, idxN * 2);
					idxVideo = java.util.Arrays.copyOf(idxVideo, idxN * 2);
				}
				idxOff[idxN] = o.pos - moviStart;
				idxSize[idxN] = f.length;
				idxVideo[idxN++] = true;
				o.fourcc("00dc");
				o.i32(f.length);
				o.bytes(f, 0, f.length);
				if ((f.length & 1) != 0) {
					o.os.write(0);
					o.pos++;
				}
			}
			long moviEnd = o.pos;
			o.fourcc("idx1");
			o.i32(idxN * 16L);
			for (int i = 0; i < idxN; i++) {
				o.fourcc(idxVideo[i] ? "00dc" : "01wb");
				o.i32(0x10);
				o.i32(idxOff[i]);
				o.i32(idxSize[i]);
			}
			for (Map.Entry<String, short[]> e : stems.entrySet()) {
				short[] s = e.getValue();
				o.fourcc(e.getKey());
				o.i32(s.length * 2L);
				byte[] b = new byte[1 << 16];
				for (int i = 0; i < s.length; ) {
					int k = Math.min(b.length / 2, s.length - i);
					ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(s, i, k);
					o.bytes(b, 0, k * 2);
					i += k;
				}
			}
			o.os.flush();
			total = o.pos;
			moviLen = moviEnd - moviStart;
		}
		try (RandomAccessFile raf = new RandomAccessFile(part, "rw")) {
			patch(raf, riffSizePos, total - 8);
			patch(raf, moviSizePos, moviLen);
		}
		if (file.exists()) {
			file.delete();
		}
		if (!part.renameTo(file)) {
			throw new IOException("Umbenennen fehlgeschlagen: " + part);
		}
	}

	private static void patch(RandomAccessFile raf, long pos, long v) throws IOException {
		raf.seek(pos);
		raf.write(new byte[] {(byte) v, (byte) (v >>> 8), (byte) (v >>> 16), (byte) (v >>> 24)});
	}
}
