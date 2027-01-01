/*
 * Guthaben (in Cent). Es kommt nur auf drei Wegen dazu: eine bestaetigte Zahlung ueber den Shop (credit:... in CATALOG), der Besitzer
 * verschenkt es, oder ein Kauf wird zurueckgegeben. Spenden ueber paypal.me gehoeren nicht dazu: davon erfaehrt der Server nichts.
 * Ausgeben kann es nur der Spieler selbst (im Spiel angemeldet oder auf der Website angemeldet). Nicht auszahlbar, nicht uebertragbar.
 */
import { CATALOG, PAID_ITEMS, itemsOf, priceFor } from "./shop.js";

export const WALLET_TABLES = `
	CREATE TABLE IF NOT EXISTS wallet (uid TEXT PRIMARY KEY, cents INTEGER NOT NULL DEFAULT 0);
	CREATE TABLE IF NOT EXISTS walletbuys (id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT NOT NULL, buyer TEXT NOT NULL, item TEXT NOT NULL, cents INTEGER NOT NULL, time INTEGER NOT NULL);
`;
export const MAX_CREDIT = 100000;

export class Wallet {
	constructor(hub) {
		this.hub = hub;
	}

	/** Stand in Cent; unter 0 nur, wenn Geld zurueckging, das schon ausgegeben war. */
	get(uid) {
		return (this.hub.one("SELECT cents FROM wallet WHERE uid = ?", uid) || { cents: 0 }).cents;
	}

	add(uid, cents) {
		this.hub.sql.exec("INSERT INTO wallet (uid, cents) VALUES (?, ?) ON CONFLICT(uid) DO UPDATE SET cents = cents + excluded.cents", uid, cents);
	}

	/** Mit Guthaben kaufen. forName = Geschenk, "" = fuer sich. -> { ok, name } oder { error } */
	async buy(me, key, forName) {
		const h = this.hub, c = Object.hasOwn(CATALOG, key) ? CATALOG[key] : null;
		if (!c || c.credit) return { error: "This item does not exist." };
		if (forName && !/^[A-Za-z0-9_]{3,16}$/.test(forName)) return { error: "That is not a valid Minecraft name." };
		const target = forName ? forName.toLowerCase() : me, gift = target !== me;
		if (gift && !h.user(target)) return { error: forName + " has never used JenoXx." };
		const items = itemsOf(key);
		if (items.length && items.every((i) => !PAID_ITEMS.has(i) || h.owns(target, i))) return { error: (gift ? forName + " already has " : "You already have ") + c.name + "." };
		const price = priceFor(key, h.hasPlus(me) && me !== h.ownerId());
		if (this.get(me) < price) return { error: "You do not have enough credit for this." };
		// Abziehen und merken ohne Pause dazwischen: zwei Klicks auf einmal koennen nie mehr ausgeben, als da ist
		this.add(me, -price);
		h.sql.exec("INSERT INTO walletbuys (uid, buyer, item, cents, time) VALUES (?, ?, ?, ?, ?)", target, me, key, price, Date.now());
		await h.grant(target, key);
		if (gift) {
			h.addGift(target, key, c.name, h.display(me));
			h.sendPerks(me);
		}
		return { ok: true, name: c.name, credit: this.get(me) };
	}

	/** Teile, die mit Guthaben gekauft wurden (bleiben, auch wenn ein anderer Kauf zurueckgeht). */
	items(uid) {
		return this.hub.all("SELECT item FROM walletbuys WHERE uid = ?", uid).flatMap((x) => itemsOf(x.item));
	}
}
