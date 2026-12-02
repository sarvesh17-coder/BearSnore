# BearSnore

BearSnore is a simple Android alarm clock with one rule: it keeps ringing until you shake your phone continuously for 10 seconds.

## Features

- Choose a one-time wake-up time using Android's exact alarm scheduling.
- Alarm sound runs in a foreground service and continues if the alarm screen is left.
- Shake progress resets when the phone stops moving for more than 650 ms.
- A persistent notification can bring the alarm screen back to the foreground.

## Build and run

Open this folder in Android Studio and let it sync the Gradle project, or run `./gradlew assembleDebug`. Use an Android 8.0 (API 26) or newer device or emulator.

On first use, allow notifications. When prompted, allow BearSnore to schedule exact alarms in Android settings, then tap **Set alarm** again. Set the device alarm volume to a comfortable level and keep the phone within reach.

The project targets Android 15 (API 35). Alarm delivery and full-screen behavior can vary by device manufacturer and Android notification settings; test on the device you intend to use.
