package dev.jenoxx.client;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.HashSet;
import java.util.Set;

/** Merkt sich Fehler aus dem JenoXx Client, die das Spiel nicht zum Absturz bringen (hoechstens drei verschiedene je Start). */
final class ErrorWatch {
	private static final Set<String> SEEN = new HashSet<>();

	private ErrorWatch() {}

	static int count() {
		synchronized (SEEN) {
			return SEEN.size();
		}
	}

	static void start() {
		try {
			AbstractAppender a = new AbstractAppender("JenoXxErrors", null, null, true, Property.EMPTY_ARRAY) {
				@Override
				public void append(LogEvent e) {
					if (e.getLevel().isMoreSpecificThan(Level.ERROR) && e.getThrown() != null) {
						look(e.getMessage().getFormattedMessage(), e.getThrown());
					}
				}
			};
			a.start();
			((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).addAppender(a);
		} catch (Throwable t) {
			JenoXxClient.LOGGER.warn("Errors are not watched: {}", t.toString());
		}
	}

	private static void look(String message, Throwable t) {
		String ours = null;
		Throwable root = t;
		for (int i = 0; i < 6 && root != null; i++) {
			if (root instanceof java.io.IOException || root instanceof InterruptedException) {
				return; // Internet weg, Datei gesperrt ...
			}
			for (StackTraceElement s : root.getStackTrace()) {
				if (ours == null && s.getClassName().startsWith("dev.jenoxx.")) {
					ours = s.getClassName() + "." + s.getMethodName();
				}
			}
			if (root.getCause() == null || root.getCause() == root) {
				break;
			}
			root = root.getCause();
		}
		if (ours == null) {
			return;
		}
		synchronized (SEEN) {
			if (SEEN.size() >= 3 || !SEEN.add(root.getClass().getName() + "|" + ours)) {
				return;
			}
		}
		java.io.StringWriter w = new java.io.StringWriter();
		t.printStackTrace(new java.io.PrintWriter(w));
		BugReport.caught("Description: " + message + "\n\n" + w);
	}
}
