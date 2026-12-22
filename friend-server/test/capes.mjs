// Test der Community-Capes (src/capes.js) gegen "wrangler dev ... --var ALLOW_OFFLINE:1 --var OWNER:CapeOwner":
//   node test/capes.mjs http://127.0.0.1:8799
import { randomBytes } from "node:crypto";
import { deflateSync, crc32 } from "node:zlib";

const base = process.argv[2] || "http://127.0.0.1:8799";
let failed = 0;
const ok = (label, cond, extra) => { console.log((cond ? "OK   " : "FAIL ") + label + (cond ? "" : " -> " + JSON.stringify(extra))); if (!cond) failed++; };
const user = (name) => ({ uuid: randomBytes(16).toString("hex"), name });
const run = randomBytes(3).toString("hex");
const A = user("Anna_" + run), B = user("Ben_" + run), C = user("Cem_" + run), D = user("Dana_" + run), O = user("CapeOwner");

async function call(u, method, path, body) {
	const headers = {};
	if (u) Object.assign(headers, { "x-jx-challenge": "cloud:" + Date.now() + ":" + randomBytes(12).toString("hex"), "x-jx-offline": u.uuid, "x-jx-offline-name": u.name });
	const r = await fetch(base + path, { method, headers, body: body === undefined ? undefined : body instanceof Uint8Array ? body : JSON.stringify(body) });
	const bytes = new Uint8Array(await r.arrayBuffer());
	let j = null;
	try { j = JSON.parse(new TextDecoder().decode(bytes)); } catch (e) {}
	return { status: r.status, json: j, bytes, type: r.headers.get("content-type") };
}
function png(w, h, extra) {
	const chunk = (t, d) => { const b = Buffer.alloc(12 + d.length); b.writeUInt32BE(d.length); b.write(t, 4); d.copy(b, 8); b.writeUInt32BE(crc32(b.subarray(4, 8 + d.length)), 8 + d.length); return b; };
	const ih = Buffer.alloc(13); ih.writeUInt32BE(w); ih.writeUInt32BE(h, 4); ih[8] = 8; ih[9] = 6;
	const raw = Buffer.alloc((w * 4 + 1) * h); raw.set(randomBytes(12), 1);
	return new Uint8Array(Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk("IHDR", ih), chunk("IDAT", deflateSync(raw)), chunk("IEND", Buffer.alloc(0)), ...(extra ? [extra] : [])]));
}

let r = await call(null, "GET", "/capes/me");
ok("ohne Anmeldung kein /me", r.status === 401, r);
r = await call(null, "POST", "/capes/upload?name=Test", png(64, 32));
ok("ohne Anmeldung kein Hochladen", r.status === 401, r);
const img = png(64, 32), name = "Sternenhimmel " + run;
r = await call(A, "POST", "/capes/upload?name=" + encodeURIComponent(name), img);
ok("Umhang hochgeladen", r.status === 200 && /^[0-9a-f]{20}$/.test(r.json.id), r);
const id = r.json.id;
r = await call(B, "POST", "/capes/upload?name=Kopie", img);
ok("gleiches Bild nicht doppelt", r.status === 409 && r.json.id === id, r);
for (const [label, data] of [["64x64 abgelehnt", png(64, 64)], ["kein PNG abgelehnt", new Uint8Array(100)], ["Daten hinter dem Bild abgelehnt", png(64, 32, Buffer.from("<script>alert(1)</script>"))], ["zu gross abgelehnt", new Uint8Array(300 << 10)]]) {
	r = await call(B, "POST", "/capes/upload?name=Test", data);
	ok(label, r.status === 400 || r.status === 413, r);
}
r = await call(B, "POST", "/capes/upload?name=" + encodeURIComponent("h.i.t.l.e.r"), png(64, 32));
ok("schlimmer Name abgelehnt", r.status === 400, r);
r = await call(null, "GET", "/capes/img?id=" + id);
ok("Bild unveraendert", r.status === 200 && r.type === "image/png" && Buffer.from(r.bytes).equals(Buffer.from(img)), r.status);
r = await call(null, "GET", "/capes/list?q=" + run);
ok("in der Liste, 0 Traeger", r.json.total === 1 && r.json.capes[0].id === id && r.json.capes[0].users === 0 && r.json.capes[0].by === A.name, r.json);
r = await call(null, "GET", "/capes/list?q=" + encodeURIComponent("%"));
ok("% ist kein Platzhalter", r.json.total === 0, r.json);

for (const u of [A, B, C]) await call(u, "POST", "/capes/use", { id });
r = await call(null, "GET", "/capes/list?q=" + run);
ok("3 Traeger gezaehlt", r.json.capes[0].users === 3, r.json);
r = await call(B, "POST", "/capes/upload?name=" + encodeURIComponent("Zweiter " + run), png(128, 64));
const id2 = r.json.id;
await call(C, "POST", "/capes/use", { id: id2 });
r = await call(null, "GET", "/capes/list?q=" + run);
ok("Wechsel zaehlt um, beliebtester zuerst", r.json.capes.length === 2 && r.json.capes[0].id === id && r.json.capes[0].users === 2 && r.json.capes[1].users === 1, r.json);
r = await call(null, "GET", "/capes/list?sort=new&q=" + run);
ok("Neueste zuerst", r.json.capes[0].id === id2, r.json);
r = await call(null, "POST", "/capes/of", [A.name, C.name.toUpperCase(), D.name, "böse'; DROP"]);
ok("Mod bekommt die Umhaenge", r.json[A.name.toLowerCase()] === id && r.json[C.name.toLowerCase()] === id2 && Object.keys(r.json).length === 2, r.json);
r = await call(A, "GET", "/capes/me");
ok("eigene Uebersicht", r.json.cape === id && r.json.mine.length === 1 && r.json.left === 4 && r.json.owner === false && r.json.reported.length === 0, r.json);
await call(A, "POST", "/capes/use", { id: "" });
r = await call(null, "POST", "/capes/of", [A.name]);
ok("abgelegt", Object.keys(r.json).length === 0, r.json);

r = await call(B, "POST", "/capes/delete", { id });
ok("fremden Umhang nicht loeschbar", r.status === 403, r);
r = await call(B, "POST", "/capes/allow", { id });
ok("Freigeben nur Besitzer", r.status === 403, r);
r = await call(A, "POST", "/capes/report", { id });
ok("eigenen nicht melden", r.status === 400, r);
for (const u of [B, B, C]) await call(u, "POST", "/capes/report", { id });
r = await call(null, "GET", "/capes/list?q=" + run);
ok("2 Konten: noch sichtbar", r.json.total === 2, r.json);
await call(D, "POST", "/capes/report", { id });
r = await call(null, "GET", "/capes/list?q=" + run);
ok("3 Konten: ausgeblendet", r.json.total === 1 && r.json.capes[0].id === id2, r.json);
r = await call(null, "POST", "/capes/of", [B.name]);
ok("ausgeblendet auch im Spiel", !r.json[B.name.toLowerCase()], r.json);
r = await call(O, "GET", "/capes/me");
ok("Besitzer sieht die Meldung", r.json.owner && r.json.reported.some((c) => c.id === id && c.hidden), r.json);
await call(O, "POST", "/capes/allow", { id });
r = await call(null, "GET", "/capes/list?q=" + run);
ok("freigegeben: wieder da", r.json.total === 2, r.json);
r = await call(O, "POST", "/capes/delete", { id });
r = await call(null, "GET", "/capes/img?id=" + id);
ok("Besitzer kann loeschen", r.status === 404, r.status);
r = await call(B, "POST", "/capes/delete", { id: id2 });
ok("eigenen loeschen", r.status === 200, r);
let codes = [];
for (let i = 0; i < 6; i++) codes.push((await call(D, "POST", "/capes/upload?name=Viele", png(64, 32))).status);
ok("hoechstens 5 am Tag", codes.join() === "200,200,200,200,200,429", codes);
for (const c of (await call(D, "GET", "/capes/me")).json.mine) await call(D, "POST", "/capes/delete", { id: c.id });
console.log(failed ? failed + " Fehler" : "Alles ok");
process.exit(failed ? 1 : 0);
