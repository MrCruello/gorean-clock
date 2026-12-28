#!/bin/bash
# Starts the built app in both languages and takes pictures into the folder $1.
set -e
cd "$(dirname "$0")"
out=$1
app="build/Gorean Clock.app"

# GitHub's network blocks NTP, so this local server answers, 90 s ahead of the Mac.
python3 -c '
import socket, struct, time
s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
s.bind(("127.0.0.1", 12399))
while True:
    d, a = s.recvfrom(512)
    t = time.time() + 90
    stamp = struct.pack(">II", int(t) + 2208988800, int(t % 1 * 2**32))
    s.sendto(bytes([36, 2, 0, 0]) + bytes(20) + d[40:48] + stamp + stamp, a)
' &
server=$!
trap 'kill $server' EXIT

ui() { # runs AppleScript on the app
    osascript -e 'with timeout of 15 seconds' \
        -e 'tell application "System Events" to tell process "GoreanClock"' \
        -e "$1" -e 'end tell' -e 'end timeout' 2>&1 || true
}

for language in en fr; do
    [ $language = fr ] && sun=YES || sun=NO
    open -n "$app" --args -language $language -sun $sun -server 127.0.0.1:12399 -AppleLanguages "($language)"
    sleep 10
    pid=$(pgrep -x GoreanClock)
    screencapture -x "$out/$language.png"
    echo "== $language, processor use:"
    ps -o %cpu,time,etime -p $pid
    echo "texts: $(ui 'get value of every static text of window 1')"

    ui 'keystroke "," using command down'
    sleep 5
    echo "settings by keyboard: $(ui 'count sheets of window 1')"
    screencapture -x "$out/$language-settings.png"
    ui 'key code 53'
    sleep 2
    echo "after Escape: $(ui 'count sheets of window 1')"
    ui 'click (last button of group 1 of window 1)'
    sleep 5
    echo "settings by button: $(ui 'count sheets of window 1')"
    ui 'key code 53'
    sleep 2

    (ui 'click menu bar item 1 of menu bar 2' >/dev/null) &
    sleep 4
    screencapture -x "$out/$language-menu.png"
    echo "menu: $(ui 'get name of every menu item of menu 1 of menu bar item 1 of menu bar 2')"
    ui 'entire contents of window 1' | head -c 3000
    kill $pid
    sleep 2
done
