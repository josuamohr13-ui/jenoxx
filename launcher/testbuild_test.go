package main

import "testing"

func TestTestBuilds(t *testing.T) {
	live, test := "https://client.jenoxx-client.workers.dev/{channel}/update.json", "https://client-test.jenoxx-client.workers.dev/{channel}/update.json"
	if serverURL(live, true) != test || serverURL(test, false) != live || serverURL(test, true) != test || serverURL(live, false) != live {
		t.Fatal("Adresse", serverURL(live, true), serverURL(test, false))
	}
	if own := "https://example.org/{channel}/update.json"; serverURL(own, true) != own || isTestURL(own) {
		t.Fatal("eigene Adresse geaendert")
	}
	if !isTestURL(test) || isTestURL(live) || isTestURL("") {
		t.Fatal("Test-Adresse nicht erkannt")
	}
	if !isTestVersion("1.0.0-beta.123.2") || isTestVersion("1.0.0-beta.123") {
		t.Fatal("Test-Version nicht erkannt")
	}
	// neuer als das letzte, aelter als das naechste Update
	if compareVersions("1.0.0-beta.123.2", "1.0.0-beta.123") <= 0 || compareVersions("1.0.0-beta.124", "1.0.0-beta.123.2") <= 0 || compareVersions("1.0.0-beta.123.10", "1.0.0-beta.123.9") <= 0 {
		t.Fatal("Reihenfolge")
	}
	settings.mu.Lock()
	old, ok := settings.s, settings.ok
	settings.s, settings.ok = defaultSettings(), true
	settings.mu.Unlock()
	defer func() { settings.mu.Lock(); settings.s, settings.ok = old, ok; settings.mu.Unlock() }()
	if !replaceVersion("1.0.0-beta.123", "1.0.0-beta.123.2") || replaceVersion("1.0.0-beta.123", "1.0.0-beta.123") || replaceVersion("1.0.0-beta.122", "1.0.0-beta.123") {
		t.Fatal("ohne Test-Versionen geht es zur normalen zurueck")
	}
	settings.mu.Lock()
	settings.s.TestBuilds = true
	settings.mu.Unlock()
	if replaceVersion("1.0.0-beta.123", "1.0.0-beta.123.2") || !replaceVersion("1.0.0-beta.124", "1.0.0-beta.123.2") {
		t.Fatal("mit Test-Versionen nur nach vorn")
	}
}
