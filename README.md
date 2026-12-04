# UK Vault

A private vault app for Android. It opens on a plain clock. The vault opens only when you want it to.

## What it does

- **Clock screen and widget:** the app opens on a big clock. Add the **UK Vault** clock widget to your home screen too.
- **Open the vault:** tap the widget to open the clock screen, then hold two fingers on the screen for 3 seconds. Single taps do nothing.
- **Private apps:** apps run inside the vault with a built-in app engine (based on the open source NewBlackbox, Apache 2.0). Add an app from the phone or install your own APK file. The app is not installed on the normal phone, so it does not show in the drawer or Settings, and the Play Store shows it as not installed. Some apps refuse to run inside such engines, and apps that came from the Play Store in several parts may need a full APK.
- **New fingerprint check:** if someone adds a fingerprint or face to the phone, the vault notices and asks for the PIN again before it trusts it.
- **Hide the app icon:** Settings, App icon. The widget stays as the way in.
- **Unlock chain:** PIN, then 0 to 3 fingerprint or face scans, then a slide, then a final face or biometric check. It uses the phone's own biometric screen.
- **Decoy PIN and wrong PIN:** a second PIN, or too many wrong PINs, play your own video (or show an empty vault if you have not chosen one).
- **Intruder photo:** after a wrong PIN a front camera photo is saved, encrypted.
- **Encrypted gallery:** photos and videos are encrypted with a key kept in the phone's Keystore. Videos play without writing a plain copy.
- **Live wallpaper:** import many videos, pick one or play all, choose Low, Medium or High quality. The app tells you if the phone decodes a video with hardware.
- **Privacy:** vault screens are hidden from recents and screenshots. The vault locks when the screen turns off, and when you leave it.

## Install

1. Open the Releases page of this repo and download `UK-Vault.apk`.
2. Open the file and allow "install unknown apps" when asked.
3. Open **UK Vault**, tap **Set up UK Vault**, choose your PIN and decoy PIN on the keypad. Then long press your home screen, open Widgets, and add the UK Vault clock.

Termux shortcut (install and update):

```
termux-setup-storage
curl -L -o ~/storage/downloads/UK-Vault.apk https://github.com/lutakrsh-a11y/uk-vault/releases/latest/download/UK-Vault.apk && termux-open ~/storage/downloads/UK-Vault.apk
```

## Good to know

- Android lets an app only learn that a scan passed. It cannot tell which finger was used or choose between face and finger.
- A hidden app icon is still listed in phone Settings, Apps.
- The build key in this repo is public, so builds from this repo can update each other. Do not install APKs from anyone else that claim to be this app.
- Uninstalling the app deletes the vault and its key.

## Build

GitHub Actions builds the APK on every push to `main` and publishes it to the `latest` release. Locally: `gradle assembleRelease` (remove the `package` attribute from the manifest first).

## Third-party model

Face recognition uses a TensorFlow Lite conversion of **MobileFaceNet**
(trained model from https://github.com/sirius-ai/MobileFaceNet_TF,
Apache License 2.0, see `third_party/MobileFaceNet_license/`). The
model file `app/src/main/assets/mobile_face_net.tflite` runs fully on
the device; nothing about your face ever leaves the phone.
