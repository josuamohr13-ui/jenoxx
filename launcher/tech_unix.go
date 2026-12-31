//go:build !windows

package main

import (
	"os"
	"runtime"
	"strings"
)

func cpuName() string {
	b, _ := os.ReadFile("/proc/cpuinfo")
	for _, l := range strings.Split(string(b), "\n") {
		if k, v, ok := strings.Cut(l, ":"); ok && strings.TrimSpace(k) == "model name" {
			return strings.TrimSpace(v)
		}
	}
	return runtime.GOARCH
}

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
