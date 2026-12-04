// MCStory: Screenshots als Storys teilen (24 Stunden sichtbar), mit Likes, Dislikes und Kommentaren.
// Ein Durable Object ("global") mit SQLite. Anmeldung ueber das einmalige Token aus dem Freunde-Server
// (TOKEN story -> /tokeninfo), das der Mod im Header x-jx-token mitschickt.
//
//   GET  /story/list               Storys der letzten 24 Stunden (neueste zuerst)
//   GET  /story/img/<id>           Bild (JPEG)
//   GET  /story/view/<id>          Seite fuer den Browser (Bild, Likes, Kommentare)
//   GET  /story/comments/<id>      Kommentare
//   POST /story/upload             Bild hochladen (JPEG, max. 1,8 MB), Header x-jx-caption = Text
//   POST /story/vote/<id>/<v>      v = 1 (Like), -1 (Dislike), 0 (zuruecknehmen)
//   POST /story/comment/<id>       Kommentar (Text im Body, max. 200 Zeichen)
//   POST /story/delete/<id>        eigene Story loeschen (der Besitzer von JenoXx darf alle)
//   POST /story/uncomment/<id>     eigenen Kommentar loeschen

const DAY = 24 * 60 * 60 * 1000;
const MAX_IMG = 1_800_000;
const MAX_PER_DAY = 10;

function json(v, status = 200) {
	return Response.json(v, { status, headers: { "cache-control": "no-store" } });
}
function err(msg, status = 400) {
	return json({ error: msg }, status);
}
function esc(s) {
	return String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
}
function cleanText(s, max) {
	return String(s || "").replace(/[\u0000-\u001f\u007f]/g, " ").replace(/\s+/g, " ").trim().slice(0, max);
}

export class StoryHub {
	constructor(ctx, env) {
		this.ctx = ctx;
		this.env = env;
		this.sql = ctx.storage.sql;
		this.tokens = new Map(); // token -> {uid, name, until}
		this.sql.exec(`
			CREATE TABLE IF NOT EXISTS stories (id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL, name TEXT NOT NULL,
				created INTEGER NOT NULL, caption TEXT NOT NULL DEFAULT '', img BLOB NOT NULL);
			CREATE TABLE IF NOT EXISTS votes (story INTEGER NOT NULL, uid TEXT NOT NULL, v INTEGER NOT NULL, PRIMARY KEY (story, uid));
			CREATE TABLE IF NOT EXISTS comments (id INTEGER PRIMARY KEY AUTOINCREMENT, story INTEGER NOT NULL, uid TEXT NOT NULL,
				name TEXT NOT NULL, text TEXT NOT NULL, created INTEGER NOT NULL);
			CREATE INDEX IF NOT EXISTS comments_story ON comments (story);
		`);
	}

	all(q, ...a) {
		return [...this.sql.exec(q, ...a)];
	}
	one(q, ...a) {
		return this.all(q, ...a)[0] || null;
	}

	ownerId() {
		return String(this.env.OWNER || "JenoXx_").toLowerCase();
	}

	/** Wer fragt? (Token aus dem Freunde-Server, wird 25 Minuten zwischengespeichert) */
	async who(request) {
		const t = (request.headers.get("x-jx-token") || "").trim();
		if (!/^[a-f0-9]{16,64}$/.test(t)) return null;
		const c = this.tokens.get(t);
		if (c && c.until > Date.now()) return c;
		if (!this.env.HUB) return null;
		const r = await this.env.HUB.get(this.env.HUB.idFromName("global")).fetch("https://hub/tokeninfo?t=" + t);
		const j = await r.json().catch(() => ({}));
		if (!j.uid) return null;
		const me = { uid: j.uid, name: j.name || j.uid, until: Date.now() + 25 * 60 * 1000 };
		this.tokens.set(t, me);
		if (this.tokens.size > 2000) this.tokens.clear();
		return me;
	}

	cleanup() {
		const old = Date.now() - DAY;
		const gone = this.all("SELECT id FROM stories WHERE created < ?", old).map((r) => r.id);
		for (const id of gone) this.remove(id);
	}

	remove(id) {
		this.sql.exec("DELETE FROM stories WHERE id = ?", id);
		this.sql.exec("DELETE FROM votes WHERE story = ?", id);
		this.sql.exec("DELETE FROM comments WHERE story = ?", id);
	}

	counts(id) {
		const r = this.one(
			"SELECT (SELECT COUNT(*) FROM votes WHERE story = ? AND v = 1) AS likes, (SELECT COUNT(*) FROM votes WHERE story = ? AND v = -1) AS dislikes, (SELECT COUNT(*) FROM comments WHERE story = ?) AS comments",
			id,
			id,
			id,
		);
		return r || { likes: 0, dislikes: 0, comments: 0 };
	}

	async fetch(request) {
		const url = new URL(request.url);
		const parts = url.pathname.replace(/\/+$/, "").split("/").slice(2); // ["list"] / ["img", "5"] ...
		const op = parts[0] || "";
		const id = Number(parts[1] || 0);
		const get = request.method === "GET";
		this.cleanup();

		if (get && op === "img") {
			const r = this.one("SELECT img FROM stories WHERE id = ?", id);
			if (!r) return new Response("not found", { status: 404 });
			return new Response(r.img, { headers: { "content-type": "image/jpeg", "cache-control": "public, max-age=86400" } });
		}
		if (get && op === "view") return this.view(id);
		if (get && op === "comments") {
			return json({ comments: this.all("SELECT id, uid, name, text, created FROM comments WHERE story = ? ORDER BY id", id) });
		}

		const me = await this.who(request);
		if (get && op === "list") {
			const rows = this.all("SELECT id, uid, name, created, caption FROM stories ORDER BY id DESC LIMIT 80");
			return json({
				me: me ? me.uid : "",
				owner: !!me && me.uid === this.ownerId(),
				stories: rows.map((r) => {
					const v = me ? this.one("SELECT v FROM votes WHERE story = ? AND uid = ?", r.id, me.uid) : null;
					return { ...r, ...this.counts(r.id), my: v ? v.v : 0, mine: !!me && r.uid === me.uid };
				}),
			});
		}
		if (get) return err("unknown", 404);
		if (!me) return err("Not signed in - open MCStory again.", 401);

		if (op === "upload") {
			const n = this.one("SELECT COUNT(*) AS n FROM stories WHERE uid = ? AND created > ?", me.uid, Date.now() - DAY).n;
			if (n >= MAX_PER_DAY && me.uid !== this.ownerId()) return err("You can post " + MAX_PER_DAY + " stories per day.", 429);
			const body = new Uint8Array(await request.arrayBuffer());
			if (body.length < 100 || body.length > MAX_IMG) return err("The picture is too big (max. 1.8 MB).", 413);
			if (body[0] !== 0xff || body[1] !== 0xd8) return err("Only JPEG pictures.", 415);
			const caption = cleanText(decodeURIComponent(request.headers.get("x-jx-caption") || ""), 120);
			this.sql.exec("INSERT INTO stories (uid, name, created, caption, img) VALUES (?, ?, ?, ?, ?)", me.uid, me.name, Date.now(), caption, body);
			const row = this.one("SELECT last_insert_rowid() AS id");
			return json({ ok: true, id: row.id });
		}
		const story = this.one("SELECT id, uid FROM stories WHERE id = ?", id);
		if (!story) return err("This story is gone.", 404);
		if (op === "vote") {
			const v = Math.max(-1, Math.min(1, Number(parts[2] || 0) | 0));
			if (v === 0) this.sql.exec("DELETE FROM votes WHERE story = ? AND uid = ?", id, me.uid);
			else this.sql.exec("INSERT INTO votes (story, uid, v) VALUES (?, ?, ?) ON CONFLICT (story, uid) DO UPDATE SET v = excluded.v", id, me.uid, v);
			return json({ ok: true, my: v, ...this.counts(id) });
		}
		if (op === "comment") {
			const text = cleanText(await request.text(), 200);
			if (!text) return err("Write something first.");
			const recent = this.one("SELECT COUNT(*) AS n FROM comments WHERE uid = ? AND created > ?", me.uid, Date.now() - 60 * 1000).n;
			if (recent >= 6) return err("Slow down a bit.", 429);
			this.sql.exec("INSERT INTO comments (story, uid, name, text, created) VALUES (?, ?, ?, ?, ?)", id, me.uid, me.name, text, Date.now());
			return json({ ok: true, ...this.counts(id) });
		}
		if (op === "uncomment") {
			const cid = Number(parts[2] || 0);
			const c = this.one("SELECT uid FROM comments WHERE id = ? AND story = ?", cid, id);
			if (!c) return err("Comment not found.", 404);
			if (c.uid !== me.uid && story.uid !== me.uid && me.uid !== this.ownerId()) return err("Not your comment.", 403);
			this.sql.exec("DELETE FROM comments WHERE id = ?", cid);
			return json({ ok: true, ...this.counts(id) });
		}
		if (op === "delete") {
			if (story.uid !== me.uid && me.uid !== this.ownerId()) return err("Not your story.", 403);
			this.remove(id);
			return json({ ok: true });
		}
		return err("unknown", 404);
	}

	/** Einfache Seite fuer den Browser. */
	view(id) {
		const s = this.one("SELECT id, name, created, caption FROM stories WHERE id = ?", id);
		const page = (body) =>
			new Response(
				`<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>MCStory${s ? " - " + esc(s.name) : ""}</title><style>
body{margin:0;background:#0b0f17;color:#e8ecf3;font:15px/1.5 system-ui,Segoe UI,sans-serif;display:flex;justify-content:center}
main{max-width:960px;width:100%;padding:24px}h1{font-size:18px;margin:0 0 4px}.dim{color:#8b95a7;font-size:13px}
img{width:100%;border-radius:14px;margin:14px 0;background:#111}.row{display:flex;gap:16px;font-weight:600}
.c{background:#151b26;border-radius:10px;padding:8px 12px;margin:6px 0}.c b{color:#7fb2ff}</style></head><body><main>${body}</main></body></html>`,
				{ status: s ? 200 : 404, headers: { "content-type": "text/html; charset=utf-8" } },
			);
		if (!s) return page("<h1>MCStory</h1><p class=dim>This story is gone (stories stay for 24 hours).</p>");
		const n = this.counts(id);
		const comments = this.all("SELECT name, text FROM comments WHERE story = ? ORDER BY id", id)
			.map((c) => `<div class=c><b>${esc(c.name)}</b> ${esc(c.text)}</div>`)
			.join("");
		return page(`<h1>${esc(s.name)}'s MCStory</h1><div class=dim>${new Date(s.created).toUTCString()}</div>
${s.caption ? `<p>${esc(s.caption)}</p>` : ""}<img src="/story/img/${s.id}" alt="">
<div class=row><span>&#128077; ${n.likes}</span><span>&#128078; ${n.dislikes}</span><span>&#128172; ${n.comments}</span></div>
${comments || "<p class=dim>No comments yet.</p>"}<p class=dim>Shared with JenoXx Client.</p>`);
	}
}
