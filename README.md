# light-list

Five simple things a day, for the Light Phone III.

Each morning, touch the stone and write 5 simple things to do today. Each thing is its own rectangle.
Press and hold one and begin: it fills slowly with white over 5 minutes, then beeps and is white
all through, finished or not. Tap it to finish sooner; hold it to start over. When all 5 are white,
the stone returns, its window filled with light. Ten days make a journey, and at the
end you see all of it: a dot for every thing, and the list of everything you did.

The goal isn't to finish. It's to choose, and to begin.

No notifications, no network. Nothing leaves the phone.

## Building

GitHub builds the tool on every push (see `.github/workflows/build.yml`). Download the
`light-list-v…` artifact from the latest run in the **Actions** tab.

To install it, follow Light's [sideloading guide](docs/sideloading). The APK is signed with the
Light SDK development key; its fingerprint is in `docs/sideloading/light_debug_signing_key.txt`.

The journey's length is `DAYS` in `tool/src/main/kotlin/com/kevinpatrickfield/lightlist/Journal.kt`.

Test settings: press and hold the "?" for 15 seconds.

Built on the [Light SDK](https://github.com/lightphone/light-sdk) (MIT). See
`docs/LIGHT_SDK_README.md` for the SDK's own documentation.
