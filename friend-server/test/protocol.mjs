// Protokoll-Test gegen einen lokal laufenden Worker (wrangler dev --var ALLOW_OFFLINE:1)
const BASE = process.argv[2] || "ws://127.0.0.1:8787";
const b64 = (s) => Buffer.from(s, "utf8").toString("base64url");
const unb64 = (s) => Buffer.from(s, "base64url").toString("utf8");
let failed = 0;
const ok = (cond, msg) => { console.log((cond ? "  ok   " : "  FAIL ") + msg); if (!cond) failed++; };
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

class Player {
	constructor(name) { this.name = name; this.inbox = []; this.state = null; }
	async connect() {
		this.ws = new WebSocket(BASE + "/friends");
		this.ws.onmessage = (e) => {
			const p = String(e.data).split("\t");
			this.inbox.push(p);
			if (p[0] === "SYNC") this.state = JSON.parse(p[1]);
			if (p[0] === "CHALLENGE") this.send("AUTH_OFFLINE");
		};
		await new Promise((r, j) => { this.ws.onopen = r; this.ws.onerror = j; });
		this.send("HELLO", this.name, "00000000-0000-0000-0000-000000000000", "1");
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
	friend(n) { return this.state && this.state.friends.find((f) => f.name === n); }
	close() { this.ws.close(); }
}

const a = new Player("Alice"), b = new Player("Bob"), c = new Player("Carl");
await a.connect(); await b.connect(); await c.connect();
ok(a.state && a.state.me === "Alice", "Login + SYNC (me = Alice)");

a.send("FREQ", "Nobody"); ok(!!(await a.wait((p) => p[0] === "ERROR" && unb64(p[1]).includes("not using"))), "Anfrage an unbekannten Namen -> Fehler");
a.send("FREQ", "bob"); await sleep(300);
ok(a.state.sent.includes("Bob"), "Anfrage steht bei Alice unter 'gesendet'");
ok(b.state.requests.includes("Alice"), "Anfrage kommt bei Bob an");
ok(!!(await b.wait((p) => p[0] === "NOTICE" && unb64(p[1]).includes("friend request"))), "Bob bekommt Hinweis");
b.send("FACCEPT", "Alice"); await sleep(300);
ok(a.friend("Bob") && a.friend("Bob").online, "Alice sieht Bob als online-Freund");
ok(b.friend("Alice") && b.friend("Alice").online, "Bob sieht Alice als online-Freund");

a.send("STATUS", b64("play.example.net"), b64(""), "0"); await sleep(250);
ok(b.friend("Alice").where === "play.example.net", "Bob sieht, wo Alice spielt");
a.send("PRIVACY", "011110"); await sleep(250);
ok(b.friend("Alice").where === "", "Privatsphaere: Server verborgen");

a.send("MSG", "Bob", b64("Hallo Bob äöü"));
const chat = await b.wait((p) => p[0] === "CHAT");
ok(chat && JSON.parse(chat[1]).text === "Hallo Bob äöü" && JSON.parse(chat[1]).conv === "f:alice|bob", "Nachricht kommt an (Umlaute, conv-ID wie in der Mod)");
b.send("HISTORY", "Alice");
const hist = await b.wait((p) => p[0] === "HIST");
ok(hist && JSON.parse(hist[1]).messages.length === 1, "Verlauf abrufbar");
c.send("MSG", "Alice", b64("hi")); ok(!!(await c.wait((p) => p[0] === "ERROR")), "Nicht-Freund darf nicht schreiben");
a.send("PRIVACY", "1111101"); await sleep(200); // 7. Stelle: Nachrichten von allen
c.send("MSG", "Alice", b64("hi von Carl"));
const fromCarl = await a.wait((p) => p[0] === "CHAT" && JSON.parse(p[1]).from === "Carl");
ok(fromCarl && JSON.parse(fromCarl[1]).text === "hi von Carl", "Nicht-Freund darf schreiben, wenn Alice Nachrichten von allen erlaubt");
c.send("MSG", "Bob", b64("hi")); ok(!!(await c.wait((p) => p[0] === "ERROR")), "Bob (alte 6-stellige Einstellung) bleibt nur fuer Freunde");
a.send("PRIVACY", "111110"); await sleep(200);

a.send("PRIVACY", "011111"); await sleep(250);
ok(!b.friend("Alice").online, "Unsichtbar: Alice erscheint offline");
a.send("PRIVACY", "111110"); await sleep(250);
ok(b.friend("Alice").online, "wieder sichtbar");

// Gruppen
c.send("FREQ", "Alice"); await sleep(200); a.send("FACCEPT", "Carl"); await sleep(200);
a.send("GCREATE", b64("Squad")); await sleep(250);
const g = a.state.groups[0];
ok(g && g.name === "Squad" && g.owner === "Alice", "Gruppe erstellt");
a.send("GINVITE", g.id, "Bob"); a.send("GINVITE", g.id, "Carl"); await sleep(300);
ok(b.state.groupInvites.length === 1 && b.state.groupInvites[0].owner === "Alice", "Gruppeneinladung bei Bob");
ok(a.state.groups[0].invited.length === 2, "Owner sieht offene Einladungen");
b.send("GACCEPT", g.id); c.send("GACCEPT", g.id); await sleep(300);
ok(a.state.groups[0].members.length === 3, "3 Mitglieder nach Annahme");
b.send("GMSG", g.id, b64("hey squad"));
ok(!!(await c.wait((p) => p[0] === "CHAT" && JSON.parse(p[1]).conv === "g:" + g.id)), "Gruppennachricht erreicht Carl");
b.send("GKICK", g.id, "Carl"); ok(!!(await b.wait((p) => p[0] === "ERROR")), "Nur Owner darf entfernen");
a.send("GKICK", g.id, "Carl"); await sleep(250);
ok(c.state.groups.length === 0 && a.state.groups[0].members.length === 2, "Owner entfernt Carl");
a.send("GLEAVE", g.id); await sleep(250);
ok(b.state.groups[0].owner === "Bob", "Owner verlaesst -> Besitz geht an Bob");

// Welt-Hosting: oeffentlich sichtbar, Einladung, Relay
a.send("STATUS", b64("Hosting a world"), b64("1.2.3.4:25565"), "1"); await sleep(250);
ok(b.friend("Alice").host === "1.2.3.4:25565", "Public-Welt: Freund sieht Adresse");
a.send("STATUS", b64("Hosting a world"), b64("1.2.3.4:25565"), "2"); await sleep(250);
ok(b.friend("Alice").host === "", "Nur-Einladung: Adresse nicht in der Liste");
a.send("WINVITE", "Bob");
const inv = await b.wait((p) => p[0] === "WINVITE");
ok(inv && JSON.parse(inv[1]).address === "1.2.3.4:25565", "Welt-Einladung mit Adresse");

a.send("RELAY");
const rc = await a.wait((p) => p[0] === "RELAYCODE");
ok(rc && /^[a-f0-9]{24}$/.test(rc[1]), "Relay-Code erhalten");
const code = rc[1];
const bad = new WebSocket(BASE + "/relay/host?code=" + "0".repeat(24));
const badRes = await new Promise((r) => { bad.onopen = () => r("open"); bad.onerror = () => r("err"); bad.onclose = () => r("closed"); });
ok(badRes !== "open", "Fremder Relay-Code wird abgelehnt");

const ctrl = new WebSocket(BASE + "/relay/host?code=" + code);
await new Promise((r) => (ctrl.onopen = r));
const opens = [];
ctrl.onmessage = (e) => opens.push(String(e.data));
const joiner = new WebSocket(BASE + "/relay/join?code=" + code);
joiner.binaryType = "arraybuffer";
const fromHost = [];
joiner.onmessage = (e) => fromHost.push(Buffer.from(e.data));
await new Promise((r) => (joiner.onopen = r));
joiner.send(Buffer.from("hello-from-joiner"));   // kommt vor der Datenleitung -> muss gepuffert werden
for (let i = 0; i < 50 && !opens.length; i++) await sleep(20);
ok(opens[0] && opens[0].startsWith("OPEN\t"), "Host bekommt OPEN");
const data = new WebSocket(BASE + "/relay/data?code=" + code + "&id=" + opens[0].split("\t")[1]);
data.binaryType = "arraybuffer";
const fromJoiner = [];
data.onmessage = (e) => fromJoiner.push(Buffer.from(e.data));
await new Promise((r) => (data.onopen = r));
const big = Buffer.alloc(200000, 7);
data.send(big);
joiner.send(Buffer.from("second"));
await sleep(500);
ok(Buffer.concat(fromJoiner).toString().startsWith("hello-from-joinersecond"), "Daten Spieler -> Host (inkl. Puffer)");
ok(Buffer.concat(fromHost).length === 200000, "Daten Host -> Spieler (200 KB)");
const closed = new Promise((r) => (joiner.onclose = r));
data.close();
ok(await Promise.race([closed.then(() => true), sleep(2000).then(() => false)]), "Schliessen wird weitergereicht");

// Abmelden: Freunde sehen offline, Relay-Code wird ungueltig
a.close(); await sleep(400);
ok(!b.friend("Alice").online, "Alice offline nach Trennung");
const after = new WebSocket(BASE + "/relay/host?code=" + code);
const afterRes = await new Promise((r) => { after.onopen = () => r("open"); after.onerror = () => r("err"); after.onclose = () => r("closed"); });
ok(afterRes !== "open", "Relay-Code nach Abmelden ungueltig");

b.close(); c.close();
console.log(failed ? failed + " Fehler" : "ALLE TESTS OK");
process.exit(failed ? 1 : 0);
