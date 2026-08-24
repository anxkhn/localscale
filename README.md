# LocalScale

Local Android client for the Healthgenie HB-411 (and other Elink/AiLink 4-electrode body fat scales). Bluetooth only. No account. No network permission.

## What it does

- Connects to the scale over BLE (`FFE0` / A6+A7)
- Up to 8 people
- Weight, BMI, body fat, subcutaneous fat, visceral fat, muscle, water, protein, bone, BMR, body age, heart rate
- History charts, CSV export, JSON backup
- Manual entries

Body composition is computed on-device with the open Jinghuawei formulas when the scale only sends weight + impedance. Handshake and A7 XOR use Elink’s published `libAILinkBle-lib.so`.

## Build

```bash
export ANDROID_SDK_ROOT=/opt/homebrew/share/android-commandlinetools
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Needs JDK 17+ and Android SDK 36.

## Protocol notes

See `research/PROTOCOL.md` after cloning the Elink SDKs, or the comments in `ble/AilinkProtocol.kt`.
