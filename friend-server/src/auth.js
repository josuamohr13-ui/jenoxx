/*
 * Anmeldung am Freunde-Server ohne Anfrage an Mojang ("AUTH_KEY").
 *
 * Mojang blockiert Anfragen aus dem Cloudflare-Netz (hasJoined liefert 403). Deshalb beweist der Client
 * sein Konto mit dem Spieler-Schluesselpaar, das Mojang jedem echten Konto ausstellt (dasselbe wie fuer
 * signierte Chat-Nachrichten):
 *   1. Zertifikat: Mojang hat (UUID, Ablaufzeit, oeffentlicher Schluessel) signiert  -> Schluessel gehoert zur UUID
 *   2. Challenge: der Client signiert die Server-Challenge mit dem privaten Schluessel -> Client besitzt das Konto
 *   3. Profil: von Mojang signierte Profil-Daten (textures) verbinden UUID und Spielername
 * Alles wird hier mit den oeffentlichen Mojang-Schluesseln geprueft (mojang-keys.js).
 */
import { PLAYER_CERTIFICATE_KEYS, PROFILE_PROPERTY_KEYS } from "./mojang-keys.js";

export const CHALLENGE_PREFIX = "JenoXx-Friends:";
const PROFILE_MAX_AGE = 48 * 3600 * 1000;

function bytes(b64) {
	const bin = atob(b64.replace(/-/g, "+").replace(/_/g, "/"));
	const out = new Uint8Array(bin.length);
	for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
	return out;
}

async function verifyAny(keys, hash, signature, data) {
	for (const k of keys) {
		try {
			const key = await crypto.subtle.importKey("spki", bytes(k), { name: "RSASSA-PKCS1-v1_5", hash }, false, ["verify"]);
			if (await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, signature, data)) return true;
		} catch (e) {
			// naechster Schluessel
		}
	}
	return false;
}

/**
 * p = [AUTH_KEY, uuid, publicKey, expiresAt, keySignature, challengeSignature, texturesValue, texturesSignature]
 * Ergebnis: { name, uuid } oder { why }
 */
export async function verifyKeyAuth(p, challenge, opts = {}) {
	const certKeys = opts.certKeys || PLAYER_CERTIFICATE_KEYS;
	const propKeys = opts.propKeys || PROFILE_PROPERTY_KEYS;
	const now = opts.now ?? Date.now();
	try {
		const uuid = (p[1] || "").replace(/-/g, "").toLowerCase();
		if (!/^[0-9a-f]{32}$/.test(uuid)) return { why: "bad uuid" };
		const pub = bytes(p[2] || "");
		const expires = Number(p[3]);
		if (!Number.isSafeInteger(expires) || expires <= now) return { why: "player key expired" };

		// 1. Mojang-Zertifikat: UUID (16 Bytes) + Ablaufzeit (8 Bytes, Big Endian) + Schluessel (X.509)
		const payload = new Uint8Array(24 + pub.length);
		const dv = new DataView(payload.buffer);
		dv.setBigUint64(0, BigInt("0x" + uuid.slice(0, 16)));
		dv.setBigUint64(8, BigInt("0x" + uuid.slice(16)));
		dv.setBigInt64(16, BigInt(expires));
		payload.set(pub, 24);
		if (!(await verifyAny(certKeys, "SHA-1", bytes(p[4] || ""), payload))) return { why: "player certificate invalid" };

		// 2. Challenge mit dem Spieler-Schluessel signiert
		const playerKey = await crypto.subtle.importKey("spki", pub, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["verify"]);
		const msg = new TextEncoder().encode(CHALLENGE_PREFIX + challenge);
		if (!(await crypto.subtle.verify("RSASSA-PKCS1-v1_5", playerKey, bytes(p[5] || ""), msg))) return { why: "challenge signature invalid" };

		// 3. Spielername aus den von Mojang signierten Profil-Daten
		const tex = p[6] || "";
		if (!(await verifyAny(propKeys, "SHA-1", bytes(p[7] || ""), new TextEncoder().encode(tex)))) return { why: "profile signature invalid" };
		const prof = JSON.parse(new TextDecoder().decode(bytes(tex)));
		if (String(prof.profileId || "").toLowerCase() !== uuid) return { why: "profile does not match" };
		if (!(Math.abs(now - Number(prof.timestamp)) < PROFILE_MAX_AGE)) return { why: "profile data too old" };
		const name = String(prof.profileName || "");
		if (!/^[A-Za-z0-9_]{1,16}$/.test(name)) return { why: "bad profile name" };
		return { name, uuid };
	} catch (e) {
		return { why: "malformed login" };
	}
}
