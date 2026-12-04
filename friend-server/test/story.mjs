// Test: MCStory (Hochladen, Liste, Likes, Kommentare, Loeschen, Browser-Seite) und Geschenk mit eigener Dauer.
// npx wrangler dev --var ALLOW_OFFLINE:1 --var OWNER:StoryOwner   dann: node test/story.mjs
const BASE = process.argv[2] || "ws://127.0.0.1:8787";
const HTTP = BASE.replace(/^ws/, "http");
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
	async token() { this.send("TOKEN", "story"); const p = await this.wait((x) => x[0] === "TOKEN"); return p && p[2]; }
	close() { this.ws.close(); }
}
const dec = (p) => (p ? Buffer.from(p[1] || "", "base64").toString() : "");
const api = async (path, tok, opts = {}) => {
	const r = await fetch(HTTP + path, { ...opts, headers: { ...(opts.headers || {}), ...(tok ? { "x-jx-token": tok } : {}) } });
	const ct = r.headers.get("content-type") || "";
	return { status: r.status, body: ct.includes("json") ? await r.json() : await r.text(), ct };
};
const a = new Player("StoryA" + (Date.now() % 1000)), b = new Player("StoryB" + (Date.now() % 1000)), o = new Player("StoryOwner");
await a.connect(); await b.connect(); await o.connect();
const ta = await a.token(), tb = await b.token(), to = await o.token();
ok(!!ta && !!tb && !!to, "Tokens fuer story");
const jpeg = new Uint8Array(400); jpeg[0] = 0xff; jpeg[1] = 0xd8; jpeg[399] = 0xd9;
let r = await api("/story/upload", null, { method: "POST", body: jpeg });
ok(r.status === 401, "ohne Anmeldung kein Upload");
r = await api("/story/upload", ta, { method: "POST", body: new Uint8Array(400) });
ok(r.status === 415, "nur JPEG");
r = await api("/story/upload", ta, { method: "POST", body: jpeg, headers: { "x-jx-caption": encodeURIComponent("Mein Haus <b>") } });
ok(r.status === 200 && r.body.id > 0, "Upload ok");
const id = r.body.id;
r = await api("/story/img/" + id);
ok(r.status === 200 && r.ct === "image/jpeg", "Bild abrufbar");
r = await api("/story/vote/" + id + "/1", tb, { method: "POST" });
ok(r.body.likes === 1 && r.body.my === 1, "Like");
r = await api("/story/vote/" + id + "/-1", tb, { method: "POST" });
ok(r.body.likes === 0 && r.body.dislikes === 1, "Like -> Dislike");
r = await api("/story/comment/" + id, tb, { method: "POST", body: "Sieht cool aus <script>" });
ok(r.body.comments === 1, "Kommentar");
r = await api("/story/list", tb);
const s = r.body.stories.find((x) => x.id === id);
ok(s && s.name === a.name && s.caption === "Mein Haus <b>" && s.dislikes === 1 && s.my === -1 && !s.mine, "Liste aus Sicht von B");
r = await api("/story/view/" + id);
ok(r.status === 200 && r.body.includes("Sieht cool aus &lt;script&gt;") && !r.body.includes("<script>") && r.body.includes("Mein Haus &lt;b&gt;"), "Browser-Seite escaped");
r = await api("/story/delete/" + id, tb, { method: "POST" });
ok(r.status === 403, "fremde Story nicht loeschbar");
r = await api("/story/delete/" + id, to, { method: "POST" });
ok(r.status === 200, "Besitzer darf loeschen");
r = await api("/story/img/" + id);
ok(r.status === 404, "weg");
// Geschenk mit eigener Dauer (3 Stunden)
o.send("ADMIN", "PLUS", b.name, String(3 / 24));
const n = dec(await b.wait((p) => p[0] === "NOTICE" && dec(p).includes("JenoXx+")));
ok(n.includes("for 3 hours"), "Geschenk 3 Stunden (" + n + ")");
o.send("ADMIN", "PLUS", b.name, String(5 * 365));
const n2 = dec(await b.wait((p) => p[0] === "NOTICE" && dec(p).includes("JenoXx+")));
ok(n2.includes("for 5 years"), "Geschenk 5 Jahre (" + n2 + ")");
a.close(); b.close(); o.close();
console.log(failed ? failed + " FEHLER" : "alles ok");
process.exit(failed ? 1 : 0);
