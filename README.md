# PicLock — 0.1.0-beta
Experimental Android picture-password authentication, inspired by BlackBerry. Not affiliated with BlackBerry. Android 10+; Kotlin and native Canvas/View UI. This is an app-level prototype, not a system lock replacement.

## Build and install
Upload the contents of this folder (including hidden `.github`) to a GitHub repository. In Actions, run **Build beta APK**. After a successful run, download the PicLock-beta-APK artifact, extract the APK, and install on your own test device using Android's normal installation confirmation. Keep your Android screen lock enabled. Alternatively open the project in Android Studio with JDK 17, SDK 35 and Gradle 8.9; run on an emulator or test phone. No Gradle wrapper is bundled. Debug signing only; CI builds are not release-signed.

## Usage
Confirm Android credentials, choose a wallpaper and digit, then tap a secret spot. Drag anywhere to align that digit with the spot and release. A failed attempt reshuffles the grid. Recovery uses Android device credentials. The wallpaper is center-cropped consistently within the app. No internet permission.

## Design
HMAC-SHA256 maps signed grid coordinates to digits using a fresh 256-bit random seed per attempt. Only visible cells are drawn; an LRU cache limits memory. Coordinates are normalized. AES-256-GCM protects the stored credential with an Android Keystore key and fresh IV. Wallpaper is private app storage but not separately encrypted. FLAG_SECURE blocks ordinary capture. Five failures trigger a 30-second cooldown, persisted across app restarts. The clock-based cooldown is not tamper-resistant. No guarantee against repeated observation, rooted devices or malicious accessibility services. No security audit. Native device credential recovery is used, not a separate fingerprint prompt.

## Manual verification checklist (not yet executed)
- Build and lint in CI; install on Android 10 and a current Android version.
- Enroll with default and gallery wallpapers; verify correct and incorrect alignments.
- Drag repeatedly in every direction; confirm no visible grid boundary or digit changes during a gesture.
- Verify no target marker, digit hint or proximity feedback during unlock.
- Verify five failures trigger cooldown, including after restarting the app.
- Verify screenshot protection, recovery and relocking after backgrounding.
- Test cancellation, photo selection, rotation policy and screen sizes.

## Status
Source prototype only: no Android SDK or Gradle available in the authoring environment, so compilation, lint, installation and runtime checks remain pending. No automated unit tests yet. Do not describe as production-ready or independently security-verified.
