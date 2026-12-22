# CatPilot AI 0.2 (Android 11+)

A prototype Android accessibility-based helper for a user-selected merge game. It uses on-device ML Kit OCR and screenshot sampling. It has **not been verified against your specific game/device**, so calibrate the grid and test while watching it.

## Build APK

The GitHub Actions workflow builds a debug APK on each push. Upload this folder's contents (including `.github`) to a GitHub repository, open **Actions → Build APK**, and download the `CatPilot-apk` artifact. You can also open the project in Android Studio and build `app`.

## Setup

1. Install the APK and open CatPilot AI.
2. Select the merge game.
3. Enable CatPilot AI under Android Accessibility settings.
4. Set the cat-grid boundaries as percentages of the full screenshot. Defaults are left 5, top 30, right 95, bottom 75, with 4 rows and 3 columns; these are only starting values and must be calibrated for your screen/game.
5. Enter the exact buy-button text and press START. Keep the game in the foreground.
6. Watch the first runs. Use the floating PAUSE/STOP controls if taps are incorrect.

## Included prototype behavior

- Captures the screen using Android's Accessibility screenshot API.
- Uses on-device ML Kit OCR to find configured Buy text and a visible Treat button.
- Samples cells and looks for visually similar pairs to merge.
- Optional FREE button tap (enable only if it is a safe, in-game free action and does not open an ad).
- Floating PAUSE/RESUME and STOP controls; selected-app foreground lock.
- No INTERNET permission; OCR runs on-device.

## Important limitations / safety

- This is heuristic automation, not a trained game-playing AI. Similar-looking art, animations, overlays, changing layouts, and different screen sizes can cause mistakes. Grid coordinates and blank-cell detection need game-specific calibration.
- It does **not** automatically watch, click, or interact with ads, ad creatives, install buttons, or third-party reward flows. Ad/reward screens are detected conservatively and the automation waits for you. This avoids accidental ad clicks and unwanted installs.
- It does not reliably read cat levels, identify sick cats, or read coin totals.
- The source project was not supplied with a Gradle wrapper and has not been compiled or device-tested in this environment. Build and test it before relying on it; use only where the game permits automation.
