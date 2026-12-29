// Test des Discord-Bots mit einem nachgebauten Discord (Port 8899), siehe README.txt.  node test/discord.mjs ws://127.0.0.1:8787
import http from "node:http";
import { generateKeyPairSync, sign } from "node:crypto";

const BASE = process.argv[2] || "ws://127.0.0.1:8787", HTTP = BASE.replace("ws", "http");
let failed = 0;
const ok = (c, m) => { console.log((c ? "  ok   " : "  FAIL ") + m); if (!c) failed++; };
const b64 = (s) => Buffer.from(s).toString("base64");
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

// ---------- Discord ----------
const { publicKey, privateKey } = generateKeyPairSync("ed25519");
const pub = publicKey.export({ format: "der", type: "spki" }).subarray(-32).toString("hex");
const D = { url: null, guilds: [], roles: [{ id: "g1", name: "@everyone", position: 0, permissions: "0" }, { id: "r-bot", name: "JenoXx", position: 5, permissions: "268435457", managed: true }],
	members: { bot1: ["r-bot"], alice: [], bob: [] }, commands: null, down: false, ping: [], log: [] };
async function interact(body, opt = {}) {
	const raw = JSON.stringify(body), ts = String(Math.floor(Date.now() / 1000) - (opt.old || 0));
	const sig = opt.bad ? "00".repeat(64) : sign(null, Buffer.from(ts + raw), privateKey).toString("hex");
	const r = await fetch(HTTP + "/discord/interactions", { method: "POST", headers: { "x-signature-ed25519": sig, "x-signature-timestamp": ts, "content-type": "application/json" }, body: raw });
	return { status: r.status, body: await r.json().catch(() => null) };
}
const cmd = async (user, name, value, locale = "de", guild = "g1") => (await interact({ type: 2, guild_id: guild, locale, member: { user: { id: user, username: user } }, data: { name, options: value ? [{ name: "code", value }] : [] } })).body.data.content;
http.createServer(async (q, s) => {
	let raw = ""; for await (const c of q) raw += c;
	const b = raw ? JSON.parse(raw) : null, r = q.method + " " + q.url;
	const out = (st, v) => { s.writeHead(st, { "content-type": "application/json" }); s.end(st === 204 ? undefined : JSON.stringify(v)); };
	D.log.push(r);
	if (q.headers.authorization !== "Bot test") return out(401, {});
	if (D.down) return out(429, { retry_after: 5 });
	const app = { id: "bot1", owner: { id: "chef" }, verify_key: pub, interactions_endpoint_url: D.url };
	if (r === "GET /applications/@me") return out(200, app);
	if (r === "PATCH /applications/@me") { // wie das echte Discord: Adresse sofort pruefen, auch mit falscher Unterschrift
		D.ping = [(await interact({ type: 1 })), (await interact({ type: 1 }, { bad: true }))];
		if (D.ping[0].body?.type !== 1 || D.ping[1].status !== 401) return out(400, {});
		D.url = b.interactions_endpoint_url; return out(200, app);
	}
	if (r === "GET /users/@me") return out(200, { id: "bot1" });
	if (r === "GET /users/@me/guilds") return out(200, D.guilds);
	if (r === "GET /guilds/g1") return out(200, { id: "g1", system_channel_id: "c1", owner_id: "chef" });
	if (r === "GET /guilds/g2") return out(200, { id: "g2", owner_id: "fremd" });
	if (r === "GET /guilds/g1/roles") return out(200, D.roles);
	if (r === "POST /guilds/g1/roles") { const n = { id: "r-plus", position: 1, permissions: "0", ...b }; D.roles.push(n); return out(200, n); }
	if (r === "GET /guilds/g1/members/bot1") return out(200, { roles: D.members.bot1 });
	if (r === "PUT /applications/bot1/guilds/g1/commands") { D.commands = b; return out(200, b); }
	if (r === "POST /channels/c1/invites") return out(200, { code: "abc" });
	const m = /^(PUT|DELETE) \/guilds\/g1\/members\/(\w+)\/roles\/([\w-]+)$/.exec(r);
	if (m) {
		if (!D.members[m[2]]) return out(404, { code: 10007 });
		D.members[m[2]] = D.members[m[2]].filter((x) => x !== m[3]); if (m[1] === "PUT") D.members[m[2]].push(m[3]);
		return out(204);
	}
	out(404, {});
}).listen(8899, "127.0.0.1");
const has = async (u, want = true) => { for (let i = 0; i < 20; i++) { if ((D.members[u] || []).includes("r-plus") === want) return true; await sleep(100); } return false; };

// ---------- Spieler ----------
class P {
	constructor(name) { this.name = name; this.inbox = []; }
	async open() {
		this.ws = new WebSocket(BASE + "/friends");
		this.ws.onmessage = (e) => { const p = String(e.data).split("\t"); this.inbox.push(p); if (p[0] === "CHALLENGE") this.send("AUTH_OFFLINE"); };
		await new Promise((r, j) => { this.ws.onopen = r; this.ws.onerror = () => j(new Error("Server nicht erreichbar")); });
		this.send("HELLO", this.name, "00000000-0000-0000-0000-000000000000", "2"); await this.wait((p) => p[0] === "WELCOME"); return this;
	}
	send(...a) { this.ws.send(a.join("\t")); }
	async wait(f, ms = 4000) { for (const end = Date.now() + ms; Date.now() < end; await sleep(20)) { const i = this.inbox.findIndex(f); if (i >= 0) return this.inbox.splice(i, 1)[0]; } return null; }
	async perks() { this.inbox = this.inbox.filter((p) => p[0] !== "PERKS"); this.send("PERKS"); const p = await this.wait((q) => q[0] === "PERKS"); return p && JSON.parse(p[1]); }
	/** Klick auf "Link Discord": Seite mit Code oeffnen. */
	async page(lang = "de") { this.send("TOKEN", "discord"); const t = await this.wait((p) => p[0] === "TOKEN"); const r = await fetch(HTTP + "/discord/login?t=" + t[2], { headers: { "accept-language": lang } }); return r.text(); }
	async code() { return (/\/link ([A-Z0-9-]{9})/.exec(await this.page()) || [])[1]; }
}
const setup = async () => { await sleep(5100); return (await (await fetch(HTTP + "/discord/setup?json")).json()).state; };

const id = Math.floor(Math.random() * 9000 + 1000), o = await new P("PlusOwner").open(), a = await new P("Alice" + id).open(), z = await new P("Zweit" + id).open();
await sleep(500);
ok((await a.perks())?.discordReady === false, "vor dem Einrichten: Knopf aus");
ok((await (await fetch(HTTP + "/discord/setup?json")).json()).state === "invite", "ohne Discord-Server: Bot will eingeladen werden");
ok(D.url === HTTP + "/discord/interactions" && D.ping[1].status === 401, "Adresse fuer Befehle selbst eingetragen, falsche Unterschrift abgelehnt");
ok((await (await fetch(HTTP + "/discord/setup")).text()).includes("client_id=bot1&scope=bot+applications.commands"), "Seite zeigt den Knopf zum Hinzufuegen");
D.guilds = [{ id: "g2", name: "Fremd" }, { id: "g1", name: "JenoXx <b>" }];
ok(await setup() === "ready", "auf dem Server: fertig, fremder Server wird nicht genommen");
ok(D.roles.some((r) => r.name === "JenoXx+" && r.permissions === "0") && D.commands.length === 3, "Rolle ohne Rechte angelegt, 3 Befehle");
ok((await a.wait((p) => p[0] === "PERKS" && JSON.parse(p[1]).discordReady)) !== null, "Knopf im Spiel wird sofort aktiv");
const html = await (await fetch(HTTP + "/discord/setup")).text();
ok(html.includes("Der Bot ist fertig") && !html.includes("JenoXx <b>"), "Seite: fertig, Name sicher angezeigt");
// verbinden ohne JenoXx+, dann kaufen
ok(/stimmt nicht/.test(await cmd("alice", "link", "FALS-CHER")), "falscher Code abgelehnt");
const pg = await a.page(), c1 = (/\/link ([A-Z0-9-]{9})/.exec(pg) || [])[1];
ok(!!c1 && pg.includes("https://discord.gg/abc"), "Seite mit Code und Einladung");
ok(/nur auf dem JenoXx-Discord/.test(await cmd("alice", "link", c1, "de", "g2")), "fremder Discord-Server: geht nicht");
ok(/Verbunden mit Minecraft: \*\*Alice/.test(await cmd("alice", "link", c1.toLowerCase())) && !D.members.alice.length, "verbunden, ohne JenoXx+ keine Rolle");
ok(/stimmt nicht/.test(await cmd("bob", "link", c1)), "Code geht nur einmal");
ok((await a.perks()).discord === "alice", "Spiel zeigt das Discord-Konto");
o.send("ADMIN", "PLUS", a.name, "31");
ok(await has("alice"), "JenoXx+ bekommen: Rolle da");
ok(/JenoXx\+ bis <t:\d+:D>/.test(await cmd("alice", "jenoxxplus")), "/jenoxxplus zeigt bis wann");
ok(/until <t:/.test(await cmd("alice", "jenoxxplus", "", "en-US")), "Englisch, wenn Discord auf Englisch ist");
D.members.alice = [];
ok(/Du hast die Rolle/.test(await cmd("alice", "jenoxxplus")) && await has("alice"), "Rolle verloren: /jenoxxplus holt sie zurueck");
o.send("ADMIN", "PLUS", a.name, "0");
ok(await has("alice", false), "JenoXx+ vorbei: Rolle weg");
// zwei Minecraft-Konten, ein Discord
o.send("ADMIN", "PLUS", a.name, "31"); o.send("ADMIN", "PLUS", z.name, "-1"); await sleep(300);
await cmd("alice", "link", await z.code()); await has("alice");
o.send("ADMIN", "PLUS", a.name, "0"); await sleep(500);
ok(await has("alice"), "zweites Konto hat noch JenoXx+: Rolle bleibt");
// anderes Discord-Konto
await cmd("bob", "link", await z.code());
ok(await has("bob") && await has("alice", false), "neu verbunden: altes Discord-Konto verliert die Rolle");
ok(/Getrennt/.test(await cmd("bob", "unlink")) && await has("bob", false) && (await z.perks()).discord === "", "/unlink trennt");
// noch nicht auf dem Discord, Discord bremst
ok(/von selbst/.test(await cmd("carl", "link", await z.code())), "noch kein Mitglied: Rolle kommt spaeter");
D.members.carl = [];
ok(/Du hast die Rolle/.test(await cmd("carl", "jenoxxplus")) && await has("carl"), "danach Mitglied: Rolle da");
D.down = true; o.send("ADMIN", "PLUS", z.name, "0"); await sleep(400); D.down = false;
ok(D.members.carl.length === 1 && (await z.perks()).plus === false, "Discord bremst: JenoXx+ im Spiel stimmt trotzdem, Rolle wird nachgeholt");
// Von selbst ueber die Discord-App: Kauf oder Geschenk -> Client meldet das Konto -> Rolle
const n = await new P("Neu" + id).open(), idN = "123456789012345678", idM = "223456789012345678"; D.members[idN] = []; D.members[idM] = [];
n.send("DISCORD", idN, b64("Neuer"), "0"); await sleep(400);
ok(!(await n.perks()).discord && !D.members[idN].length, "ohne JenoXx+: Discord-Konto wird nicht gespeichert");
o.send("ADMIN", "PLUS", n.name, "31");
const pn = await n.wait((p) => p[0] === "PERKS" && JSON.parse(p[1]).plus), jn = pn && JSON.parse(pn[1]);
ok(jn && jn.discordApp === "bot1" && !jn.discord && !jn.discordOff, "Client erfaehrt vom Geschenk und fragt die Discord-App");
await sleep(2700); n.send("DISCORD", idN, b64("Neuer"), "0");
ok(await has(idN) && (await n.perks()).discord === "Neuer", "Rolle ohne Verbinden bekommen");
await sleep(3000); n.send("DISCORD", idM, b64("Zweites"), "0"); await sleep(400);
ok(await has(idN) && !D.members[idM].length, "anderes Konto ersetzt es nicht von selbst");
await sleep(3000); n.send("DISCORD", idM, b64("Zweites"), "1");
ok(await has(idM) && await has(idN, false), "mit Klick auf den Knopf: Konto gewechselt");
await cmd(idM, "unlink"); await sleep(3000); n.send("DISCORD", idM, b64("Zweites"), "0"); await sleep(400);
ok(!D.members[idM].length && (await n.perks()).discordOff, "nach /unlink nicht von selbst wieder verbunden");
await sleep(3000); n.send("DISCORD", "abc/../x", b64("x"), "1"); await sleep(300);
ok(!(await n.perks()).discord, "unsinnige ID abgelehnt");
delete D.members[idN]; await sleep(3000); n.send("DISCORD", idN, b64("Neuer"), "1");
const nt = await n.wait((p) => p[0] === "NOTICE" && Buffer.from(p[1], "base64").toString().includes("Join our Discord"));
ok(nt && Buffer.from(nt[1], "base64").toString().includes("https://discord.gg/abc"), "noch nicht auf dem Discord: Hinweis mit Einladung");
// Shop auf der Website
const { spawn } = await import("node:child_process");
const web = await new Promise((r) => { let t = ""; const c = spawn(process.execPath, [new URL("web.mjs", import.meta.url).pathname.replace(/^\/(\w:)/, "$1"), HTTP]); c.stdout.on("data", (d) => t += d); c.on("close", (k) => r({ k, t })); });
ok(web.k === 0 && web.t.includes("ok Discord verbinden: Code"), "Shop: Anmeldung und Code");
// Sicherheit
ok((await interact({ type: 1 }, { bad: true })).status === 401 && (await interact({ type: 1 }, { old: 3600 })).status === 401, "falsche und alte Unterschriften abgelehnt");
D.members.bot1 = [];
console.log(failed ? failed + " FAILED" : "all ok");
process.exit(failed ? 1 : 0);
