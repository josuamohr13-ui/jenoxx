/*
 * Dev JenoXx: Fehler verstehen und beheben. Aus Bericht, Log und Mod-Liste wird
 *   - eine Ursache mit Begruendung und wie sicher sie ist (3 sicher, 2 wahrscheinlich, 1 Vermutung)
 *   - eine Loesung, die der Launcher des Spielers mit einem Klick ausfuehren kann (steps)
 *   - die Stelle im eigenen Code
 *
 * steps sind nur Namen aus STEPS. Was genau passiert, steht fest im Launcher (launcher/fix.go); der Spieler klickt immer selbst.
 */

/** Was der Launcher kann. modoff braucht dazu id (Mod-ID). */
export const STEPS = { ram: "Mehr Arbeitsspeicher geben", ramless: "Arbeitsspeicher senken", modoff: "Mod ausschalten", update: "JenoXx Mod aktualisieren", repair: "Dateien prüfen und reparieren", shaderoff: "Shader ausschalten", packsoff: "Resource Packs ausschalten", jvm: "Java-Einstellungen zurücksetzen", java: "Passendes Java benutzen", view: "Sichtweite senken" };

/** Paket im Bericht -> Name und Mod-ID. */
const PACKAGES = [["dev.jenoxx", "JenoXx", "jenoxxclient"], ["net.caffeinemc", "Sodium", "sodium"], ["me.jellysquid", "Sodium", "sodium"], ["net.irisshaders", "Iris", "iris"], ["net.coderbot", "Iris", "iris"], ["dev.isxander.controlify", "Controlify", "controlify"], ["dev.isxander", "YACL", "yet_another_config_lib_v3"],
	["xaero.map", "Xaero's World Map", "xaeroworldmap"], ["xaero", "Xaero's Minimap", "xaerominimap"], ["com.replaymod", "ReplayMod", "replaymod"], ["com.moulberry.flashback", "Flashback", "flashback"], ["com.moulberry", "Axiom", "axiom"], ["de.maxhenkel", "Simple Voice Chat", "voicechat"], ["gg.essential", "Essential", "essential"], ["org.polyfrost", "OneConfig", "oneconfig"],
	["dev.tr7zw", "tr7zw-Mod", ""], ["com.terraformersmc", "Mod Menu", "modmenu"], ["squeek.appleskin", "AppleSkin", "appleskin"], ["net.fabricmc", "Fabric", ""], ["net.minecraft", "Minecraft", ""], ["com.mojang", "Minecraft", ""], ["org.lwjgl", "Grafik (LWJGL)", ""], ["java", "Java", ""], ["jdk", "Java", ""], ["sun", "Java", ""], ["it.unimi", "Java", ""], ["org.spongepowered", "Fabric", ""], ["io.netty", "Netzwerk", ""]];
const packageOf = (f) => PACKAGES.find(([p]) => f.startsWith(p + "."));

export function areaOf(frame) {
	const p = packageOf(frame);
	if (p) return p[1] === "JenoXx" ? "JenoXx: " + (/client\.(?:mixin\.)?([A-Za-z0-9]+)/.exec(frame) || [, "?"])[1] : p[1];
	return frame.split(".").slice(0, 3).join(".");
}

/**
 * Regeln: k = Kennung, sure = wie eindeutig der Text ist, steps = was dem Spieler hilft ("mod" = die verdaechtige Mod ausschalten).
 * Reihenfolge zaehlt: das Eindeutige zuerst.
 */
const RULES = [
	{ k: "ram", sure: 3, re: /OutOfMemoryError|Java heap space|GC overhead/i, title: "Zu wenig Arbeitsspeicher", cause: "Minecraft hat allen zugeteilten RAM verbraucht.", player: "Mehr RAM einstellen und die Sichtweite senken.", dev: "Kommt es oft vor: nach Listen und Texturen suchen, die nie geleert werden.", steps: ["ram", "view"] },
	{ k: "vm", sure: 3, re: /Could not reserve enough space|Invalid maximum heap size|Too small initial heap|Could not create the Java Virtual Machine|occurred during initialization of VM/i, title: "Java startet nicht", cause: "Der eingestellte RAM ist größer als frei ist, oder die Java-Argumente stimmen nicht.", player: "RAM senken und die Java-Argumente zurücksetzen.", dev: "Kein Fehler in unserem Code.", steps: ["ramless", "jvm"] },
	{ k: "java", sure: 3, re: /UnsupportedClassVersionError|compiled by a more recent version of the Java|Unsupported major\.minor/i, title: "Falsche Java-Version", cause: "Das eingestellte Java ist zu alt für diese Minecraft-Version.", player: "Den eigenen Java-Pfad entfernen, dann nimmt der Launcher das passende.", dev: "Kein Fehler in unserem Code.", steps: ["java"] },
	{ k: "files", sure: 3, re: /zip END header not found|invalid LOC header|invalid CEN header|Error opening zip file|ZipException|Could not find or load main class|Unable to access jarfile/i, title: "Beschädigte Dateien", cause: "Eine Datei ist kaputt, meist nach einem abgebrochenen Download.", player: "Dateien prüfen und neu laden lassen.", dev: "Kein Fehler in unserem Code.", steps: ["repair"] },
	{ k: "deps", sure: 3, re: /Some of your mods are incompatible|Incompatible mod set|Mod resolution failed|Missing or unsupported mandatory|Duplicate mod/i, title: "Mods passen nicht zusammen", cause: "Fabric hat beim Start Mods gefunden, die fehlen, doppelt sind oder nicht zur Version passen.", player: "Die genannte Mod ausschalten oder aktualisieren.", dev: "Steht jenoxxclient im Bericht: Abhängigkeiten in fabric.mod.json prüfen.", steps: ["mod"] },
	{ k: "mixin", sure: 2, re: /Mixin apply|InvalidInjection|MixinApplyError|InjectionError|Mixin transformation|Critical injection failure/i, title: "Mod passt nicht zu dieser Version", cause: "Eine Mod wollte Minecraft an einer Stelle ändern, die es so nicht gibt.", player: "Die genannte Mod aktualisieren oder ausschalten.", dev: "Den Mixin für diese Minecraft-Version prüfen und require = 0 setzen.", steps: ["mod", "update"] },
	{ k: "shader", sure: 2, re: /ShaderCompileException|Failed to (?:compile|load|create) (?:shader|the shader|shaderpack)|shader compilation failed|Failed to link program/i, title: "Shader geht nicht", cause: "Der eingeschaltete Shader lässt sich auf dieser Grafikkarte oder Version nicht laden.", player: "Shader ausschalten oder einen anderen nehmen.", dev: "Prüfen, ob unsere eigenen Shader für diese Version stimmen.", steps: ["shaderoff"] },
	{ k: "atlas", sure: 2, re: /StitcherException|Unable to fit:|Maybe try a lower resolution resourcepack/i, title: "Resource Pack ist zu groß", cause: "Die Texturen passen nicht mehr in den Speicher der Grafikkarte.", player: "Resource Packs ausschalten oder eine kleinere Auflösung nehmen.", dev: "Kein Fehler in unserem Code.", steps: ["packsoff"] },
	{ k: "class", sure: 2, re: /NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|ClassNotFoundException|AbstractMethodError|IncompatibleClassChangeError/i, title: "Falsche Version einer Mod", cause: "Ein Programmteil fehlt. Meist ist eine Mod für eine andere Minecraft-Version gebaut.", player: "Die genannte Mod aktualisieren oder ausschalten.", dev: "Methode in dieser Minecraft-Version umbenannt. Port prüfen.", steps: ["mod", "update"] },
	{ k: "gpu", sure: 2, re: /GLFW error|Pixel format not|No OpenGL context|WGL:|EXCEPTION_ACCESS_VIOLATION|atio6axx|atig6pxx|nvoglv|ig\d+icd|SIGSEGV/i, title: "Grafiktreiber", cause: "Die Grafikkarte oder ihr Treiber hat gestreikt.", player: "Grafiktreiber aktualisieren und Shader ausschalten.", dev: "Prüfen, ob wir außerhalb des Render-Threads zeichnen.", steps: ["shaderoff"] },
	{ k: "cme", sure: 2, re: /ConcurrentModificationException/i, title: "Liste wurde gleichzeitig geändert", cause: "Ein Programmteil liest eine Liste, während ein anderer sie ändert.", player: "Neu starten. Das passiert meist nur selten.", dev: "Zugriff in den Haupt-Thread legen (mc.execute) oder über eine Kopie laufen.", steps: ["update"] },
	{ k: "pose", sure: 2, re: /Pose stack not empty|Not building|Already building|BufferBuilder/i, title: "Zeichnen nicht sauber beendet", cause: "Ein Zeichenvorgang wurde begonnen, aber nicht beendet.", player: "Die genannte Mod ausschalten.", dev: "Jedes Gfx.push braucht ein Gfx.pop, auch bei vorzeitigem return.", steps: ["mod", "update"] },
	{ k: "npe", sure: 1, re: /NullPointerException/i, title: "Etwas war noch nicht da", cause: "Der Code hat etwas benutzt, das gerade leer war, zum Beispiel Welt oder Spieler beim Verlassen.", player: "Neu starten. Passiert es immer an derselben Stelle: die betroffene Mod ausschalten.", dev: "Vor dem Zugriff auf null prüfen (mc.player, mc.level).", steps: ["mod", "update"] },
	{ k: "index", sure: 1, re: /IndexOutOfBounds/i, title: "Zugriff neben die Liste", cause: "Der Code wollte einen Eintrag lesen, den es nicht gibt.", player: "Neu starten und die betroffene Mod ausschalten.", dev: "Grenzen prüfen, besonders bei leeren Listen.", steps: ["mod", "update"] },
	{ k: "hang", sure: 2, re: /Watching Server|server tick took|deadlock/i, title: "Spiel hing fest", cause: "Ein Rechenschritt hat zu lange gedauert.", player: "Sichtweite senken, weniger Mods.", dev: "Lange Arbeit in einen eigenen Thread legen.", steps: ["view"] },
	{ k: "draw", sure: 1, re: /Ticking (entity|block entity|screen)|Rendering (entity|screen|overlay|item)/i, title: "Fehler beim Zeichnen oder Berechnen", cause: "Ein bestimmtes Objekt oder Menü bringt das Spiel zum Absturz.", player: "Das betroffene Menü oder Objekt meiden, Mods aktualisieren.", dev: "Im Bericht steht unter „Details“, welches Objekt es war.", steps: ["mod", "update"] },
	{ k: "net", sure: 2, re: /Timed out|ConnectException|UnknownHost|SocketException/i, title: "Verbindung", cause: "Das Internet oder ein Server hat nicht geantwortet.", player: "Internet prüfen und neu verbinden.", dev: "Netzwerkfehler abfangen, statt sie weiterzugeben.", steps: [] },
];

const cleanFrame = (l) => l.replace(/^at /, "").replace(/^(knot|app|TRANSFORMER)[^/]*\/+/, "").replace(/\(.*$/, "");

/** Aus dem Text: Titel, Bereich, Kennung und Loesung. */
export function diagnose(kind, text) {
	const lines = text.split("\n").map((l) => l.trim());
	if (kind === "report") return { title: (lines[0] || "Meldung").slice(0, 120), area: "Meldung von Spielern", cause: "", player: "", dev: "", rule: "", key: "r:" + lines.join(" ").toLowerCase().replace(/[^a-zäöüß0-9]+/g, " ").slice(0, 160) };
	const exc = lines.find((l) => /^(Caused by: )?[\w.$]+(Exception|Error|Throwable)\b/.test(l)) || lines[0] || "Unbekannt";
	const caused = lines.filter((l) => /^Caused by: /.test(l)).pop();
	const main = (caused || exc).replace(/^Caused by: /, "");
	const from = lines.indexOf(caused || exc);
	const frames = lines.slice(Math.max(0, from)).filter((l) => /^at /.test(l)).map(cleanFrame);
	const all = lines.filter((l) => /^at /.test(l)).map(cleanFrame);
	const ours = frames.find((f) => f.startsWith("dev.jenoxx.")) || all.find((f) => f.startsWith("dev.jenoxx."));
	const other = frames.find((f) => !/^(java|jdk|sun|net\.minecraft|com\.mojang|org\.lwjgl)\./.test(f));
	const spot = ours || other || frames[0] || "";
	const rule = RULES.find((r) => r.re.test(text));
	const cls = main.split(/[:\s]/)[0].split(".").pop();
	return {
		title: (rule ? rule.title : cls) + (spot && !(rule && ["Java", "Fabric"].includes(areaOf(spot))) ? " in " + areaOf(spot) : ""), area: spot ? areaOf(spot) : "?", spot, error: main.slice(0, 240), ours: !!ours, rule: rule ? rule.k : "",
		cause: rule ? rule.cause : "Diesen Fehler kennt die Liste noch nicht.", player: rule ? rule.player : "Mods aktualisieren und zuletzt hinzugefügte ausschalten.", dev: rule ? rule.dev : "Die erste Zeile mit dev.jenoxx im Bericht ansehen.",
		key: "c:" + cls + "|" + spot,
	};
}

/** "1.0.0-beta.114+1.21.11" -> 114; ohne Nummer 0 */
export const beta = (v) => Number((/beta\.(\d+)/.exec(v || "") || [])[1] || 0);

const NOT_MODS = new Set(["minecraft", "java", "fabricloader", "fabric-api", "fabric", "jenoxxclient", "mixinextras"]);

/**
 * Genaue Pruefung mit Log und Mod-Liste.
 * d: { kind, text, v, mc, log, crash, mods: [[id, name, version]] }, newest = neueste beta-Nummer, common = Mods, die alle Berichte dieses Fehlers gemeinsam haben
 */
export function analyze(d, newest = 0, common = []) {
	const text = String(d.text || ""), log = String(d.log || ""), all = text + "\n" + String(d.crash || ""), mods = d.mods || [];
	const why = [], sus = new Map(), nameOf = (id) => (mods.find((m) => m[0] === id) || [])[1] || (PACKAGES.find((p) => p[2] === id) || [])[1] || id;
	const blame = (id, n, reason) => {
		id = String(id || "").toLowerCase().replace(/[^a-z0-9_-]/g, "").slice(0, 64);
		if (!id || NOT_MODS.has(id) || id.startsWith("fabric-")) return;
		if (mods.length && !mods.some((m) => m[0] === id)) return; // nicht installiert, dann ist es die auch nicht
		const s = sus.get(id) || { id, name: nameOf(id), score: 0, why: [] };
		s.score += n;
		if (!s.why.includes(reason)) s.why.push(reason);
		sus.set(id, s);
	};
	const base = diagnose(d.kind === "report" ? "crash" : d.kind, d.kind === "report" ? "Meldung" : text);
	let rule = d.kind === "report" ? null : RULES.find((r) => r.re.test(text)) || RULES.find((r) => r.re.test(String(d.crash || "").slice(0, 20000)));
	const errors = log.split("\n").filter((l) => /\/(ERROR|FATAL)\]|Exception|Caused by|^\s*- (Replace|Install|Remove)/.test(l)).slice(-400).join("\n");
	if (!rule) { // das Log verraet es manchmal, auch bei Meldungen ohne Bericht; nur das wirklich Eindeutige
		rule = RULES.find((r) => r.sure === 3 && r.re.test(errors)) || RULES.find((r) => ["mixin", "shader", "atlas"].includes(r.k) && r.re.test(errors));
		if (rule) why.push("Das steht so im Log, nicht im Bericht selbst.");
	}
	const seen = all + "\n" + errors;
	for (const m of seen.matchAll(/Mixin apply for mod ([\w-]+) failed/g)) blame(m[1], 6, "Fabric nennt sie als Ursache");
	for (const m of seen.matchAll(/from mod ([\w-]+)\b[^\n]{0,80}(?:failed|FAILED|conflict)/g)) blame(m[1], 5, "ihr Eingriff ins Spiel ist gescheitert");
	for (const m of seen.matchAll(/Mod '([^']+)' \(([\w-]+)\)[^\n]*?\brequires\b/g)) blame(m[2], 6, "ihr fehlt etwas oder sie passt nicht zur Version");
	for (const m of seen.matchAll(/(?:Replace|Remove) mod '[^']+' \(([\w-]+)\)/g)) blame(m[1], 6, "Fabric schlägt vor, sie zu tauschen oder zu entfernen");
	const sm = /Suspected Mods?:([^\n]*(?:\n[ \t]+[^\n]+){0,6})/.exec(all);
	if (sm) for (const m of sm[1].matchAll(/\(([\w-]+)\)/g)) blame(m[1], 3, "der Absturzbericht nennt sie verdächtig");
	const lines = text.split("\n").map((l) => l.trim()), last = lines.map((l) => /^Caused by: /.test(l)).lastIndexOf(true), frames = lines.slice(Math.max(0, last)).filter((l) => /^at /.test(l)).slice(0, 14);
	frames.forEach((raw, i) => {
		const f = cleanFrame(raw), h = /\$(?:[a-z]{3}\d{3}|[a-z0-9]{6})\$([\w-]+?)\$/.exec(raw), p = packageOf(f), w = i < 3 ? 4 : i < 8 ? 2 : 1;
		if (h) blame(h[1], w, "ihr Eingriff ist im Bericht zu sehen");
		if (p) return void (p[2] && p[2] !== "jenoxxclient" && blame(p[2], w, "ihr Code steht im Bericht"));
		const parts = f.toLowerCase().split(".").slice(0, 5).map((x) => x.replace(/[^a-z0-9]/g, "")), m = mods.find((x) => x[0].length > 3 && parts.includes(x[0].toLowerCase().replace(/[^a-z0-9]/g, "")));
		if (m) blame(m[0], w, "ihr Code steht im Bericht");
	});
	for (const id of common.slice(0, 3)) if (rule && rule.steps.includes("mod")) blame(id, 2, "alle Betroffenen haben sie, die meisten anderen nicht");
	const suspects = [...sus.values()].sort((a, b) => b.score - a.score).slice(0, 4), top = suspects[0];
	const ours = d.kind !== "report" && base.ours && !(top && top.score >= 6), old = newest && beta(d.v) && beta(d.v) < newest;
	// wie sicher
	let sure = rule ? rule.sure : 0;
	if (rule && rule.steps.includes("mod")) sure = top && top.score >= 6 && !ours ? 3 : top && top.score >= 4 && !ours ? 2 : Math.min(rule.sure, 1);
	if (ours && sure < 3) sure = Math.max(sure, 2);
	if (rule) why.unshift(`Der Bericht passt zu „${rule.title}“.`);
	if (ours) why.push("Unser eigener Code steht im Bericht: " + base.spot.replace(/^dev\.jenoxx\.client\./, "") + ".");
	else if (top) why.push(`${top.name}: ${top.why.join(", ")}.`);
	if (old) why.push(`Der Spieler hat beta.${beta(d.v)}, neu ist beta.${newest}.`);
	// Loesung zum Anklicken
	const steps = [];
	for (const s of (rule || { steps: old ? ["update"] : [] }).steps) {
		if (s === "mod") { if (top && !ours && top.score >= 4) steps.push({ do: "modoff", id: top.id, name: top.name }); }
		else if (s === "update") { if (old && (ours || !top)) steps.push({ do: "update" }); }
		else steps.push({ do: s });
	}
	return { rule: rule ? rule.k : "", cause: rule ? rule.cause : base.cause, player: rule ? rule.player : base.player, dev: rule ? rule.dev : base.dev, sure, why, suspects: suspects.map(({ id, name, why: w }) => ({ id, name, why: w })), steps, ours, code: codeOf(text, d.mc) };
}

/** Datei und Zeile im eigenen Code, mit Link zu GitHub. Die Zeile gilt fuer die Version des Spielers. */
export function codeOf(text, mc) {
	const m = /dev\.jenoxx\.client\.((?:[a-z]\w*\.)*)([A-Z]\w*)[\w.$]*\((\w+)\.java:(\d+)\)/.exec(text);
	if (!m) return null;
	const file = "src/main/java/dev/jenoxx/client/" + m[1].replace(/\./g, "/") + m[3] + ".java", dir = !mc || mc === "1.21.4" || !/^[\d.]+$/.test(mc) ? "client-mod/" : "client-mod-versions/" + mc + "/";
	return { file: m[3] + ".java", line: +m[4], url: "https://github.com/josuamohr13-ui/jenoxx/blob/main/" + dir + file + "#L" + m[4] };
}

/** Schritte von der Seite pruefen: nur Bekanntes, jedes hoechstens einmal (modoff je Mod). */
export function cleanSteps(a) {
	const out = [];
	for (const s of Array.isArray(a) ? a.slice(0, 12) : []) {
		if (!s || !Object.hasOwn(STEPS, s.do)) continue;
		const id = s.do === "modoff" ? String(s.id || "").toLowerCase() : "";
		if (s.do === "modoff" && (!/^[a-z0-9_-]{2,64}$/.test(id) || NOT_MODS.has(id))) continue;
		if (out.some((x) => x.do === s.do && (x.id || "") === id)) continue;
		out.push(id ? { do: s.do, id, name: String(s.name || id).replace(/[\u0000-\u001f<>]/g, "").slice(0, 60) } : { do: s.do });
	}
	return out.slice(0, 6);
}

/** Gepacktes JSON vom Launcher (Base64, gzip): { log, crash, mods, info }. Hoechstens 4 MB ausgepackt. */
export async function unpack(s) {
	const raw = Uint8Array.from(atob(s.replace(/-/g, "+").replace(/_/g, "/")), (c) => c.charCodeAt(0)), rd = new Blob([raw]).stream().pipeThrough(new DecompressionStream("gzip")).getReader(), dec = new TextDecoder();
	let out = "", n = 0;
	for (;;) {
		const { done, value } = await rd.read();
		if (done) break;
		if ((n += value.length) > 4 << 20) { await rd.cancel(); throw new Error("zu gross"); }
		out += dec.decode(value, { stream: true });
	}
	const j = JSON.parse(out + dec.decode()), str = (x) => (typeof x === "string" ? x : "");
	return { log: str(j.log), crash: str(j.crash), mods: (Array.isArray(j.mods) ? j.mods : []).slice(0, 600).filter((m) => Array.isArray(m) && typeof m[0] === "string").map((m) => [m[0].toLowerCase().slice(0, 64), String(m[1] || m[0]).slice(0, 80), String(m[2] || "").slice(0, 40)]),
		info: Object.fromEntries(Object.entries(j.info && typeof j.info === "object" ? j.info : {}).slice(0, 20).map(([k, v]) => [String(k).slice(0, 40), String(v).slice(0, 600)])) };
}
