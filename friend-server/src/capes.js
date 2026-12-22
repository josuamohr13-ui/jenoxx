/*
 * JenoXx Community-Capes: Spieler laden im Launcher eigene Umhaenge hoch, andere waehlen sie aus.
 *
 * Ein Durable Object "CapeHub" (SQLite) fuer alle:
 *   capes(id, name, uuid, author, at, png, size, hidden, ok)   id = Anfang des SHA-256 vom Bild (gleiches Bild = gleicher Umhang)
 *   wearers(uuid, name, cape, at)                              wer traegt was (ein Umhang pro Konto)
 *   reports(cape, uuid)                                        Meldungen; ab REPORT_HIDE verschiedenen Konten ausgeblendet
 *
 * Ohne Anmeldung:
 *   GET  /capes/list?sort=popular|new&q=&page=   {capes: [{id, name, by, users, at}], total, page, pages}
 *   GET  /capes/img?id=                          PNG
 *   POST /capes/of      ["name", ...]            {name: id} - fuer die Mod im Spiel
 * Mit Anmeldung (wie Cloud-Sync, siehe cloud.js):
 *   GET  /capes/me                               {cape, mine, left, owner, reported}
 *   POST /capes/upload?name=   (PNG)             {id}
 *   POST /capes/use     {id}                     "" = keinen tragen
 *   POST /capes/report  {id}
 *   POST /capes/delete  {id}                     eigener Umhang, der Besitzer (OWNER) jeden
 *   POST /capes/allow   {id}                     nur Besitzer: Meldungen verwerfen, bleibt sichtbar
 */
import { cloudAuth } from "./cloud.js";

const ID_RE = /^[0-9a-f]{20}$/;
const NAME_RE = /^[A-Za-z0-9_]{1,16}$/;
const MAX_PNG = 256 << 10;
const MAX_PER_DAY = 5;
const MAX_PER_ACCOUNT = 20;
const REPORT_HIDE = 3;
const PAGE = 48;
const DAY = 24 * 3600 * 1000;
// grobe Beleidigungen und Nazi-Begriffe im Namen (Rest regeln Meldungen und der Besitzer)
const BAD = /nigg|neger|hitler|nazi|heil|1488|faggot|schwuchtel|hurensohn|fotze|wichs|fick|fuck|porn|penis|vagina|rape|kanak/i;

function json(v, status = 200, headers = {}) {
	return new Response(JSON.stringify(v), { status, headers: { "content-type": "application/json", ...headers } });
}
const err = (msg, status) => json({ error: msg }, status);

/** Prueft ein Umhang-Bild. Ergebnis: Fehlertext oder "". */
export function checkCape(b) {
	if (b.length > MAX_PNG) return "Das Bild ist zu gross (hoechstens 256 KB)";
	if (b.length < 45 || ![137, 80, 78, 71, 13, 10, 26, 10].every((x, i) => b[i] === x)) return "Bitte ein PNG-Bild nehmen";
	const dv = new DataView(b.buffer, b.byteOffset, b.byteLength);
	const type = (o) => String.fromCharCode(b[o], b[o + 1], b[o + 2], b[o + 3]);
	if (dv.getUint32(8) !== 13 || type(12) !== "IHDR") return "Das PNG ist beschaedigt";
	const w = dv.getUint32(16), h = dv.getUint32(20);
	if (w !== h * 2 || ![64, 128, 256, 512, 1024].includes(w)) return "Ein Umhang ist 64x32 Pixel gross (oder 128x64, 256x128, 512x256, 1024x512)";
	// alle Abschnitte muessen genau aufgehen: nichts haengt hinter dem Bild
	let o = 8, data = false;
	while (o + 12 <= b.length) {
		const len = dv.getUint32(o), t = type(o + 4);
		o += 12 + len;
		if (t === "IDAT") data = true;
		if (t === "acTL") return "Bewegte Bilder gehen nicht";
		if (t === "IEND") return o === b.length && data ? "" : "Das PNG ist beschaedigt";
	}
	return "Das PNG ist beschaedigt";
}

export async function capesRoute(request, env, url, path) {
	if (!path.startsWith("/capes/")) return null;
	if (!env.CAPES) return err("Community-Umhaenge sind noch nicht eingerichtet", 503);
	const inner = new Request("https://capes" + path + url.search, request);
	for (const h of ["x-jx-uuid", "x-jx-name"]) inner.headers.delete(h);
	if (!["/capes/list", "/capes/img", "/capes/of"].includes(path)) {
		const a = await cloudAuth(request, env);
		if (!a.uuid) return err("Anmeldung fehlgeschlagen: " + a.why, 401);
		inner.headers.set("x-jx-uuid", a.uuid);
		inner.headers.set("x-jx-name", a.name || "");
		inner.headers.set("x-jx-nonce", a.challenge);
	}
	return env.CAPES.get(env.CAPES.idFromName("global")).fetch(inner);
}

export class CapeHub {
	constructor(ctx, env) {
		this.env = env;
		this.sql = ctx.storage.sql;
		this.sql.exec(`
			CREATE TABLE IF NOT EXISTS capes (id TEXT PRIMARY KEY, name TEXT NOT NULL, uuid TEXT NOT NULL, author TEXT NOT NULL, at INTEGER NOT NULL,
				png BLOB NOT NULL, hidden INTEGER NOT NULL DEFAULT 0, ok INTEGER NOT NULL DEFAULT 0);
			CREATE INDEX IF NOT EXISTS capes_uuid ON capes (uuid, at);
			CREATE TABLE IF NOT EXISTS wearers (uuid TEXT PRIMARY KEY, name TEXT NOT NULL, cape TEXT NOT NULL, at INTEGER NOT NULL);
			CREATE INDEX IF NOT EXISTS wearers_name ON wearers (name);
			CREATE INDEX IF NOT EXISTS wearers_cape ON wearers (cape);
			CREATE TABLE IF NOT EXISTS reports (cape TEXT NOT NULL, uuid TEXT NOT NULL, PRIMARY KEY (cape, uuid));
			CREATE TABLE IF NOT EXISTS uploads (uuid TEXT NOT NULL, at INTEGER NOT NULL);
			CREATE TABLE IF NOT EXISTS nonces (n TEXT PRIMARY KEY, t INTEGER NOT NULL);
		`);
	}

	rows(q, ...a) {
		return this.sql.exec(q, ...a).toArray();
	}

	async fetch(request) {
		const url = new URL(request.url);
		const uuid = request.headers.get("x-jx-uuid") || "", name = request.headers.get("x-jx-name") || "";
		const now = Date.now();
		if (uuid) {
			// Jede Anmeldung nur einmal (wie beim Cloud-Sync)
			const nonce = request.headers.get("x-jx-nonce") || "";
			this.sql.exec("DELETE FROM nonces WHERE t < ?", now - 20 * 60 * 1000);
			if (this.rows("SELECT 1 FROM nonces WHERE n = ?", nonce).length) return err("Anfrage schon benutzt", 401);
			this.sql.exec("INSERT INTO nonces (n, t) VALUES (?, ?)", nonce, now);
		}
		const owner = !!name && name.toLowerCase() === String(this.env.OWNER || "JenoXx_").toLowerCase();
		switch (request.method + " " + url.pathname) {
			case "GET /capes/list":
				return this.list(url.searchParams);
			case "GET /capes/img": {
				const r = this.rows("SELECT png FROM capes WHERE id = ?", url.searchParams.get("id") || "")[0];
				if (!r) return err("Diesen Umhang gibt es nicht", 404);
				return new Response(r.png, { headers: { "content-type": "image/png", "cache-control": "public, max-age=86400", "x-content-type-options": "nosniff" } });
			}
			case "POST /capes/of":
				return this.of(await request.json().catch(() => null));
			case "GET /capes/me":
				return this.me(uuid, owner, now);
			case "POST /capes/upload":
				return this.upload(request, uuid, name, url.searchParams.get("name") || "", now);
		}
		const id = String(((await request.json().catch(() => null)) || {}).id || "");
		if (request.method !== "POST") return err("Nicht gefunden", 404);
		if (url.pathname === "/capes/use" && id === "") {
			this.sql.exec("DELETE FROM wearers WHERE uuid = ?", uuid);
			return json({ ok: true });
		}
		const c = ID_RE.test(id) ? this.rows("SELECT id, uuid, hidden, ok FROM capes WHERE id = ?", id)[0] : null;
		if (!c) return err("Diesen Umhang gibt es nicht mehr", 404);
		switch (url.pathname) {
			case "/capes/use":
				if (c.hidden) return err("Dieser Umhang wurde gemeldet und wird gerade geprueft", 403);
				if (!NAME_RE.test(name)) return err("Spielername fehlt", 400);
				this.sql.exec("DELETE FROM wearers WHERE name = ?", name.toLowerCase()); // alter Besitzer des Namens
				this.sql.exec("INSERT OR REPLACE INTO wearers (uuid, name, cape, at) VALUES (?, ?, ?, ?)", uuid, name.toLowerCase(), id, now);
				return json({ ok: true });
			case "/capes/report":
				if (c.uuid === uuid) return err("Das ist dein eigener Umhang", 400);
				this.sql.exec("INSERT OR IGNORE INTO reports (cape, uuid) VALUES (?, ?)", id, uuid);
				if (!c.ok && this.rows("SELECT COUNT(*) AS n FROM reports WHERE cape = ?", id)[0].n >= REPORT_HIDE) this.sql.exec("UPDATE capes SET hidden = 1 WHERE id = ?", id);
				return json({ ok: true });
			case "/capes/delete":
				if (c.uuid !== uuid && !owner) return err("Du kannst nur eigene Umhaenge loeschen", 403);
				for (const q of ["DELETE FROM capes WHERE id = ?", "DELETE FROM wearers WHERE cape = ?", "DELETE FROM reports WHERE cape = ?"]) this.sql.exec(q, id);
				return json({ ok: true });
			case "/capes/allow":
				if (!owner) return err("Das darf nur der Besitzer", 403);
				this.sql.exec("DELETE FROM reports WHERE cape = ?", id);
				this.sql.exec("UPDATE capes SET hidden = 0, ok = 1 WHERE id = ?", id);
				return json({ ok: true });
		}
		return err("Nicht gefunden", 404);
	}

	select(where, order, args) {
		return this.rows(`SELECT c.id, c.name, c.author AS by, c.at, c.hidden, (SELECT COUNT(*) FROM wearers w WHERE w.cape = c.id) AS users
			FROM capes c ${where} ${order}`, ...args).map((r) => ({ ...r, hidden: !!r.hidden }));
	}

	list(p) {
		const q = (p.get("q") || "").trim().slice(0, 32).replace(/[\\%_]/g, "\\$&");
		const page = Math.min(1000, Math.max(0, Number(p.get("page")) | 0));
		const where = "WHERE c.hidden = 0" + (q ? " AND (c.name LIKE ? ESCAPE '\\' OR c.author LIKE ? ESCAPE '\\')" : "");
		const args = q ? ["%" + q + "%", "%" + q + "%"] : [];
		const total = this.rows("SELECT COUNT(*) AS n FROM capes c " + where, ...args)[0].n;
		const order = (p.get("sort") === "new" ? "ORDER BY c.at DESC, c.id" : "ORDER BY users DESC, c.at DESC, c.id") + " LIMIT " + PAGE + " OFFSET " + page * PAGE;
		return json({ capes: this.select(where, order, args), total, page, pages: Math.ceil(total / PAGE) });
	}

	of(names) {
		if (!Array.isArray(names) || names.length > 200) return err("Liste ungueltig", 400);
		const out = {};
		const list = [...new Set(names.filter((n) => typeof n === "string" && NAME_RE.test(n)).map((n) => n.toLowerCase()))];
		for (let i = 0; i < list.length; i += 50) {
			const part = list.slice(i, i + 50);
			for (const r of this.rows("SELECT w.name, w.cape FROM wearers w JOIN capes c ON c.id = w.cape WHERE c.hidden = 0 AND w.name IN (" + part.map(() => "?").join(",") + ")", ...part)) out[r.name] = r.cape;
		}
		return json(out);
	}

	left(uuid, now) {
		this.sql.exec("DELETE FROM uploads WHERE at < ?", now - DAY);
		const today = this.rows("SELECT COUNT(*) AS n FROM uploads WHERE uuid = ?", uuid)[0].n;
		const all = this.rows("SELECT COUNT(*) AS n FROM capes WHERE uuid = ?", uuid)[0].n;
		return Math.max(0, Math.min(MAX_PER_DAY - today, MAX_PER_ACCOUNT - all));
	}

	me(uuid, owner, now) {
		const w = this.rows("SELECT w.cape FROM wearers w WHERE w.uuid = ?", uuid)[0];
		return json({
			cape: w ? w.cape : "",
			current: w ? this.select("WHERE c.id = ?", "", [w.cape])[0] || null : null,
			mine: this.select("WHERE c.uuid = ?", "ORDER BY c.at DESC", [uuid]),
			left: this.left(uuid, now),
			owner,
			reported: owner ? this.select("WHERE c.ok = 0 AND c.id IN (SELECT cape FROM reports)", "ORDER BY c.hidden DESC, c.at DESC LIMIT 100", []) : [],
		});
	}

	async upload(request, uuid, author, title, now) {
		// Bild immer erst ganz annehmen (sonst reisst die Verbindung ab und der Spieler sieht keinen Grund)
		if (Number(request.headers.get("content-length") || 0) > 4 * MAX_PNG) return err("Das Bild ist zu gross (hoechstens 256 KB)", 413);
		const png = new Uint8Array(await request.arrayBuffer());
		title = [...title.replace(/[\u0000-\u001f\u007f<>]/g, " ").replace(/\s+/g, " ").trim()].slice(0, 24).join("");
		if (title.length < 2) return err("Bitte einen Namen mit mindestens 2 Zeichen eingeben", 400);
		if (BAD.test(title.replace(/[^a-z0-9]/gi, ""))) return err("Dieser Name geht nicht", 400);
		if (!NAME_RE.test(author)) return err("Spielername fehlt", 400);
		const why = checkCape(png);
		if (why) return err(why, 400);
		const id = [...new Uint8Array(await crypto.subtle.digest("SHA-256", png))].slice(0, 10).map((x) => x.toString(16).padStart(2, "0")).join("");
		if (this.rows("SELECT 1 FROM capes WHERE id = ?", id).length) return json({ error: "Diesen Umhang gibt es schon", id }, 409);
		if (this.left(uuid, now) <= 0) return err("Mehr Umhaenge gehen gerade nicht (" + MAX_PER_DAY + " am Tag, " + MAX_PER_ACCOUNT + " insgesamt)", 429);
		this.sql.exec("INSERT INTO capes (id, name, uuid, author, at, png) VALUES (?, ?, ?, ?, ?, ?)", id, title, uuid, author, now, png);
		this.sql.exec("INSERT INTO uploads (uuid, at) VALUES (?, ?)", uuid, now);
		return json({ id });
	}
}
