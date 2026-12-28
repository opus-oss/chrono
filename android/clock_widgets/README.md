# Clock widgets

A self-contained Android library that adds three configurable widgets to
Chrono, for the home screen and the lock screen widget page:

- **Custom clock**: time, date and the phone's next alarm.
- **Local | UTC**: a full-width strip with both times and a divider.
- **Single alarm**: one Chrono alarm you pick, with an on/off switch and its UTC time.

## Build the APK

You need JDK 17, Flutter 3.22.2 (the version upstream builds with) and the
Android SDK with `platforms;android-34`, `build-tools;34.0.0` and
`build-tools;30.0.3`.

1. Create a signing key once and keep it. Android only installs an update over
   an existing app if both are signed with the same key. Both files are ignored
   by git.

   ```bash
   keytool -genkeypair -keystore android/app/release-key.jks -storepass android -keypass android -alias androiddebugkey -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -keysize 2048 -validity 10950
   printf 'keyPassword=android\nstorePassword=android\nkeyAlias=androiddebugkey\n' > android/key.properties
   ```

2. Build:

   ```bash
   flutter pub get --enforce-lockfile
   flutter build apk --release --flavor prod --target-platform android-arm64
   ```

3. Install over USB, with USB debugging turned on:

   ```bash
   adb install -r build/app/outputs/flutter-apk/app-prod-release.apk
   ```

Do not use `flutter build apk --debug` for a phone you rely on. Chrono clears
all alarms and settings on every launch in debug mode (`initializeStorage` in
`lib/settings/logic/initialize_settings.dart`), Flutter adds the internet
permission to debug builds, and upstream 0.6.0 does not compile in debug mode
with this toolchain.

`--flavor dev` builds "Chrono Dev", which installs next to the regular Chrono.

## Changes to upstream files

| File | Change |
| --- | --- |
| `android/settings.gradle` | includes this module |
| `android/app/build.gradle` | depends on this module |
| `lib/main.dart` | exports `alarm_switch.dart`, so it is part of the build |
| `lib/theme/data/default_color_schemes.dart` | adds `...opusColorSchemes` |
| `lib/theme/data/default_style_themes.dart` | adds `...opusStyleThemes` |

Everything else is new: this folder, `lib/theme/data/opus_theme.dart` and
`lib/home_widgets/alarm_switch.dart`.

To take upstream updates:

```bash
git fetch upstream
git merge upstream/master
```

## How it works

- `ClockWidgetProvider` redraws on changes to settings, size, time zone,
  language and the next alarm. The clock itself is a `TextClock`, which the
  launcher keeps running, so the widget needs no background work.
- The next alarm comes from Android (`AlarmManager.getNextAlarmClock`), where
  Chrono already registers its alarms. An earlier alarm from another app is
  shown instead, as in the status bar.
- Fonts are limited to the families built into Android. Launchers do not load
  font files from other apps' widgets.
- The single alarm widget reads Chrono's own alarm file, `alarms.txt`, and never
  writes to it. `AlarmFileWatcher` redraws the widget when Chrono saves that
  file. If upstream changes the format, `ChronoAlarms.kt` is the file to update.
- The switch on that widget starts a background Dart isolate that runs Chrono's
  own code for turning an alarm on or off (`alarm_switch.dart`).
