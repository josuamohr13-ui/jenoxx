// Test: JenoXx-Spieler in der Naehe (WHO), Cosmetics (COS/JXCOS) und Emotes (EMOTE).
// Gegen einen lokal laufenden Worker: npx wrangler dev --var ALLOW_OFFLINE:1   dann: node test/cosmetics.mjs
const BASE = process.argv[2] || "ws://127.0.0.1:8787";
let failed = 0;
const ok = (cond, msg) => { console.log((cond ? "  ok   " : "  FAIL ") + msg); if (!cond) failed++; };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

class Player {
	constructor(name) { this.name = name; this.inbox = []; }
	async connect() {
		this.ws = new WebSocket(BASE + "/friends");
		this.ws.onmessage = (e) => {
			const p = String(e.data).split("\t");
			this.inbox.push(p);
			if (p[0] === "CHALLENGE") this.send("AUTH_OFFLINE");
		};
		await new Promise((r, j) => { this.ws.onopen = r; this.ws.onerror = j; });
		this.send("HELLO", this.name, "00000000-0000-0000-0000-000000000000", "2");
		await this.wait((p) => p[0] === "WELCOME");
	}
	send(...p) { this.ws.send(p.join("\t")); }
	async wait(pred, ms = 3000) {
		const t = Date.now();
		while (Date.now() - t < ms) {
			const i = this.inbox.findIndex(pred);
			if (i >= 0) return this.inbox.splice(i, 1)[0];
			await sleep(20);
		}
		return null;
	}
	close() { this.ws.close(); }
}

const a = new Player("CosAlice"), b = new Player("CosBob"), c = new Player("CosCarl");
await a.connect(); await b.connect(); await c.connect();

a.send("COS", "wings:angel,cape:galaxy,pet:ghost");
b.send("COS", "headband:halo");
await sleep(200);

// Bob hat Alice und einen Nicht-JenoXx-Spieler in der Naehe
b.send("WHO", "CosAlice,SomeVanillaGuy");
const users = await b.wait((p) => p[0] === "JXUSERS");
ok(users && users[1] === "CosAlice", "WHO: nur JenoXx-Spieler zurueck (" + (users && users[1]) + ")");
const cos = await b.wait((p) => p[0] === "JXCOS");
ok(cos && cos[1] === "CosAlice=wings:angel,cape:galaxy,pet:ghost", "JXCOS: Alices Cosmetics (" + (cos && cos[1]) + ")");

// Ungueltige Zeichen werden entfernt
a.send("COS", "wings:angel;<x>=1");
await sleep(150);
b.send("WHO", "CosAlice");
await b.wait((p) => p[0] === "JXUSERS");
const cos2 = await b.wait((p) => p[0] === "JXCOS");
ok(cos2 && cos2[1] === "CosAlice=wings:angelx1", "COS wird bereinigt (" + (cos2 && cos2[1]) + ")");

// Emote: Bob hat Alice in der Naehe -> bekommt es; Carl nicht (hat kein WHO mit Alice)
a.send("EMOTE", "dance");
const em = await b.wait((p) => p[0] === "EMOTE");
ok(em && em[1] === "CosAlice" && em[2] === "dance", "EMOTE an Spieler in der Naehe");
const emC = await c.wait((p) => p[0] === "EMOTE", 600);
ok(!emC, "EMOTE nicht an Spieler, die Alice nicht in der Naehe haben");
a.send("EMOTE", "");
const stop = await b.wait((p) => p[0] === "EMOTE");
ok(stop && stop[1] === "CosAlice" && stop[2] === "", "Emote beendet");

// Duo-Emote: Einladung nur an den genannten Spieler, und nur wenn er mich in der Naehe hat
a.send("DUO", "CosBob", "invite", "boxing");
const duo = await b.wait((p) => p[0] === "DUO");
ok(duo && duo[1] === "CosAlice" && duo[2] === "invite" && duo[3] === "boxing", "DUO-Einladung an Spieler in der Naehe");
a.send("DUO", "CosCarl", "invite", "hug");
ok(!(await c.wait((p) => p[0] === "DUO", 500)), "DUO nicht an Spieler ohne Alice in der Naehe");
a.send("DUO", "CosBob", "hack", "hug");
ok(!(await b.wait((p) => p[0] === "DUO", 500)), "DUO mit unbekannter Aktion wird verworfen");

// Pings: Bob hat Alice in der Naehe -> bekommt den Ping, Carl nicht
a.send("MARK", "1a2b3c", "10.5", "64", "-20.5", "-1", Buffer.from("Grass Block").toString("base64url"), "15", "5cb8ff", "0");
const pg = await b.wait((p) => p[0] === "MARK");
ok(pg && pg[1] === "CosAlice" && pg[2] === "1a2b3c" && pg[3] === "10.50" && Buffer.from(pg[7], "base64url").toString() === "Grass Block"
	&& pg[8] === "15", "PING an Spieler in der Naehe (" + (pg && pg.join("|")) + ")");
ok(!(await c.wait((p) => p[0] === "MARK", 500)), "PING nicht an Spieler ohne Alice in der Naehe");
// nur Freunde: Bob ist kein Freund von Alice
await new Promise((r) => setTimeout(r, 250));
a.send("MARK", "1a2b3c", "1", "2", "3", "-1", "", "10", "ff0000", "1");
ok(!(await b.wait((p) => p[0] === "MARK", 500)), "PING 'nur Freunde' nicht an Nicht-Freunde");
// Muell wird verworfen
await new Promise((r) => setTimeout(r, 250));
a.send("MARK", "zz", "NaN", "2", "3", "-1", "", "10", "ff0000", "0");
ok(!(await b.wait((p) => p[0] === "MARK", 500)), "Ungueltiger PING wird verworfen");

// Unsichtbar: kein Icon, keine Cosmetics
a.send("PRIVACY", "111111");
await sleep(150);
b.send("WHO", "CosAlice");
const inv = await b.wait((p) => p[0] === "JXUSERS");
ok(inv && inv[1] === "", "Unsichtbare Spieler werden nicht verraten");

a.close(); b.close(); c.close();
console.log(failed ? failed + " Fehler" : "Alle Cosmetics-Tests bestanden");
process.exit(failed ? 1 : 0);
