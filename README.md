# LocalScale

LocalScale is an offline Android client for cheap Elink / AiLink 4-electrode bathroom scales. The unit this was built against is a Healthgenie HB-411 that advertises as `LYE-0003`.

You step on the scale. The phone listens to Bluetooth advertisements. You tap save. That is the whole product.

There is no account, no cloud, and the APK does not request the `INTERNET` permission. Readings live in a Room database on the phone. Export is a file you pick.

The official AiLink app (`com.pingwang.elink`) will show the same weight. It also wants a login. This repo exists so you can read what the scale already broadcasts, keep the history locally, and leave.

## What it does

- Listens to BLE advertisements from LingYang / AiLink broadcast scales (and still has the GATT connect path for `FFE0` scales)
- Up to 8 people, each with their own height, birthday, sex, and history
- Saves only when you tap save, onto the person selected on Home
- Weight, BMI, fat, muscle, water, protein, bone, BMR, visceral index, body age, optional heart rate
- Full-screen reading with an age-band scale and short copy for each metric
- History chart (week / month / quarter / year / all)
- CSV export and JSON backup through the system file picker
- Manual weigh-in if you just want to type a number

The scale measures two things: weight and foot-to-foot impedance (ohms). Everything else is estimated on the phone from that plus the height, age, and sex you typed in. The numbers are for spotting trends on the same scale, not a clinic visit.

## Supported hardware

Built and tested on a Healthgenie HB-411.

| What the phone sees | Value |
|---|---|
| Advertised name | `LYE-0003` |
| Family | LingYang broadcast scale |
| CID | `0x16` |
| Service hint | `F0A0` (broadcast). It does **not** complete a GATT connection. |
| What the scale sends | live/stable weight, impedance ADC, algorithm id, sometimes temperature |

Other Elink / AiLink 4-electrode scales that speak the same broadcast frame (CID `0x01`, `0x09`, `0x16`) should decode. Connect-style scales on service `FFE0` (CID `0x000E`) have handshake + A7 parsing in the tree, but this bathroom scale never stays connected, so that path is unused in daily use.

If the official AiLink app is open, it eats the advertisements and LocalScale sees nothing. Force-stop `com.pingwang.elink` first.

## How a weigh-in works

1. Create a person (name, sex, height, birthday). That stays on the phone.
2. Open Weigh, grant Bluetooth (and location on Android 8-11).
3. Step on barefoot. The scale wakes up and starts bursting advertisements.
4. When the number looks right, optionally tag it (after toilet, after lunch, …) and tap save.
5. The reading opens as a full screen. Tap a tile for the usual band and what the number means.

Save is manual on purpose. The scale chatters the same weight many times a second. Auto-saving that would fill the database with duplicates.

## Privacy

- No `INTERNET` permission
- `android:allowBackup="false"` so Android Auto Backup does not upload the database
- BLE scan is declared `neverForLocation` on Android 12+
- Profiles, readings, and the last paired address live in Room + DataStore only
- Export writes a file you choose. Nothing is uploaded

This is an open source tool. Read the code, keep the data, or fork it and strip whatever you do not want.

## Bluetooth, in short

The HB-411 never becomes a connected GATT peripheral in practice. It is a broadcast scale.

While you stand on it, it fires manufacturer-data advertisements. Twenty bytes: CID / VID / PID, MAC, a checksum, then ten bytes of TEA ciphertext. LocalScale decrypts those ten bytes with Elink's published `decryptLingYang` (CID `0x16`) or `decryptBroadcast` (other CIDs), then reads status, flags, weight, ADC, and algorithm id.

Status walks a short state machine:

| Status | Meaning |
|---|---|
| `0x00` | Weighing. ADC is usually 0. Flag bit 0 is 0 while the number is still moving, 1 once it locks. |
| `0x01` | Measuring impedance. Stay still, barefoot. |
| `0x02` | Impedance ok. ADC is a useful ohm value (about 1-1000). |
| `0x03` | Impedance failed (`0xFFFF`). Weight is still usable. |
| `0xFF` | Done. |

The burst is dense for a few seconds of live weight, then a stable lock, then a couple of seconds of impedance, then it goes quiet when you step off. Full frame layout, encryption, and the unused connect-scale path are in [docs/architecture.md](docs/architecture.md).

## Body composition

When the advertisement carries a valid ADC, `JinghuaweiAlgorithm` runs the open Jinghuawei / Aicare formulas (`algNum = 1`) ported from Elink's iOS `AlgorithmSDK.m`. Inputs: weight kg, ADC, sex, age, height cm. Outputs: BMI, fat %, subcutaneous %, visceral index, muscle %, water %, protein %, bone kg, BMR, body age.

Labels on the tiles (Standard, Overweight, High, …) do not change the numbers. They are cutoffs only:

- BMI uses WHO Asian adult lines (risk rises at 23 / 25, not 25 / 30)
- Body fat uses ACE / ACSM adult bands by sex
- Ideal weight is BMI 22 × height²
- BMR is compared to Mifflin-St Jeor

If the scale's algorithm id is Holtek (`algNum = 2`), these formulas will not match the official app. The HB-411's broadcast path is the Jinghuawei one.

## Tech stack

| Piece | Choice |
|---|---|
| Language | Kotlin 2.1 |
| UI | Jetpack Compose + Material 3 |
| Min / target SDK | 26 / 36 |
| BLE | Android `BluetoothLeScanner`, no third-party BLE wrapper |
| Crypto / TEA / A7 XOR | `AILinkSecretAndroid.jar` + `libAILinkBle-lib.so` (Elink, published with their SDK) |
| Storage | Room 2.7 (profiles, measurements) + DataStore (settings) |
| Navigation | Navigation Compose |
| Build | Gradle 8.13, JDK 17+, Android SDK 36 |

Native libs ship for `arm64-v8a` and `armeabi-v7a` only. An x86 emulator will not decrypt advertisements.

```mermaid
flowchart LR
  scale["HB-411<br/>LYE-0003"] -->|adv manufacturer data| scan[ScaleScanner]
  scan --> codec[BroadcastCodec]
  codec -->|LingYang TEA| plain["10-byte plaintext"]
  plain --> vm[AppViewModel]
  profile[Profile] --> bia[JinghuaweiAlgorithm]
  plain --> bia
  bia --> room[(Room)]
  vm --> room
  room --> ui[Compose UI]
  vm --> ui
```

## Build

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk-17-or-21
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Unit tests (algorithm + reference ranges):

```bash
./gradlew :app:testDebugUnitTest
```

## Repo layout

```
app/src/main/java/dev/anxkhn/localscale/
  ble/           scan, broadcast decrypt, GATT client, A6/A7 framing
  data/          Room, DataStore, CSV/JSON export
  domain/        Jinghuawei math, WHO/ACE ranges, tile copy
  ui/            Home, Weigh, History, Reading, Settings, profiles
app/libs/        AILinkSecretAndroid.jar, AILinkUtils.jar
app/src/main/jniLibs/   libAILinkBle-lib.so
docs/            architecture notes
```

`research/` on a local checkout is gitignored. That folder held the cloned Elink SDKs and a jadx dump used while writing the parser. You do not need it to build.

## Sources that made this possible

Elink archived the public demo and pointed new work at a private git, but the protocol is still sitting in the old GitHub orgs and the Flutter plugin.

| Source | Why it mattered |
|---|---|
| [elinkthings/AILinkSDKParsingLibraryAndroid](https://github.com/elinkthings/AILinkSDKParsingLibraryAndroid) | Java packet layouts for every Elink device. `BodyFatDataUtil` / `BroadcastScale` are the connect and broadcast maps. |
| [elinkthings/AiLinkSecretFlutter](https://github.com/elinkthings/AiLinkSecretFlutter) | A6/A7 framing in Dart, broadcast plaintext, handshake command ids. `ios/Classes/Algorithm/AlgorithmSDK.m` is the open Jinghuawei math. |
| [elinkthings/AILinkSDKRepositoryAndroid](https://github.com/elinkthings/AILinkSDKRepositoryAndroid) | BLE stack jars + `libAILinkBle-lib.so` (handshake, A7 XOR). |
| [elinkthings/AILinkSDKDemoAndroid](https://github.com/elinkthings/AILinkSDKDemoAndroid) | Archived demo. Useful for UUID and device-type routing, not for parsing. |
| `com.elinkthings.ailinksecretlib.AiLinkBleCheckUtil` | `decryptLingYang`, `decryptBroadcast`, `mcuEncrypt`, handshake format. Closed source, redistributed as they published it. |
| `com.pinwang.ailinkble.AiLinkPwdUtil` | Same LingYang TEA entry used by the official app. Confirmed with a jadx dump of the jar. |
| Official AiLink app (`com.pingwang.elink`) | Ground truth while debugging. It also only decrypts advertisements on this scale. It will starve LocalScale if left running. |
| WHO Expert Consultation 2004 | Asian BMI cutoffs used on the tiles. |
| ACE / ACSM adult body-fat categories | Fat % labels. |
| Mifflin-St Jeor (1990) | BMR comparison, not the scale's own BMR estimate. |

Debugging notes that ate the most time:

- The HB-411 refuses GATT. Chasing `FFE0` connect + handshake was a dead end on this SKU. The official app never connects either.
- Manufacturer data is split by Android's `ScanRecord` (company id vs payload). The decoder tries headed and raw slices, plus a walk of the raw AD structure for type `0xFF`.
- Checksum is the sum of the ten ciphertext bytes, not the whole frame.
- CID `0x16` must use `decryptLingYang`. The generic `decryptBroadcast` path returns garbage on this scale.
- Scan mode has to be `SCAN_MODE_LOW_LATENCY` with no service filter. A filtered scan misses the burst.
- `com.pingwang.elink` registered a scan callback that silently consumes the same ads.

## Disclaimer

This is not a medical device. Impedance on a bathroom scale is a rough guess. Use the trend, not a single decimal, and do not make health decisions from it.

## License

[MIT](LICENSE). Elink's jars and `libAILinkBle-lib.so` remain their code, shipped here because they published them with the SDK. Jinghuawei formulas are a port of their published iOS source.
