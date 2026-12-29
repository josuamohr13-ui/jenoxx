package dev.jenoxx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sammelt alle Cosmetics eines Spielers und gibt sie nach Arten getrennt weiter: deckend, Glas, Leuchten.
 * Frueher hat ein weicher Partikel vor einem Fluegel den Fluegel ausgeloescht, weil er selbst Tiefe geschrieben hat.
 */
final class Layers implements Cosmetics.Sink {
	/** Ab 1.21.9 zeichnet Minecraft erst spaeter im selben Bild: benutzte Speicher erst danach wieder nehmen. */
	private static final ArrayDeque<Layers> USED = new ArrayDeque<>();

	private final Take white = new Take();
	private final Map<ResourceLocation, Take> pics = new LinkedHashMap<>();
	private Cosmetics.Sink to;
	private long frame;

	private Layers() {
	}

	static Layers begin(Cosmetics.Sink to) {
		Layers l = USED.peekFirst();
		if (l != null && l.frame + 2 < HudRenderer.frame) {
			USED.pollFirst();
		} else {
			l = new Layers();
		}
		l.white.clear();
		l.pics.values().removeIf(Take::empty); // lange nicht gebraucht
		l.pics.values().forEach(Take::clear);
		l.to = to;
		return l;
	}

	@Override
	public void submit(PoseStack pose, Cosmetics.Geometry g) {
		g.draw(pose.last(), white);
	}

	@Override
	public void submit(PoseStack pose, ResourceLocation texture, Cosmetics.Geometry g) {
		g.draw(pose.last(), pics.computeIfAbsent(texture, k -> new Take()));
	}

	@Override
	public void layer(PoseStack pose, ResourceLocation texture, int kind, Cosmetics.Geometry g) {
		to.layer(pose, texture, kind, g);
	}

	@Override
	public void end() {
		PoseStack none = new PoseStack(); // die Punkte liegen schon an ihrem Platz
		pics.forEach((texture, t) -> to.take(none, texture, t));
		to.take(none, null, white);
		to.end();
		to = null;
		frame = HudRenderer.frame;
		if (USED.size() < 256) {
			USED.addLast(this);
		}
	}
}
