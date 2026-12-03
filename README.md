# UK Vault

A private launcher and vault for Android. It looks like a plain clock home screen. Your vault opens only when you want it to.

## What it does

- **Home screen:** big clock, app list (swipe up), search, a small dock. Works on any Android phone, with or without a second space.
- **Open the vault:** touch and hold the clock with 3 fingers for 3 seconds. Fallback: tap the clock 7 times quickly.
- **Unlock chain:** PIN, then 0 to 3 fingerprint or face scans, then a slide, then a final face or biometric check. It uses the phone's own biometric screen.
- **Decoy PIN:** a second PIN opens a fake vault that plays your own video. Too many wrong PINs do the same.
- **Intruder photo:** after a wrong PIN a front camera photo is saved, encrypted.
- **Encrypted gallery:** photos and videos are encrypted with a key kept in the phone's Keystore. Videos play without writing a plain copy.
- **Hide and lock apps:** hide apps from the home list, or ask for the PIN before they open.
- **Live wallpaper:** import many videos, pick one or play all, choose Low, Medium or High quality. The app tells you if the phone decodes a video with hardware.
- **Privacy:** vault screens are hidden from recents and screenshots. The vault locks when the screen turns off, and when you go to the home screen.

## Install

1. Open the Releases page of this repo and download `UK-Vault.apk`.
2. Open the file and allow "install unknown apps" when asked.
3. Open **UK Home**, tap **Set up UK Vault**, choose your PIN and decoy PIN, then make UK Home your home app.

Termux shortcut (install and update):

```
termux-setup-storage
curl -L -o ~/storage/downloads/UK-Vault.apk https://github.com/lutakrsh-a11y/uk-vault/releases/latest/download/UK-Vault.apk && termux-open ~/storage/downloads/UK-Vault.apk
```

## Good to know

- It does not make apps impossible to find. Hidden apps stay installed and show in phone Settings.
- Android lets an app only learn that a scan passed. It cannot tell which finger was used or choose between face and finger.
- Some phones use a 3 finger hold for their own feature. If the clock gesture does nothing, turn that phone feature off, or use the 7 tap fallback.
- The build key in this repo is public, so builds from this repo can update each other. Do not install APKs from anyone else that claim to be this app.
- Uninstalling the app deletes the vault and its key.

## Build

GitHub Actions builds the APK on every push to `main` and publishes it to the `latest` release. Locally: `gradle assembleRelease` (remove the `package` attribute from the manifest first).
