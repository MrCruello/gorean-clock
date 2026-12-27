#!/bin/sh
# Runs the tests on a Mac.
set -e
cd "$(dirname "$0")"
mkdir -p build
xcrun swiftc -swift-version 5 -parse-as-library -o build/tests test/Tests.swift \
    $(ls src/*.swift | grep -v App.swift)
build/tests ../testdata/golden.tsv
