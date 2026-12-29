<p align="center">
  <img src="branding/banner.svg" alt="MyQuest" width="100%">
</p>

# MyQuest

> **Work in progress:** MyQuest is not finished yet — expect bugs and issues,
> especially on untested headset models and firmware versions. If you run into
> problems, please open an issue or a pull request (see
> [Reporting issues and contributing](#reporting-issues-and-contributing)).

MyQuest is an Android app that sets up and manages Meta Quest headsets over
Bluetooth, without the Meta Horizon app and without a Meta account.

It talks to the headset directly from your phone. Nothing goes through a
server, and the app has no analytics.

## What it does

**Setup**

- Sets a factory-fresh headset up without a Meta account: pairs with it and
  gives it a local placeholder account.
- Works out from the headset's own handshake which generation of firmware it
  is talking to, and uses the setup steps that generation accepts.
- Current firmware: switches the headset's welcome screens off and restarts
  it, so it opens at its home screen. No Wi-Fi is needed for this.
- Older firmware (around v59): drives the headset's first-time setup forward
  and keeps it on the firmware it shipped with. System updates are switched
  off, and confirmed off, before the headset is allowed onto Wi-Fi.
- Connects the headset to Wi-Fi from the phone: scan, pick a network, type the
  password.
- Shows every step as it happens and can be stopped and started again at any
  point.
- Setup with real account tokens is included, but has not been verified
  against real accounts yet.

**After setup**

- Developer mode (USB debugging) and USB file transfer.
- Wireless ADB: shows ready-to-copy `adb pair` and `adb connect` commands,
  including the connect port that older firmware does not report.
- Force USB ADB: turns USB debugging on through wireless debugging when the
  headset refuses the normal switch.
- Block or allow system updates (older firmware only), turn crash reports to
  Meta on or off.
- Manage the headset's Wi-Fi networks, set a headset PIN, factory reset.
- Restart the headset (current firmware only).

**Remote control**

- Turns the phone into a controller: left and right halves with trigger, grip,
  thumbstick and two face buttons each, plus Menu, Meta, Back and volume.
- Aim by moving the phone, or use the touchpad: drag to move the pointer, tap
  to click, two fingers to scroll or right-click, hold then drag to drag.
- Types text into the headset from the phone's keyboard.
- Works by creating a virtual gamepad, mouse and keyboard on the headset over
  wireless debugging. Tested on a Quest 2 running v59.

**Staying connected**

- Remembers your headsets and their keys, so reconnecting is one tap.
- Recognises a saved headset by serial number when its Bluetooth address
  changes.
- Reconnects and signs back in automatically when the Bluetooth link drops.
- Shows the firmware as a version (for example v59) instead of a build number.

## What it cannot do

- On older firmware the headset still shows its own welcome screens after
  setup. You click through those with a controller or the remote; the last
  screen asks for the Meta button, which the remote's Meta button presses.
- Current firmware does not let a phone turn system updates off, so the
  headset may update itself once it is online.
- Current firmware only turns developer mode on for a signed-in, registered
  developer account. Force USB ADB is the way around that.
- The placeholder account only exists on the headset. Once the headset is
  online, Meta's servers reject it and the headset may ask you to sign in.
- The remote is not a tracked controller. It aims a pointer rather than a hand
  in 3D, so apps that need tracked controllers do not work with it.
- A headset that was set up with another phone or app only accepts that
  device's key. Without the key it has to be factory reset before MyQuest can
  pair with it.
- Removing a headset PIN from the phone is not possible on older firmware.
- Enterprise Wi-Fi networks (username and password) are not supported yet.

## Tested with

Developed and tested on a Quest 2 running v59. Support for current firmware
was written against the Quest 2 v2.10 system software and has not been run on
a headset yet. MyQuest is written to work with Quest, Quest 2, Quest Pro,
Quest 3 and Quest 3S, but other models and firmware versions have had far
less testing. Reports are welcome.

## Requirements

- Android 8.0 (API 26) or newer, with Bluetooth Low Energy.
- For Wireless ADB, Force USB ADB and the remote, the phone and the headset
  have to be on the same Wi-Fi network.

## Privacy

- The phone talks only to the headset: over Bluetooth, and over your local
  network for the wireless ADB features and the remote.
- Device keys and PINs are stored in the app's private storage on the phone
  and are excluded from backups.
- Deleting a saved headset deletes its key. Keep that in mind: without the key
  the headset needs a factory reset to pair again.

## Building

You need JDK 17 or newer and the Android SDK.

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/`.

## Status

**Work in progress — this app is not finished.** Expect bugs, rough edges and
things that behave differently across headset models and firmware versions.

### Reporting issues and contributing

If something breaks, please open an issue on GitHub. You do not need a full
bug report or logs to help — even a short note like *"X and Y fail when I do
Z"* (plus your headset model and firmware version if you know them) is plenty
for me to investigate and fix it.

Pull requests with fixes or improvements are also very welcome.

Distributed as an APK via GitHub Releases.

## Author

Made by [ratman-bit](https://github.com/ratman-bit). This app was also coded
and assisted by generative AI.

## License

MyQuest is released under the [Apache License 2.0](LICENSE). You are free to
use it, change it and publish your own fork, including commercially.

In return, a fork has to keep the license and the credit in [NOTICE](NOTICE),
which names MyQuest and its author and links back to this project, and it has
to say that it was changed.

Third-party software and artwork used by the app are listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Disclaimer

MyQuest is an independent project. It is not affiliated with, endorsed by or
sponsored by Meta. Meta, Meta Quest, Quest, Oculus and Meta Horizon are
trademarks of Meta Platforms, Inc. Use the app with headsets you own, at your
own risk.
