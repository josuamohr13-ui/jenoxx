// test-config.js <wrangler.toml> <ziel>: dieselbe Einrichtung fuer den Test-Server (eigener Name, eigener leerer Speicher).
const fs = require("fs"), [from, to] = process.argv.slice(2);
const s = fs.readFileSync(from, "utf8").replace(/\r\n/g, "\n");
const out = s.replace(/^name *= *"([^"]+)"/m, 'name = "$1-test"').replace(/^transferred_classes *=.*$/m, "").replace(/new_sqlite_classes *= *\["Relay"\]/, 'new_sqlite_classes = ["Relay", "FriendHub"]');
if (out.includes("from_script") && /^[^#]*from_script/m.test(out) || !out.includes('"FriendHub"]') || !/^name = "[^"]+-test"/m.test(out)) throw new Error("wrangler.toml sieht anders aus als erwartet");
fs.writeFileSync(to, out);
