# InstaWrist

![InstaWrist icon](docs/icon.svg)

> A small InstaShare 2 remote that lives on the watch.

I wanted to control the smartboard without pulling my phone out, so I made this
for Wear OS. It is mainly aimed at my Galaxy Watch Ultra and the boards at
school, but the app does not use Samsung-only APIs.

## Status

Usable for board discovery, host approval and the main remote controls. The
touchpad and reconnect behavior still need more testing with different board
firmware versions.

## What it can do

- Find InstaShare 2 boards on the same Wi-Fi.
- Connect to a board manually if discovery does not find it.
- Send Home, Back, Recent, Settings, volume, app-list and keyboard commands.
- Request host access and reconnect if the board drops the connection.
- Use the watch as a touchpad, including drag, hold, glide and two-finger scroll.

The board still has to approve the host request normally. Pairing-code lookup is
not implemented yet, so the board list or manual IP entry is used for now.

## Requirements

- Wear OS watch on the same Wi-Fi as the InstaShare 2 board
- Android API 28 or newer
- Wireless debugging for sideloading

## Install it

The easiest way is to download the latest `InstaWrist-debug` artifact from the
Actions tab. With Wireless debugging enabled on the watch, install it with:

```text
adb install -r app-debug.apk
```

## Build it yourself

```text
gradlew.bat assembleDebug
```

The project expects Android SDK 36 and JDK 17. The generated APK is in
`build/outputs/apk/debug/`.

## Limitations

- Pairing-code lookup is not implemented; use discovery or enter the board IP.
- The board still has to approve the host request normally.
- Only control boards you are allowed to operate.

## License

No separate license has been added yet. If you want to reuse the code, ask
first.
