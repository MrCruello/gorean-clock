#!/bin/sh
# Starts the built app in both languages and takes pictures into the folder $1.
set -e
cd "$(dirname "$0")"
app="build/Gorean Clock.app"
for mode in "en NO" "fr YES"; do
    set -- "$1" $mode
    open -n "$app" --args -language "$2" -sun "$3" -AppleLanguages "($2)"
    sleep 12
    pgrep -x GoreanClock
    screencapture -x "$1/$2.png"
    osascript -e 'tell application "System Events" to keystroke "," using command down' || echo "no keyboard access"
    sleep 2
    screencapture -x "$1/$2-settings.png"
    pkill -x GoreanClock
    sleep 1
done
