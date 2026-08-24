# LocalScale agent notes

Conventions for anyone (or any agent) changing this repo. Product and protocol background lives in `README.md` and `docs/architecture.md`. Read those before touching BLE.

## What this is

Offline Kotlin / Compose client for Elink / AiLink 4-electrode scales. Daily driver is a Healthgenie HB-411 (`LYE-0003`, CID `0x16`) that **only broadcasts**. It does not complete GATT. Save is manual. No network permission.

Package: `dev.anxkhn.localscale`. App name: LocalScale.

## Commands

SDK and JDK paths differ per machine. On the machine this was built on:

```bash
export ANDROID_SDK_ROOT=/opt/homebrew/share/android-commandlinetools
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Needs JDK 17+ and compileSdk 36. There is no separate lint script. `compileDebugKotlin` plus the unit tests are the check.

Native crypto is `arm64-v8a` and `armeabi-v7a` only. Do not expect advertisements to decrypt on an x86 emulator.

## Layout

```
app/src/main/java/dev/anxkhn/localscale/
  ble/        ScaleScanner, BroadcastCodec, ScaleClient, frames, protocol
  data/       Room, DataStore, Backup
  domain/     JinghuaweiAlgorithm, ReferenceRanges, Models
  ui/         screens + Widgets.kt + Theme.kt + AppViewModel.kt
app/libs/                 AILinkSecretAndroid.jar, AILinkUtils.jar
app/src/main/jniLibs/     libAILinkBle-lib.so
docs/                     architecture notes
research/                 gitignored local SDK clones and jadx dumps
```

## Rules of the road

- Smallest diff that fixes the thing. Do not restyle, rename, or reformat unrelated files.
- Match the file you are in: Compose, no extra comments, existing names (`PendingWeigh`, `ReadingReport`, `MetricCopy`, `TinyChip`).
- Do not add `INTERNET`. Do not turn `allowBackup` back on.
- Do not commit `research/`, `local.properties`, APKs, or `.opencode/`.
- Do not reimplement TEA / handshake / A7 XOR. Call `AiLinkPwdUtil` / `AiLinkBleCheckUtil`.
- Do not invent advertisement offsets. The 20-byte frame and 10-byte plaintext are written down in `docs/architecture.md`. If a new CID shows up, decode it from Elink's parser, not from memory.
- Body-composition formulas stay in `JinghuaweiAlgorithm`. Labels stay in `ReferenceRanges`. Do not mix them.
- Tile copy and age bands go through `ReadingReport.copy` / `ReadingReport.band`. Do not hardcode paragraphs in a screen.
- Save stays manual on the broadcast path. `persistIfReady` is the GATT auto-save and should not fire for advertisements.
- After a successful `savePending`, clear `pendingWeigh` first, then insert, then `scale.resetIdle()`. A double tap must not insert twice.
- `HomeState.ready` must be false until Room has emitted. Otherwise onboarding flashes on every cold start.
- CSV vs JSON export is a flag set before `CreateDocument`. Do not sniff the SAF URI for a file extension.
- Height fields keep draft text. Do not `coerceIn(80, 250)` on every keystroke.
- Manual weigh-in converts through `MetricMath.displayToKg` using the selected unit.

## BLE quirks (HB-411)

- Broadcast only. `connect(FoundScale)` must pin the address and keep scanning when `broadcast` is true or the name starts with `LYE`.
- CID `0x16` decrypts with `decryptLingYang`. Generic `decryptBroadcast` fails the sanity checks.
- Scan: `SCAN_MODE_LOW_LATENCY`, no filter, `neverForLocation` on API 31+. Below API 31 request `ACCESS_FINE_LOCATION` and actually check it.
- If ads vanish, force-stop `com.pingwang.elink`. It steals the same manufacturer packets.
- Accept kg in `5..250` and ADC in `{0, 0xFFFF} ∪ [1, 1000]`. Drop everything else.

## UI conventions

- Copper primary `#D35400`, cream background `#FAF6F2`, serif display numbers (`Theme.kt`).
- Metric tiles are a fixed height (`MetricTile` 128.dp) so a 2-column grid stays even.
- Weigh tags are `TinyChip` + `WeighContext`, single select.
- Reading is a route (`reading/{id}`), not a dialog. Metric detail is `reading/{id}/metric/{metricId}`.
- Theme pref is `"system"` / `"light"` / `"dark"` in DataStore. `MainActivity` reads it.

## Tests

`app/src/test` is JUnit 4. No instrumented tests.

- `JinghuaweiAlgorithmTest`: sane ranges for an adult male, reject ADC 0.
- `ReferenceRangesTest`: BMI 22 ideal weight, WHO Asian 23 = Overweight, ACE male 27 % = High, lb → kg round trip.

If you change a formula or a cutoff, extend those tests. Do not add a test that needs the native `.so`.

## Commits

Sentence-case, one thought: `Even out metric tiles and write clearer reading copy.` Stage only the files for that thought. Do not commit unless asked.
