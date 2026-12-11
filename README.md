<p align="center">
  <img src="branding/banner.svg" alt="MyQuest" width="100%">
</p>

# MyQuest

MyQuest is an Android companion app for setting up and managing Meta Quest
headsets over Bluetooth Low Energy, without the official Meta Horizon app and
without requiring a Meta account.

It supports anonymous setup, account-based setup, and manual configuration, and
remembers the headsets you have paired so you can reconnect later to enable
features such as ADB.

## Features

- Discover nearby Quest headsets over BLE.
- Anonymous automatic setup: completes setup, skips the new-user experience, and
  drops straight into the OS with no account or a local account.
- Logged-in automatic setup: provide account tokens and user ids.
- Manual setup: enable developer mode, ADB, MTP, wireless ADB pairing, Wi-Fi,
  device PIN, factory reset, and more.
- Remembers paired headsets, their device keys, and certificate pins.
- Version adaptive: works across both older and newer Horizon OS builds.

## Requirements

- Android 8.0 (API 26) or newer.
- A device with Bluetooth Low Energy.

## Building

```
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`.

## Status

Pre-release. Distributed as an APK only.

## Author

Made by [ratman-bit](https://github.com/ratman-bit).

## License

MyQuest is released under a custom source-available license — see
[LICENSE](LICENSE). You are free to use and fork it. If you publish a fork
(for example, sharing your modified version on a Discord server), you must
credit the author and link back to https://github.com/ratman-bit. Casually
sharing the app with friends needs no attribution.
