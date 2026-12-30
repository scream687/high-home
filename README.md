# Car Home

Car Home is a free home screen for aftermarket Android car displays. I made it because the one on my second-hand display was slow. It is under 1 MB, works on displays with little memory, and has no ads, accounts or tracking.

**Website: [carhome.bytanmay.com](https://carhome.bytanmay.com)** has step-by-step setup, a way to check your display, and tips for speeding up a slow one.

![Car Home](fastlane/metadata/android/en-US/images/phoneScreenshots/1-home.png)

- Fuel left, mileage and monthly cost, if you also install Fuel Log
- Speed while driving, with an optional warning above a limit you choose
- One tap to your maps app, Work and Home
- An Android Auto button if you want one, using the separate app Open Headunit
- One music panel that controls whichever app is playing, and a big Mute button
- Air quality and weather, with alerts for fog, rain, snow, ice and storms
- Four buttons for the apps you choose. Hold one to change it
- Your car's shape and colour, or your own picture
- Light by day and dark by night
- An optional welcome message when the car starts

You can use Car Home on its own. It then shows a clock and the distance you have driven. If you want fuel figures there, also install my other app, **[Fuel Log](https://github.com/mrtanmaypandey/fuel-log)**.

| Without Fuel Log | Upright displays |
|---|---|
| ![Without Fuel Log](fastlane/metadata/android/en-US/images/phoneScreenshots/5-no-fuel-log.png) | ![Upright](fastlane/metadata/android/en-US/images/phoneScreenshots/6-upright.png) |

The app's own code drew these pictures, with sample data.

## Video

[![Play the video: My Car Screen Was Terrible. Here's How I Fixed It](https://i.ytimg.com/vi/Q1OTPQ7tX4A/maxresdefault.jpg)](https://www.youtube.com/watch?v=Q1OTPQ7tX4A)

▶ **[Watch on YouTube](https://www.youtube.com/watch?v=Q1OTPQ7tX4A)** (17 minutes, in Hindi). It shows the version I made for my own car, so yours will look a little different.

Jump to: [the developer options password](https://www.youtube.com/watch?v=Q1OTPQ7tX4A&t=193s), [wireless debugging with Termux](https://www.youtube.com/watch?v=Q1OTPQ7tX4A&t=279s), [removing the old home screen](https://www.youtube.com/watch?v=Q1OTPQ7tX4A&t=312s), [Car Home in the car](https://www.youtube.com/watch?v=Q1OTPQ7tX4A&t=553s).

## Install

You need a car display that runs Android 8.0 or newer. The layout adjusts to wide and upright screens of any size.
Do this while parked. These are the basic steps. The [setup guide](https://carhome.bytanmay.com/setup) also covers USB, phone and computer.

1. On the display, download the `.apk` file from [Releases](https://github.com/mrtanmaypandey/car-home/releases/latest), or copy it to a USB stick.
2. Open the file and allow installing from that source when asked.
3. Open Car Home. It asks whether to make it your home screen. Tap **Yes, use Car Home** and do what it tells you to tap next.
4. On its **Settings** page, allow location and song names if you want them.

### Update

From version 1.1.0, open **Settings** in Car Home and tap **Update Car Home**. If there is a newer version, Car Home downloads it from this project's releases and Android asks you to confirm. Your settings stay. The first time, Android also asks you to allow Car Home to install apps.

Version 1.0.1 doesn't have this button. Install the newest file over it once, as above.

### Android Auto

Car Home can show an Android Auto button next to Map and bring up your phone's maps, music and calls when the phone connects. The button is off until you switch it on. Car Home doesn't contain Android Auto itself. That part comes from [Open Headunit](https://github.com/andreknieriem/open-headunit), a separate free app by André Rinas (AGPL-3.0). You need an Android phone.

In Car Home's Settings, open **Android Auto** and tap **Install**. Car Home downloads Open Headunit 4.2.2 (23 MB) from its author's GitHub page and checks that it is exactly that file. Android then asks you before it installs. If your display already has an app for this, such as ZLink or AutoKit, choose **Use another app** instead. The [step-by-step page](https://carhome.bytanmay.com/android-auto) covers the first connection.

Open Headunit has its own settings, where you can also check for newer versions of it.

### If something doesn't work

- **"Song names" can't be switched on (Android 13 or newer):** open the display's Settings, then Apps, Car Home, the three-dot menu, and **Allow restricted settings**. Then try again.
- **The display has no page for notification access:** connect a computer with adb and run
  `adb shell cmd notification allow_listener carhome.launcher/app.carhome.launcher.MediaAccess`
- **The old home screen keeps coming back:** some displays hide the choice. Try Settings, Apps, Default apps, Home app. With adb:
  `adb shell cmd package set-home-activity carhome.launcher/app.carhome.launcher.HomeActivity`
- **Fuel figures don't show:** get Fuel Log from [its own project](https://github.com/mrtanmaypandey/fuel-log). Car Home can't read a copy from anywhere else.
- **Mute doesn't stop the FM radio or AUX:** on many displays those don't go through Android, so an app can't mute them. Android Auto also keeps playing on displays that don't let apps change the volume.
- **The play sign is wrong during Android Auto:** in Open Headunit's settings, switch on **AA now playing on media session**. It also brings song names.
- **Go back to the old home screen:** uninstall Car Home.
- **Something else:** open an [issue](https://github.com/mrtanmaypandey/car-home/issues) with your display's Android version and screen size.

## Privacy

To get the weather, Car Home sends your position to Open-Meteo, rounded to about 1 km. Everything else stays on the display. It contacts GitHub only when you tap **Update Car Home**, or **Install** for Open Headunit. See [PRIVACY.md](PRIVACY.md).

## Build it yourself

You need the Android SDK (platform 36) and JDK 21.

- `./build.sh` makes a test version without Gradle, and `./gradlew assembleRelease` an unsigned release.
- `./test.sh` checks the rules.
- `./preview.sh` draws the screen at 15 display sizes without a device.

To show figures from Fuel Log in your own build, sign both apps with the same key.

## Credits

Weather and air quality data by [Open-Meteo.com](https://open-meteo.com/), licence CC BY 4.0.

[Open Headunit](https://github.com/andreknieriem/open-headunit) by André Rinas, licence AGPL-3.0, shows Android Auto. It is a separate app, and Car Home contains none of its code. Android Auto is a trademark of Google LLC. Car Home and Open Headunit are not made, approved or supported by Google.

Speed and distance come from GPS and fuel figures are estimates. Trust your car's own instruments, and don't use the display while driving.

## ☕ Support the Developer

Car Home is free. If it helps you, you can buy me a tea:

[![Buy Me A Tea](https://img.shields.io/badge/Support-Buy%20Me%20A%20Tea-ffd500?style=for-the-badge&logoColor=black)](https://buymeatea.in/bytanmay)

## Licence

[MIT](LICENSE)
