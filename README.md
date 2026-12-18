# TowerPilotV2

Android prototype for local gameplay testing of a generic block-stacking game.

## Current functionality
- Requests Android screen-capture permission using MediaProjection.
- Analyses captured frames locally on the device.
- Uses a conservative colour-band heuristic to look for two horizontally aligned block-like regions.
- Dispatches a tap through an explicitly enabled Android Accessibility Service when the heuristic believes alignment is sufficient.
- Includes a visible Stop control.

## Important limitations
This is an experimental generic detector, not a game-specific trained vision model. Different game art, backgrounds, animations, overlays, or screen layouts may cause missed detections or false detections. It has not been validated against your particular game. Use only in ordinary non-reward practice/testing. Keep the game visible, test cautiously, and stop if behaviour is unexpected. Do not rely on it for unattended play.

Screen capture and accessibility gesture permissions are powerful Android capabilities. They are requested explicitly and processing is local; captured frames are not uploaded.

## Build and install without a PC
1. Open the **Actions** tab in this repository.
2. Select **Build Android APK** and tap **Run workflow**, or wait for the automatic build after a commit.
3. Open the newest successful run.
4. Scroll to **Artifacts** and download **TowerPilot-debug-apk**.
5. On your phone, open the ZIP in My Files and extract it.
6. Tap `app-debug.apk` to install. If Android blocks it, allow installation from that file manager when prompted.

## First use on Samsung
1. Open TowerPilot.
2. Tap **1. Enable Accessibility**.
3. In Android Accessibility settings, open **Installed apps** (or **Downloaded apps**) and enable **TowerPilot**.
4. Return to TowerPilot.
5. Open your stacking game and leave it visible.
6. Tap **2. Grant screen capture and start**, then approve Android's screen-sharing prompt.
7. Keep TowerPilot running in the foreground/background notification. Tap **STOP** in TowerPilot to stop.

If the service is not listed in Accessibility settings, reinstall the APK after confirming the installation succeeded.

## Requirements
- Android 8.0 (API 26) or newer; Android 14+ will show a screen-sharing permission prompt each session.
- Internet access for the GitHub Actions build.

## License
MIT
