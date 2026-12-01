# InstaWrist

![InstaWrist icon](docs/icon.svg)

I wanted a small remote for the InstaShare 2 board that I could keep on my
Galaxy Watch, so I made one. It is still a work in progress, but it is already
useful for the basic stuff I need in class.

## What it can do

- Find InstaShare 2 boards on the same Wi-Fi.
- Connect to a board manually if discovery does not find it.
- Send Home, Back, Recent, Settings, volume, app-list and keyboard commands.
- Request host access and reconnect if the board drops the connection.
- Use the watch as a touchpad, including drag, hold, glide and two-finger scroll.

The board still has to approve the host request normally. Pairing-code lookup is
not implemented yet, so the board list or manual IP entry is used for now.

## Install it

The easiest way is to download the latest `InstaWrist-debug` artifact from the
Actions tab. With Wireless debugging enabled on the watch, install it with:

```text
adb install -r app-debug.apk
```

To build it yourself, open the project in Android Studio or run
`gradlew.bat assembleDebug` with Android SDK 36 and JDK 17.

## Notes

This was built around my Galaxy Watch Ultra, but it uses regular Wear OS APIs
and should be fine on other round Wear OS watches. The heartbeat and touchpad
still deserve more testing with different boards.
