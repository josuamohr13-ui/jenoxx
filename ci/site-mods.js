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

// Einstellungen je Mod: MOD.toggle("id", "Text", an) usw. -> [Art, Text, Wert, ...]
const rows = {}, str = '"((?:[^"\\\\]|\\\\.)*)"';
for (const m of settings.matchAll(new RegExp("= (\\w+)\\.(toggle|slider|choice|color)\\(\\s*" + str + ",\\s*" + str + ",\\s*([^;]*);", "g"))) {
  const uni = (s) => s.replace(/\\u([0-9a-fA-F]{4})/g, (_, h) => String.fromCharCode(parseInt(h, 16))).replace(/\\"/g, '"');
  const [, mod, kind, , label, rest] = m.map(uni), a = rest.split(",").map((s) => s.trim()), L = rows[mod] ||= [];
  if (L.length >= 14 || /visibleIf\(\(\) -> !|HIDDEN/.test(rest)) continue;
  if (kind === "toggle") L.push(["t", label, a[0].startsWith("true") ? 1 : 0]);
  else if (kind === "color" && /^0x/i.test(a[0])) L.push(["f", label, "#" + parseInt(a[0], 16).toString(16).padStart(6, "0").slice(-6)]);
  else if (kind === "slider" && a.slice(0, 4).every((x) => /^-?\d+$/.test(x))) {
    const unit = /PCT|"%"/.test(rest) ? " %" : /\bPX\b|"px"/.test(rest) ? " px" : (rest.match(/v \+ "([^"]{1,8})"/) || [])[1] || "";
    L.push(["s", label, +a[3], +a[0], +a[1], +a[2], unit]);
  } else if (kind === "choice") { const o = [...rest.split(/\)\./)[0].matchAll(/"([^"]*)"/g)].map((x) => x[1]); if (o.length > 1) L.push(["c", label, +a[0] || 0, o]); }
}

const mods = [];
fs.mkdirSync(path.join(out, "img/mods"), { recursive: true });
for (const m of settings.matchAll(/ClientModule (\w+) = new ClientModule\(\s*"([^"]+)",\s*"([^"]+)",\s*"((?:[^"\\]|\\.)*)"[\s\S]*?;[ \t]*\r?\n/g)) {
  if (/settingsPage\(\)|hiddenInMenu\(\)/.test(m[0])) continue;
  const [, key, id, name, desc] = m, icon = path.join(icons, id + ".png");
  if (!de[id]) console.error("Kein deutscher Text fuer " + id + " in ci/mods-de.json");
  if (fs.existsSync(icon)) fs.copyFileSync(icon, path.join(out, "img/mods", id + ".png"));
  mods.push({ id, name, cat: cats[id] || "visual", text: de[id] || desc.replace(/\\"/g, '"'), set: rows[key] || [] });
}
if (mods.length < 30) throw new Error("Nur " + mods.length + " Mods gefunden");
fs.writeFileSync(path.join(out, "mods.json"), JSON.stringify(mods));
console.log(mods.length);
