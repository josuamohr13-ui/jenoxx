//go:build windows

package main

import (
	"os/exec"
	"syscall"
)

// hideWindow verhindert ein aufpoppendes Konsolenfenster beim Starten von Gradle.
func hideWindow(cmd *exec.Cmd) {
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000}
}

// gamePriority: Minecraft mit "hoeher als normal" starten - Windows teilt dem Spiel dann zuerst CPU-Zeit zu
// (gleichmaessigere FPS, wenn nebenbei Discord, Browser usw. laufen).
func gamePriority(cmd *exec.Cmd) {
	if cmd.SysProcAttr == nil {
		cmd.SysProcAttr = &syscall.SysProcAttr{}
	}
	cmd.SysProcAttr.CreationFlags |= 0x00008000 // ABOVE_NORMAL_PRIORITY_CLASS
}
