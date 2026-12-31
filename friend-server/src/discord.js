/*
 * JenoXx Discord-Bot: gibt Kaeufern die Rolle "JenoXx+", solange JenoXx+ laeuft, und nimmt sie danach wieder weg.
 *
 * Er laeuft im Freunde-Server mit (Cloudflare, immer an) und braucht nur einen Schluessel: DISCORD_BOT_TOKEN.
 * Alles andere richtet er selbst ein (setup): Adresse fuer die Befehle, Discord-Server, Rolle, Einladung, /link /jenoxxplus /unlink.
 * Verbinden geht von selbst: Der Client fragt die Discord-App auf dem PC, wer angemeldet ist, sobald jemand JenoXx+ hat (auto).
 * Ist dort kein Discord offen: Knopf "Get Discord role" -> Seite mit Code -> in Discord /link <Code>.
 * Freiwillig: DISCORD_GUILD_ID und DISCORD_PLUS_ROLE_ID legen Server und Rolle fest; mit DISCORD_CLIENT_SECRET geht das
 * Verbinden ohne Code (Discord-Anmeldung, siehe shop.js).
 */
const ROLE_NAME = "JenoXx+";
const CODE_AGE = 15 * 60 * 1000;
const HOUR = 60 * 60 * 1000;
/** Rollen verwalten + Einladung erstellen. */
const PERMISSIONS = "268435457";
const ABC = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

export const DISCORD_TABLES = `
	CREATE TABLE IF NOT EXISTS discord (k TEXT PRIMARY KEY, v TEXT NOT NULL);
	CREATE TABLE IF NOT EXISTS discodes (code TEXT PRIMARY KEY, uid TEXT NOT NULL, created INTEGER NOT NULL);
	CREATE TABLE IF NOT EXISTS dischecks (uid TEXT PRIMARY KEY, t INTEGER NOT NULL);
`;

const COMMANDS = [
	{
		name: "link", description: "Connect your Minecraft account with JenoXx+",
		description_localizations: { de: "Verbinde dein Minecraft-Konto mit JenoXx+" },
		options: [{ type: 3, name: "code", description: "The code from \"Get Discord role\" in the JenoXx Client", description_localizations: { de: "Der Code von \"Get Discord role\" im JenoXx Client" }, required: true, max_length: 20 }],
	},
	{ name: "jenoxxplus", description: "Show your JenoXx+ and refresh your role", description_localizations: { de: "Zeigt dein JenoXx+ und aktualisiert deine Rolle" } },
	{ name: "unlink", description: "Disconnect your Minecraft account", description_localizations: { de: "Trennt dein Minecraft-Konto" } },
];

const bytes = (hex) => new Uint8Array((String(hex).match(/../g) || []).map((x) => parseInt(x, 16)));
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

/** Arbeitet im FriendHub: der kennt die Kaeufe und speichert die Verbindungen. */
export class DiscordBot {
	constructor(hub) {
		this.hub = hub;
		this.sql = hub.sql;
		this.env = hub.env;
		this.tries = new Map();
	}

	get(k) {
		const r = this.hub.one("SELECT v FROM discord WHERE k = ?", k);
		return r ? r.v : "";
	}

	set(k, v) {
		if (v) this.sql.exec("INSERT INTO discord (k, v) VALUES (?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v", k, String(v));
		else this.sql.exec("DELETE FROM discord WHERE k = ?", k);
	}

	ready() {
		return !!this.env.DISCORD_BOT_TOKEN && this.get("state") === "ready";
	}

	/** Anfrage an Discord. -> { status, body } (status 0 = nicht erreichbar) */
	async api(method, path, body) {
		try {
			const r = await fetch((this.env.DISCORD_API || "https://discord.com/api/v10") + path, {
				method,
				headers: {
					Authorization: "Bot " + String(this.env.DISCORD_BOT_TOKEN).trim(),
					"User-Agent": "DiscordBot (https://client.jenoxx-client.workers.dev, 1.0)",
					...(body ? { "Content-Type": "application/json" } : {}),
				},
				body: body ? JSON.stringify(body) : undefined,
			});
			return { status: r.status, body: await r.json().catch(() => ({})) };
		} catch (e) {
			return { status: 0, body: {} };
		}
	}

	// ---------- Einrichten ----------

	/** Richtet alles ein, was noch fehlt; darf beliebig oft laufen. -> { state, ... } fuer die Seite /discord/setup */
	async setup(origin) {
		if (!this.env.DISCORD_BOT_TOKEN) return this.state("no_token");
		if (origin) this.set("origin", origin);
		const app = await this.api("GET", "/applications/@me");
		if (app.status === 401) return this.state("bad_token");
		if (app.status !== 200) return this.ready() ? this.info() : this.state("offline");
		this.set("app", app.body.id);
		this.set("key", app.body.verify_key);
		const me = await this.api("GET", "/users/@me");
		// Adresse, an die Discord die Befehle schickt (Discord prueft sie dabei sofort)
		const target = this.get("origin") && this.get("origin") + "/discord/interactions";
		if (target && app.body.interactions_endpoint_url !== target) {
			const r = await this.api("PATCH", "/applications/@me", { interactions_endpoint_url: target });
			if (r.status !== 200) return this.state("endpoint");
		}
		const guilds = await this.api("GET", "/users/@me/guilds");
		if (guilds.status !== 200) return this.ready() ? this.info() : this.state("offline");
		const known = guilds.body.map((g) => g.id), wish = String(this.env.DISCORD_GUILD_ID || "").trim() || this.get("guild");
		let guild = known.includes(wish) ? wish : "";
		// Hat jemand Fremdes den Bot auch hinzugefuegt: immer der Discord-Server, der dem Besitzer des Bots gehoert
		const boss = (app.body.owner || {}).id;
		if (boss && !String(this.env.DISCORD_GUILD_ID || "").trim()) {
			for (const id of [...new Set([guild, ...known])].filter(Boolean).slice(0, 6)) {
				if ((await this.api("GET", "/guilds/" + id)).body.owner_id === boss) {
					guild = id;
					break;
				}
			}
		}
		if (!guild && !String(this.env.DISCORD_GUILD_ID || "").trim() && known.length === 1) guild = known[0];
		if (!guild) return this.state(known.length > 1 ? "many_guilds" : "invite");
		if (guild !== this.get("guild")) {
			this.set("guild", guild);
			this.set("role", "");
			this.set("invite", "");
		}
		this.set("guild_name", (guilds.body.find((g) => g.id === guild) || {}).name || "");
		// Rolle: vorgegeben, schon benutzt, gleicher Name oder neu anlegen
		const roles = await this.api("GET", `/guilds/${guild}/roles`);
		if (roles.status !== 200) return this.ready() ? this.info() : this.state("offline");
		const byId = (id) => roles.body.find((r) => r.id === id);
		let role = byId(String(this.env.DISCORD_PLUS_ROLE_ID || "").trim()) || byId(this.get("role"))
			|| roles.body.find((r) => !r.managed && /^jenoxx\s*\+$/i.test(r.name.trim()));
		if (!role) {
			const made = await this.api("POST", `/guilds/${guild}/roles`, { name: ROLE_NAME, color: 0xdfe3ea, hoist: true, mentionable: false, permissions: "0" });
			if (made.status !== 200 && made.status !== 201) return this.state(made.status === 403 ? "no_permission" : "offline");
			role = made.body;
		} else {
			const member = await this.api("GET", `/guilds/${guild}/members/${me.body.id || app.body.id}`);
			const mine = (member.body.roles || []).map(byId).filter(Boolean);
			if (member.status === 200) {
				const allowed = mine.concat(byId(guild) || []).some((r) => BigInt(r.permissions || 0) & (8n | 268435456n));
				if (!allowed) return this.state("no_permission");
				if (Math.max(0, ...mine.map((r) => r.position)) <= role.position) return this.state("role_order");
			}
		}
		if (role.id !== this.get("role")) {
			this.set("role", role.id);
			this.sql.exec("UPDATE perks SET role = 0");
		}
		const cmds = await this.api("PUT", `/applications/${app.body.id}/guilds/${guild}/commands`, COMMANDS);
		if (cmds.status !== 200) return this.state("commands");
		if (!this.get("invite")) await this.makeInvite(guild);
		const first = !this.ready();
		this.state("ready");
		if (first) for (const w of this.hub.ctx.getWebSockets()) { // Discord-Teil im Spiel sofort freischalten
			const uid = this.hub.info(w).uid;
			if (uid) this.hub.sendPerks(uid);
		}
		await this.sweep();
		return this.info();
	}

	/** Dauerhafte Einladung, damit Kaeufer auf den Discord finden (klappt es nicht, geht es auch ohne). */
	async makeInvite(guild) {
		const g = await this.api("GET", "/guilds/" + guild);
		let ch = g.body.rules_channel_id || g.body.system_channel_id;
		if (!ch) {
			const all = await this.api("GET", `/guilds/${guild}/channels`);
			ch = all.status === 200 ? (all.body.find((c) => c.type === 0) || {}).id : "";
		}
		if (!ch) return;
		const r = await this.api("POST", `/channels/${ch}/invites`, { max_age: 0, max_uses: 0, unique: false });
		if (r.body.code) this.set("invite", "https://discord.gg/" + r.body.code);
	}

	state(s) {
		this.set("state", s);
		return this.info();
	}

	info() {
		const app = this.get("app"), state = this.env.DISCORD_BOT_TOKEN ? this.get("state") || "new" : "no_token";
		return {
			state,
			guild: this.get("guild_name"),
			add: state !== "ready" && app ? `https://discord.com/oauth2/authorize?client_id=${app}&scope=bot+applications.commands&permissions=${PERMISSIONS}` : "",
		};
	}

	// ---------- Rolle ----------

	/** Rolle an JenoXx+ anpassen. -> "ok", "same", "not_member" oder "later" (wird von selbst nochmal versucht) */
	async sync(uid, force) {
		const r = this.hub.perkRow(uid);
		if (!r || !r.discord || !this.ready()) return "same";
		const want = this.hub.hasPlus(uid) ? 1 : 0;
		if (want === r.role && !force) return "same";
		if (!want && !r.role) return "same";
		const id = r.discord;
		// ein anderes Minecraft-Konto derselben Person hat noch JenoXx+: Rolle behalten
		if (!want && this.hub.all("SELECT uid FROM perks WHERE discord = ? AND uid != ?", id, uid).some((o) => this.hub.hasPlus(o.uid))) {
			this.sql.exec("UPDATE perks SET role = 0 WHERE uid = ?", uid);
			return "ok";
		}
		const res = await this.role(id, !!want);
		const now = this.hub.perkRow(uid);
		if (!now || now.discord !== id) return "same"; // inzwischen neu verbunden
		if (res === "ok") {
			this.sql.exec("UPDATE perks SET role = ? WHERE uid = ?", want, uid);
			this.checked(uid);
		} else if (res === "not_member") {
			this.sql.exec("UPDATE perks SET role = 0 WHERE uid = ?", uid);
			this.checked(uid);
		} else {
			this.hub.wakeBy(Date.now() + 2 * 60 * 1000);
		}
		return res;
	}

	async role(discordId, on) {
		const r = await this.api(on ? "PUT" : "DELETE", `/guilds/${this.get("guild")}/members/${discordId}/roles/${this.get("role")}`);
		if (r.status >= 200 && r.status < 300) return "ok";
		if (r.status === 404 && r.body.code === 10007) return on ? "not_member" : "ok"; // nicht (mehr) auf dem Discord
		return "later";
	}

	checked(uid) {
		this.sql.exec("INSERT INTO dischecks (uid, t) VALUES (?, ?) ON CONFLICT(uid) DO UPDATE SET t = excluded.t", uid, Date.now());
	}

	/** Verbindung speichern; ein vorher verbundenes Discord-Konto verliert die Rolle. */
	async link(uid, id, name) {
		const old = this.hub.ensurePerks(uid);
		this.set("off:" + uid, "");
		if (old && old.discord && old.discord !== id) await this.drop(uid);
		this.sql.exec("UPDATE perks SET discord = ?, discord_name = ?, role = 0 WHERE uid = ?", id, name, uid);
		const res = await this.sync(uid);
		this.hub.sendPerks(uid);
		this.hub.notice(uid, "Discord linked: " + name + (res === "ok" ? ". You have the JenoXx+ role now." : res === "not_member" ? ". Join our Discord server, then you get the JenoXx+ role." + this.where() : ""));
		return res;
	}

	/** Vom Client erkanntes Discord-Konto. replace = der Spieler hat selbst geklickt. */
	async auto(uid, id, name, replace) {
		if (!this.ready() || !this.hub.hasPlus(uid) || !/^\d{15,22}$/.test(id)) return;
		const r = this.hub.ensurePerks(uid);
		if (!replace && (r.discord || this.get("off:" + uid))) return;
		if (r.discord === id) {
			const res = await this.sync(uid, true);
			this.hub.notice(uid, res === "not_member" ? "Join our Discord server, then you get the JenoXx+ role." + this.where() : "You have the JenoXx+ role on Discord.");
			return;
		}
		await this.link(uid, id, String(name || "Discord").replace(/[\x00-\x1f]/g, "").slice(0, 40) || "Discord");
	}

	where() {
		return this.get("invite") ? " " + this.get("invite") : "";
	}

	async drop(uid) {
		const r = this.hub.perkRow(uid);
		if (!r || !r.discord) return;
		this.sql.exec("UPDATE perks SET discord = NULL, discord_name = NULL, role = 0 WHERE uid = ?", uid);
		const other = this.hub.all("SELECT uid FROM perks WHERE discord = ?", r.discord).some((o) => this.hub.hasPlus(o.uid));
		if (r.role && !other && (await this.role(r.discord, false)) !== "ok") this.set("drop:" + r.discord, "1");
		this.hub.sendPerks(uid);
	}

	/** Regelmaessig: abgelaufen -> Rolle weg, neu auf dem Discord -> Rolle geben, einmal am Tag nachsehen. */
	async sweep() {
		if (!this.ready()) return;
		const now = Date.now();
		let left = 25; // Cloudflare erlaubt nur 50 Anfragen je Durchlauf
		for (const r of this.hub.all("SELECT k FROM discord WHERE k LIKE 'drop:%' LIMIT 5")) {
			const id = r.k.slice(5);
			left--;
			const has = this.hub.all("SELECT uid FROM perks WHERE discord = ?", id).some((o) => this.hub.hasPlus(o.uid));
			if (has || (await this.role(id, false)) === "ok") this.set(r.k, "");
		}
		const rows = this.hub.all("SELECT p.uid, p.role, p.plus_until, COALESCE(c.t, 0) AS t FROM perks p LEFT JOIN dischecks c ON c.uid = p.uid WHERE p.discord IS NOT NULL ORDER BY t");
		for (const r of rows) {
			const plus = this.hub.hasPlus(r.uid);
			const due = plus ? now - r.t > (r.role ? 24 * HOUR : this.hub.online(r.uid) ? 4 * 60 * 1000 : HOUR - 60000) : r.role === 1;
			if (!due) continue;
			if (left-- <= 0) {
				this.hub.wakeBy(now + 2 * 60 * 1000);
				break;
			}
			if ((await this.sync(r.uid, true)) === "later") break; // Discord bremst oder ist weg: spaeter weiter
			if (!plus) this.hub.sendPerks(r.uid);
		}
	}

	/** Wann der naechste Durchlauf faellig ist: stuendlich, oder genau dann, wenn ein JenoXx+ ablaeuft. */
	next(now) {
		// jemand mit JenoXx+ ist noch nicht auf dem Discord: oefter nachsehen, solange er spielt
		const open = this.hub.all("SELECT uid FROM perks WHERE discord IS NOT NULL AND role = 0").some((o) => this.hub.hasPlus(o.uid) && this.hub.online(o.uid));
		if (open) return now + 5 * 60 * 1000;
		const r = this.hub.one("SELECT MIN(plus_until) AS t FROM perks WHERE discord IS NOT NULL AND role = 1 AND plus_until > ?", now);
		return Math.max(now + 60 * 1000, Math.min(now + HOUR, (r && r.t ? r.t : Infinity) + 5000));
	}

	// ---------- Verbinden mit Code ----------

	newCode(uid) {
		this.sql.exec("DELETE FROM discodes WHERE created < ? OR uid = ?", Date.now() - CODE_AGE, uid);
		const code = [...crypto.getRandomValues(new Uint8Array(8))].map((b) => ABC[b % ABC.length]).join("");
		this.sql.exec("INSERT INTO discodes (code, uid, created) VALUES (?, ?, ?)", code, uid, Date.now());
		return { code: code.slice(0, 4) + "-" + code.slice(4), invite: this.get("invite"), guild: this.get("guild") };
	}

	/** Befehle aus Discord. Discord unterschreibt jede Anfrage, alles andere wird abgelehnt. */
	async interaction(request) {
		const sig = request.headers.get("x-signature-ed25519") || "", ts = request.headers.get("x-signature-timestamp") || "";
		const raw = await request.text(), key = this.get("key");
		const bad = () => new Response("invalid request signature", { status: 401 });
		if (!key || !/^[0-9a-f]{128}$/i.test(sig) || !/^\d{1,12}$/.test(ts) || Math.abs(Date.now() / 1000 - Number(ts)) > 600) return bad();
		try {
			const k = await crypto.subtle.importKey("raw", bytes(key), { name: "Ed25519" }, false, ["verify"]);
			if (!(await crypto.subtle.verify({ name: "Ed25519" }, k, bytes(sig), new TextEncoder().encode(ts + raw)))) return bad();
		} catch (e) {
			return bad();
		}
		const i = JSON.parse(raw);
		if (i.type === 1) return Response.json({ type: 1 });
		const text = i.type === 2 ? await this.command(i) : "?";
		return Response.json({ type: 4, data: { content: text, flags: 64, allowed_mentions: { parse: [] } } });
	}

	async command(i) {
		const de = String(i.locale || "").startsWith("de"), say = (g, e) => (de ? g : e);
		const user = (i.member && i.member.user) || i.user;
		if (!user || !i.guild_id || i.guild_id !== this.get("guild")) return say("Das geht nur auf dem JenoXx-Discord.", "This only works on the JenoXx Discord server.");
		const id = user.id, name = String(user.global_name || user.username || "Discord").slice(0, 40);
		// Discord wartet nur 3 Sekunden auf die Antwort
		const quick = (p) => Promise.race([p, wait(2000).then(() => "later")]);
		const roleText = (r) => r === "not_member" || r === "later"
			? say("Die Rolle kommt in ein paar Minuten von selbst.", "Your role will arrive by itself in a few minutes.")
			: say("Du hast die Rolle **JenoXx+**.", "You have the **JenoXx+** role.");
		if (i.data.name === "link") {
			const now = Date.now(), t = (this.tries.get(id) || []).filter((x) => now - x < 10 * 60 * 1000);
			if (t.length >= 10) return say("Zu viele Versuche. Warte ein paar Minuten.", "Too many tries. Wait a few minutes.");
			if (this.tries.size > 1000) this.tries.clear();
			this.tries.set(id, [...t, now]);
			const code = String(((i.data.options || [])[0] || {}).value || "").toUpperCase().replace(/[^A-Z0-9]/g, "");
			const r = this.hub.one("SELECT uid FROM discodes WHERE code = ? AND created > ?", code, now - CODE_AGE);
			if (!r) return say("Dieser Code stimmt nicht oder ist abgelaufen. Hol dir im JenoXx Client unter **JenoXx+** mit **Get Discord role** einen neuen.",
				"This code is wrong or expired. Get a new one in the JenoXx Client under **JenoXx+** with **Get Discord role**.");
			this.sql.exec("DELETE FROM discodes WHERE code = ?", code);
			const res = await quick(this.link(r.uid, id, name));
			const mc = this.hub.display(r.uid);
			return say(`Verbunden mit Minecraft: **${mc}**. `, `Connected to Minecraft: **${mc}**. `) + (this.hub.hasPlus(r.uid) ? roleText(res)
				: say("Du hast gerade kein JenoXx+. Sobald du es kaufst, bekommst du die Rolle von selbst.", "You do not have JenoXx+ right now. You get the role by itself as soon as you buy it."));
		}
		const mine = this.hub.all("SELECT uid FROM perks WHERE discord = ?", id).map((r) => r.uid);
		if (!mine.length) return say("Dein Discord ist noch nicht verbunden. Starte Minecraft mit dem JenoXx Client, während Discord offen ist. Mit JenoXx+ kommt die Rolle dann von selbst.",
			"Your Discord is not connected yet. Start Minecraft with the JenoXx Client while Discord is open. With JenoXx+ the role then comes by itself.");
		if (i.data.name === "unlink") {
			await quick((async () => {
				for (const uid of mine) {
					this.set("off:" + uid, "1");
					await this.drop(uid);
				}
			})());
			return say("Getrennt. Die Rolle ist weg, dein JenoXx+ im Spiel bleibt.", "Disconnected. The role is gone, your JenoXx+ in the game stays.");
		}
		const plus = mine.filter((uid) => this.hub.hasPlus(uid));
		const lines = mine.map((uid) => {
			const u = uid === this.hub.ownerId() ? -1 : this.hub.perkRow(uid).plus_until;
			return `**${this.hub.display(uid)}**: ` + (!plus.includes(uid) ? say("kein JenoXx+", "no JenoXx+") : u === -1 ? say("JenoXx+ für immer", "JenoXx+ forever")
				: say("JenoXx+ bis ", "JenoXx+ until ") + `<t:${Math.floor(u / 1000)}:D>`);
		});
		return lines.join("\n") + (plus.length ? "\n" + roleText(await quick(this.sync(plus[0], true))) : "");
	}
}

// ---------------------------------------------------------------- Seiten

const STATES = {
	no_token: ["Der Bot wartet auf seinen Schlüssel", `<ol>
		<li>Öffne <a href="https://discord.com/developers/applications" target="_blank" rel="noopener">discord.com/developers/applications</a> und klick auf <b>New Application</b>. Name: <b>JenoXx</b>.</li>
		<li>Links auf <b>Bot</b>, dann auf <b>Reset Token</b> und <b>Copy</b>. Zeig den Token niemandem.</li>
		<li>Öffne auf GitHub im Projekt <b>Settings → Secrets and variables → Actions</b> und klick auf <b>New repository secret</b>.</li>
		<li>Name: <b>DISCORD_BOT_TOKEN</b>, bei Secret den Token einfügen, dann <b>Add secret</b>.</li>
		<li>Beim nächsten Release bekommt der Bot den Schlüssel. Danach geht es auf dieser Seite weiter.</li></ol>`],
	bad_token: ["Der Schlüssel stimmt nicht", "Discord lehnt den Bot-Token ab. Erstelle unter <b>Bot → Reset Token</b> einen neuen, trag ihn auf GitHub bei <b>DISCORD_BOT_TOKEN</b> ein und starte den Release neu."],
	invite: ["Fast fertig: Hol den Bot auf deinen Discord", "Klick auf den Knopf, wähl deinen Server und bestätige. Lade danach diese Seite neu."],
	many_guilds: ["Der Bot ist auf mehreren Servern", "Entferne ihn von den falschen Servern oder leg auf GitHub das Secret <b>DISCORD_GUILD_ID</b> mit der ID deines Servers an."],
	no_permission: ["Der Bot darf keine Rollen vergeben", "Gib der Rolle des Bots in den Server-Einstellungen das Recht <b>Rollen verwalten</b>. Lade danach diese Seite neu."],
	role_order: ["Die Rolle des Bots steht zu weit unten", "Zieh in <b>Server-Einstellungen → Rollen</b> die Rolle des Bots über <b>JenoXx+</b>. Lade danach diese Seite neu."],
	endpoint: ["Discord erreicht den Bot noch nicht", "Warte eine Minute und lade diese Seite neu."],
	commands: ["Die Befehle fehlen noch", "Klick auf den Knopf und bestätige noch einmal. Lade danach diese Seite neu."],
	offline: ["Discord antwortet gerade nicht", "Warte eine Minute und lade diese Seite neu."],
};
STATES.new = STATES.offline;

/** Wege des Workers. null = nicht zustaendig. page = html() aus shop.js, hub = Anfrage an den FriendHub. */
export async function discordRoute(request, env, url, path, page, hub) {
	if (path === "/discord/interactions") {
		if (request.method !== "POST") return new Response("POST", { status: 405 });
		if (Number(request.headers.get("content-length") || 0) > 65536) return new Response("too big", { status: 413 });
		return env.HUB.get(env.HUB.idFromName("global")).fetch(new Request("https://hub/discord/interactions", request));
	}
	if (path === "/discord/app") return Response.json((await hub(env, "/discord/app", {})) || { app: "" }, { headers: { "Cache-Control": "public, max-age=3600" } });
	if (path === "/discord/setup") {
		const i = (await hub(env, "/discord/setup", { origin: url.origin })) || { state: "offline" };
		if (url.searchParams.has("json")) return Response.json({ state: i.state });
		if (i.state === "ready") return page("Der Bot ist fertig", "Er läuft auf <b>" + escape(i.guild) + "</b> und gibt Käufern automatisch die Rolle JenoXx+.");
		const s = STATES[i.state] || STATES.offline;
		return page(s[0], s[1] + (i.add ? `<p><a class="b" href="${i.add}">Bot hinzufügen</a></p>` : ""));
	}
	return null;
}

const escape = (s) => String(s).replace(/[&<>"']/g, (c) => "&#" + c.charCodeAt(0) + ";");

/** Seite mit dem Code fuer /link. */
export function codePage(page, c, name, de) {
	const t = (g, e) => (de ? g : e);
	return page(t("Discord verbinden", "Connect Discord"), `${t("Minecraft-Konto", "Minecraft account")}: <b>${escape(name)}</b></p>
		<p style="margin-top:18px">${t("Schreib auf dem JenoXx-Discord:", "Type this on the JenoXx Discord server:")}</p>
		<p><code id="c">/link ${c.code}</code></p>
		<p><button class="b" onclick="navigator.clipboard.writeText('/link ${c.code}').then(()=>{this.textContent='${t("Kopiert", "Copied")}'})">${t("Kopieren", "Copy")}</button>
		<a class="b" href="${c.invite || "https://discord.com/channels/" + c.guild}" target="_blank" rel="noopener">${t("Discord öffnen", "Open Discord")}</a></p>
		<p>${t("Der Code gilt 15 Minuten. Die Rolle bekommst du, solange du JenoXx+ hast.", "The code works for 15 minutes. You keep the role as long as you have JenoXx+.")}`);
}
