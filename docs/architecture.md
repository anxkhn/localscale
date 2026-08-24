# Architecture

LocalScale is a single-module Android app. The interesting part is the BLE edge. Everything after a decrypted advertisement is ordinary Compose + Room.

## High level

```mermaid
flowchart TB
  subgraph radio [BLE]
    scale["Scale<br/>LYE-0003 / HB-411"]
    scan[ScaleScanner]
    codec[BroadcastCodec]
    gatt[ScaleClient]
    frames[AilinkFrames + FrameAssembler]
    scale -->|manufacturer adv| scan
    scan --> codec
    codec -->|LingYang or generic TEA| pending[PendingWeigh]
    scale -.->|FFE0 GATT, unused on HB-411| gatt
    gatt --> frames
    frames --> pending
  end

  subgraph app [App process]
    vm[AppViewModel]
    room[(Room<br/>localscale.db)]
    store[DataStore<br/>settings]
    bia[JinghuaweiAlgorithm]
    ranges[ReferenceRanges + ReadingReport]
    ui[Compose screens]
    pending --> vm
    vm --> bia
    bia --> room
    vm --> room
    vm --> store
    room --> ranges
    ranges --> ui
    vm --> ui
  end
```

`LocalScaleApp` holds the long-lived objects: `AppDatabase`, `SettingsStore`, `ScaleScanner`, `ScaleClient`. `AppViewModel` is the only UI entry. Screens collect `home: StateFlow<HomeState>`.

## Modules in the tree

| Path | Job |
|---|---|
| `ble/ScaleScanner.kt` | Low-latency LE scan, no filter. Builds `FoundScale` from name, UUIDs, manufacturer `0x496E`, and a successful decode. |
| `ble/BroadcastCodec.kt` | Pulls 20-byte frames out of `ScanRecord`, checksums, decrypts, parses the 10-byte plaintext. |
| `ble/ScaleClient.kt` | GATT connect, CCCD, handshake, A6/A7 write/notify. Used if a connect-scale ever appears. |
| `ble/AilinkFrames.kt` | A6/A7 wrap, checksum, handshake helpers, A7 XOR via `mcuEncrypt`. |
| `ble/FrameAssembler.kt` | Reassembles notify chunks into `A6…6A` / `A7…7A` frames. |
| `ble/AilinkProtocol.kt` | Connect-scale command builders and A7 plaintext parsers. |
| `domain/JinghuaweiAlgorithm.kt` | Open BIA math. Returns `null` on bad inputs. |
| `domain/ReferenceRanges.kt` | Labels, age-band, `ReadingReport` tiles, metric copy. |
| `domain/Models.kt` | Sex, units, `MetricMath` (BMI, kg/lb/st, height). |
| `data/db/` | Room v1. `profiles`, `measurements`. Destructive migration only. |
| `data/SettingsStore.kt` | Active profile, units, theme, last paired address/CID. |
| `data/export/Backup.kt` | JSON backup and CSV history. |
| `ui/` | Onboarding, Home, Weigh, History, Reading, Metric detail, Settings, profile editor. |

## Data model

```mermaid
erDiagram
  profiles ||--o{ measurements : "profileId"
  profiles {
    long id PK
    int slot
    string name
    int sex
    long birthdayEpochDay
    int heightCm
    int mode
    double goalWeightKg
    int colorIndex
    int lastAdc
    double lastWeightKg
  }
  measurements {
    long id PK
    long profileId FK
    long takenAt
    double weightKg
    int impedance
    int algorithmId
    int heartRate
    double temperatureC
    double bmi
    double bodyFatPercent
    string note
    string source
  }
```

A measurement stores the raw scale fields (weight, impedance, algorithm id, optional HR/temp) and the derived composition columns computed at save time. Opening an old reading does not re-run the algorithm against a later height edit. That is deliberate: the snapshot is what you saw that day.

`source` is `"scale"` or `"manual"`. Tags such as "After toilet" go in `note`.

Settings (DataStore, not Room): active profile id, weight unit, height unit, theme, paired address / name / CID.

## UI flow

```mermaid
flowchart TD
  launch[Cold start] --> ready{Room emitted?}
  ready -->|no| blank[Blank frame]
  ready -->|yes, no profiles| onboard[Onboarding]
  ready -->|yes, has profiles| tabs[Bottom tabs]
  tabs --> home[Home]
  tabs --> weigh[Weigh]
  tabs --> history[History]
  tabs --> settings[Settings]
  home -->|Weigh CTA| weigh
  weigh -->|Save| reading["reading/{id}"]
  home -->|tile or row| reading
  history -->|row| reading
  reading --> metric["reading/{id}/metric/{id}"]
```

Home shows the selected person, a 7-day strip, the latest weight, a sparkline of the last 14 saves, four summary tiles, and the last five rows. Weigh starts a scan as soon as permissions land. History filters by range and metric. Reading is a full-screen report. Metric detail is the age-band bar plus the four short paragraphs from `ReadingReport.copy`.

`AppRoot` waits for `HomeState.ready` before showing onboarding, so a cold start does not flash the first-run screen over existing profiles.

## Broadcast path (what the HB-411 actually does)

### Discovery

`ScaleScanner` starts `BluetoothLeScanner` with `SCAN_MODE_LOW_LATENCY` and `setReportDelay(0)`. There is no `ScanFilter`. The useful bytes are in manufacturer specific data, and a UUID filter drops them.

A result is treated as a scale if any of these hold:

- Name matches `ailink`, `elink`, `healthgenie`, `hb-411`, `lye`, `lingyang`, …
- Advertised service contains `ffe0` or `f0a0`
- Manufacturer company id `0x496E` (Inet / Elink, little-endian `nI`)
- `BroadcastCodec.decode` returns a frame

`LYE-0003` hits the name rule and the decode rule. `broadcast` is set true when the name is LingYang, the UUID looks like `F0A0`, or the decoded CID is `0x16` / `0x09` / `0x01`. Tapping that device does **not** call `connectGatt`. It pins the address and keeps scanning.

### When the radio bursts

Observed on the HB-411, barefoot, official app force-stopped:

1. Scale is asleep. No advertisements.
2. You step on. Within about a second it starts advertising. Rate is high, many packets per second.
3. Status `0x00`, stable bit 0. Weight climbs or jitters. ADC is 0. LocalScale shows the live number and lets you save already.
4. Weight locks. Same status, stable bit 1. Display stops twitching.
5. Status `0x01`. Impedance pass. A couple of seconds. Do not shift your feet.
6. Status `0x02` with ADC in `1..1000`, or `0x03` with `0xFFFF` if the pads did not like the contact.
7. Status `0xFF`. Done. A few more ads, then silence after you step off.

If `com.pingwang.elink` is running, step 2 still happens on the air, but LocalScale's scan callback sees nothing useful. The official app holds a competing scan. Force-stop it.

The scale does not keep a connection open. There is no bonding. Next weigh-in is a new burst.

### 20-byte advertisement

```
offset  size  field
0       1     CID          0x16 on this unit
1       1     VID
2       1     PID
3       6     MAC
9       1     checksum     sum of bytes [10..19], truncated to 8 bits
10      10    ciphertext   TEA
```

Android may hand you the company id already split out of the payload. `BroadcastCodec.manufacturerPayloads` therefore tries:

- `ScanRecord.manufacturerSpecificData` with the 16-bit key prepended
- the value alone
- a walk of the raw AD structure for type `0xFF`

Then it slides a 20-byte window across whatever it got. A frame is accepted only if the checksum matches **and** a decrypt produces a plausible plaintext.

### Decrypt

```kotlin
if (cid == 0x16 || name looks LingYang)
    AiLinkPwdUtil.decryptLingYang(enc)
AiLinkBleCheckUtil.decryptBroadcast(cid, vid, pid, enc)
AiLinkPwdUtil.decryptLingYang(enc)   // fallback
```

CID `0x16` must take the LingYang entry. The generic TEA (`decryptBroadcast`) returns bytes that fail the status / weight / ADC sanity checks on this scale.

Both functions live in Elink's closed jar / `.so`. LocalScale does not reimplement TEA. It calls the same symbols the official app calls.

### 10-byte plaintext

```
[0]     sequence
[1]     status          0x00 / 0x01 / 0x02 / 0x03 / 0xFF
[2]     flags
          bit 0         0 = live weight, 1 = stable
          bits 2-1      decimals (0..3)
          bits 5-3      unit (0 kg, 1 jin, 4 st:lb, 6 lb)
          bits 7-6      temperature unit (parsers disagree; unused here)
[3..4]  weight          15-bit big-endian, bit 7 of [3] = negative
[5..6]  ADC             big-endian ohms. 0 or 0xFFFF = ignore
[7]     algorithm id
[8..9]  temperature*10  unused on the HB-411 path we ship
```

`weight_display = raw / 10^decimals`, then convert jin / lb back to kg. Frames with kg outside `5..250` or ADC outside `{0, 0xFFFF} ∪ [1, 1000]` are dropped. That filter is what stops random BLE noise from becoming a 3 kg "reading".

`AppViewModel.applyBroadcast` writes `PendingWeigh(weight, adc, algorithmId)` on every accepted frame. Save snapshots whatever is current, then clears the pending value and resets the session so a double tap cannot insert twice.

## Connect path (implemented, idle on this scale)

For a CID `0x000E` scale that advertises `FFE0`:

```mermaid
sequenceDiagram
  participant App
  participant FFE3 as FFE3 A6
  participant FFE2 as FFE2 A7
  participant MCU as Scale MCU

  App->>FFE3: notify on
  App->>FFE2: notify on
  App->>FFE3: A6 0x23 random 16-byte key
  FFE3->>App: A6 0x23 challenge
  App->>FFE3: A6 0x24 encrypt(challenge)
  FFE3->>App: A6 0x24 confirm
  App->>FFE3: time sync 0x37, version 0x0E, user list 0x2B
  MCU-->>FFE2: 0x01 live weight
  MCU-->>FFE2: 0x02 stable weight
  MCU-->>FFE2: 0x08 0x01 request user
  App->>FFE2: 0x08 0x02 mode/id/sex/age/height
  MCU-->>FFE2: 0x05 / 0x07 ADC
  MCU-->>FFE2: 0x09 fat parts (if MCU algorithm)
  MCU-->>FFE2: 0x0A done
```

A6 frame: `A6 | len | payload | sum | 6A`.  
A7 frame: `A7 | CID_hi | CID_lo | len | XOR(payload) | sum | 7A`.

Checksum is the sum of every byte between the header and the checksum, 8 bits.

A7 XOR is `AiLinkBleCheckUtil.mcuEncrypt(cid, payload, macString)`. Same function encrypts and decrypts. The MAC string is the reversed colon hex from the advertisement, not the Android device address.

Handshake crypto is `sendHandshakeFormat` / `bleEncrypt` in the same library. If the 8 second timer wins the race, a late `0x24` is ignored (`CompletableDeferred.complete` is the gate).

This path is why `app/libs/` and `jniLibs/` exist. The HB-411 never reaches Ready. The code stays so a connect-scale does not need a rewrite.

Manufacturer data on a connect-scale (after company id `0x496E`):

```
[0..1] CID LE
[2..3] VID
[4..5] PID
[6..11] MAC LE (reverse for display)
```

## Composition math

`JinghuaweiAlgorithm.calculate(weightKg, adc, sex, age, heightCm)` is a straight port of `AlgorithmSDK.m`. Valid ranges: weight `(0, 220]`, age `[0, 120]`, height `[1, 269]`, ADC `[1, 1000]`.

Each sub-formula clamps (fat 5-50 %, water 20-70 %, muscle 15-75 %, visceral 1-20, ...). BMI and fat % round half-up to one decimal. The rest truncate toward zero.

`ReadingReport.build` then attaches labels. Those labels are not the algorithm. Changing a cutoff never rewrites a stored percentage.

Derived masses are `weight * percent / 100`. Ideal weight is `22 * (height_m)^2`. Obesity index is `weight / ideal * 100`.

## Permissions

| Permission | Why |
|---|---|
| `BLUETOOTH_SCAN` + `neverForLocation` | Android 12+ scan |
| `BLUETOOTH_CONNECT` | Android 12+ (adapter name, connect path) |
| `ACCESS_FINE_LOCATION` | Android 8-11 BLE scan requirement only. Not requested on 12+. |
| `BLUETOOTH` / `BLUETOOTH_ADMIN` | `maxSdkVersion=30` |

No `INTERNET`. No accounts. Backup is off.

## Export

Settings offers two SAF `CreateDocument` calls. The returned `content://` URI does not end in `.json` or `.csv`, so the screen keeps a flag for which button was pressed. JSON is a versioned dump of profiles + measurements. CSV is one row per reading, ISO-ish timestamps, profile name in the first column.

## What we are not doing

- No Holtek (`algNum = 2`) binary. If a scale needs it, the official numbers will disagree.
- No 8-electrode / dual-frequency A7 maps.
- No Wi-Fi provision (CID `0x0011`).
- No upload, no account, no analytics.
- `research/` (cloned SDKs, jadx output) is gitignored and is not required to build.
