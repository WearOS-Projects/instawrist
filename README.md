# InstaWrist

An experimental Wear OS remote for BenQ InstaShare 2 boards.

## Implemented

- Discovers boards on the same Wi-Fi using InstaShare 2's UDP broadcast on port 20002.
- Connects to a selected board over TCP port 8888, with manual IP entry as a fallback.
- Sends the observed host request and Home, Back, Recent, Settings, touchpad, app-list, keyboard, and volume commands.
- Uses InstaShare 2's three-second heartbeat and reconnects after a dropped socket.
- Includes a full-screen touchpad with Drift-style speed control, glide, hold, drag, and two-finger scrolling.
- Includes an original watch icon and a round-screen-friendly layout.

## Before relying on it

This build has compiled successfully. The user confirmed that board connection and host access worked in the previous build. Heartbeat, reconnection, and the new touchpad still need a live board retest. Pairing-code lookup is not implemented; use the board list. Use the board's normal host approval process and only control boards you are allowed to operate.

## Install on a watch

Download the latest `InstaWrist-debug` artifact from Actions, or build locally
and run `adb install -r app-debug.apk` with Wireless debugging enabled.

Build with Android Studio's JBR, Android SDK 36, and `gradlew.bat assembleDebug`.
