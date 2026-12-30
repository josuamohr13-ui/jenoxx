JenoXx Friend Server
====================

Freunde, Gruppen, Chat, Welt-Relay, die Download-Webseite und die
Update-Dateien laufen zusammen in diesem Cloudflare Worker.

Hochgeladen wird er automatisch von GitHub bei jedem Update
(siehe ANLEITUNG.txt). Hier muss man normalerweise nichts tun.

Freunde und Nachrichten bleiben bei Updates erhalten.
Anmeldung mit dem echten Minecraft-Konto (Mojang "hasJoined").

Lokal testen (nur fuer Entwickler, braucht Node.js):
  npm install
  npm run dev      (zweites Fenster: npm test)

JXC+, Shop, Discord und CurseForge
----------------------------------
Funktionieren erst, wenn die Schluessel als Cloudflare-Secrets gesetzt sind
(niemals in den Code schreiben). Im Ordner friend-server:
  npx wrangler secret put PAYPAL_CLIENT_ID         (PayPal: Apps & Credentials, Live)
  npx wrangler secret put PAYPAL_SECRET            (hat Vorrang vor Stripe; die Meldungen richtet der Server selbst ein)
  npx wrangler secret put STRIPE_SECRET_KEY        (Stripe: sk_live_...)
  npx wrangler secret put STRIPE_WEBHOOK_SECRET    (Stripe-Webhook auf https://<adresse>/pay/webhook, Ereignis checkout.session.completed)
  npx wrangler secret put DISCORD_BOT_TOKEN        (Discord-Bot fuer die Rolle JenoXx+, richtet sich selbst ein: https://<adresse>/discord/setup)
     freiwillig: DISCORD_GUILD_ID, DISCORD_PLUS_ROLE_ID (sonst sucht der Bot sie selbst),
     DISCORD_CLIENT_ID / DISCORD_CLIENT_SECRET (Verbinden ohne Code, Redirect: https://<adresse>/discord/callback)
  npx wrangler secret put CF_API_KEY               (CurseForge fuer alle Launcher-Nutzer)
Besitzer (darf JXC+ und Cosmetics vergeben): OWNER, Standard JenoXx_.
Lokaler Test: npx wrangler dev --var ALLOW_OFFLINE:1 --var OWNER:PlusOwner  dann: node test/plus.mjs
Discord-Bot testen: node test/discord.mjs (startet ein nachgebautes Discord auf Port 8899), der Server braucht dafuer
  --var DISCORD_API:http://127.0.0.1:8899 --var DISCORD_BOT_TOKEN:test
