// Sammelt die gesetzten Server-Schluessel (aus GitHub-Secrets) in eine Datei fuer "wrangler secret bulk".
const names = ["PAYPAL_CLIENT_ID","PAYPAL_SECRET","PAYPAL_ENV","STRIPE_SECRET_KEY","STRIPE_WEBHOOK_SECRET","DISCORD_CLIENT_ID","DISCORD_CLIENT_SECRET","DISCORD_BOT_TOKEN","DISCORD_GUILD_ID","DISCORD_PLUS_ROLE_ID","CF_API_KEY"];
const out = {};
for (const n of names) {
	const v = (process.env[n] || "").trim();
	if (v) out[n] = v;
}
require("fs").writeFileSync(process.argv[2], JSON.stringify(out));
console.log("Server-Schluessel gesetzt: " + (Object.keys(out).join(", ") || "keine"));
