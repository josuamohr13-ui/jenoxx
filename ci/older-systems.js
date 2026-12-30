// older-systems.js <adresse> <kanal> <ordner systems> <ordner older>
// Fehlt dieses Mal der Launcher fuer Mac (GitHub hatte keinen Mac frei), die letzte veroeffentlichte Datei weiter anbieten.
// Sie steht in update.json unter launcher.older: Webseite und /dl/ nutzen sie, das Selbst-Update nicht.
const fs = require("fs"), path = require("path"), { createHash } = require("crypto");
const [site, channel, have, out] = process.argv.slice(2);
(async () => {
	const old = (await (await fetch(site + "/" + channel + "/update.json?t=" + Date.now())).json()).launcher || {};
	fs.mkdirSync(out, { recursive: true });
	for (const k of ["darwin-arm64", "darwin-amd64", "darwin-arm64-dmg", "darwin-amd64-dmg"]) {
		if (fs.existsSync(path.join(have, k.endsWith("-dmg") ? k.replace("-dmg", ".dmg") : k + ".zip"))) continue;
		const f = (old.systems || {})[k] || (old.older || {})[k];
		if (!f) { console.log("Mac: keine aeltere Datei fuer " + k); continue; }
		const b = Buffer.from(await (await fetch(f.url)).arrayBuffer()), name = path.basename(new URL(f.url).pathname);
		if (createHash("sha256").update(b).digest("hex") !== f.sha256 || !/^JenoXxClient-[0-9A-Za-z.-]+\.(zip|dmg)$/.test(name)) { console.log("Mac: aeltere Datei passt nicht, " + k); continue; }
		fs.writeFileSync(path.join(out, name), b);
		console.log("Mac: behalte " + name);
	}
})().catch((e) => console.log("Mac: aeltere Dateien nicht geholt (" + e.message + ")"));
