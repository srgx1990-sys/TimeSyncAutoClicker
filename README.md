# TimeSync AutoClicker

Standalone Android Studio project (Kotlin + Jetpack Compose).

## Compatibility target
- Minimum Android: 7.0 Nougat (API 24), required because gesture dispatch through AccessibilityService is available from API 24.
- Target SDK: 35; runs on Android 7 through newer Android releases subject to platform and OEM restrictions.
- Supports phones and tablets with responsive Compose layout; marker positions are normalized to the active display.
- Android Go, heavily customized OEM builds, work profiles, secure/system screens, and devices that restrict overlays or accessibility gestures may limit features.
- “All devices/all OS” cannot be guaranteed; validate on representative physical devices before release.

## Included in this starter build
- Independent app ID: `id.timesync.autoclicker`
- NTP calibration using `pool.ntp.org` and comparison with `time.google.com`
- Monotonic-clock-based schedule after calibration
- T1 one-shot tap, followed by an adjustable delay, then T2 repeated taps
- Editable schedule offsets and click interval (50–1,000 ms; default 100 ms)
- Floating HUD with START / STOP and minimize/restore
- Draggable T1/T2 markers; marker positions are saved as normalized screen coordinates
- Android AccessibilityService gesture dispatch

## Build
Open this folder in Android Studio with JDK 17 and Android SDK 35, sync Gradle, then run:
`./gradlew assembleDebug`

The source project is provided. No APK has been built or device-tested in this environment. The compatibility changes are source-level only until built and tested on physical devices.

## Accuracy and platform limits
- NTP offset is estimated from the request/response midpoint. This starter does not yet validate all NTP fields (stratum, leap state, originate timestamp, RTT rejection, or era rollover).
- `time.google.com` is queried as a separate NTP source; network filtering may block UDP port 123.
- Accessibility gesture dispatch is asynchronous and subject to Android scheduling. A 50 ms setting is a requested interval, not a guarantee of 50 ms physical taps.
- Android may suspend or restrict work under battery optimization, force-stop, or OEM background limits. Validate on the actual device before relying on a scheduled run.
- Coordinates are normalized to the active display dimensions. Insets, navigation bars, rotation, split-screen, display cutouts, and OEM overlay policies may require recalibration on-device.

## Latest verification pass
- Fixed numeric settings parsing so Long-valued fields are parsed safely; T2 interval is clamped to 50–1,000 ms.
- NTP source selection now prefers the lower measured round-trip time rather than the smaller absolute clock offset.
- The calibrated clock is anchored to `SystemClock.elapsedRealtime()` and advances monotonically after synchronization.
- Floating HUD clock display uses `HH:MM:SS.m` (tenths of a second), refreshed at 100 ms intervals.
- WAR start is blocked until NTP calibration has succeeded.
- Static source checks: 10/10 passed for the checks listed above.
- APK build and emulator/device tests were not run: this environment has no Gradle executable/wrapper, Android SDK, or connected emulator.
