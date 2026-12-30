package main

import (
	"errors"
	"os/exec"
)

func openFolder(dir string) { _ = exec.Command("explorer.exe", dir).Start() }

// showFile markiert eine Datei im Explorer.
func showFile(path string) { _ = exec.Command("explorer.exe", "/select,", path).Start() }

// browserPaths: nur ausserhalb von Windows gebraucht (openAppWindow kennt hier Edge und Chrome).
func browserPaths() []string { return nil }

func lastingExe(exe string) string { return exe }

func installUnix() {}

func replaceUnix(string, string, string) (func() error, error) { return nil, errors.New("nur Linux und Mac") }
