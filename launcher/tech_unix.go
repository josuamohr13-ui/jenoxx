//go:build !windows

package main

import "runtime"

func osName() string {
	if runtime.GOOS == "darwin" {
		return "macOS"
	}
	return "Linux"
}

func gpuName() string {
	if runtime.GOOS == "darwin" && runtime.GOARCH == "arm64" {
		return "Apple"
	}
	return ""
}
