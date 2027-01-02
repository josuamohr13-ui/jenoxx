/*
 * JenoXx-Bot in Dev JenoXx: liest einen Bericht mit Log, Mods und Einstellungen und macht daraus
 *   say   was passiert ist, in einfachen Worten
 *   clues was ihm im Log aufgefallen ist
 *   plan  was das Team der Reihe nach tun sollte
 *   text  fertige Antwort fuer den Spieler (de / en)
 * Alles feste Regeln, kein Sprachmodell: er erfindet nichts und schickt auch nichts selbst weiter.
 */

/** Antwort an den Spieler, je Regel aus devfix.js. Nur was ein Spieler wirklich tun kann. */
const TELL = {
	ram: ["Minecraft hatte zu wenig Arbeitsspeicher. Klick auf die Lösung, dann bekommt es mehr.", "Minecraft ran out of memory. Click the fix and it gets more."],
	vm: ["Minecraft darf gerade mehr Arbeitsspeicher benutzen, als dein PC frei hat. Die Lösung stellt das richtig ein.", "Minecraft is allowed to use more memory than your PC has free. The fix sets it correctly."],
	java: ["Dein eingestelltes Java passt nicht zu dieser Minecraft-Version. Mit der Lösung nimmt der Launcher das richtige.", "Your Java does not match this Minecraft version. With the fix the launcher uses the right one."],
	files: ["Eine Datei ist beschädigt, meist durch einen abgebrochenen Download. Die Lösung lädt sie neu.", "A file is damaged, usually from an interrupted download. The fix downloads it again."],
	deps: ["Zwei deiner Mods passen nicht zusammen oder es fehlt eine.", "Two of your mods do not fit together, or one is missing."],
	mixin: ["Eine deiner Mods passt nicht zu dieser Minecraft-Version.", "One of your mods does not fit this Minecraft version."],
	shader: ["Dein Shader läuft auf deiner Grafikkarte nicht. Ohne ihn startet das Spiel wieder. Probier danach einen anderen.", "Your shader does not run on your graphics card. Without it the game starts again. Try another one afterwards."],
	atlas: ["Dein Resource Pack ist zu groß für deine Grafikkarte. Nimm eine kleinere Auflösung.", "Your resource pack is too big for your graphics card. Use a smaller resolution."],
	class: ["Eine deiner Mods ist für eine andere Version gemacht. Aktualisiere sie oder schalte sie aus.", "One of your mods is made for another version. Update it or turn it off."],
	gpu: ["Dein Grafiktreiber hat gestreikt. Aktualisiere ihn bitte und starte den PC neu.", "Your graphics driver had a problem. Please update it and restart your PC."],
	hang: ["Dein Spiel hat zu lange gerechnet. Eine kleinere Sichtweite hilft.", "Your game was busy for too long. A lower render distance helps."],
	net: ["Die Verbindung war weg. Prüf dein Internet und verbinde dich neu.", "The connection was lost. Check your internet and reconnect."],
};
const OURS = ["Das war ein Fehler von uns, nicht von dir. Wir beheben ihn. Du bekommst das Update von selbst, wenn du den Launcher neu startest.", "This was our mistake, not yours. We are fixing it. You get the update by itself when you restart the launcher."];
const ASK = ["Danke für deine Meldung! Damit wir es finden: Was hast du genau davor gemacht? Passiert es jedes Mal? Und passiert es auch ohne deine anderen Mods?", "Thanks for your report! To find it: What did you do right before? Does it happen every time? And does it also happen without your other mods?"];

/** Meldungen in eigenen Worten: Thema -> was das Team tut, was man antwortet. */
const TOPICS = [
	[/fps|lag|ruckel|stutter|slow|langsam|performance/i, "Es geht um FPS oder Ruckeln.", "Auf Sichtweite, Shader und Arbeitsspeicher schauen. Bei vielen Meldungen die neueste Version messen.", ["Danke! Probier bitte eine Sichtweite von 10 bis 12 und schalte den Shader einmal aus. Wird es besser, schreib uns, was geholfen hat.", "Thanks! Please try a render distance of 10 to 12 and turn your shader off once. If it gets better, tell us what helped."]],
	[/shop|kauf|bought|paid|bezahl|guthaben|credit|ko-?fi|paypal/i, "Es geht um einen Kauf oder Guthaben.", "Den Spieler öffnen und unter Käufe nachsehen. Fehlt etwas, entscheidet der Besitzer.", ["Danke, wir schauen uns deinen Kauf an. Schreib uns bitte, wann du bezahlt hast und welcher Minecraft-Name in der Nachricht stand.", "Thanks, we are checking your purchase. Please tell us when you paid and which Minecraft name was in the message."]],
	[/log ?in|sign ?in|anmeld|einlogg|account|konto|microsoft/i, "Es geht um die Anmeldung.", "Prüfen, ob sich andere gerade anmelden können. Wenn nur einer betroffen ist, liegt es meist an seinem Konto.", ["Melde dich im Launcher bitte einmal ab und wieder an. Geht es dann noch nicht, schreib uns, was genau auf dem Bildschirm steht.", "Please sign out of the launcher and sign in again. If it still fails, tell us exactly what the screen says."]],
	[/start(et|s)? nicht|won'?t (start|launch|open)|not (start|launch|open)ing|öffnet nicht|crash|absturz|stürzt/i, "Das Spiel startet nicht oder stürzt ab.", "Im Log die erste rote Zeile ansehen. Ohne Log nach einem fragen.", ["Öffne im Launcher bitte „Dateien prüfen“ und starte neu. Kommt es wieder, schick uns die Meldung noch einmal mit Log.", "Please run “Check files” in the launcher and start again. If it comes back, send the report again with the log."]],
	[/cosmetic|cape|umhang|flügel|wings|emote|hut\b|hat\b|pet\b/i, "Es geht um Cosmetics oder Emotes.", "Das Teil im Spiel selbst anziehen und mit denselben Mods nachstellen.", ["Danke! Welches Teil ist es, und was sieht falsch aus? Ein Screenshot hilft uns am meisten.", "Thanks! Which item is it, and what looks wrong? A screenshot helps us the most."]],
	[/wünsch|feature|idee|idea|suggest|could you add|bitte.*(hinzu|einbau)/i, "Das ist ein Wunsch, kein Fehler.", "Auf die Ideenliste setzen und danach als erledigt markieren.", ["Coole Idee, danke! Wir haben sie aufgeschrieben.", "Cool idea, thanks! We wrote it down."]],
];

/** Mods, die nicht zusammen laufen. */
const CLASH = [["sodium", "optifabric"], ["iris", "optifabric"], ["sodium", "vulkanmod"], ["iris", "vulkanmod"], ["sodium", "canvas"], ["iris", "canvas"]];
/** Zeilen, die fast jeder im Log hat und die nichts bedeuten. */
const NOISE = /Couldn't load tag|missing following references|Unable to load model|Missing sound|No data fixer|Ignored advancement|Couldn't parse element|authlib|Failed to fetch (user )?propert|realms|Narrator|@Mixin target .* was not found/i;
const seconds = (l) => { const m = /^\[(\d\d):(\d\d):(\d\d)/.exec(l); return m ? m[1] * 3600 + m[2] * 60 + +m[3] : -1; };
const short = (s, n) => (s.length > n ? s.slice(0, n - 1).trim() + "…" : s);

/** Was im Log, im Absturzbericht und bei den Einstellungen auffaellt. Wichtiges zuerst, hoechstens 7. */
export function clues(d) {
	const out = [], log = String(d.log || ""), lines = log.split("\n"), crash = String(d.crash || "") + "\n" + String(d.text || ""), info = d.info || {}, ids = new Set((d.mods || []).map((m) => m[0]));
	const add = (k, t) => out.push({ k, t });
	for (const [a, b] of CLASH) if (ids.has(a) && ids.has(b)) add("clash", `${a} und ${b} laufen nicht zusammen. Eine davon muss raus.`);
	const ram = /^(\d+) MB(?: \/ (\d+) MB)?/.exec(String(info.RAM || ""));
	if (ram) {
		const mine = +ram[1], all = +ram[2] || 0;
		if (mine && mine < 3000 && ids.size > 60) add("ram", `Nur ${mine} MB für Minecraft bei ${ids.size} Mods. Das ist knapp, gut wären 4000 bis 6000 MB.`);
		else if (all && mine > all * 0.7) add("ramhigh", `Minecraft darf ${mine} von ${all} MB nehmen. Für Windows bleibt dann zu wenig übrig.`);
	}
	const sight = /renderDistance (\d+)/.exec(String(info["Game settings"] || ""));
	if (sight && +sight[1] > 20) add("view", `Die Sichtweite steht auf ${sight[1]}. Das braucht sehr viel Arbeitsspeicher und FPS.`);
	const pack = lines.map((l) => /Using shaderpack: (.+)/.exec(l)).filter(Boolean).pop();
	if (pack) add("shader", "Shader war an: " + short(pack[1].trim(), 60) + ".");
	const screen = /Screen name: (\S+)/.exec(crash), entity = /Entity Type: ([^\n(]+)/.exec(crash), block = /Block: Block\{([^}]+)\}/.exec(crash);
	if (screen && !/null|~~/.test(screen[1])) add("screen", "Offen war das Menü " + screen[1].split(".").pop() + ".");
	if (entity) add("entity", "Es ging um dieses Objekt: " + short(entity[1].trim(), 60) + ".");
	if (block) add("block", "Es ging um diesen Block: " + short(block[1].trim(), 60) + ".");
	const gpu = /(?:Backend API|GL Renderer|Graphics card #0 name): ([^\n]+)/.exec(crash) || (info.GPU ? [0, String(info.GPU)] : null);
	if (gpu && /Microsoft Basic|GDI Generic|llvmpipe/i.test(gpu[1])) add("gpu", "Es ist kein richtiger Grafiktreiber installiert (" + short(gpu[1].trim(), 50) + ").");
	const first = lines.map(seconds).find((x) => x >= 0), last = lines.map(seconds).filter((x) => x >= 0).pop();
	if (first !== undefined && last !== undefined) {
		const s = (last - first + 86400) % 86400, world = /Connecting to |Starting integrated minecraft server/i.test(log), menu = /Sound engine started|Created: \d+x\d+/i.test(log);
		const where = world ? (/Starting integrated minecraft server/i.test(log) ? "in einer eigenen Welt" : "auf einem Server") : menu ? "im Menü" : "beim Starten";
		add("when", s < 60 && !world ? "Es passierte " + where + ", nach " + s + " Sekunden." : "Der Spieler war " + where + (s >= 120 ? " und spielte schon " + Math.round(s / 60) + " Minuten." : "."));
	}
	const same = new Map();
	for (const l of lines) {
		const m = /\/(?:ERROR|FATAL)\]:? ?(?:\([^)]*\) )?(.+)/.exec(l);
		if (!m || NOISE.test(m[1])) continue;
		const key = m[1].replace(/\d+|0x[0-9a-f]+/gi, "#").slice(0, 70), e = same.get(key) || { n: 0, t: m[1].trim() };
		e.n++;
		same.set(key, e);
	}
	const top = [...same.values()].sort((a, b) => b.n - a.n)[0];
	if (top) add("error", (top.n > 1 ? top.n + "× im Log: " : "Im Log steht: ") + short(top.t, 130));
	return out.slice(0, 7);
}

/**
 * Aus Analyse und Spuren wird der Rat.
 * b: { kind, title, text, count, people, status, newest, last (neueste betroffene beta), log (gibt es eins), sent (schon geschickte Loesungen), record }, ana: aus analyze()
 */
export function advise(b, ana) {
	const list = ana.clues || [], has = (k) => list.some((c) => c.k === k), say = [], plan = [], who = b.people === 1 ? "1 Spieler" : b.people + " Spieler", top = ana.suspects[0], add = (t, go) => plan.push(go ? { t, go } : { t });
	let text = TELL[ana.rule] || ASK;
	if (b.kind === "report" && !ana.rule) {
		const topic = TOPICS.find(([re]) => re.test(b.text));
		say.push(topic ? topic[1] : "Das hat ein Spieler selbst geschrieben. Ein bekannter Fehler steckt nicht drin.");
		add(topic ? topic[2] : "Die Meldung unten lesen und im Spiel nachstellen.");
		text = topic ? topic[3] : ASK;
		if (!b.log) add("Ohne Log bleibt es Raten. Frag danach, der Text unten ist fertig.", "text");
		else add("Dem Spieler antworten. Der Text unten ist fertig.", "text");
		return { say, clues: list, plan, text: { de: text[0], en: text[1] } };
	}
	say.push(ana.cause || "Diesen Fehler kenne ich noch nicht.");
	if (ana.ours) {
		say.push("Der Fehler steckt in unserem eigenen Code. Der Spieler kann nichts dafür.");
		text = OURS;
		if (b.newest && b.last && b.last < b.newest) add(`In beta.${b.newest} kam er noch nicht vor. Prüf zuerst, ob er schon behoben ist.`);
		add(ana.code ? `${ana.code.file} bei Zeile ${ana.code.line} öffnen. ${ana.dev}` : ana.dev, ana.code ? "code" : "");
		add("Für Claude kopieren und beheben lassen.", "copy");
		add("Den Spielern sagen, dass wir dran sind.", "text");
		add("Nach dem Update unten „Behoben“ schicken. Das sagt den Spielern Bescheid und hakt den Fehler ab.");
	} else if (ana.steps.length) {
		if (top && ana.steps.some((s) => s.do === "modoff")) {
			say.push(`Am ehesten ist es ${top.name}: ${top.why[0]}.`);
			text = [text === ASK ? "" : text[0] + " ", text === ASK ? "" : text[1] + " "].map((t, i) => t + (i ? `It looks like ${top.name} is the cause. Turn it off with the fix, or look for a newer version.` : `Wahrscheinlich ist es ${top.name}. Schalte sie mit der Lösung aus oder such eine neuere Version.`));
		}
		if (b.sent) add("Eine Lösung ist schon unterwegs. Warte ab, ob sie hilft, bevor du noch eine schickst.");
		else add(ana.sure >= 2 ? "Lösung schicken. Die passenden Schritte sind unten schon angekreuzt." : "Ich bin mir nicht sicher. Schick die Lösung zuerst nur einem Spieler.", "fix");
		if (b.record.again > b.record.helped) add(`Diese Lösung hat bisher öfter nicht geholfen (${b.record.again}× gegen ${b.record.helped}×). Nimm lieber einen anderen Weg.`);
		add(b.people > 2 && top ? `${who} haben das. Teste ${top.name} einmal selbst mit JenoXx.` : "Kommt es danach wieder, steht es hier unter „Schon geschickt“.");
	} else {
		if (top) say.push(`Auffällig ist ${top.name}: ${top.why[0]}.`);
		else if (!b.log) say.push("Es kam kein Log mit, deshalb sehe ich nur den kurzen Bericht.");
		add(TELL[ana.rule] ? "Dem Spieler antworten. Er kann es selbst lösen." : "Den Spieler fragen, was er davor gemacht hat.", "text");
		if (!ana.rule) add("Für Claude kopieren, dort steht alles zusammen drin.", "copy");
	}
	if (has("clash")) plan.unshift({ t: list.find((c) => c.k === "clash").t });
	if (has("ram") && ana.rule !== "ram") add("Auch den Arbeitsspeicher erhöhen, der ist bei so vielen Mods knapp.");
	if (b.status === "back") say.push("Achtung: Der Fehler war schon behoben und ist wieder da.");
	return { say, clues: list, plan: plan.slice(0, 5), text: { de: text[0], en: text[1] } };
}
