/*
 * Bezahlen mit PayPal (Orders v2). Aktiv, sobald PAYPAL_CLIENT_ID und PAYPAL_SECRET als Cloudflare-Secrets gesetzt sind (nie im Code).
 * PAYPAL_ENV=sandbox benutzt die Testumgebung von PayPal.
 *
 * Ablauf: Bestellung anlegen -> Kaeufer bestaetigt bei PayPal -> zurueck auf /pay/paypal?token=... -> dort wird abgebucht und freigeschaltet.
 * Wer abbricht oder das Fenster schliesst, zahlt nichts. Freigeschaltet wird nur, was PayPal auf Nachfrage selbst als bezahlt bestaetigt.
 * PayPal-Meldungen (/pay/paypal/hook) sind deshalb nur ein Anstoss: ihr Inhalt wird nicht geglaubt, die Zahlung wird immer neu abgefragt.
 * Die Meldungen richtet der Server selbst ein (ready); gebraucht werden sie fuer Zahlungen, die PayPal erst prueft, und fuer Rueckzahlungen.
 */
const EVENTS = ["PAYMENT.CAPTURE.COMPLETED", "PAYMENT.CAPTURE.REFUNDED", "PAYMENT.CAPTURE.REVERSED"];

export const paypalSet = (env) => !!(env.PAYPAL_CLIENT_ID && env.PAYPAL_SECRET);

const base = (env) => (env.ALLOW_OFFLINE === "1" && env.PAYPAL_API ? env.PAYPAL_API : env.PAYPAL_ENV === "sandbox" ? "https://api-m.sandbox.paypal.com" : "https://api-m.paypal.com");

let auth = { key: "", until: 0, token: "" };

async function token(env) {
	const key = base(env) + env.PAYPAL_CLIENT_ID;
	if (auth.key === key && Date.now() < auth.until) return auth.token;
	const r = await fetch(base(env) + "/v1/oauth2/token", {
		method: "POST",
		headers: { Authorization: "Basic " + btoa(env.PAYPAL_CLIENT_ID + ":" + env.PAYPAL_SECRET), "Content-Type": "application/x-www-form-urlencoded" },
		body: "grant_type=client_credentials",
		signal: AbortSignal.timeout(10000),
	});
	const j = await r.json().catch(() => ({}));
	if (!r.ok || !j.access_token) throw Object.assign(new Error("Anmeldung " + r.status + " " + (j.error || "")), { key: r.status === 401 });
	auth = { key, token: j.access_token, until: Date.now() + Math.max(0, (j.expires_in || 0) - 120) * 1000 };
	return auth.token;
}

/** Aufruf bei PayPal. Fehler tragen code (z. B. ORDER_ALREADY_CAPTURED). */
async function call(env, method, path, body, id) {
	const r = await fetch(base(env) + path, {
		method,
		headers: { Authorization: "Bearer " + (await token(env)), "Content-Type": "application/json", Prefer: "return=representation", ...(id ? { "PayPal-Request-Id": id } : {}) },
		body: body ? JSON.stringify(body) : undefined,
		signal: AbortSignal.timeout(20000),
	});
	const j = await r.json().catch(() => ({}));
	if (r.status === 401) auth = { key: "", until: 0, token: "" };
	if (!r.ok) {
		const code = ((j.details || [])[0] || {}).issue || j.name || String(r.status);
		throw Object.assign(new Error(path.split("/").slice(0, 4).join("/") + " " + r.status + " " + code), { code });
	}
	return j;
}

const euro = (cents) => (cents / 100).toFixed(2);

/** Bestellung anlegen -> Adresse, auf der der Kaeufer bestaetigt. o = { item, name, price, uid, buyer } */
export async function createOrder(env, site, o) {
	const amount = { currency_code: "EUR", value: euro(o.price) };
	const j = await call(env, "POST", "/v2/checkout/orders", {
		intent: "CAPTURE",
		purchase_units: [{
			custom_id: [o.uid, o.buyer, o.item].join("|"),
			description: o.name.slice(0, 127),
			amount: { ...amount, breakdown: { item_total: amount } },
			items: [{ name: o.name.slice(0, 127), quantity: "1", category: "DIGITAL_GOODS", unit_amount: amount }],
		}],
		payment_source: { paypal: { experience_context: { brand_name: "JenoXx Client", shipping_preference: "NO_SHIPPING", user_action: "PAY_NOW", return_url: site + "/pay/paypal", cancel_url: site + "/pay/done?ok=0" } } },
	}, crypto.randomUUID());
	const link = (j.links || []).find((l) => l.rel === "payer-action" || l.rel === "approve");
	if (!link) throw new Error("keine Adresse zum Bestaetigen");
	return link.href;
}

/** Was wurde bezahlt? null, wenn es nicht zu uns gehoert. minPrice(item) = kleinster erlaubter Preis in Cent, 0 = gibt es nicht. */
export function readCapture(c, minPrice) {
	const [uid, buyer, item] = String((c && c.custom_id) || "").split("|"), a = (c && c.amount) || {}, cents = Math.round(Number(a.value) * 100), min = item ? minPrice(item) : 0;
	if (!uid || !min || a.currency_code !== "EUR" || !(cents >= min)) return null;
	return { uid, item, buyer: buyer || "", cents, ref: "paypal:" + c.id };
}

const captureOf = (o) => {
	const u = (o.purchase_units || [])[0] || {}, c = ((u.payments || {}).captures || [])[0];
	return c ? { ...c, custom_id: c.custom_id || u.custom_id } : null;
};

/** Der Kaeufer ist zurueck: abbuchen. -> paid | pending | declined | open (noch nicht bestaetigt) */
export async function finishOrder(env, id, minPrice, hub) {
	if (!/^[A-Z0-9]{8,36}$/.test(id)) return "open";
	let o;
	try {
		o = await call(env, "POST", "/v2/checkout/orders/" + id + "/capture", {}, "jx-" + id);
	} catch (e) {
		if (e.code === "ORDER_NOT_APPROVED" || e.code === "RESOURCE_NOT_FOUND" || e.code === "INVALID_RESOURCE_ID") return "open";
		if (e.code === "INSTRUMENT_DECLINED") return "declined";
		if (e.code !== "ORDER_ALREADY_CAPTURED") throw e;
		o = await call(env, "GET", "/v2/checkout/orders/" + id); // Seite neu geladen
	}
	const c = captureOf(o);
	if (!c) return "open";
	if (c.status === "PENDING") return "pending";
	if (c.status !== "COMPLETED") return "declined";
	const p = readCapture(c, minPrice);
	if (!p) throw new Error("Zahlung passt zu nichts im Shop: " + c.id);
	if (!(await hub(env, "/grant", p))) throw new Error("Freischalten fehlgeschlagen: " + c.id);
	return "paid";
}

/** Meldung von PayPal. Gelesen wird daraus nur die Nummer der Zahlung. */
export async function paypalHook(request, env, minPrice, hub) {
	const ev = await request.json().catch(() => null), res = (ev && ev.resource) || {};
	if (!ev || !EVENTS.includes(ev.event_type)) return new Response("ok");
	const up = (Array.isArray(res.links) ? res.links : []).map((l) => /\/v2\/payments\/captures\/([A-Z0-9]{8,36})$/.exec(String(l.href))).find(Boolean);
	const id = up ? up[1] : String(res.id || "");
	if (!/^[A-Z0-9]{8,36}$/.test(id)) return new Response("ok");
	let c;
	try {
		c = await call(env, "GET", "/v2/payments/captures/" + id);
	} catch (e) {
		if (e.code === "RESOURCE_NOT_FOUND") return new Response("ok");
		console.error("PayPal: " + e.message);
		return new Response("later", { status: 503 }); // PayPal schickt es dann noch einmal
	}
	const p = readCapture(c, minPrice);
	if (p && c.status === "COMPLETED" && ev.event_type === EVENTS[0] && !(await hub(env, "/grant", p))) return new Response("later", { status: 503 });
	if (p && ["REFUNDED", "REVERSED"].includes(c.status) && !(await hub(env, "/refund", { ref: p.ref }))) return new Response("later", { status: 503 });
	return new Response("ok");
}

/** Stimmen die Schluessel? Richtet dabei auch die Meldungen ein. -> { provider, paypal: on|wait, account: ok|key|down } */
export async function paypalState(env, site) {
	try {
		await token(env);
	} catch (e) {
		console.error("PayPal: " + e.message);
		return { provider: "paypal", paypal: "wait", account: e.key ? "key" : "down" };
	}
	if (site.startsWith("https://") || (site && env.PAYPAL_API)) try {
		const url = site + "/pay/paypal/hook", list = (await call(env, "GET", "/v1/notifications/webhooks")).webhooks || [];
		if (!list.some((w) => w.url === url)) await call(env, "POST", "/v1/notifications/webhooks", { url, event_types: EVENTS.map((name) => ({ name })) });
	} catch (e) {
		console.error("PayPal-Meldungen: " + e.message); // Kaufen geht trotzdem
	}
	return { provider: "paypal", paypal: "on", account: "ok" };
}
