// Test des Cloud-Syncs (src/cloud.js) gegen "wrangler dev ... --var ALLOW_OFFLINE:1":
//   node test/cloud.mjs http://127.0.0.1:8799
import { createHash, randomBytes } from "node:crypto";

const base = (process.argv[2] || "http://127.0.0.1:8799").replace(/^ws/, "http");
const U1 = randomBytes(16).toString("hex"), U2 = randomBytes(16).toString("hex");
let failed = 0;
const ok = (label, cond, extra) => { console.log((cond ? "OK   " : "FAIL ") + label + (cond ? "" : " -> " + JSON.stringify(extra))); if (!cond) failed++; };

function challenge() { return "cloud:" + Date.now() + ":" + randomBytes(12).toString("hex"); }
async function call(uuid, method, path, body, opts = {}) {
	const headers = { "x-jx-challenge": opts.challenge || challenge() };
	if (uuid) headers["x-jx-offline"] = uuid;
	const r = await fetch(base + path, { method, headers, body: body === undefined ? undefined : typeof body === "string" || body instanceof Uint8Array ? body : JSON.stringify(body) });
	const t = new Uint8Array(await r.arrayBuffer());
	let j = null;
	try { j = JSON.parse(new TextDecoder().decode(t)); } catch (e) {}
	return { status: r.status, json: j, bytes: t };
}

let r = await call(null, "GET", "/cloud/index");
ok("ohne Anmeldung abgelehnt", r.status === 401, r);
r = await call(U1, "GET", "/cloud/index", undefined, { challenge: "cloud:" + (Date.now() - 3600_000) + ":" + "ab".repeat(8) });
ok("alte Challenge abgelehnt", r.status === 401, r);
const ch = challenge();
r = await call(U1, "GET", "/cloud/index", undefined, { challenge: ch });
ok("leerer Index", r.status === 200 && Array.isArray(r.json) && r.json.length === 0, r);
r = await call(U1, "GET", "/cloud/index", undefined, { challenge: ch });
ok("gleiche Challenge zweimal abgelehnt", r.status === 401, r);

const data = { meta: { name: "PvP", mc: "1.21.4" }, files: [] };
r = await call(U1, "POST", "/cloud/profile", { id: "pvp", base: 0, data, device: "A" });
ok("Profil angelegt", r.status === 200 && r.json.rev > 0, r);
const rev1 = r.json.rev;
r = await call(U1, "POST", "/cloud/profile", { id: "pvp", base: 0, data, device: "B" });
ok("veralteter Stand -> 409", r.status === 409 && r.json.rev === rev1, r);
r = await call(U1, "POST", "/cloud/profile", { id: "pvp", base: rev1, data: { ...data, meta: { ...data.meta, name: "PvP 2" } }, device: "B" });
ok("Aenderung mit aktuellem Stand", r.status === 200 && r.json.rev > rev1, r);
r = await call(U1, "GET", "/cloud/profile?id=pvp");
ok("Profil gelesen", r.status === 200 && r.json.data.meta.name === "PvP 2" && r.json.device === "B", r);
r = await call(U2, "GET", "/cloud/index");
ok("anderes Konto sieht nichts", r.status === 200 && r.json.length === 0, r);
r = await call(U1, "POST", "/cloud/profile", { id: "../x", base: 0, data });
ok("ungueltige ID abgelehnt", r.status === 400, r);

const blob = randomBytes(2_500_000); // mehr als ein Stueck (1 MB)
const sha = createHash("sha1").update(blob).digest("hex");
r = await call(U1, "POST", "/cloud/missing", [sha]);
ok("Datei fehlt noch", r.status === 200 && r.json[0] === sha, r);
r = await call(U1, "PUT", "/cloud/blob?sha=" + "0".repeat(40), new Uint8Array(blob));
ok("falsche Pruefsumme abgelehnt", r.status === 400, r);
r = await call(U1, "PUT", "/cloud/blob?sha=" + sha, new Uint8Array(blob));
ok("Datei hochgeladen", r.status === 200, r);
r = await call(U1, "POST", "/cloud/missing", [sha]);
ok("Datei jetzt vorhanden", r.status === 200 && r.json.length === 0, r);
r = await call(U1, "GET", "/cloud/blob?sha=" + sha);
ok("Datei unveraendert zurueck", r.status === 200 && Buffer.from(r.bytes).equals(blob), r.status);
r = await call(U2, "GET", "/cloud/blob?sha=" + sha);
ok("anderes Konto bekommt die Datei nicht", r.status === 404, r.status);

const keep = { path: "config/a.json", sha1: sha, size: 1 }, priv = Buffer.from("anmeldung"), psha = createHash("sha1").update(priv).digest("hex");
await call(U1, "PUT", "/cloud/blob?sha=" + psha, new Uint8Array(priv));
r = await call(U1, "POST", "/cloud/profile", { id: "pvp", base: (await call(U1, "GET", "/cloud/profile?id=pvp")).json.rev, data: { ...data, files: [keep, { path: "config/jenoxx-watch/profile/Cookies", sha1: psha, size: 9 }, { path: "config/jenoxx-watch/x", sha1: sha, size: 9 }] }, device: "A" });
r = await call(U1, "GET", "/cloud/profile?id=pvp");
ok("Browser-Ordner kommt nicht in die Cloud", r.json.data.files.length === 1 && r.json.data.files[0].path === "config/a.json", r);
ok("und seine Dateien sind geloescht", (await call(U1, "GET", "/cloud/blob?sha=" + psha)).status === 404 && (await call(U1, "GET", "/cloud/blob?sha=" + sha)).status === 200);

r = await call(U1, "POST", "/cloud/profile", { id: "pvp", base: (await call(U1, "GET", "/cloud/profile?id=pvp")).json.rev, deleted: true, data: {}, device: "A" });
r = await call(U1, "GET", "/cloud/index");
ok("Loeschung als Grabstein", r.status === 200 && r.json[0].deleted === true, r);

console.log(failed ? failed + " Fehler" : "alles ok");
process.exit(failed ? 1 : 0);
