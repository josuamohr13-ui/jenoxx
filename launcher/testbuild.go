package main

import (
	"net/url"
	"regexp"
	"strings"
)

// Test-Versionen: der Besitzer bekommt ein Update zuerst allein. Sie liegen auf einem eigenen Test-Server
// (client-test statt client, siehe .github/workflows/test.yml) und heissen z. B. 1.0.0-beta.123.2:
// neuer als beta.123, aelter als beta.124. Erscheint das richtige Update, wird es von selbst genommen.

var reTestVersion = regexp.MustCompile(`-beta\.\d+\.\d+$`)

func isTestVersion(v string) bool { return reTestVersion.MatchString(strings.TrimSpace(v)) }

// serverURL macht aus einer Update-Adresse die vom echten oder vom Test-Server.
func serverURL(u string, test bool) string {
	p, err := url.Parse(strings.ReplaceAll(u, "{channel}", "CHANNEL"))
	if err != nil || p.Host == "" {
		return u
	}
	name, rest, ok := strings.Cut(p.Host, ".")
	if !ok || !strings.HasSuffix(rest, "workers.dev") {
		return u // eigene Adresse: gibt es nur einmal
	}
	name = strings.TrimSuffix(name, "-test")
	if test {
		name += "-test"
	}
	p.Host = name + "." + rest
	return strings.ReplaceAll(p.String(), "CHANNEL", "{channel}")
}

func isTestURL(u string) bool { return u != "" && serverURL(u, true) == u && serverURL(u, false) != u }

// onTestServer: laeuft gerade eine Test-Version? Dann reden Launcher und Mod mit dem Test-Server.
func onTestServer() bool { return settings.get().TestBuilds && isTestVersion(launcherVersion()) }

// replaceVersion: soll have durch offer ersetzt werden? Neuere immer; wer Test-Versionen ausschaltet, bekommt die normale zurueck.
func replaceVersion(offer, have string) bool {
	return compareVersions(offer, have) > 0 || isTestVersion(have) && !settings.get().TestBuilds && offer != have
}
