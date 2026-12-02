# BearSnore

BearSnore is an Android alarm app with a cozy midnight-and-amber interface. It keeps ringing until you shake your phone continuously for 10 seconds.

## Features

- Create, edit, enable, and delete multiple alarms.
- Make an alarm one-time or repeat it on selected weekdays.
- Choose an alarm sound for each alarm from the device's available alarm tones.
- See every alarm on the home screen and add one with the floating + button.
- Restore enabled alarms after a reboot or a system time/time-zone change.
- Hear the alarm from a foreground service and return to it from its notification.
- Shake progress resets after the phone stops moving for more than 650 ms.
- Existing one-time alarms are migrated when upgrading from BearSnore 1.x.

## Build and test

Open the project in Android Studio, or run:

```sh
./gradlew testDebugUnitTest assembleDebug lintDebug
```

The app supports Android 8.0 (API 26) and newer and targets Android 16 (API 36). On first use, allow notifications and exact alarms. Keep the phone nearby and its alarm volume up.

## Google Play release

The project targets API 36, as required for new apps by [Google Play's current target API policy](https://support.google.com/googleplay/android-developer/answer/11926878). Publishing still requires a Google Play Console developer account and a signed app bundle. BearSnore has not yet been submitted to or published on Google Play.

Create and protect an upload key; do not commit it:

```sh
keytool -genkeypair -v \
  -keystore "$HOME/.android/bearsnore-upload-key.jks" \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias bearsnore-upload
```

Copy `keystore.properties.example` to `keystore.properties`, set the actual keystore path and passwords, then build the signed bundle:

```sh
./gradlew bundleRelease
```

The bundle is written to `app/build/outputs/bundle/release/app-release.aab`. Keep the keystore and its passwords backed up securely; Play Console will also require the store listing, data-safety answers, content rating, and declarations for alarm/full-screen notification permissions. Alarm times and labels stay on-device; motion readings are processed locally and are not sent to a server.
