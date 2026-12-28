// Mod-Liste fuer die Webseite direkt aus dem Code der Mod: so passt sie nach jedem Release von selbst.
// node ci/site-mods.js <repo> <ausgabeordner>   schreibt mods.json + img/mods/*.png und gibt die Anzahl aus
const fs = require("fs"), path = require("path");
const [root, out] = process.argv.slice(2);
const java = path.join(root, "client-mod/src/main/java/dev/jenoxx/client");
const icons = path.join(root, "client-mod/src/main/resources/assets/jenoxxclient/textures/gui/mods");
const settings = fs.readFileSync(path.join(java, "Settings.java"), "utf8");
const de = JSON.parse(fs.readFileSync(path.join(root, "ci/mods-de.json"), "utf8"));

const cats = {};
const block = fs.readFileSync(path.join(java, "ModIcons.java"), "utf8").match(/int categoryOf[\s\S]*?default ->/)[0];
for (const m of block.matchAll(/case ([\s\S]*?) -> CAT_(\w+)/g)) for (const id of m[1].matchAll(/"(\w+)"/g)) cats[id[1]] = m[2].toLowerCase();

const mods = [];
fs.mkdirSync(path.join(out, "img/mods"), { recursive: true });
for (const m of settings.matchAll(/new ClientModule\(\s*"([^"]+)",\s*"([^"]+)",\s*"((?:[^"\\]|\\.)*)"[\s\S]*?;[ \t]*\r?\n/g)) {
  if (/settingsPage\(\)|hiddenInMenu\(\)/.test(m[0])) continue;
  const [, id, name, desc] = m, icon = path.join(icons, id + ".png");
  if (!de[id]) console.error("Kein deutscher Text fuer " + id + " in ci/mods-de.json");
  if (fs.existsSync(icon)) fs.copyFileSync(icon, path.join(out, "img/mods", id + ".png"));
  mods.push({ id, name, cat: cats[id] || "visual", text: de[id] || desc.replace(/\\"/g, '"') });
}
if (mods.length < 30) throw new Error("Nur " + mods.length + " Mods gefunden");
fs.writeFileSync(path.join(out, "mods.json"), JSON.stringify(mods));
console.log(mods.length);
