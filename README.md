# Gorean Clock

Shows local and universal time in the calendar of Ar, from John Norman's Gor
novels. There are versions for
[Windows](#windows), [Mac](#mac), [iPhone](#iphone), [Android](#android) and any
computer with [Java](#java).

## Download

- **Windows 10 and 11 (64-bit):** [GoreanClock.exe](https://github.com/MrCruello/gorean-clock/raw/main/release/GoreanClock.exe)
- **Android 8 or later:** [GoreanClock.apk](https://github.com/MrCruello/gorean-clock/raw/main/release/GoreanClock.apk)
- **iPhone and iPad:** open [mrcruello.github.io/gorean-clock](https://mrcruello.github.io/gorean-clock/) in Safari
- **Mac, macOS 13 or later:** [GoreanClock-Mac.zip](https://github.com/MrCruello/gorean-clock/raw/main/release/GoreanClock-Mac.zip)
- **Windows, Mac or Linux with Java 17 or later:** [GoreanClock.jar](https://github.com/MrCruello/gorean-clock/raw/main/release/GoreanClock.jar)

The files are in the [release](release) folder.

## Windows

Runs on 64-bit Windows 10 and 11 with nothing to install: double-click
`GoreanClock.exe`. It is not signed, so Windows SmartScreen may warn the first
time.

- **Local time** follows the time zone of your location. **Show sun time**
  switches to true sun time, where the 10th Ahn is when the sun is highest at
  your longitude.
- **Universal time** is Earth's UTC expressed in Ahn, Ehn and Ihn.
- **Français / English** switches the language.
- Minimizing sends the clock to the notification area. Right-click its icon for
  **Start with Windows** and **Quit**. The window's X also quits.
- **Settings** lets you set the place yourself, choose an NTP server and change
  the year offset. A wrong place is likely with a VPN. One degree of longitude
  changes sun time by 4 minutes.

Time comes from pool.ntp.org, time.windows.com or time.cloudflare.com, every
hour. Your Windows clock is never changed. If no server or location service
answers, the window says so and uses the PC clock, the last known place or the
Windows time zone.

**Privacy:** automatic location shows your IP address to ipwho.is, or to
freeipapi.com if that fails. Setting the place yourself turns this off.
Settings are in `%APPDATA%\GoreanClock\config.json`.

## Mac

One app for Apple silicon and Intel. Unzip it and move it to Applications. It is
not signed with a paid Apple developer account, so macOS blocks the first
opening: open it once, then go to System Settings > Privacy & Security and choose
**Open Anyway**.

It works like the Windows program, and shows the Ahn and Ehn in the menu bar.
Closing the window keeps it there. Its menu has **Open at Login** and **Quit**.
Time comes from pool.ntp.org, time.apple.com or time.cloudflare.com. Location
works as on Windows, with the same privacy.

## Java

Needs [Java 17 or later](https://adoptium.net). Double-click `GoreanClock.jar`, or
run `java -jar GoreanClock.jar`. It works like the Windows program, with the same
servers and the same privacy, but cannot start with the computer. The tray icon
appears only on systems that have a tray. Settings are in
`GoreanClock/java.properties` in your settings folder (`%APPDATA%`,
`~/Library/Application Support` or `~/.config`).

## iPhone

A web app. Open [the page](https://mrcruello.github.io/gorean-clock/) in Safari, tap
Share, then **Add to Home Screen**. It then opens like an app, also without a
connection. The page works in other browsers too.

- **Time:** web pages cannot use NTP. It uses the time of the web server that the
  page comes from (GitHub), usually right to about a tenth of a second.
- **Location:** only asked for when you choose **Show sun time**. If you refuse, the
  place comes from your IP address, as on Windows. Settings stay on your device.

## Android

`GoreanClock.apk` needs Android 8 or later. Open it on the phone and allow
installing from that source when asked. It shows the same times as the Windows
program, with these differences:

- Local time follows the phone's own time zone, which needs no location.
- **Show sun time** asks for the approximate location of the phone. If you
  refuse, or the phone has none, your IP address is sent to ipwho.is, or to
  freeipapi.com if that fails. Setting the place yourself avoids both.
- Time comes from pool.ntp.org, time.android.com or time.cloudflare.com while
  the app is open. There is no tray icon.

**Widget:** touch and hold the home screen, choose Widgets, then Gorean Clock.
It shows the local Ahn, Ehn and date, and universal time too when it is wide
enough. It redraws at each new Ehn (108 seconds) without waking the phone, and
uses the app's language, sun time and place settings. It never uses the network
itself: it keeps the last NTP correction while the app is still in memory, and
the phone's own clock otherwise.

## Conversion rules and where they come from

The novels themselves were not available when this was written. "Fan" means
reference pages that cite or summarize them; only search summaries of those
pages could be read. Check these rules against the books if precision matters.

| Rule | Source |
|---|---|
| 20 Ahn a day, 10th = noon, 20th = midnight | Fan, citing *Outlaw of Gor* |
| 40 Ehn an Ahn, 80 Ihn an Ehn (1 Ihn = 1.35 s) | Fan, citing the novels |
| 12 months of 5 hands of 5 days | Fan, citing the novels |
| A 5-day Passage Hand after each month, then the 5-day Waiting Hand | Fan; Waiting Hand tied to *Assassin of Gor* |
| The year starts at the vernal equinox, with En'Kara | Fan, citing *Outlaw of Gor* p. 178 |
| Hesius 2nd, En'Var 4th, Se'Kara 7th, Se'Var 10th month | Fan; one page puts Se'Kara 8th, but 7th fits the autumn equinox |
| Camerius 3rd month | One fan page only |
| Other months are numbered | Fan: not all months are named in the books |
| Year = Earth year of the last March equinox + 8150 | Fan: 1969 = 10,119 C.A. Other pages imply 8151 |
| The new year is the day containing the equinox, so it can differ between the two panels | This program |
| When two equinoxes are 366 days apart, the Waiting Hand has a 6th day | This program; no rule found |
| The date changes at midnight; 00:00 to 01:12 reads "20 Ahn" | This program |
| Universal time | This program; not found in the books |

Pages used:
[Gorean Info](https://mygoreaninfo.blogspot.com/2013/10/calendar-chronology.html),
[Gorean Codex](https://goreancodex.wordpress.com/time-money-measurements/weeks-months-years-quotes/),
[Annals of Gor](https://www.moonproductions.com/Fantasy/Gor/gorcalendar.html),
[Victoria's calendar](https://www.oocities.org/victoria_gor/calendar.html),
[chronology](https://www.oocities.org/bretthor_kor/chrono.html),
[time measures](https://www.oocities.org/waterfall_inn/timemeasurecalender.html).

Months and rules are in `internal/gorean`, ported to Java (Android
and `java`) in `Gorean.java`, to the Mac in `Gorean.swift` and to the web
in `gorean.js`. All are tested against `testdata/golden.tsv`; after changing a
rule, update all four and run
`UPDATE_GOLDEN=1 go test ./internal/gorean`.

## Building

Windows: with Go installed, run `./build.sh`. Tests: `go test ./...`.

Mac: on a Mac with Xcode's command line tools, run `mac/build.sh`. Tests:
`mac/test.sh`. GitHub also builds and saves the app after each change in `mac`.

iPhone: the page is `docs`, which GitHub Pages publishes from `main`. It has no
build step. Tests: `node --test web-test/test.mjs`.

Java: with JDK 17 or later, run `java/build.sh`. Tests: `java/test.sh`.

Android: with JDK 17 or later and the Android SDK, run `./gradlew
assembleDebug` in `android`. Tests: `./gradlew testDebugUnitTest`. Release
builds are signed with the key described in `android/app/build.gradle`.

## License

[MIT](LICENSE). `GoreanClock.exe` also contains code from Go and lxn/win; if you
share it, include [their license notices](THIRD_PARTY_LICENSES.txt).
