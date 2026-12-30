package main

import (
	"fmt"
	"os"
)

// Auf dem Mac gehoert das Fenster der App (native/app_mac.m). Sie startet dieses Programm und liest diese Zeilen.

var macShell = func() bool {
	on := os.Getenv("JENOXX_SHELL") == "1"
	_ = os.Unsetenv("JENOXX_SHELL") // nicht ans Spiel weitergeben
	return on
}()

func openOwnWindow(u string, width, height int) bool {
	if !macShell || os.Getenv("JENOXX_WINDOW") == "browser" {
		return false
	}
	_, err := fmt.Printf("@jx open %s %d %d\n", u, width, height)
	return err == nil
}

func frontWindow() {
	if macShell {
		fmt.Println("@jx front")
	}
}
