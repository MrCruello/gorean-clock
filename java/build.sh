#!/bin/sh
# Builds release/GoreanClock.jar with JDK 17 or later.
set -e
cd "$(dirname "$0")"
rm -rf build
p=io/github/fbboisclair/goreanclock
mkdir -p "build/classes/$p"
# The calendar is shared with the Android app.
javac --release 17 -encoding UTF-8 -Xlint:all,-serial -Werror -d build/classes src/$p/*.java ../android/app/src/main/java/$p/Gorean.java
cp ../cmd/goreanclock/icon.png "build/classes/$p/"
mkdir build/classes/META-INF
cp ../LICENSE build/classes/META-INF/
jar --create --file ../release/GoreanClock.jar --main-class io.github.fbboisclair.goreanclock.Main \
    --date 2026-01-01T00:00:00Z -C build/classes .
