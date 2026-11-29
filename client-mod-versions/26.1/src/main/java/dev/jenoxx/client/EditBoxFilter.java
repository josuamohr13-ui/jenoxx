package dev.jenoxx.client;

import java.util.function.Predicate;
import net.minecraft.client.gui.components.EditBox;

/** Ab 26.1 hat EditBox kein setFilter mehr: ungueltige Eingaben werden sofort auf den letzten gueltigen Wert zurueckgesetzt. */
public final class EditBoxFilter {
	private EditBoxFilter() {}

	public static void apply(EditBox box, Predicate<String> ok) {
		String[] last = {box.getValue()};
		box.setResponder(s -> {
			if (ok.test(s)) {
				last[0] = s;
			} else if (!s.equals(last[0])) {
				box.setValue(last[0]);
			}
		});
	}
}
