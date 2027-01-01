/*
 * Guthaben ueber Ko-fi. Der Spieler schreibt seinen Minecraft-Namen in die Nachricht, Ko-fi meldet die Zahlung an /pay/kofi, und der
 * Betrag landet als Guthaben bei diesem Spieler. Der Besitzer traegt auf der Shop-Seite seinen Ko-fi-Namen und den geheimen Schluessel
 * ("Verification Token") ein; gemerkt wird nur dessen Pruefsumme. Ohne richtigen Schluessel wird keiner Meldung geglaubt.
 * Ist der Name nicht eindeutig, bleibt die Zahlung offen, bis der Besitzer sie zuordnet. E-Mail-Adressen werden nie gespeichert.
 */
import { MAX_CREDIT } from "./wallet.js";
import { sha } from "./weblogin.js";

export const KOFI_TABLES = `
	CREATE TABLE IF NOT EXISTS kofi (ref TEXT PRIMARY KEY, time INTEGER NOT NULL, cents INTEGER NOT NULL, cur TEXT NOT NULL, sender TEXT NOT NULL, msg TEXT NOT NULL, uid TEXT NOT NULL);
`;
/** Die Probe-Meldung von der Ko-fi-Seite: sagt nur, dass alles verbunden ist. */
const TEST_REF = "00000000-1111-2222-3333-444444444444";
const NAME = /^[A-Za-z0-9_]{3,16}$/;
const text = (cents) => (cents / 100).toFixed(2).replace(".", ",") + " € credit";

/** "3", "3.00", "1,234.50" -> Cent; 0 = ungueltig. */
export function toCents(s) {
	const t = String(s == null ? "" : s).replace(/,(?=\d{3}\b)/g, "");
	return /^\d{1,7}(\.\d{1,2})?$/.test(t) ? Math.round(Number(t) * 100) : 0;
}

/** Ko-fi-Name aus "ko-fi.com/name" oder "name"; "" = ausschalten, null = ungueltig. */
export function pageName(s) {
	const t = String(s || "").trim().replace(/^(https?:\/\/)?(www\.)?ko-fi\.com\//i, "").replace(/[/?#].*$/, "");
	return !t ? "" : /^[A-Za-z0-9_]{2,40}$/.test(t) ? t : null;
}

/**
 * Welcher Spieler ist gemeint? known(uid) = spielt JenoXx. "" = nicht eindeutig.
 * Zuerst "Minecraft: Name" (so gibt es die Website vor), dann eine Nachricht nur aus dem Namen, zuletzt der einzige bekannte Name im Text.
 */
export function findPlayer(msg, sender, known) {
	const s = String(msg || ""), low = (x) => x.toLowerCase();
	const marked = [...new Set([...s.matchAll(/(?:minecraft|mc|ign|username|benutzername)(?:[ -]?name)?\s*[:=]\s*@?([A-Za-z0-9_]{3,16})(?![A-Za-z0-9_])/gi)].map((m) => low(m[1])))];
	if (marked.length) return marked.length === 1 && known(marked[0]) ? marked[0] : "";
	const bare = s.trim().replace(/^@/, "");
	if (NAME.test(bare)) return known(low(bare)) ? low(bare) : "";
	const words = s.match(/(?<![A-Za-z0-9_])[A-Za-z0-9_]{3,16}(?![A-Za-z0-9_])/g) || [];
	const hits = [...new Set(words.map(low).filter(known))];
	// Mitten in einem Satz nur, wenn es wie ein Spielername aussieht ("danke" koennte auch jemand heissen)
	if (hits.length === 1) return words.length <= 3 || words.some((w) => low(w) === hits[0] && /[0-9_]|[a-z][A-Z]/.test(w)) ? hits[0] : "";
	if (hits.length) return "";
	const from = String(sender || "").trim();
	return !bare && NAME.test(from) && known(low(from)) ? low(from) : "";
}

export class Kofi {
	constructor(hub) {
		this.hub = hub;
	}

	get(k) {
		return (this.hub.one("SELECT v FROM sitelinks WHERE k = ?", k) || { v: "" }).v;
	}

	set(k, v) {
		this.hub.sql.exec("DELETE FROM sitelinks WHERE k = ?", k);
		if (v) this.hub.sql.exec("INSERT INTO sitelinks (k, v) VALUES (?, ?)", k, String(v));
	}

	/** Fuer alle sichtbar: der Ko-fi-Name, sobald Name und Schluessel da sind und Ko-fi sich einmal gemeldet hat. */
	page() {
		return this.get("kofiToken") && this.get("kofiSeen") ? this.get("kofi") : "";
	}

	/** Meldung von Ko-fi. Liefert den HTTP-Status: bei 200 schickt Ko-fi sie nicht noch einmal. */
	async hook(d) {
		const h = this.hub, want = this.get("kofiToken");
		if (!want || !d || typeof d !== "object" || (await sha(String(d.verification_token || ""))) !== want) return 403;
		this.set("kofiSeen", Date.now());
		const ref = String(d.kofi_transaction_id || d.message_id || "").slice(0, 80);
		if (ref === TEST_REF) return 200;
		const cents = toCents(d.amount), cur = String(d.currency || "").toUpperCase().slice(0, 5);
		if (!ref || !cents) return 400;
		if (h.one("SELECT ref FROM kofi WHERE ref = ?", ref)) return 200;
		const msg = String(d.message || "").slice(0, 300), sender = String(d.from_name || "").slice(0, 60);
		const uid = cur === "EUR" && cents <= MAX_CREDIT ? findPlayer(msg, sender, (u) => !!h.user(u)) : "";
		// Eingetragen wird vor dem Gutschreiben und ohne Pause dazwischen: dieselbe Zahlung zaehlt nie zweimal
		h.sql.exec("INSERT INTO kofi (ref, time, cents, cur, sender, msg, uid) VALUES (?, ?, ?, ?, ?, ?, ?)", ref, Date.now(), cents, cur, uid ? "" : sender, uid ? "" : msg, uid);
		if (uid) this.credit(uid, cents);
		const o = h.ownerId();
		if (o) h.notice(o, uid ? h.display(uid) + " added " + text(cents) + "." : "A Ko-fi payment has no clear player name. Open the shop page to assign it.");
		return 200;
	}

	credit(uid, cents) {
		const h = this.hub;
		h.ensurePerks(uid);
		h.wallet.add(uid, cents);
		h.addGift(uid, "credit:" + cents, text(cents), "JenoXx");
		h.sendPerks(uid);
	}

	/** Nur fuer den Besitzer (prueft index.js): einrichten, ansehen, offene Zahlungen zuordnen. */
	async admin(b) {
		const h = this.hub;
		if (b.op === "save") {
			const page = pageName(b.page), token = String(b.token || "").trim();
			if (page === null) return { error: "page" };
			if (token && !/^[A-Za-z0-9-]{16,64}$/.test(token)) return { error: "token" };
			this.set("kofi", page);
			if (token) {
				this.set("kofiToken", await sha(token));
				this.set("kofiSeen", "");
			}
			if (!page) {
				this.set("kofiToken", "");
				this.set("kofiSeen", "");
			}
			h.perksToAll();
		} else if (b.op === "give" || b.op === "drop") {
			const row = h.one("SELECT ref, cents, cur FROM kofi WHERE ref = ? AND uid = ''", String(b.ref || ""));
			if (!row) return { error: "gone" };
			if (b.op === "drop") h.sql.exec("UPDATE kofi SET uid = '-', msg = '', sender = '' WHERE ref = ?", row.ref);
			else {
				const uid = String(b.name || "").trim().toLowerCase(), cents = row.cur === "EUR" ? row.cents : toCents(String(b.euro || "").replace(",", "."));
				if (!NAME.test(uid) || !h.user(uid)) return { error: "name" };
				if (!cents || cents > MAX_CREDIT) return { error: "euro" };
				h.sql.exec("UPDATE kofi SET uid = ?, msg = '', sender = '', cents = ?, cur = 'EUR' WHERE ref = ?", uid, cents, row.ref);
				this.credit(uid, cents);
			}
		}
		return {
			page: this.get("kofi"), token: !!this.get("kofiToken"), seen: Number(this.get("kofiSeen")) || 0,
			open: h.all("SELECT ref, time, cents, cur, sender, msg FROM kofi WHERE uid = '' ORDER BY time DESC LIMIT 50"),
			last: h.all("SELECT time, cents, uid FROM kofi WHERE uid != '' AND uid != '-' ORDER BY time DESC LIMIT 8").map((r) => ({ time: r.time, cents: r.cents, name: h.display(r.uid) })),
		};
	}
}

/** /pay/kofi: Formular mit einem Feld "data" (JSON). */
export async function kofiHook(request, env) {
	const raw = await request.text();
	if (raw.length > 20000) return new Response("too big", { status: 413 });
	let d = null;
	try {
		d = JSON.parse(new URLSearchParams(raw).get("data") || "");
	} catch {
		return new Response("bad request", { status: 400 });
	}
	const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub/kofi", { method: "POST", body: JSON.stringify({ hook: d }) });
	const status = (await r.json()).status;
	return new Response(status === 200 ? "ok" : "no", { status });
}
