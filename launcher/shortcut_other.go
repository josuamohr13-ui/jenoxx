//go:build !windows

package main

import "errors"

func createShortcut(lnkPath, target, workDir, iconPath, description string) error {
	return errors.New("Verknuepfungen gibt es nur unter Windows")
}

func refreshShellIcons(paths []string) {}
