package jdk.test.whitebox;

import java.lang.reflect.Executable;

/**
 * Zugang zu den eingebauten Pruef-Werkzeugen von Java. Name und Methoden gibt Java so vor. Hotwire legt diese Klasse in seine Helfer-Datei
 * und raeumt damit nach dem Umbau die Notizen des Optimierers auf, siehe HotwireLive.
 */
public final class WhiteBox {
	static {
		registerNatives();
	}

	private static native void registerNatives();

	public native void clearMethodState0(Executable method);

	public native void lockCompilation();

	public native void unlockCompilation();
}
