/*
 * JenoXx Cloud-Sync: Profile (Einstellungen, Mods, Ressourcenpakete, Shader, Konfiguration) pro Minecraft-Konto.
 *
 * Der Launcher meldet sich bei jeder Anfrage wie beim Freunde-Server mit dem Mojang-Spieler-Schluessel an
 * (AUTH_KEY, siehe auth.js). Die Challenge waehlt hier der Launcher selbst: "cloud:<ms>:<zufall>" - sie muss
 * frisch sein (10 Minuten) und wird nur einmal angenommen. Weil echte Freunde-Challenges reine Hex-Zeichen
 * sind, laesst sich eine Cloud-Signatur nicht als Freunde-Anmeldung wiederverwenden (und umgekehrt).
 *
 * Jedes Konto hat einen eigenen Durable Object "CloudStore" (SQLite):
 *   profiles(id, rev, data)   Profil-Beschreibung als JSON (Dateiliste mit SHA-1, Download-Links)
 *   blobs(sha, part, data)    Dateien, die es nicht auf Modrinth gibt (Konfiguration, eigene Mods), in 1-MB-Stuecken
 *
 * Routen (alle mit Anmeldung):
 *   GET  /cloud/index                 [{id, rev, device, deleted}]
 *   GET  /cloud/profile?id=           {id, rev, data}
 *   POST /cloud/profile   {id, base, data}  -> {rev}  (409 + {rev}, wenn sich die Cloud seit "base" geaendert hat)
 *   POST /cloud/missing   [sha1...]   -> [sha1...] die noch fehlen
 *   PUT  /cloud/blob?sha=             Datei hochladen (wird geprueft)
 *   GET  /cloud/blob?sha=             Datei holen
 */
import { verifyKeyAuth } from "./auth.js";

const CHALLENGE_RE = /^cloud:(\d{13}):[a-f0-9]{16,64}$/;
const ID_RE = /^[a-z0-9\-]{1,40}$/;
const SHA_RE = /^[a-f0-9]{40}$/;
const CHALLENGE_AGE = 10 * 60 * 1000;
const MAX_PROFILES = 60;
const MAX_PROFILE_JSON = 768 << 10;
const MAX_BLOB = 24 << 20;
const MAX_BLOB_TOTAL = 300 << 20;
const PART = 1 << 20;
/** Browser-Ordner von Watch Together: darin stehen Anmeldungen, das gehoert nicht in die Cloud (beta.124 lud ihn hoch). */
const PRIVATE = "config/jenoxx-watch/";

function json(v, status = 200) {
	return new Response(JSON.stringify(v), { status, headers: { "content-type": "application/json" } });
}
function err(msg, status) {
	return json({ error: msg }, status);
}
function unb64url(s) {
	s = (s || "").replace(/-/g, "+").replace(/_/g, "/");
	while (s.length % 4) s += "=";
	return new TextDecoder().decode(Uint8Array.from(atob(s), (c) => c.charCodeAt(0)));
}

/** Anmeldung pruefen. Ergebnis: { uuid, name, challenge } oder { why }. */
export async function cloudAuth(request, env, opts = {}) {
	const challenge = request.headers.get("x-jx-challenge") || "";
	const m = CHALLENGE_RE.exec(challenge);
	const now = opts.now ?? Date.now();
	if (!m || Math.abs(now - Number(m[1])) > CHALLENGE_AGE) return { why: "challenge expired" };
	// Lokale Tests ohne echtes Konto (wie ALLOW_OFFLINE beim Freunde-Server)
	if (env.ALLOW_OFFLINE === "1" && request.headers.get("x-jx-offline")) {
		const uuid = request.headers.get("x-jx-offline").toLowerCase();
		return /^[0-9a-f]{32}$/.test(uuid) ? { uuid, challenge, name: request.headers.get("x-jx-offline-name") || "" } : { why: "bad uuid" };
	}
	let fields;
	try {
		fields = JSON.parse(unb64url(request.headers.get("x-jx-auth") || ""));
	} catch (e) {
		return { why: "malformed login" };
	}
	if (!Array.isArray(fields) || fields[0] !== "AUTH_KEY") return { why: "malformed login" };
	const res = await verifyKeyAuth(fields, challenge, opts);
	return res.uuid ? { uuid: res.uuid, name: res.name, challenge } : res;
}

export async function cloudRoute(request, env, url, path) {
	if (!path.startsWith("/cloud/")) return null;
	if (!env.CLOUD) return err("Cloud nicht eingerichtet", 503);
	const a = await cloudAuth(request, env);
	if (!a.uuid) return err("Anmeldung fehlgeschlagen: " + a.why, 401);
	const stub = env.CLOUD.get(env.CLOUD.idFromName("u:" + a.uuid));
	const inner = new Request("https://cloud" + path + url.search, request);
	inner.headers.set("x-jx-nonce", a.challenge);
	return stub.fetch(inner);
}

export class CloudStore {
	constructor(ctx, env) {
		this.ctx = ctx;
		this.sql = ctx.storage.sql;
		this.sql.exec(`
			CREATE TABLE IF NOT EXISTS profiles (id TEXT PRIMARY KEY, rev INTEGER NOT NULL, device TEXT, deleted INTEGER NOT NULL DEFAULT 0, data TEXT NOT NULL);
			CREATE TABLE IF NOT EXISTS blobs (sha TEXT NOT NULL, part INTEGER NOT NULL, data BLOB NOT NULL, PRIMARY KEY (sha, part));
			CREATE TABLE IF NOT EXISTS bmeta (sha TEXT PRIMARY KEY, size INTEGER NOT NULL, parts INTEGER NOT NULL, at INTEGER NOT NULL);
			CREATE TABLE IF NOT EXISTS nonces (n TEXT PRIMARY KEY, t INTEGER NOT NULL);
		`);
		for (const r of this.sql.exec("SELECT id, data FROM profiles WHERE instr(data, ?) > 0", PRIVATE).toArray()) {
			const d = JSON.parse(r.data), gone = this.strip(d);
			this.sql.exec("UPDATE profiles SET data = ? WHERE id = ?", JSON.stringify(d), r.id);
			this.drop(gone);
		}
	}

	/** Private Dateien aus der Liste nehmen; gibt ihre Pruefsummen zurueck. */
	strip(data) {
		if (!Array.isArray(data.files)) return [];
		const out = data.files.filter((f) => f && String(f.path).startsWith(PRIVATE));
		if (out.length) data.files = data.files.filter((f) => !out.includes(f));
		return out.map((f) => f.sha1);
	}

	/** Diese Dateien sofort loeschen, ausser ein Profil braucht sie noch. */
	drop(shas) {
		if (!shas.length) return;
		const used = this.sql.exec("SELECT data FROM profiles").toArray().map((r) => r.data).join("\n");
		for (const s of new Set(shas)) {
			if (SHA_RE.test(s) && !used.includes(s)) {
				this.sql.exec("DELETE FROM blobs WHERE sha = ?", s);
				this.sql.exec("DELETE FROM bmeta WHERE sha = ?", s);
			}
		}
	}

	async fetch(request) {
		const url = new URL(request.url);
		// Jede Challenge nur einmal (Schutz gegen wiederholte Anfragen)
		const nonce = request.headers.get("x-jx-nonce") || "";
		const now = Date.now();
		this.sql.exec("DELETE FROM nonces WHERE t < ?", now - 2 * CHALLENGE_AGE);
		if (this.sql.exec("SELECT 1 FROM nonces WHERE n = ?", nonce).toArray().length) return err("Anfrage schon benutzt", 401);
		this.sql.exec("INSERT INTO nonces (n, t) VALUES (?, ?)", nonce, now);

		const route = request.method + " " + url.pathname;
		switch (route) {
			case "GET /cloud/index":
				return json(this.sql.exec("SELECT id, rev, device, deleted FROM profiles ORDER BY id").toArray().map((r) => ({ id: r.id, rev: r.rev, device: r.device || "", deleted: !!r.deleted })));
			case "GET /cloud/profile": {
				const r = this.sql.exec("SELECT id, rev, device, deleted, data FROM profiles WHERE id = ?", url.searchParams.get("id") || "").toArray()[0];
				if (!r) return err("Profil nicht in der Cloud", 404);
				return json({ id: r.id, rev: r.rev, device: r.device || "", deleted: !!r.deleted, data: JSON.parse(r.data) });
			}
			case "POST /cloud/profile":
				return this.putProfile(request);
			case "POST /cloud/missing": {
				const list = await request.json().catch(() => null);
				if (!Array.isArray(list) || list.length > 5000) return err("Liste ungueltig", 400);
				const missing = [];
				for (const s of new Set(list)) {
					if (!SHA_RE.test(s)) return err("ungueltige Pruefsumme", 400);
					if (!this.sql.exec("SELECT 1 FROM bmeta WHERE sha = ?", s).toArray().length) missing.push(s);
				}
				return json(missing);
			}
			case "PUT /cloud/blob":
				return this.putBlob(request, url.searchParams.get("sha") || "");
			case "GET /cloud/blob": {
				const sha = url.searchParams.get("sha") || "";
				const meta = this.sql.exec("SELECT size, parts FROM bmeta WHERE sha = ?", sha).toArray()[0];
				if (!meta) return err("Datei nicht in der Cloud", 404);
				const out = new Uint8Array(meta.size);
				let off = 0;
				for (const r of this.sql.exec("SELECT data FROM blobs WHERE sha = ? ORDER BY part", sha)) {
					const b = new Uint8Array(r.data);
					out.set(b, off);
					off += b.length;
				}
				return new Response(out, { headers: { "content-type": "application/octet-stream" } });
			}
		}
		return err("Nicht gefunden", 404);
	}

	async putProfile(request) {
		const body = await request.text();
		if (body.length > MAX_PROFILE_JSON) return err("Profil zu gross", 413);
		let b;
		try {
			b = JSON.parse(body);
		} catch (e) {
			return err("JSON ungueltig", 400);
		}
		if (!ID_RE.test(b.id || "") || typeof b.data !== "object" || b.data === null) return err("Profil ungueltig", 400);
		const cur = this.sql.exec("SELECT rev FROM profiles WHERE id = ?", b.id).toArray()[0];
		const curRev = cur ? cur.rev : 0;
		if (Number(b.base || 0) !== curRev) return json({ error: "conflict", rev: curRev }, 409);
		if (!cur && this.sql.exec("SELECT COUNT(*) AS n FROM profiles").one().n >= MAX_PROFILES) return err("Zu viele Profile in der Cloud", 413);
		const rev = Math.max(Date.now(), curRev + 1);
		const device = String(b.device || "").slice(0, 64);
		const deleted = b.deleted ? 1 : 0;
		const gone = this.strip(b.data);
		this.sql.exec("INSERT OR REPLACE INTO profiles (id, rev, device, deleted, data) VALUES (?, ?, ?, ?, ?)", b.id, rev, device, deleted, JSON.stringify(b.data));
		this.drop(gone);
		return json({ rev });
	}

	async putBlob(request, sha) {
		if (!SHA_RE.test(sha)) return err("ungueltige Pruefsumme", 400);
		const data = new Uint8Array(await request.arrayBuffer());
		if (data.length > MAX_BLOB) return err("Datei zu gross fuer die Cloud", 413);
		const got = [...new Uint8Array(await crypto.subtle.digest("SHA-1", data))].map((x) => x.toString(16).padStart(2, "0")).join("");
		if (got !== sha) return err("Pruefsumme stimmt nicht", 400);
		if (this.sql.exec("SELECT 1 FROM bmeta WHERE sha = ?", sha).toArray().length) return json({ ok: true });
		if (this.used() + data.length > MAX_BLOB_TOTAL) {
			this.collect();
			if (this.used() + data.length > MAX_BLOB_TOTAL) return err("Cloud-Speicher voll (300 MB)", 413);
		}
		const parts = Math.max(1, Math.ceil(data.length / PART));
		for (let i = 0; i < parts; i++) this.sql.exec("INSERT OR REPLACE INTO blobs (sha, part, data) VALUES (?, ?, ?)", sha, i, data.subarray(i * PART, (i + 1) * PART));
		this.sql.exec("INSERT OR REPLACE INTO bmeta (sha, size, parts, at) VALUES (?, ?, ?, ?)", sha, data.length, parts, Date.now());
		return json({ ok: true });
	}

	used() {
		return this.sql.exec("SELECT COALESCE(SUM(size), 0) AS n FROM bmeta").one().n;
	}

	// collect: Dateien loeschen, die kein Profil mehr nennt (aelter als eine Stunde - frische Uploads gehoeren
	// vielleicht zu einem Profil, das gleich hochgeladen wird).
	collect() {
		const used = new Set();
		for (const r of this.sql.exec("SELECT data FROM profiles")) {
			for (const m of r.data.matchAll(/"([a-f0-9]{40})"/g)) used.add(m[1]);
		}
		const old = Date.now() - 3600 * 1000;
		for (const r of this.sql.exec("SELECT sha, at FROM bmeta").toArray()) {
			if (!used.has(r.sha) && r.at < old) {
				this.sql.exec("DELETE FROM blobs WHERE sha = ?", r.sha);
				this.sql.exec("DELETE FROM bmeta WHERE sha = ?", r.sha);
			}
		}
	}
}
