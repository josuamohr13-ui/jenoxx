package dev.jenoxx.client;

import java.util.List;

/** Reine Rechenlogik fuer das Einrasten und die Hilfslinien im HUD-Editor. */
final class Snap {
	static final int RANGE = 4;

	private Snap() {}

	/**
	 * Kleinste Verschiebung (|d| &lt;= RANGE), mit der einer der Anker (pos + anchor) auf eine Kandidatenlinie faellt;
	 * 0, wenn nichts nah genug ist.
	 */
	static int bestOffset(int pos, int[] anchors, List<int[]> cands) {
		int best = 0;
		int bestAbs = RANGE + 1;
		for (int a : anchors) {
			for (int[] c : cands) {
				int d = c[0] - (pos + a);
				if (Math.abs(d) < bestAbs) {
					bestAbs = Math.abs(d);
					best = d;
				}
			}
		}
		return bestAbs <= RANGE ? best : 0;
	}

	/** Alle Kandidatenlinien, auf denen jetzt (exakt) ein Anker liegt; pro Position nur einmal. */
	static void collect(int pos, int[] anchors, List<int[]> cands, List<int[]> out) {
		for (int a : anchors) {
			for (int[] c : cands) {
				if (c[0] == pos + a) {
					boolean dup = false;
					for (int[] o : out) {
						if (o[0] == c[0]) {
							dup = true;
							break;
						}
					}
					if (!dup) {
						out.add(new int[]{c[0], c[1]});
					}
				}
			}
		}
	}
}
