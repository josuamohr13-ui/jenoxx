/*
 * JenoXx+ und kostenpflichtige Cosmetics: Preise, Bezahlung (PayPal, sonst Stripe), Discord-Verknuepfung, CurseForge-Proxy.
 *
 * Alles ist erst aktiv, wenn die Schluessel als Cloudflare-Secrets gesetzt sind (nie im Code oder in der EXE):
 *   PAYPAL_CLIENT_ID, PAYPAL_SECRET                 -> Bezahlen mit PayPal (paypal.js); hat Vorrang vor Stripe
 *   STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET        -> Bezahlen mit Stripe, wenn PayPal nicht gesetzt ist
 *   DISCORD_CLIENT_ID, DISCORD_CLIENT_SECRET, DISCORD_BOT_TOKEN, DISCORD_GUILD_ID, DISCORD_PLUS_ROLE_ID
 *   CF_API_KEY                                      -> CurseForge fuer alle Launcher-Nutzer
 * Besitzer (darf JenoXx+ und Cosmetics vergeben): OWNER (Standard JenoXx_).
 */
import { donate } from "./weblogin.js";
import { discordRoute, codePage } from "./discord.js";
import { kofiHook } from "./kofi.js";
import { createOrder, finishOrder, paypalHook, paypalSet, paypalState } from "./paypal.js";

const DAY = 24 * 60 * 60 * 1000;

/** Was man kaufen kann (Preise in Cent, EUR). */
export const CATALOG = {
	plus_month: { name: "JenoXx+ (1 month)", price: 599, days: 31 },
	plus_year: { name: "JenoXx+ (1 year)", price: 4499, days: 366 },
	// Guthaben aufladen (src/wallet.js): genau so viel, wie man bezahlt
	"credit:500": { name: "5 € JenoXx credit", price: 500, credit: 500 },
	"credit:1000": { name: "10 € JenoXx credit", price: 1000, credit: 1000 },
	"credit:2000": { name: "20 € JenoXx credit", price: 2000, credit: 2000 },
	"credit:5000": { name: "50 € JenoXx credit", price: 5000, credit: 5000 },
	// einzelne Cosmetics: normal 2 EUR, besondere 6 EUR
	"item:fairy_wings": { name: "Fairy Wings", price: 200 },
	"item:slime_pet": { name: "Slime Buddy", price: 200 },
	"item:bubble_aura": { name: "Bubble Aura", price: 200 },
	"item:frost_crown": { name: "Frost Crown", price: 200 },
	"item:frost_cape": { name: "Frost Cape", price: 200 },
	"item:frost_aura": { name: "Snowfall", price: 200 },
	"item:frost_boots": { name: "Frost Boots", price: 200 },
	"item:comet_cape": { name: "Comet Cape", price: 600 },
	"item:ember_dragon": { name: "Ember Dragon", price: 600 },
	"item:celestial_wings": { name: "Celestial Wings", price: 600 },
	"item:celestial_cape": { name: "Celestial Cape", price: 600 },
	"item:celestial_halo": { name: "Orbit Halo", price: 600 },
	"item:celestial_aura": { name: "Starfall", price: 600 },
	"item:moon_pet": { name: "Little Moon", price: 600 },
	"item:seraph_wings": { name: "Seraph Wings", price: 600 },
	"item:heaven_cape": { name: "Heaven Cape", price: 600 },
	"item:seraph_halo": { name: "Seraph Halo", price: 200 },
	"item:winged_sandals": { name: "Winged Sandals", price: 200 },
	"item:feather_fall": { name: "Feather Fall", price: 600 },
	"item:cloud_lamb": { name: "Cloud Lamb", price: 600 },
	"item:fire_wings": { name: "Fire Dragon Wings", price: 600 },
	"item:fire_cape": { name: "Fire Dragon Cape", price: 600 },
	"item:fire_horns": { name: "Fire Dragon Horns", price: 200 },
	"item:fire_claws": { name: "Fire Dragon Claws", price: 200 },
	"item:fire_serpent": { name: "Fire Serpent", price: 600 },
	"item:fire_whelp": { name: "Fire Whelp", price: 600 },
	"item:ice_wings": { name: "Ice Dragon Wings", price: 600 },
	"item:ice_cape": { name: "Ice Dragon Cape", price: 600 },
	"item:ice_horns": { name: "Ice Dragon Horns", price: 200 },
	"item:ice_claws": { name: "Ice Dragon Claws", price: 200 },
	"item:ice_serpent": { name: "Ice Serpent", price: 600 },
	"item:ice_whelp": { name: "Ice Whelp", price: 600 },
	"item:sun_wings": { name: "Sunwing Wings", price: 600 },
	"item:sun_cape": { name: "Sunwing Cape", price: 600 },
	"item:sun_tiara": { name: "Sunwing Tiara", price: 200 },
	"item:sun_boots": { name: "Sunwing Boots", price: 200 },
	"item:sun_dust": { name: "Golden Dust", price: 600 },
	"item:sun_moth": { name: "Fluffy Moth", price: 600 },
	"item:soul_wings": { name: "Soul Wings", price: 600 },
	"item:soul_cape": { name: "Soul Cape", price: 600 },
	"item:soul_skull": { name: "Soul Skull", price: 200 },
	"item:soul_boots": { name: "Soul Boots", price: 200 },
	"item:soul_wisps": { name: "Lost Souls", price: 600 },
	"item:soul_imp": { name: "Lantern Imp", price: 600 },
	"item:forest_wings": { name: "Forest Wings", price: 600 },
	"item:forest_cape": { name: "Forest Cape", price: 600 },
	"item:antler_crown": { name: "Antler Crown", price: 200 },
	"item:moss_boots": { name: "Moss Boots", price: 200 },
	"item:forest_glade": { name: "Firefly Glade", price: 600 },
	"item:forest_frog": { name: "Leaf Frog", price: 600 },
	"item:fallen_wings": { name: "Fallen Wings", price: 600 },
	"item:fallen_cape": { name: "Fallen Cape", price: 600 },
	"item:broken_halo": { name: "Broken Halo", price: 200 },
	"item:fallen_boots": { name: "Fallen Boots", price: 200 },
	"item:ash_fall": { name: "Ash Circle", price: 600 },
	"item:night_raven": { name: "Night Raven", price: 600 },
	"item:glass_wings": { name: "Glass Wings", price: 600 },
	"item:glass_cape": { name: "Glass Cape", price: 600 },
	"item:koi": { name: "Koi Duo", price: 600 },
	"item:obsidian_wings": { name: "Obsidian Wings", price: 600 },
	"item:kitsune_tails": { name: "Kitsune Tails", price: 600 },
	"item:fir_wings": { name: "Fir Wings", price: 600 },
	"item:santa_cape": { name: "Santa Cape", price: 600 },
	"item:christmas_lights": { name: "Christmas Lights", price: 600 },
	"item:reindeer": { name: "Rudi the Reindeer", price: 600 },
	"item:kitsune_mask": { name: "Kitsune Mask", price: 200 },
	"item:glass_medallion": { name: "Glass Medallion", price: 200 },
	"item:glass_sneakers": { name: "Glass Sneakers", price: 200 },
	"item:paper_crane": { name: "Paper Crane", price: 200 },
	"item:ink_cape": { name: "Ink Cape", price: 200 },
	"item:astro_helmet": { name: "Astro Helmet", price: 200 },
	"item:santa_hat": { name: "Santa Hat", price: 200 },
	"item:jingle_bell": { name: "Jingle Bell", price: 200 },
	"item:candy_cane": { name: "Candy Cane", price: 200 },
	"item:santa_boots": { name: "Santa Boots", price: 200 },
	"item:aurora_wings": { name: "Aurora Wings", price: 600 },
	"item:aurora_cape": { name: "Aurora Cape", price: 600 },
	"item:solar_system": { name: "Solar System", price: 600 },
	"item:planet_pet": { name: "Little Earth", price: 600 },
	"item:raven_wings": { name: "Raven Wings", price: 600 },
	"item:storm_aura": { name: "Thunderstorm", price: 600 },
	"item:balloons": { name: "Balloon Bunch", price: 600 },
	"item:rocket_boots": { name: "Rocket Boots", price: 200 },
	"item:chrome_cape": { name: "Liquid Chrome Cape", price: 200 },
	"item:rain_cloud": { name: "Rain Cloud", price: 200 },
	"item:duck_hat": { name: "Rubber Duck", price: 200 },
	"item:duck_ring": { name: "Duck Swim Ring", price: 200 },
	"item:duck_slippers": { name: "Duck Slippers", price: 200 },
	"item:teddy": { name: "Teddy Backpack", price: 200 },
	"item:music_aura": { name: "Equalizer", price: 200 },
	"item:corgi": { name: "Corgi", price: 200 },
	"item:balloon_pet": { name: "Balloon Dog", price: 200 },
	"item:drone_pet": { name: "Mini Drone", price: 200 },
	// besondere Emotes (Gitarre, DJ-Pult, Rakete ...): je 2,99 EUR, alle anderen sind gratis
	"emote:guitar_solo": { name: "Guitar Solo (Emote)", price: 299 },
	"emote:air_guitar": { name: "Air Guitar (Emote)", price: 299 },
	"emote:dj": { name: "DJ (Emote)", price: 299 },
	"emote:rocket": { name: "Rocket (Emote)", price: 299 },
	"emote:disco": { name: "Disco (Emote)", price: 299 },
	"emote:confetti": { name: "Confetti (Emote)", price: 299 },
	"emote:jump_rope": { name: "Jump Rope (Emote)", price: 299 },
	"emote:meditate": { name: "Meditate (Emote)", price: 299 },
	"emote:superhero": { name: "Superhero Landing (Emote)", price: 299 },
	"emote:dodge": { name: "Slow-Mo Dodge (Emote)", price: 299 },
	"emote:windmill": { name: "Windmill (Emote)", price: 299 },
	"emote:bench": { name: "Park Bench (Emote)", price: 299 },
	"emote:anvil": { name: "Anvil Drop (Emote)", price: 299 },
	"emote:campfire": { name: "Campfire (Emote)", price: 299 },
	"emote:magic": { name: "Magic Trick (Emote)", price: 299 },
	"emote:light_blade": { name: "Light Blade (Emote)", price: 299 },
	"emote:basketball": { name: "Basketball (Emote)", price: 299 },
	"emote:tornado": { name: "Tornado (Emote)", price: 299 },
	"emote:throne": { name: "Throne (Emote)", price: 299 },
	"emote:six_seven": { name: "6 7 (Emote)", price: 299 },
	"emote:ufo": { name: "UFO (Emote)", price: 299 },
	"emote:power_up": { name: "Power Up (Emote)", price: 299 },
	"emote:hoverboard": { name: "Hoverboard (Emote)", price: 299 },
	"emote:piano": { name: "Grand Piano (Emote)", price: 299 },
	"emote:balloon_ride": { name: "Balloon Ride (Emote)", price: 299 },
	"emote:trophy": { name: "Champion (Emote)", price: 299 },
	"emote:painter": { name: "Painter (Emote)", price: 299 },
	// Sets: normal 4,50 EUR, besondere 9,50 EUR
	"set:angel": { name: "Angel Set", price: 950, items: ["seraph_wings", "heaven_cape", "seraph_halo", "winged_sandals", "feather_fall", "cloud_lamb"] },
	"set:fire_dragon": { name: "Fire Dragon Set", price: 950, items: ["fire_wings", "fire_cape", "fire_horns", "fire_claws", "fire_serpent", "fire_whelp"] },
	"set:ice_dragon": { name: "Ice Dragon Set", price: 950, items: ["ice_wings", "ice_cape", "ice_horns", "ice_claws", "ice_serpent", "ice_whelp"] },
	"set:sunwing": { name: "Sunwing Set", price: 950, items: ["sun_wings", "sun_cape", "sun_tiara", "sun_boots", "sun_dust", "sun_moth"] },
	"set:soul": { name: "Soul Set", price: 950, items: ["soul_wings", "soul_cape", "soul_skull", "soul_boots", "soul_wisps", "soul_imp"] },
	"set:forest": { name: "Forest Set", price: 950, items: ["forest_wings", "forest_cape", "antler_crown", "moss_boots", "forest_glade", "forest_frog"] },
	"set:dark_angel": { name: "Dark Angel Set", price: 950, items: ["fallen_wings", "fallen_cape", "broken_halo", "fallen_boots", "ash_fall", "night_raven"] },
	"set:space": { name: "Space Set", price: 950, items: ["aurora_wings", "aurora_cape", "astro_helmet", "rocket_boots", "solar_system", "planet_pet"] },
	"set:storm": { name: "Storm Set", price: 950, items: ["raven_wings", "chrome_cape", "rain_cloud", "storm_aura"] },
	"set:duck": { name: "Rubber Duck Set", price: 450, items: ["duck_hat", "duck_ring", "duck_slippers"] },
	"set:christmas": { name: "Christmas Set", price: 950, items: ["santa_hat", "santa_cape", "fir_wings", "candy_cane", "jingle_bell", "santa_boots", "christmas_lights", "reindeer"] },
	"set:mono": { name: "Mono Set", price: 950, items: ["glass_wings", "glass_cape", "kitsune_mask", "glass_medallion", "glass_sneakers", "koi", "paper_crane"] },
	"set:frost": { name: "Frost Set", price: 450, items: ["frost_crown", "frost_cape", "frost_aura", "frost_boots"] },
	"set:celestial": { name: "Celestial Set", price: 950, items: ["celestial_wings", "celestial_cape", "celestial_halo", "celestial_aura", "moon_pet"] },
};

/** Name in der Besitz-Liste: Cosmetics wie sie heissen, Emotes mit "emote_" davor (sonst waeren gleiche Namen moeglich). */
const owned = (key) => (key.startsWith("item:") ? key.slice(5) : key.startsWith("emote:") ? "emote_" + key.slice(6) : "");

/** Cosmetics und Emotes, die etwas kosten (alle anderen sind gratis). */
export const PAID_ITEMS = new Set(Object.keys(CATALOG).map(owned).filter(Boolean));

/** Gegenstaende, die ein Kauf freischaltet. */
export function itemsOf(key) {
	const c = CATALOG[key];
	if (!c) return [];
	if (c.items) return c.items;
	return owned(key) ? [owned(key)] : [];
}

export function plusDays(key) {
	return (CATALOG[key] && CATALOG[key].days) || 0;
}

export const PLUS_FX = ["shake", "wave", "hop", "ripple", "float", "drop", "zigzag", "bounce", "spin", "wobble", "jump", "glitch", "pulse", "blink", "glow", "sparkle", "shimmer",
	"heartbeat", "typewriter", "neon", "rainbow", "metallic", "fire", "chromatic", "aurora", "ocean", "sunset", "frost", "toxic", "candy", "gold",
	"outline", "slant", "gradient", "flip", "twirl", "roll", "tumble", "domino", "swing", "pop", "swell"];
export const MAX_FX = 4;

/** JenoXx+ Mitglieder zahlen im Shop 15 % weniger (nicht auf JenoXx+ selbst). */
export const PLUS_DISCOUNT = 15;

/** Preis in Cent fuer einen Kaeufer (mit oder ohne JenoXx+). */
export function priceFor(key, plus) {
	const c = CATALOG[key];
	if (!c) return 0;
	if (!plus || c.days || c.credit) return c.price;
	return Math.round((c.price * (100 - PLUS_DISCOUNT)) / 100);
}

/** Namens-Stil pruefen (alles, was nicht passt, faellt weg). */
export function cleanStyle(st) {
	st = st && typeof st === "object" ? st : {};
	const col = (v) => (Number.isInteger(v) && v >= 0 && v <= 0xffffff ? v : 0xffffff);
	const fx = [...new Set((Array.isArray(st.fx) ? st.fx : []).filter((x) => PLUS_FX.includes(x)))].slice(0, MAX_FX);
	const nc = [0, 1, 2].includes(st.nc) ? st.nc : 0;
	return { fx, nc, n1: col(st.n1), n2: col(st.n2), na: st.na ? 1 : 0 };
}

/** Hat der Stil ueberhaupt etwas Besonderes? */
export function styleUsed(st) {
	return !!st && (st.fx.length > 0 || st.nc > 0);
}

function html(title, body, status = 200) {
	const page = `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>${title}</title><link rel="icon" href="/img/icon.png"><style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0b0d12;color:#e8ecf4;font:16px/1.5 system-ui,Segoe UI,sans-serif}
.c{max-width:440px;padding:32px;border-radius:18px;background:#141821;border:1px solid #ffffff14;text-align:center}img{width:64px;height:64px;border-radius:14px}h1{font-size:22px;margin:16px 0 8px}p{color:#9aa4b6;margin:0}p+p{margin-top:12px}ol{color:#9aa4b6;text-align:left;margin:0;padding-left:20px}li+li{margin-top:8px}b{color:#e8ecf4}a{color:#e8ecf4}code{display:inline-block;padding:10px 16px;border-radius:12px;background:#0b0d12;color:#fff;font:600 20px ui-monospace,Consolas,monospace;user-select:all}.b{display:inline-block;margin:4px;padding:10px 20px;border:0;border-radius:999px;background:#fff;color:#0b0d12;font:600 15px system-ui,Segoe UI,sans-serif;text-decoration:none;cursor:pointer}</style></head>
<body><div class="c"><img src="/img/icon.png" alt=""><h1>${title}</h1><p>${body}</p></div></body></html>`;
	return new Response(page, { status, headers: { "content-type": "text/html; charset=utf-8" } });
}

const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);

async function hub(env, path, body) {
	const r = await env.HUB.get(env.HUB.idFromName("global")).fetch("https://hub" + path, {
		method: body ? "POST" : "GET",
		body: body ? JSON.stringify(body) : undefined,
	});
	return r.ok ? r.json() : null;
}

// ---------------------------------------------------------------- Stripe

async function stripe(env, path, form) {
	const r = await fetch("https://api.stripe.com/v1/" + path, {
		method: "POST",
		headers: { Authorization: "Bearer " + env.STRIPE_SECRET_KEY, "Content-Type": "application/x-www-form-urlencoded" },
		body: new URLSearchParams(form).toString(),
	});
	const j = await r.json().catch(() => ({}));
	if (!r.ok) throw new Error((j.error && j.error.message) || "Stripe " + r.status);
	return j;
}

let payCache = { at: 0, v: null };

/** Kann man im Shop bezahlen? */
export const payReady = (env) => paypalSet(env) || !!env.STRIPE_SECRET_KEY;

/** Kleinster Preis, den es fuer etwas gibt (mit JenoXx+ Rabatt); 0 = gibt es nicht. */
const minPrice = (item) => (Object.hasOwn(CATALOG, item) ? priceFor(item, true) : 0);

/** Welche Bezahlarten an sind: { card: "on" | "off" | "wait", paypal: ... } oder null. Einschalten kann sie nur der Besitzer bei Stripe. */
export async function payMethods(env, site) {
	if (!payReady(env)) return null;
	if (Date.now() - payCache.at < 5 * 60 * 1000 && (payCache.site || !site || !paypalSet(env))) return payCache.v;
	if (paypalSet(env)) {
		payCache = { at: Date.now(), site, v: await paypalState(env, site || "") }; // ohne site werden keine Meldungen eingerichtet
		return payCache.v;
	}
	let v = null;
	try {
		const get = async (path) => {
			const r = await fetch("https://api.stripe.com/v1/" + path, { headers: { Authorization: "Bearer " + env.STRIPE_SECRET_KEY }, signal: AbortSignal.timeout(5000) }), j = await r.json();
			if (!r.ok) throw new Error((j.error && j.error.message) || "Stripe " + r.status);
			return j;
		};
		const [list, acc] = await Promise.all([get("payment_method_configurations?limit=100"), get("account").catch((e) => console.error("Stripe-Konto: " + e.message))]);
		v = payStates(list.data || []);
		if (v && acc) v.account = accountState(acc);
	} catch (e) {
		console.error("Bezahlarten: " + e.message);
	}
	payCache = { at: Date.now(), v };
	return v;
}

/** Darf das Stripe-Konto Geld annehmen? ok, setup = Anmeldung nicht fertig, due = Angaben fehlen, review = Stripe prueft, blocked = gesperrt */
export function accountState(a) {
	if (a.charges_enabled) return "ok";
	if (!a.details_submitted) return "setup";
	const r = a.requirements || {}, n = (r.currently_due || []).length + (r.past_due || []).length;
	return n ? "due" : /review|pending/.test(r.disabled_reason || "pending") ? "review" : "blocked";
}

/** Aus der Liste von Stripe; es gilt die Standard-Einstellung. "wait" = an, aber noch nicht fertig eingerichtet. */
export function payStates(list) {
	const c = list.find((x) => x.is_default && x.active && !x.application) || list.find((x) => x.active);
	if (!c) return null;
	return Object.fromEntries(["card", "paypal", "google_pay", "apple_pay", "klarna", "link"].map((k) => {
		const m = c[k] || {}, on = (m.display_preference || {}).value === "on";
		return [k, on ? (m.available ? "on" : "wait") : "off"];
	}));
}

async function hmacHex(secret, msg) {
	const key = await crypto.subtle.importKey("raw", new TextEncoder().encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
	const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(msg));
	return [...new Uint8Array(sig)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function safeEqual(a, b) {
	if (a.length !== b.length) return false;
	let x = 0;
	for (let i = 0; i < a.length; i++) x |= a.charCodeAt(i) ^ b.charCodeAt(i);
	return x === 0;
}

/** Prueft die Stripe-Signatur (Header "Stripe-Signature: t=...,v1=..."). */
export async function verifyStripe(secret, header, body, now = Date.now()) {
	const parts = Object.fromEntries((header || "").split(",").map((kv) => kv.split("=")).filter((a) => a.length === 2).map(([k, v]) => [k.trim(), v.trim()]));
	const sigs = (header || "").split(",").filter((kv) => kv.trim().startsWith("v1=")).map((kv) => kv.trim().slice(3));
	const t = Number(parts.t);
	if (!t || !sigs.length || Math.abs(now / 1000 - t) > 600) return false;
	const expected = await hmacHex(secret, t + "." + body);
	return sigs.some((s) => safeEqual(s, expected));
}

function payError(e) {
	console.error("Bezahlen: " + e.message);
	return { title: "Payment is not available right now", text: "The shop could not start the payment. Nothing was charged. Please try again later.", status: 502 };
}

async function checkout(request, env, url) {
	const done = (r) => (r.url ? Response.redirect(r.url, 303) : html(r.title, r.text, r.status));
	if (!payReady(env)) return done(NOT_READY);
	const token = url.searchParams.get("t") || "";
	const item = url.searchParams.get("item") || "";
	let forName = (url.searchParams.get("for") || "").trim();
	const webName = (url.searchParams.get("name") || "").trim();
	let who;
	if (token) {
		who = await hub(env, "/tokeninfo?t=" + encodeURIComponent(token));
		if (!who || !who.uid) return html("Link expired", "Open the shop in the game again and click buy.", 403);
	} else {
		// Website: gekauft wird fuer den eingegebenen Minecraft-Namen (Rabatt, wenn dieser Spieler JenoXx+ hat)
		if (!/^[A-Za-z0-9_]{3,16}$/.test(webName)) return html("Enter your Minecraft name", "Type the Minecraft name the item should go to.", 400);
		const info = await hub(env, "/shopinfo?name=" + encodeURIComponent(webName));
		who = { uid: webName.toLowerCase(), plus: !!(info && info.plus) };
		forName = forName || webName;
	}
	return done(await startCheckout(env, url.origin, item, who, forName));
}

const NOT_READY = { title: "Payments are not set up yet", text: "The owner has not connected the payment provider yet. Please try again later.", status: 503 };

/** Bezahlung anlegen. who = Kaeufer { uid, plus }, forName = Geschenk ("" = fuer sich). -> { url } oder { title, text, status } */
export async function startCheckout(env, site, item, who, forName) {
	if (!payReady(env)) return NOT_READY;
	const c = Object.hasOwn(CATALOG, item) ? CATALOG[item] : null;
	if (!c) return { title: "Unknown item", text: "This item does not exist.", status: 400 };
	if (forName && !/^[A-Za-z0-9_]{1,16}$/.test(forName)) return { title: "Invalid name", text: "That is not a valid Minecraft name.", status: 400 };
	const target = forName ? forName.toLowerCase() : who.uid;
	const price = priceFor(item, !!who.plus);
	if (paypalSet(env)) {
		try {
			return { url: await createOrder(env, site, { item, name: c.name + (forName && target !== who.uid ? " - gift for " + forName : ""), price, uid: target, buyer: who.uid }) };
		} catch (e) {
			return payError(e);
		}
	}
	const form = {
		mode: "payment",
		"line_items[0][quantity]": "1",
		"line_items[0][price_data][currency]": "eur",
		"line_items[0][price_data][unit_amount]": String(price),
		"line_items[0][price_data][product_data][name]": c.name + (forName ? " - gift for " + forName : ""),
		"metadata[uid]": target,
		"metadata[buyer]": who.uid,
		"metadata[item]": item,
		client_reference_id: target,
		success_url: site + "/pay/done?ok=1",
		cancel_url: site + "/pay/done?ok=0",
	};
	let session;
	try {
		session = await stripe(env, "checkout/sessions", form);
	} catch (e) {
		// Keine Zahlungsarten im Dashboard freigeschaltet: wenigstens Karte versuchen
		if (!/payment method/i.test(e.message)) return payError(e);
		try {
			session = await stripe(env, "checkout/sessions", { ...form, "allowed_payment_method_types[0]": "card" });
		} catch (e2) {
			return payError(e2);
		}
	}
	return { url: session.url };
}

/** Zurueck von PayPal: abbuchen und freischalten. */
async function paypalReturn(env, url) {
	if (!paypalSet(env)) return html(NOT_READY.title, NOT_READY.text, 503);
	let r;
	try {
		r = await finishOrder(env, url.searchParams.get("token") || "", minPrice, hub);
	} catch (e) {
		console.error("PayPal: " + e.message);
		return html("Almost done", "We could not confirm the payment yet. Please reload this page in a moment. You are never charged twice.", 502);
	}
	if (r === "paid") return Response.redirect(url.origin + "/pay/done?ok=1", 303);
	if (r === "pending") return html("Payment is being checked", "PayPal is still checking your payment. Your purchase is unlocked by itself as soon as PayPal is done.");
	if (r === "declined") return html("Payment declined", "PayPal could not charge this payment method. Nothing was unlocked. Go back to the shop and try another one.", 402);
	return html("Payment not finished", "The payment was not confirmed at PayPal, so nothing was charged. You can start again in the shop.", 400);
}

async function webhook(request, env) {
	if (!env.STRIPE_WEBHOOK_SECRET) return new Response("not configured", { status: 503 });
	const body = await request.text();
	if (!(await verifyStripe(env.STRIPE_WEBHOOK_SECRET, request.headers.get("stripe-signature"), body))) {
		return new Response("bad signature", { status: 400 });
	}
	const ev = JSON.parse(body);
	if (ev.type === "checkout.session.completed" || ev.type === "checkout.session.async_payment_succeeded") {
		const s = ev.data.object;
		if (s.payment_status === "paid" && s.metadata && CATALOG[s.metadata.item]) {
			await hub(env, "/grant", { uid: s.metadata.uid, item: s.metadata.item, ref: "stripe:" + s.id, buyer: s.metadata.buyer || "", cents: Number.isInteger(s.amount_total) ? s.amount_total : null });
		}
	}
	return new Response("ok");
}

// ---------------------------------------------------------------- Discord

/** Anmeldung direkt bei Discord (ohne Code) - nur wenn der Besitzer auch CLIENT_ID und CLIENT_SECRET gesetzt hat. */
function oauthReady(env) {
	return !!(env.DISCORD_CLIENT_ID && env.DISCORD_CLIENT_SECRET);
}

async function discordLogin(env, url, request) {
	const de = /^de/i.test(request.headers.get("accept-language") || "");
	const t = url.searchParams.get("t") || "";
	const who = await hub(env, "/tokeninfo?t=" + encodeURIComponent(t));
	if (!who || !who.uid) return html("Link expired", "Click \"Get Discord role\" in the game again.", 403);
	if (!oauthReady(env)) {
		const c = await hub(env, "/discord/code", { uid: who.uid });
		return c && c.code ? codePage(html, c, who.name, de) : html("Discord is not set up yet", "The owner has not connected Discord yet.", 503);
	}
	const q = new URLSearchParams({ client_id: env.DISCORD_CLIENT_ID, response_type: "code", scope: "identify", redirect_uri: url.origin + "/discord/callback", state: t, prompt: "none" });
	return Response.redirect("https://discord.com/oauth2/authorize?" + q, 302);
}

async function discordCallback(env, url) {
	if (!oauthReady(env)) return html("Discord is not set up yet", "", 503);
	const code = url.searchParams.get("code") || "";
	const t = url.searchParams.get("state") || "";
	const who = await hub(env, "/tokeninfo?t=" + encodeURIComponent(t));
	if (!who || !who.uid || !code) return html("Link expired", "Click \"Get Discord role\" in the game again.", 403);
	const tok = await fetch("https://discord.com/api/oauth2/token", {
		method: "POST",
		headers: { "Content-Type": "application/x-www-form-urlencoded" },
		body: new URLSearchParams({ client_id: env.DISCORD_CLIENT_ID, client_secret: env.DISCORD_CLIENT_SECRET, grant_type: "authorization_code", code, redirect_uri: url.origin + "/discord/callback" }),
	}).then((r) => r.json()).catch(() => ({}));
	if (!tok.access_token) return html("Discord said no", "The link did not work. Try again in the game.", 400);
	const me = await fetch("https://discord.com/api/users/@me", { headers: { Authorization: "Bearer " + tok.access_token } }).then((r) => r.json()).catch(() => ({}));
	if (!me.id) return html("Discord said no", "Could not read your Discord account.", 400);
	await hub(env, "/discordlink", { uid: who.uid, id: me.id, name: me.global_name || me.username || "" });
	return html("Discord linked", "Your Minecraft account " + esc(who.name) + " is now linked with Discord (" + esc(me.username || me.id) + "). You can close this page.");
}

// ---------------------------------------------------------------- CurseForge

const CF_PATH = /^\/(mods\/search|games\/432|mods\/\d{1,9}|mods\/\d{1,9}\/files|mods\/\d{1,9}\/files\/\d{1,12}\/download-url)$/;

async function curseforge(request, env, url) {
	if (!env.CF_API_KEY) return Response.json({ error: "CurseForge is not set up on the server" }, { status: 503 });
	if (request.method !== "GET") return new Response("GET only", { status: 405 });
	const rest = url.pathname.slice(3); // nach "/cf"
	if (!CF_PATH.test(rest)) return new Response("not allowed", { status: 403 });
	const r = await fetch("https://api.curseforge.com/v1" + rest + url.search, {
		headers: { "x-api-key": env.CF_API_KEY, Accept: "application/json", "User-Agent": "JenoXx-Launcher-Proxy" },
	});
	return new Response(r.body, { status: r.status, headers: { "content-type": r.headers.get("content-type") || "application/json", "cache-control": "public, max-age=120" } });
}

const SKIN_TEXTURE = /^https?:\/\/textures\.minecraft\.net\/texture\/[0-9a-f]+$/;
const UA = { headers: { "User-Agent": "JenoXx-Shop" } };

async function json(url) {
	const r = await fetch(url, { ...UA, signal: AbortSignal.timeout(4000) });
	return r.ok ? r.json() : null;
}

async function image(url) {
	const r = await fetch(url, { ...UA, signal: AbortSignal.timeout(4000) });
	return r.ok && (r.headers.get("content-type") || "").startsWith("image/png") ? r : null;
}

/** Skin aus einem Mojang-Profil: { url, slim } oder null. */
function skinOf(profile) {
	const tex = profile && (profile.properties || []).find((x) => x.name === "textures");
	const skin = tex ? (JSON.parse(atob(tex.value)).textures || {}).SKIN : null;
	return skin && SKIN_TEXTURE.test(skin.url) ? { url: skin.url.replace("http://", "https://"), slim: !!(skin.metadata && skin.metadata.model === "slim") } : null;
}

/**
 * Skin-Bild zu einem Minecraft-Namen. Mojang selbst antwortet dem Cloudflare-Netz oft nicht; dann liefert playerdb.co dasselbe
 * Profil, sonst minotar.net das Bild. mc-heads.net kommt zuletzt: es schickt fuer manche Spieler einfach Steve.
 */
export async function playerSkin(name) {
	const mojang = async () => {
		const p = await json("https://api.mojang.com/users/profiles/minecraft/" + name);
		return p && p.id ? skinOf(await json("https://sessionserver.mojang.com/session/minecraft/profile/" + p.id)) : null;
	};
	let unknown = false;
	const playerdb = async () => {
		const r = await fetch("https://playerdb.co/api/player/minecraft/" + name, { ...UA, signal: AbortSignal.timeout(4000) });
		const j = await r.json();
		unknown = j.code === "minecraft.invalid_username"; // diesen Spieler gibt es nicht
		return skinOf((j.data || {}).player);
	};
	const reply = (r, slim) => {
		const h = { "content-type": "image/png", "cache-control": "public, max-age=300", "x-name": name };
		if (slim !== undefined) h["x-slim"] = slim ? "1" : "0";
		return new Response(r.body, { headers: h });
	};
	for (const find of [mojang, playerdb]) {
		try {
			const s = await find();
			const png = s && await image(s.url);
			if (png) return reply(png, s.slim);
		} catch (e) { /* naechste Quelle */ }
	}
	for (const url of unknown ? [] : ["https://minotar.net/skin/", "https://mc-heads.net/skin/"]) {
		try {
			const png = await image(url + name);
			if (png && png.headers.get("x-account-valid") !== "false") return reply(png);
		} catch (e) { /* naechste Quelle */ }
	}
	return new Response("unknown", { status: 404 });
}

/** Wege des Workers fuer den Shop. null = nicht zustaendig. */
export async function shopRoute(request, env, url, path) {
	if (path === "/pay/checkout") return checkout(request, env, url);
	if (path === "/shop/catalog") {
		const pay = await payMethods(env, url.origin), help = await donate(env).catch(() => ({}));
		return Response.json({
			discount: PLUS_DISCOUNT,
			shop: payReady(env) && !(pay && ["key", "setup", "due", "review", "blocked"].includes(pay.account)), // sonst "wird gerade eingerichtet"
			pay,
			kofi: help.kofi || "", // Guthaben ueber Ko-fi, src/kofi.js
			donate: help.url || "", // freiwillige Spende, hat nichts mit Kaeufen zu tun
			prices: Object.fromEntries(Object.entries(CATALOG).map(([k, v]) => [k, v.price])),
			names: Object.fromEntries(Object.entries(CATALOG).map(([k, v]) => [k, v.name])),
			sets: Object.fromEntries(Object.entries(CATALOG).filter(([k, v]) => v.items).map(([k, v]) => [k, v.items])),
		}, { headers: { "cache-control": "public, max-age=60" } });
	}
	if (path === "/shop/skin") {
		// Skin eines Minecraft-Namens fuer die 3D-Vorschau im Shop (ueber Mojang, nur textures.minecraft.net)
		const name = (url.searchParams.get("name") || "").trim();
		if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) return new Response("bad name", { status: 400 });
		return playerSkin(name);
	}
	if (path === "/shop/player") {
		const name = (url.searchParams.get("name") || "").trim();
		if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) return Response.json({ error: "bad name" }, { status: 400 });
		const info = await hub(env, "/shopinfo?name=" + encodeURIComponent(name));
		return Response.json(info || { plus: false, items: [], free: [] });
	}
	if (path === "/pay/kofi") return request.method === "POST" ? kofiHook(request, env) : new Response("JenoXx: this address is for Ko-fi.");
	if (path === "/pay/webhook" && request.method === "POST") return webhook(request, env);
	if (path === "/pay/paypal") return paypalReturn(env, url);
	if (path === "/pay/paypal/hook" && request.method === "POST") return paypalSet(env) ? paypalHook(request, env, minPrice, hub) : new Response("not configured", { status: 503 });
	if (path === "/pay/done") {
		return url.searchParams.get("ok") === "1"
			? html("Thank you!", "Your purchase is being unlocked - it shows up in the game within a few seconds. With JenoXx+ you also get the role on our Discord by itself: just keep Discord open while you play.")
			: html("Payment cancelled", "Nothing was charged. You can close this page.");
	}
	if (path === "/discord/login") return discordLogin(env, url, request);
	if (path === "/discord/callback") return discordCallback(env, url);
	const bot = await discordRoute(request, env, url, path, html, hub);
	if (bot) return bot;
	if (path === "/cf" || path.startsWith("/cf/")) return curseforge(request, env, url);
	return null;
}

export { DAY };
