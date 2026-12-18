# TowerPilotV2

Android prototype for local gameplay testing of a generic block-stacking game.

## Current status

This is the initial Android app scaffold and automated APK build workflow. It currently builds a preview app only; automatic gameplay is **not implemented yet**. The next development step is on-device screen capture, block-position detection, calibration, and user-approved tap dispatch. Those features need testing against the actual game's visual layout and Android permissions.

## Build an APK without a PC

1. Open the **Actions** tab in this repository.
2. Select **Build Android APK**.
3. Tap **Run workflow** (or wait for the push-triggered build).
4. Open the completed workflow run and download the `TowerPilot-debug-apk` artifact.
5. Extract the ZIP to obtain `app-debug.apk` and install it on your Android device.

## Privacy

The planned vision processing is intended to run locally on the phone. Screen capture and tap automation will require explicit Android permissions.
