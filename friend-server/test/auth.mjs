// Test der Anmeldung per Spieler-Schluessel (src/auth.js):  node test/auth.mjs
// Profil-Teil mit echten, von Mojang signierten Daten; Zertifikat mit einem Test-Schluessel statt Mojangs.
import { generateKeyPairSync, sign } from "node:crypto";
import { verifyKeyAuth, CHALLENGE_PREFIX } from "../src/auth.js";

const UUID = "069a79f444e94726a5befca90e38aaf5"; // Notch (oeffentliches Profil)
const r = await fetch("https://sessionserver.mojang.com/session/minecraft/profile/" + UUID + "?unsigned=false");
if (r.status !== 200) throw new Error("Mojang profile fetch " + r.status);
const tex = (await r.json()).properties.find((x) => x.name === "textures");

const mojang = generateKeyPairSync("rsa", { modulusLength: 2048 }); // steht fuer Mojangs Zertifikats-Schluessel
const player = generateKeyPairSync("rsa", { modulusLength: 2048 });
const certKeys = [mojang.publicKey.export({ type: "spki", format: "der" }).toString("base64")];
const pubDer = player.publicKey.export({ type: "spki", format: "der" });
const expires = Date.now() + 3600_000;

function cert(uuid, exp) {
	const b = Buffer.alloc(24);
	b.writeBigUInt64BE(BigInt("0x" + uuid.slice(0, 16)), 0);
	b.writeBigUInt64BE(BigInt("0x" + uuid.slice(16)), 8);
	b.writeBigInt64BE(BigInt(exp), 16);
	return sign("sha1", Buffer.concat([b, pubDer]), mojang.privateKey).toString("base64");
}
function line({ uuid = UUID, exp = expires, challenge = "abc123", certUuid = uuid, texValue = tex.value, texSig = tex.signature } = {}) {
	const chSig = sign("sha256", Buffer.from(CHALLENGE_PREFIX + challenge), player.privateKey).toString("base64");
	return ["AUTH_KEY", uuid, pubDer.toString("base64"), String(exp), cert(certUuid, exp), chSig, texValue, texSig];
}

let failed = 0;
async function expect(label, p, want) {
	const res = await verifyKeyAuth(p, "abc123", { certKeys });
	const ok = want === "ok" ? res.name === "Notch" && res.uuid === UUID : res.why === want;
	console.log((ok ? "OK   " : "FAIL ") + label + " -> " + JSON.stringify(res));
	if (!ok) failed++;
}

await expect("gueltige Anmeldung (echtes Mojang-Profil)", line(), "ok");
await expect("falsche Challenge", line({ challenge: "other" }), "challenge signature invalid");
await expect("Zertifikat fuer andere UUID", line({ certUuid: "0".repeat(32) }), "player certificate invalid");
await expect("abgelaufener Schluessel", line({ exp: Date.now() - 1000 }), "player key expired");
await expect("Profil manipuliert", line({ texValue: tex.value.slice(0, -4) + "AAAA" }), "profile signature invalid");
const other = "853c80ef3c3749fdaa49938b674adae6"; // jeb_: Zertifikat passt, Profil gehoert jemand anderem
await expect("Profil eines anderen Spielers", line({ uuid: other }), "profile does not match");
const real = await verifyKeyAuth(line(), "abc123");
console.log((real.why === "player certificate invalid" ? "OK   " : "FAIL ") + "ohne Override (echte Mojang-Schluessel) -> " + JSON.stringify(real));
if (real.why !== "player certificate invalid") failed++;

console.log(failed ? failed + " Fehler" : "Alle Tests bestanden");
process.exit(failed ? 1 : 0);
