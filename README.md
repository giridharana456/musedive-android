# MuseDive for Android

[日本語](README.ja.md)

Talk to Muse and let it use your Android phone. MuseDive registers the phone with your own Muse as a gadget
("MuseDive Android") and carries out Muse's `phone.*` commands through an Android accessibility service: it reads
the on-screen text, taps, swipes, types (Japanese and emoji included) and opens apps.

**[Get MuseDive for Android on GitHub Releases](https://github.com/notef-neighbor/musedive-android/releases)** · [Design](docs/DESIGN.md) · [Tools](docs/API-REFERENCE.md)

This independent community project requires your own Muse. No ESP32 board is needed. Our tested same-phone setup uses a Mac and USB once. See below for a community report about pairing without a Mac. See [Pair with Muse](#pair-with-muse). The app is under development. Check the active screen before asking Muse to perform sensitive actions.

**Privacy.** When requested, screen content, screenshots and voice input can be sent to your Muse on Meta's servers. The latest uploaded screen image stays in your Muse until replaced. Exclude sensitive apps in Details. Pause in the notification or disable MuseDive in Android accessibility settings to stop control. Keep pairing files and SDK tokens private.

## Build from source

For the animated avatar, install Android NDK 27.2.12479018 and see [avatar](avatar/README.md). The debug APK and the published APK have different signing keys. Switching between them requires a fresh install and pairing.

Requirements: JDK 17 or newer (`JAVA_HOME` set, or `java` on `PATH`), Android SDK with platform android-36
(`local.properties` with `sdk.dir=…`, or `ANDROID_HOME`).

```sh
./gradlew test assembleDebug
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`. The wrapper downloads its pinned Gradle version; dependency
versions are pinned in `gradle/libs.versions.toml`.

Release builds run `:app:verifyReleasePairing` automatically. Run `./gradlew :app:assembleRelease` to build the APK and inspect the shipped DEX with Android SDK Build Tools. The gate rejects missing camera, QR, registration and protected file entry points after R8.

## Install

For the signed build, download the APK from Releases, compare its SHA-256 against the release checksum, then open the APK on your phone. The following debug instructions are for developers.

Android 8.0 (API 26) or later. Screenshots for Muse need Android 11, the keyboard-independent typing method
Android 13.

- With a USB cable and developer options on: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
- Or copy the APK to the phone and open it (allow "Install unknown apps" for the file manager when asked).

On Android 13 and later, an app installed outside Google Play cannot turn on its accessibility service until you
allow it: Settings › Apps › MuseDive › ⋮ › **Allow restricted settings**. The setup screen says so at that step.

## Set up (in the app)

1. **Welcome**.
2. **What MuseDive reads, and why**: read it and tap **Agree** (nothing is turned on before this).
3. **Accessibility**: turn on MuseDive in Settings › Accessibility.
4. **Microphone** and 5. **Notifications**: allow both.
6. **Keep running in the background**: choose "Don't optimise" / "Unrestricted" for MuseDive.
7. **Pair with Muse** (next section).
8. **Your Muse avatar**. Tap Muse to talk or hold to hide without disconnecting. Drag to either side to
   leave just the face visible. Tap the face to restore it. The **MUSE** Quick Settings tile and the home
   screen switch show or hide Muse without starting the microphone. You can also talk using the notification,
   the optional accessibility shortcut or the digital assistant.
9. **Start**: the link starts and stays on, with a notification showing its state, **Talk**, **Pause** and
   **Quit** (and **Stop** while Muse is working).

Press the talk button, speak, and Muse acts on the phone; the screen you are on stays as it is. When Muse finishes
you get "Muse" with its last answer, or "Done ✓". **Details** shows each setup item, the pairing, the last
commands (name, result and how long each took; never screen text) and the list of apps MuseDive must never read or touch.

New voice requests share one dedicated Muse side chat on this installation. Restarting the app or reconnecting keeps the same chat. Clearing app data or reinstalling starts a new one. Existing main chat messages stay where they are.

**PayPay** — When MuseDive detects a PayPay window, it turns off its own accessibility service and stops the link. If PayPay still shows a restriction, reopen it. After payment, tap the notification or go to Settings → Accessibility → MuseDive to turn it back on.

## Pair with Muse

### Muse Pair QR

1. Choose **Mac** or **Windows** in MuseDive. On your computer, download Muse Pair for [Mac](https://museearth.ai/download/muse-pair) (`Muse-Pair-macOS.dmg`) or [Windows](https://museearth.ai/download/muse-pair-windows) (`Muse-Pair-Windows.zip`), turn Bluetooth on, open Muse Pair, and choose **MuseDive**.
2. Enter your [SDK token](https://gadgets.muse.ai/settings/sdk-tokens) (`mgst_…`) in Muse Pair (a token link is also shown in Muse Pair). In Muse → Settings → Devices, add the device shown by Muse Pair to display the mobile QR code.
3. Tap **Scan QR code** in MuseDive, allow camera access and fit the whole code in view. Tap to focus or pinch to zoom. Never share or capture the private code.
4. The built-in reader in this source tree works offline without Google Play services. Camera frames stay on the phone and are never saved. Muse registration needs internet access. Leave the code open and scan again when connected. If permission prompts stop, open Settings → Apps → MuseDive → Permissions → Camera.

Android 0.1.2 uses the old scanner. The Windows Muse Pair 1.0.1 desktop UI only displays a QR code. Direct Bluetooth requires Muse on a second device and is unverified. Muse may filter out this phone by name.

**Without a camera on Windows.** This requires the **Encrypted file** button on both devices. In Muse Pair on Windows, choose **Encrypted file (Android)** on the QR screen. Save a new file to a private local folder. Copy only the `.musedive` file to this phone using USB file transfer. Leave USB debugging off. On Android, choose **Encrypted file** in step 3 of Windows pairing, select the file and type the eight groups from the PC. Keep the PC window open until connected. Never send anyone the file or code. Delete both copies after connecting. The separate USB relay and JSON creation instructions below are for Mac.

For the following methods choose **USB, Bluetooth or pairing file**.

**Muse on this phone.** Connect the phone to a trusted Mac by USB for the first setup. Follow the [Mac relay instructions](mac-relay/README.md) to register through Muse on this phone without transferring a pairing file.

### No Mac? Ask Muse about your setup (advanced)

One user reported pairing without a Mac after giving Muse SSH and Android Debug Bridge (ADB) access. We have not reproduced this. The host, connection method and commands are unknown. This is not a built-in pairing mode or a confirmed phone-only setup.

Start by asking Muse **without granting access**:

> Can you help me pair MuseDive on Android without a Mac? First explain what devices and permissions you need, what each command does, and how to revoke access. Wait for my approval before making changes.

SSH and ADB can give broad control over a computer and phone. Only use devices you control. Review each step, keep debugging off the public internet and never paste private keys, SDK tokens or pairing files into chat. Verify the linked Muse in MuseDive. Even if setup fails, revoke temporary SSH access, remove ADB authorizations and turn off any debugging you enabled.

### Pairing file

The pairing script lives in MuseDive for iPhone's repository,
[github.com/notef-neighbor/musedive-iphone](https://github.com/notef-neighbor/musedive-iphone). It needs a Mac
with Bluetooth and `swiftc` (Xcode or the Xcode Command Line Tools: `xcode-select --install`). In a clone of that
repository:

```sh
git clone https://github.com/notef-neighbor/musedive-iphone.git && cd musedive-iphone
bash Scripts/muse-pair.sh --token-file /path/to/sdk-token --out ~/muse-pairing-android.json
```

Add the gadget in the Muse app when the script asks, then copy the file to the phone (for example
`adb push ~/muse-pairing-android.json /sdcard/Download/`) and choose it in **Pair with Muse › Choose pairing file**.
MuseDive checks it with Muse, keeps it encrypted with the Android Keystore and offers to delete the copy. Use a
new file for this phone: reusing the iPhone's file makes the two phones keep pushing each other off Muse. Never
commit or share the file; it holds Muse tokens.

**Bluetooth (built, untested).** When the Muse app runs on another phone or tablet: paste your Muse SDK token,
tap **Start Bluetooth pairing**, then add a gadget in the Muse app on the other device.
This phone stays awake while waiting in the foreground. Its existing Bluetooth name may be filtered out by Muse.
Names longer than 29 UTF-8 bytes are omitted. Do not rely on this route as a workaround for a failed scan.

## Tests

```sh
./gradlew test                       # protocol, commands, plans and cues on the JVM
ANDROID_SERIAL=emulator-5554 ./gradlew :app:connectedDebugAndroidTest   # on an emulator (android-35 image)
```

The instrumented tests turn on the accessibility service themselves and drive a debug-only test screen: reading
texts and bounds, password fields, taps, typing Japanese and emoji, Enter, swipes, keys, screenshots, plans,
opening apps and Home. Run them on an emulator, not on your own phone (they change accessibility settings).

## Layout

See [docs/STRUCTURE.md](docs/STRUCTURE.md).

## License

Apache License 2.0 ([LICENSE](LICENSE)). Parts are translated from Meta's Muse Gadget SDK; see [NOTICE](NOTICE)
and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Fork additions

This fork adds an original voice pack (Details › Voice): a wake phrase ("hey muse") that starts a turn
without a tap, hands-free follow-up listening after each answer, and reading speed for replies. It also
ports the design language of shadcn/ui and Radix (hairline cards, switch rows, segmented tabs) onto
MuseDive's palette, plus a widget, app shortcuts, captions, transcript copy/share, a violet theme and
selectable avatars (Orb, Robot, Nix, Pixel). See `docs/VOICE-PACK.md`.
