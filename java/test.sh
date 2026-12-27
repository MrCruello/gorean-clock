#!/bin/sh
# Builds the program and runs its tests.
set -e
cd "$(dirname "$0")"
./build.sh
javac --release 17 -encoding UTF-8 -cp build/classes -d build/tests test/io/github/fbboisclair/goreanclock/*.java
java -ea -Djava.awt.headless=true -cp build/classes:build/tests io.github.fbboisclair.goreanclock.Tests ../testdata/golden.tsv
