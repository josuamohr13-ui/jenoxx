package dev.jenoxx.client;

import java.lang.instrument.Instrumentation;

/**
 * Der kleine Helfer, den Java von Hotwire bekommt: er reicht das Werkzeug zum Umbauen laufender Klassen weiter.
 * Hotwire packt diese eine Klasse in eine eigene Datei, darum darf hier nichts anderes benutzt werden.
 */
public final class HotAgent {
	public static volatile Instrumentation tool;

	private HotAgent() {}

	public static void agentmain(String args, Instrumentation i) {
		tool = i;
	}
}
