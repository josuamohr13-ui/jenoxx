//go:build !windows

package main

func openOwnWindow(string, int, int) bool { return false }
func openExternal(string)                 {}
func registerLinks(string)                {}
func allowForeground()                    {}
func frontWindow()                        {}
func driverFpsCap() int                   { return 0 }
func amdSoftware() string                 { return "" }
