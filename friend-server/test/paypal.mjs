// Test: Bezahlen mit PayPal gegen ein nachgemachtes PayPal (startet hier auf Port 8790).
// npx wrangler dev --var ALLOW_OFFLINE:1 --var OWNER:PlusOwner --var PAYPAL_CLIENT_ID:id --var PAYPAL_SECRET:geheim --var PAYPAL_API:http://127.0.0.1:8790   dann: node test/paypal.mjs
import http from "node:http";
const BASE = process.argv[2] || "ws://127.0.0.1:8787", HTTP = BASE.replace(/^ws/, "http"), MOCK = "http://127.0.0.1:8790";
let failed = 0; const ok = (c, m, x) => { console.log((c ? "  ok   " : "  FAIL ") + m + (c || x === undefined ? "" : " " + JSON.stringify(x))); if (!c) failed++; };
const orders = {}, caps = {}, hooks = [], calls = { capture: 0 }; let n = 0;
const id = (p) => p + String(++n).padStart(4, "0") + "ABCDEFGHJ";
http.createServer(async (q, r) => {
	let b = ""; for await (const c of q) b += c;
	const out = (s, j) => { r.writeHead(s, { "content-type": "application/json" }); r.end(JSON.stringify(j)); }, bad = (issue) => out(422, { name: "UNPROCESSABLE_ENTITY", details: [{ issue }] });
	if (q.url === "/v1/oauth2/token") return q.headers.authorization === "Basic " + btoa("id:geheim") ? out(200, { access_token: "tok", expires_in: 3000 }) : out(401, { error: "invalid_client" });
	if (q.headers.authorization !== "Bearer tok") return out(401, {});
	if (q.url === "/v1/notifications/webhooks") { if (q.method === "POST") { hooks.push(JSON.parse(b)); return out(201, {}); } return out(200, { webhooks: hooks }); }
	if (q.url === "/v2/checkout/orders") { const o = { id: id("ORDER"), state: "new", ...JSON.parse(b) }; orders[o.id] = o; return out(200, { id: o.id, links: [{ rel: "self", href: "x" }, { rel: "payer-action", href: MOCK + "/pay?token=" + o.id }] }); }
	let m = /^\/v2\/checkout\/orders\/(\w+)(\/capture)?$/.exec(q.url);
	if (m) {
		const o = orders[m[1]]; if (!o) return out(404, { name: "RESOURCE_NOT_FOUND" });
		if (m[2]) {
			calls.capture++;
			if (o.cap) return bad("ORDER_ALREADY_CAPTURED"); if (o.state === "new") return bad("ORDER_NOT_APPROVED"); if (o.state === "declined") return bad("INSTRUMENT_DECLINED");
			const u = o.purchase_units[0], c = { id: id("CAP"), status: o.state === "later" ? "PENDING" : "COMPLETED", amount: o.pay || u.amount, custom_id: u.custom_id }; caps[c.id] = c; o.cap = c;
		}
		return out(200, { id: o.id, purchase_units: [{ payments: o.cap ? { captures: [o.cap] } : {} }] });
	}
	m = /^\/v2\/payments\/captures\/(\w+)$/.exec(q.url); if (m) return caps[m[1]] ? out(200, caps[m[1]]) : out(404, { name: "RESOURCE_NOT_FOUND" });
	out(404, {});
}).listen(8790, "127.0.0.1");

const get = (p) => fetch(HTTP + p, { redirect: "manual" }), rnd = String(Date.now() % 1e6), A = "PayA" + rnd, B = "PayB" + rnd;
const info = async (name) => (await get("/shop/player?name=" + name)).json();
const buy = async (item, name, gift) => { const r = await get("/pay/checkout?item=" + encodeURIComponent(item) + "&name=" + name + (gift ? "&for=" + gift : "")), to = r.headers.get("location") || ""; return { r, id: to.split("token=")[1], to }; };
const back = async (o) => { const r = await get("/pay/paypal?token=" + o); return { s: r.status, to: r.headers.get("location") || "", t: await r.text() }; };
const hook = (type, resource) => fetch(HTTP + "/pay/paypal/hook", { method: "POST", body: JSON.stringify({ event_type: type, resource }) });

let c = await (await get("/shop/catalog")).json();
ok(c.shop === true && c.pay.provider === "paypal" && c.pay.paypal === "on" && c.pay.account === "ok", "Shop zeigt PayPal", c.pay);
await get("/shop/catalog"); ok(hooks.length === 1 && hooks[0].url.endsWith("/pay/paypal/hook") && hooks[0].event_types.length === 3, "Meldungen einmal eingerichtet", hooks);
let o = await buy("item:angel_not", A); ok(o.r.status === 400, "Unbekanntes geht nicht");
const item = Object.keys(c.prices).find((k) => k.startsWith("item:")), key = item.slice(5);
o = await buy(item, A); let u = orders[o.id].purchase_units[0];
ok(o.to.startsWith(MOCK) && Number(u.amount.value) * 100 === c.prices[item] && u.amount.currency_code === "EUR" && u.custom_id === [A.toLowerCase(), A.toLowerCase(), item].join("|"), "Bestellung mit richtigem Preis", u);
let r = await back(o.id); ok(r.s === 400 && !(await info(A)).items.includes(key), "nicht bestaetigt: nichts abgebucht, nichts freigeschaltet", r.s);
orders[o.id].state = "declined"; r = await back(o.id); ok(r.s === 402 && !(await info(A)).items.includes(key), "abgelehnt");
orders[o.id].state = "yes"; r = await back(o.id); ok(r.s === 303 && r.to.endsWith("/pay/done?ok=1") && (await info(A)).items.includes(key), "bezahlt und freigeschaltet", r);
r = await back(o.id); ok(r.s === 303, "Seite neu geladen: alles gut");
await hook("PAYMENT.CAPTURE.COMPLETED", { id: orders[o.id].cap.id }); ok((await info(A)).items.filter((x) => x === key).length === 1, "Meldung schaltet nicht doppelt frei");
const cap = orders[o.id].cap;
await hook("PAYMENT.CAPTURE.REFUNDED", { id: "REFUND00001", links: [{ rel: "up", href: "https://api-m.paypal.com/v2/payments/captures/" + cap.id }] }); ok((await info(A)).items.includes(key), "erfundene Rueckzahlung aendert nichts");
cap.status = "PARTIALLY_REFUNDED"; await hook("PAYMENT.CAPTURE.REFUNDED", { links: [{ rel: "up", href: "https://api-m.paypal.com/v2/payments/captures/" + cap.id }] }); ok((await info(A)).items.includes(key), "Teil zurueck: bleibt");
cap.status = "REFUNDED"; await hook("PAYMENT.CAPTURE.REFUNDED", { links: [{ rel: "up", href: "https://api-m.paypal.com/v2/payments/captures/" + cap.id }] }); ok(!(await info(A)).items.includes(key), "Geld zurueck: wieder weg");
r = await back(o.id); ok(r.s === 402 && !(await info(A)).items.includes(key), "danach nicht wieder freischaltbar", r.s);
o = await buy("set:angel", A, B); orders[o.id].state = "yes"; await back(o.id); ok((await info(B)).items.includes("seraph_wings") && !(await info(A)).items.includes("seraph_wings"), "Geschenk geht an den anderen");
o = await buy("plus_month", A); orders[o.id].state = "later"; r = await back(o.id); ok(r.s === 200 && /being checked/.test(r.t) && !(await info(A)).plus, "PayPal prueft noch");
await hook("PAYMENT.CAPTURE.COMPLETED", { id: orders[o.id].cap.id }); ok(!(await info(A)).plus, "erfundene Meldung schaltet nichts frei");
orders[o.id].cap.status = "COMPLETED"; await hook("PAYMENT.CAPTURE.COMPLETED", { id: orders[o.id].cap.id }); ok((await info(A)).plus, "fertig geprueft: JenoXx+ da");
o = await buy(item, A); ok(Number(orders[o.id].purchase_units[0].amount.value) * 100 === Math.round(c.prices[item] * 0.85), "Rabatt mit JenoXx+", orders[o.id].purchase_units[0].amount);
orders[o.id].state = "yes"; orders[o.id].pay = { currency_code: "EUR", value: "0.01" }; r = await back(o.id); ok(r.s === 502 && !(await info(A)).items.includes(key), "falscher Betrag schaltet nichts frei", r.s);
orders[o.id].cap.status = "REFUNDED"; const plusCap = Object.values(caps).find((x) => x.custom_id.endsWith("plus_month")); plusCap.status = "REFUNDED"; await hook("PAYMENT.CAPTURE.REFUNDED", { links: [{ href: "https://x/v2/payments/captures/" + plusCap.id }] }); ok(!(await info(A)).plus, "JenoXx+ zurueckgezahlt: Zeit weg");
r = await back("..%2F..%2Fx"); ok(r.s === 400, "komische Nummer"); r = await back("GIBTSNICHT1"); ok(r.s === 400, "unbekannte Bestellung");
r = await hook("QUATSCH", {}); ok(r.status === 200, "fremde Meldung egal");
console.log(failed ? failed + " Fehler" : "Alles ok"); process.exit(failed ? 1 : 0);
