// Test: JenoXx+, Besitzer-Befehle, Namens-Stil, Skin-Sync, bezahlte Cosmetics.
// npx wrangler dev --var ALLOW_OFFLINE:1 --var OWNER:PlusOwner   dann: node test/plus.mjs
const BASE = process.argv[2] || "ws://127.0.0.1:8787";
let failed = 0;
const ok = (cond, msg) => { console.log((cond ? "  ok   " : "  FAIL ") + msg); if (!cond) failed++; };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
class Player {
	constructor(name) { this.name = name; this.inbox = []; }
	async connect() {
		this.ws = new WebSocket(BASE + "/friends");
		this.ws.onmessage = (e) => { const p = String(e.data).split("\t"); this.inbox.push(p); if (p[0] === "CHALLENGE") this.send("AUTH_OFFLINE"); };
		await new Promise((r, j) => { this.ws.onopen = r; this.ws.onerror = j; });
		this.send("HELLO", this.name, "00000000-0000-0000-0000-000000000000", "2");
		await this.wait((p) => p[0] === "WELCOME");
	}
	send(...p) { this.ws.send(p.join("\t")); }
	async wait(pred, ms = 3000) { const t = Date.now(); while (Date.now() - t < ms) { const i = this.inbox.findIndex(pred); if (i >= 0) return this.inbox.splice(i, 1)[0]; await sleep(20); } return null; }
	async perks() { this.inbox = this.inbox.filter((p) => p[0] !== "PERKS"); this.send("PERKS"); const p = await this.wait((x) => x[0] === "PERKS"); return p ? JSON.parse(p[1]) : null; }
	close() { this.ws.close(); }
}
const b64 = (s) => Buffer.from(s).toString("base64url");
const o = new Player("PlusOwner"), u = new Player("PlusUser" + (Date.now() % 10000)), v = new Player("PlusView");
await o.connect(); await u.connect(); await v.connect();
const po = await o.perks();
ok(po && po.owner && po.plus, "Besitzer hat JXC+ und Admin");
let pu = await u.perks();
ok(pu && !pu.plus && !pu.owner && pu.maxFriends === 100 && pu.maxGroups === 10 && pu.discount === 0, "normaler Spieler: kein JenoXx+, 100 Freunde, 10 Gruppen");
ok(pu && pu.prices && pu.prices.plus_month === 599 && pu.prices["set:celestial"] === 950, "Preise kommen mit");
// Nicht-Besitzer darf nichts vergeben
u.send("ADMIN", "PLUS", u.name, "30");
ok(!!(await u.wait((p) => p[0] === "ERROR")), "ADMIN nur fuer den Besitzer");
// Bezahltes Cosmetic wird gefiltert
u.send("COS", "wings:celestial_wings,hat:crown,minime:minime_head@notch");
await sleep(200);
v.send("WHO", u.name);
const c1 = await v.wait((p) => p[0] === "JXCOS");
ok(c1 && c1[1] === u.name + "=hat:crown,minime:minime_head@notch", "bezahltes Cosmetic ohne Kauf entfernt, Mini Me @ bleibt (" + (c1 && c1[1]) + ")");
// Besitzer vergibt JXC+ und ein Set
o.send("ADMIN", "PLUS", u.name, "30");
await o.wait((p) => p[0] === "NOTICE");
o.send("ADMIN", "ITEM", u.name, "celestial");
await o.wait((p) => p[0] === "NOTICE");
pu = await u.perks();
ok(pu && pu.plus && pu.until > Date.now() + 29 * 864e5 && pu.maxFriends === -1 && pu.maxGroups === 75 && pu.discount === 15, "JenoXx+ fuer 30 Tage: unbegrenzte Freunde, 75 Gruppen, 15 % Rabatt");
ok(pu && pu.items.includes("celestial_wings") && pu.items.includes("moon_pet"), "Set freigeschaltet (" + (pu && pu.items) + ")");
u.send("COS", "wings:celestial_wings,hat:crown");
u.send("STYLE", b64(JSON.stringify({ fx: ["wave", "aurora", "glow", "spin", "fire", "hack"], nc: 2, n1: 16711680, n2: 255, na: 1, im: 2, i1: 65280, i2: 99999999, ia: 0, l2: "x" })));
await u.wait((p) => p[0] === "PERKS");
u.send("MUSIC", b64(JSON.stringify({ t: "Blinding Lights", a: "The Weeknd" })));
u.send("SKIN", "https://textures.minecraft.net/texture/" + "ab".repeat(32), "1");
await sleep(200);
v.inbox = [];
v.send("WHO", u.name);
const c2 = await v.wait((p) => p[0] === "JXCOS");
ok(c2 && c2[1] === u.name + "=wings:celestial_wings,hat:crown", "nach Kauf: Cosmetic sichtbar");
const ex = await v.wait((p) => p[0] === "JXEXTRA");
const e = ex ? JSON.parse(ex[1])[u.name] : null;
ok(e && e.p === 1 && e.s && e.s.fx.join() === "wave,aurora,glow,spin" && e.s.l2 === undefined, "Stil: max 4 bekannte Effekte, keine 2. Zeile");
ok(e && e.s.nc === 2 && e.s.n1 === 16711680 && e.s.n2 === 255 && e.s.na === 1, "Stil: eigener Namens-Verlauf");
ok(e && e.s.im === undefined && e.s.i1 === undefined, "Stil: eigene Stern-Farben gibt es nicht mehr");
// Rollen: nur der Besitzer vergibt sie, sie aendern nur die Farbe des Sterns
ok(po.role === "owner" && pu.role === "" && !e.r, "Besitzer hat die Rolle owner, andere keine");
u.inbox = []; u.send("ADMIN", "ROLE", u.name, "vip");
ok(!!(await u.wait((p) => p[0] === "ERROR")) && (await u.perks()).role === "", "Rolle: Spieler koennen sich keine geben");
o.inbox = []; o.send("ADMIN", "ROLE", v.name, "special");
let rl = await o.wait((p) => p[0] === "ROLES");
ok(rl && JSON.parse(rl[1]).some((x) => x.n === v.name && x.r === "special"), "Rolle ohne JenoXx+ vergeben, Liste kommt zurueck");
u.inbox = []; u.send("WHO", v.name); await u.wait((p) => p[0] === "JXUSERS");
let xr = JSON.parse((await u.wait((p) => p[0] === "JXEXTRA"))[1])[v.name];
ok(xr && xr.r === "special" && !xr.p, "andere sehen die Rolle auch ohne JenoXx+");
for (const r of ["dev", "vip", "friend", "tester"]) { o.send("ADMIN", "ROLE", v.name, r); await sleep(80); ok((await v.perks()).role === r, "Rolle wechseln: " + r); }
o.inbox = []; o.send("ADMIN", "ROLE", v.name, "owner"); o.send("ADMIN", "ROLE", o.name, "admin"); o.send("ADMIN", "ROLE", "x y", "vip"); o.send("ADMIN", "ROLE", v.name, "white"); await sleep(200);
ok(o.inbox.filter((p) => p[0] === "ERROR").length === 4 && (await v.perks()).role === "tester" && (await o.perks()).role === "owner", "Rolle: owner und white nicht vergebbar, falscher Stern und Name abgelehnt");
// Der Besitzer sucht sich seinen Stern aus, bleibt aber Besitzer und steht nicht in der Liste
for (const r of ["friend", "white", "plus"]) { o.send("ADMIN", "ROLE", o.name, r); await sleep(80); const p = await o.perks(); ok(p.role === r && p.owner, "Eigener Stern: " + r); }
v.inbox = []; v.send("WHO", o.name); await v.wait((p) => p[0] === "JXUSERS");
ok((JSON.parse((await v.wait((p) => p[0] === "JXEXTRA"))[1])[o.name] || {}).r === "plus", "andere sehen den eigenen Stern des Besitzers");
o.inbox = []; o.send("ADMIN", "ROLES"); const ol = await o.wait((p) => p[0] === "ROLES");
ok(ol && !JSON.parse(ol[1]).some((x) => x.n === o.name), "Besitzer steht nicht in der Liste");
o.send("ADMIN", "ROLE", o.name, "none"); await sleep(80); ok((await o.perks()).role === "owner", "Eigener Stern zurueckgesetzt");
o.inbox = []; o.send("ADMIN", "ROLE", v.name, "none"); rl = await o.wait((p) => p[0] === "ROLES");
ok(rl && !JSON.parse(rl[1]).some((x) => x.n === v.name) && (await v.perks()).role === "", "Rolle entfernt");
ok(e && e.m && e.m.t === "Blinding Lights", "Musik sichtbar");
ok(e && e.k && e.k.slim === true, "Skin-Sync");
// fremde Skin-URLs werden ignoriert
u.send("SKIN", "https://evil.example/x.png", "0");
await sleep(150);
v.send("WHO", u.name);
await v.wait((p) => p[0] === "JXCOS");
const ex2 = await v.wait((p) => p[0] === "JXEXTRA");
ok(ex2 && !(JSON.parse(ex2[1])[u.name] || {}).k, "fremde Skin-Adresse abgelehnt");
// Freigabe fuer alle
o.send("ADMIN", "FREE", "fairy_wings");
const pf = await u.wait((p) => p[0] === "PERKS" && JSON.parse(p[1]).free.includes("fairy_wings"));
ok(!!pf, "FREE: fuer alle freigegeben");
o.send("ADMIN", "UNFREE", "fairy_wings");
await sleep(200);
// Bezahlte Emotes: ohne Kauf sieht sie niemand, nach dem Verschenken schon
v.send("WHO", u.name); await sleep(150); v.inbox = [];
u.send("EMOTE", "guitar_solo");
ok(!(await v.wait((p) => p[0] === "EMOTE", 500)), "bezahltes Emote ohne Kauf wird nicht gezeigt");
u.send("EMOTE", "wave");
ok(((await v.wait((p) => p[0] === "EMOTE")) || [])[2] === "wave", "Gratis-Emote geht weiter");
o.send("ADMIN", "ITEM", u.name, "emote_guitar_solo");
const pe = await u.wait((p) => p[0] === "PERKS" && JSON.parse(p[1]).items.includes("emote_guitar_solo"));
ok(pe && JSON.parse(pe[1]).prices["emote:guitar_solo"] === 299, "Emote verschenkt, Preis 2,99");
u.send("EMOTE", "guitar_solo");
ok(((await v.wait((p) => p[0] === "EMOTE")) || [])[2] === "guitar_solo", "gekauftes Emote ist sichtbar");
// Bank: hinstellen kostet, dazusetzen ist frei
v.inbox = [];
u.send("EMOTE", "bench_12");
ok(!(await v.wait((p) => p[0] === "EMOTE", 500)), "Bank ohne Kauf wird nicht gezeigt");
u.send("EMOTE", "seat_1");
ok(((await v.wait((p) => p[0] === "EMOTE")) || [])[2] === "seat_1", "auf eine Bank setzen ist gratis");
o.send("ADMIN", "ITEM", u.name, "emote_bench");
await u.wait((p) => p[0] === "PERKS" && JSON.parse(p[1]).items.includes("emote_bench"));
u.send("EMOTE", "bench_12");
ok(((await v.wait((p) => p[0] === "EMOTE")) || [])[2] === "bench_12", "gekaufte Bank ist mit Richtung sichtbar");
// Weihnachts-Set: einzeln gesperrt, nach dem Set alles frei
u.send("COS", "hat:santa_hat,neck:scarf"); await sleep(150); v.inbox = []; v.send("WHO", u.name);
ok(((await v.wait((p) => p[0] === "JXCOS")) || [])[1] === u.name + "=neck:scarf", "Santa Hat ohne Kauf entfernt, Schal gratis");
o.send("ADMIN", "ITEM", u.name, "christmas");
ok(!!(await u.wait((p) => p[0] === "PERKS" && ["santa_hat", "santa_cape", "fir_wings", "candy_cane", "jingle_bell", "santa_boots", "christmas_lights", "reindeer"].every((i) => JSON.parse(p[1]).items.includes(i)))), "Christmas Set schaltet alle 8 Teile frei");
o.send("ADMIN", "ITEM", u.name, "space");
ok(!!(await u.wait((p) => p[0] === "PERKS" && ["aurora_wings", "aurora_cape", "astro_helmet", "rocket_boots", "solar_system", "planet_pet"].every((i) => JSON.parse(p[1]).items.includes(i)))), "Space Set schaltet alle 6 Teile frei");
u.send("COS", "pet:planet_pet@s,pet2:corgi@w"); await sleep(150); v.inbox = []; v.send("WHO", u.name);
ok((((await v.wait((p) => p[0] === "JXCOS")) || [])[1] || "").includes("pet:planet_pet@s"), "Haustier mit Position kommt an");
// Geschenke: Meldung bleibt liegen, bis das Spiel sie gezeigt hat; der Besitzer sieht, was ein Spieler hat
const un = (s) => JSON.parse(Buffer.from(s, "base64").toString("utf8"));
u.inbox = []; o.inbox = []; o.send("ADMIN", "ITEM", u.name, "angel");
let gi = await u.wait((p) => p[0] === "GIFT");
ok(gi && un(gi[1]).some((g) => g.item === "set:angel" && g.text === "Angel Set" && g.src === "JenoXx"), "Geschenk kommt mit Bild-Schluessel an");
let pl = await o.wait((p) => p[0] === "PLAYER");
ok(pl && un(pl[1]).n === u.name && un(pl[1]).on && ["seraph_wings", "heaven_cape", "seraph_halo", "winged_sandals", "feather_fall", "cloud_lamb"].every((i) => un(pl[1]).items.includes(i)), "Besitzer sieht den neuen Stand");
u.inbox = []; u.send("GIFTS"); gi = await u.wait((p) => p[0] === "GIFT");
ok(gi && un(gi[1]).some((g) => g.item === "set:angel"), "ohne Bestaetigung kommt es noch einmal");
u.send("GIFTSEEN", String(Math.max(...un(gi[1]).map((g) => g.id)))); await sleep(100); u.inbox = []; u.send("GIFTS");
ok(!(await u.wait((p) => p[0] === "GIFT", 500)), "bestaetigte Geschenke sind weg");
o.inbox = []; o.send("ADMIN", "PLUS", "NeverSeen_1", "31"); pl = await o.wait((p) => p[0] === "PLAYER");
ok(pl && !un(pl[1]).known && un(pl[1]).plus && un(pl[1]).waiting === 1, "Geschenk wartet auf neuen Spieler");
v.inbox = []; v.send("ADMIN", "PLAYER", u.name); ok(!(await v.wait((p) => p[0] === "PLAYER", 500)), "PLAYER nur fuer den Besitzer");
o.inbox = [];
// JXC+ entfernen
o.send("ADMIN", "PLUS", u.name, "0");
await o.wait((p) => p[0] === "NOTICE");
pu = await u.perks();
ok(pu && !pu.plus, "JXC+ entfernt");
// Token fuer Kauf
u.send("TOKEN", "buy");
const tk = await u.wait((p) => p[0] === "TOKEN");
ok(tk && tk[1] === "buy" && /^[a-f0-9]{32}$/.test(tk[2]), "Kauf-Token");
const http = BASE.replace("ws", "http");
const r = await fetch(http + "/pay/checkout?t=" + tk[2] + "&item=plus_month", { redirect: "manual" });
ok(r.status === 503, "ohne Stripe-Schluessel: freundliche Meldung (" + r.status + ")");
const cf = await fetch(http + "/cf/mods/search?gameId=432");
ok(cf.status === 503, "CurseForge-Proxy ohne Schluessel: 503");
o.close(); u.close(); v.close();
console.log(failed ? failed + " FAILED" : "all ok");
process.exit(failed ? 1 : 0);
