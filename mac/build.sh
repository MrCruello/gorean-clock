#!/bin/sh
# Builds release/GoreanClock-Mac.zip for Apple silicon and Intel. Needs a Mac with Xcode's tools.
set -e
cd "$(dirname "$0")"
rm -rf build
app="build/Gorean Clock.app"
mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources" build/AppIcon.iconset
for arch in arm64 x86_64; do
    xcrun swiftc -swift-version 5 -O -parse-as-library -target $arch-apple-macos13.0 src/*.swift -o build/$arch
done
lipo -create build/arm64 build/x86_64 -output "$app/Contents/MacOS/GoreanClock"
for size in 16 32 128 256; do
    sips -z $size $size ../cmd/goreanclock/icon.png --out build/AppIcon.iconset/icon_${size}x$size.png >/dev/null
done
iconutil -c icns build/AppIcon.iconset -o "$app/Contents/Resources/AppIcon.icns"
cp Info.plist "$app/Contents/"
cp ../LICENSE "$app/Contents/Resources/"
codesign --force --sign - "$app" # an ad-hoc signature, which Apple silicon requires
codesign --verify --strict "$app"
rm -f ../release/GoreanClock-Mac.zip
ditto -c -k --keepParent "$app" ../release/GoreanClock-Mac.zip
