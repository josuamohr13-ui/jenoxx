//go:build !windows

package main

func openOwnWindow(string, int, int) bool { return false }
