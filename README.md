# light-list

Five simple things a day, for the Light Phone III.

Each morning, write 5 simple things to do today. Touch the circle beside one and begin: a short
line circles it, and after 5 minutes a bell rings and the box is checked, finished or not. You can
also check a box yourself. Check all 5 and the day is complete, and the referent stone appears. Ten days make a journey, and at the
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
