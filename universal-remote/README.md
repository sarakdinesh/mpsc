# Universal Remote

A native Android remote control that works entirely offline: no server, account, ads or analytics. It controls
Android TVs and Google TVs over **Wi-Fi**, and other appliances by **infrared**, through the phone's own IR blaster or a
Wi-Fi IR bridge.

**Status: 0.2.1, phases 1 and 2 and the start of phase 3 of the [roadmap](docs/ROADMAP.md).** It passes its automated
tests and runs on an Android 14 emulator. No real appliance has been confirmed working yet.

| Works now | Not built yet |
|---|---|
| TVs, set-top and streaming boxes, projectors, audio, disc players, fans, lights | ACs, fridges, washers |
| Android TV and Google TV of any brand over Wi-Fi, paired with a code on the TV | |
| Setup that sends a test code, asks whether it worked, and moves on to the next | Samsung, LG and Roku TVs over Wi-Fi |
| 233 infrared remotes from 110 brands, plus import of `.ir` files | Bluetooth, NFC, scenes, custom layouts |
| Several code sets per device, rooms, favourites, light and dark themes | Translations: the text is English only |

## Documentation

- [Architecture](docs/ARCHITECTURE.md): modules, offline design, database, permissions
- [Compatibility](docs/COMPATIBILITY.md): hardware and protocol matrices, brands, what the status labels mean
- [Roadmap and known limitations](docs/ROADMAP.md)
- [IR data sources and licences](docs/IR_DATA_SOURCES.md)
- [Catalog tools](tools/catalog/README.md)

## Build

You need JDK 21 and the Android SDK with platform 36. Open this folder in Android Studio, or:

```bash
echo "sdk.dir=/path/to/Android/sdk" > local.properties
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :core:model:test :protocols:ir:test   # all tests; no phone needed
./gradlew :app:recordRoborazziDebug # also saves screenshots to app/build/screenshots
```

## Release

Create your own signing key once and keep a backup. Losing it means installed apps can't be updated.

```bash
keytool -genkeypair -v -keystore release.jks -alias remote -keyalg RSA -keysize 4096 -validity 10000
```

Then create `keystore.properties` next to this file (both files are ignored by git):

```properties
storeFile=release.jks
storePassword=...
keyAlias=remote
keyPassword=...
```

`./gradlew :app:bundleRelease` builds the file for Google Play and `:app:assembleRelease` an APK. Without
`keystore.properties` the output is unsigned and can't be installed.

The application id is `com.universalremote.app`. It can't change after the first Play release, so change it in
`app/build.gradle.kts` before then if you want another.

## Use a Wi-Fi IR bridge

Phones without an IR blaster can use an ESP8266 or ESP32 IR transmitter running Tasmota's `tasmota-ir` firmware. Connect it to
your home Wi-Fi, then add its IP address under **Connections**. It needs no internet. The app doesn't support a Tasmota
web password, so anyone on your Wi-Fi can use the bridge.
