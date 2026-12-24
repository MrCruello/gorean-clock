#!/bin/sh
# Builds release/GoreanClock.exe for 64-bit Windows, from any system with Go.
# After changing the icon or manifest, first run in cmd/goreanclock:
#   go run github.com/tc-hib/go-winres@latest make --in winres.json --arch amd64
set -e
cd "$(dirname "$0")"
GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -ldflags "-s -w -H windowsgui" -o release/GoreanClock.exe ./cmd/goreanclock
