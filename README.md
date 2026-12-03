# PocketTEC

Android app for recording raw dual-frequency GNSS measurements and computing relative
Total Electron Content (TEC). Formerly "IonoWatch" and "TECapp"; written by Maxwell and YoAn. Contact: pockettec@protonmail.com.

## Requirements

- Android 12 (API 31) or newer
- A phone with dual-frequency GNSS (L1 + L5) that supports raw measurements
- Precise location permission; recording works best outdoors with a clear sky view

## Usage

Press **Start recording**. Recording continues in a foreground service (with a notification)
while the screen is off. Press **Stop & export CSV**, or **Stop Recording** in the notification,
to save the recording to **Documents/PocketTEC** (see Output files).
If the app is killed mid-recording, the partial file is exported the next time you record.

While the app is open or recording, it asks the GNSS chip for continuous ("full") tracking so
carrier phase stays locked between epochs; Android drops the request when the app closes. The
**Force full GNSS measurements** developer option isn't needed.

## Output files

Each recording is saved to `Documents/PocketTEC/` as `POCKETTEC_<date>_<time>.csv`, with every column including the exact receiver location.

"Share a recording" (Contact us) sends a gzip-compressed copy (`….csv.gz`, ~4–5× smaller), made in
the app's cache only for sharing. If the user removes their location, the copy is
`…_nolocation.csv.gz`: it drops `latitude`, `longitude`, `altitude` and `locationAccuracy`, plus the
raw measurements that allow the position to be recomputed: `f*_satTime` and `f*_satTimeUncertainty`
(full pseudoranges, a few meters), and `f*_dopplerShift`, `f*_PseudorangeRateUncertainty`,
`f*_carrierPhase` and `f*_carrierPhaseUncertainty` (Doppler and carrier-phase positioning, roughly
tens of meters to a few km). `azimuth`/`elevation` are rounded to whole degrees. `TEC`, `prTEC`,
C/N0 and tracking state are kept. Whole-degree azimuth/elevation and the set of visible satellites
still constrain the location to a region (tens to hundreds of km).

Both `.csv` and `.csv.gz` open directly in pandas (compression is inferred from the extension):

```python
import pandas as pd

df = pd.read_csv("POCKETTEC_2026-11-28_13-12-33.csv", parse_dates=["timestamp"])
df[df.satellite == "G05"].plot(x="timestamp", y="TEC")
```

For `.csv.gz` elsewhere: `gunzip file.csv.gz` on the command line, `f = gunzip("file.csv.gz"); T = readtable(f{1});`
in MATLAB, `read.csv(gzfile("file.csv.gz"))` in R.

## CSV format

One row per satellite per receiver epoch (≈1 Hz). Only GPS, QZSS, Galileo and BeiDou are recorded.

| Column | Meaning |
| --- | --- |
| `satellite` | RINEX-style id, e.g. `G05`, `E12`, `C30`, `J02` |
| `timestamp` | Epoch time in **UTC**, `yyyy-MM-dd HH:mm:ss.SSS`, from the GNSS receiver clock |
| `TEC` | Relative TEC in TECU (see below); empty if not computable |
| `f1_*` | Signal on L1 / E1 / B1I / B1C |
| `f2_*` | Signal on L5 / E5a / B2a |
| `gpsTimeNanos` | Epoch as GPS time in ns since 1980-01-06 (empty before the receiver has GPS time) |
| `azimuth`, `elevation` | Satellite direction in degrees (0° az = north, clockwise; 90° el = zenith), from the phone's GNSS chip using broadcast orbits. Approximate; empty until the phone has a fix and orbit data |
| `prTEC` | Pseudorange (code) TEC in TECU (see below); empty unless both bands have a fully decoded satellite time |
| `latitude`, `longitude` | Receiver position in degrees (WGS 84) from the phone's latest GPS fix, on every row; empty before the first fix. Not in `_nolocation` copies |
| `altitude` | Receiver height in m above the WGS 84 ellipsoid (not mean sea level). Not in `_nolocation` copies |
| `locationAccuracy` | Estimated horizontal accuracy of the fix in m (68 %). Not in `_nolocation` copies |

Per-signal fields: `freqBand, freq, codeType, carrierPhase` (cycles), `dopplerShift`
(pseudorange rate, m/s), `cn0, basebandCn0` (dB-Hz), `carrierPhaseUncertainty` (m),
`carrierPhaseState` (ADR state bits), `PseudorangeRateUncertainty, IFB, IFBUncertainty,
multipath, satTime, satTimeUncertainty, satIFB, satIFBUncertainty, SNRdB, state, timeOffset`,
and `agcDb` (automatic gain control level, dB).

Receiver clock (Android `GnssClock`, unchanged, repeated on every row of the epoch), after
`locationAccuracy`: `clockTimeNanos, clockTimeUncertaintyNanos, clockFullBiasNanos, clockBiasNanos,
clockBiasUncertaintyNanos, clockDriftNanosPerSecond, clockDriftUncertaintyNanosPerSecond,
clockLeapSecond, clockDiscontinuityCount, clockElapsedRealtimeNanos,
clockElapsedRealtimeUncertaintyNanos, isbReferenceConstellation, isbReferenceCarrierFrequencyHz,
isbReferenceCodeType, isFullTracking`. A change in `clockDiscontinuityCount` breaks every
carrier-phase arc.
Values that are unavailable are written as empty fields (pandas, MATLAB and Excel read them as missing). A missing band is all empty.

### Timestamps

Both signals of a satellite come from the same measurement event and share that event's epoch,
so f1 and f2 always have identical timestamps, and consecutive epochs never collapse into the
same second. Use `gpsTimeNanos` when you need full precision.

### TEC

`TEC = (ADR_f1 − ADR_f2) · f1²·f2² / (40.3 · (f1² − f2²)) / 1e16`

This is the geometry-free carrier-phase combination. The integer phase ambiguity is not resolved,
so the value is **relative**: only changes within an unbroken lock are meaningful. TEC is only
computed when both signals have valid carrier phase with no reset or cycle slip.

### Pseudorange TEC

`prTEC = (P_f2 − P_f1) · f1²·f2² / (40.3 · (f1² − f2²)) / 1e16`, with
`P_f2 − P_f1 = c · ((timeOffset_f2 − timeOffset_f1) − (satTime_f2 − satTime_f1))` (the shared
receiver time cancels). It is absolute but noisy, and includes the satellite and receiver
inter-signal biases, which are not corrected. It is only computed when both signals have a full
satellite time (`STATE_TOW_DECODED` or `STATE_TOW_KNOWN`, and not `STATE_MSEC_AMBIGUOUS`), and is
left empty if it is implausibly large (|prTEC| > 1000 TECU).

## Building

```sh
./gradlew assembleDebug      # build
./gradlew testDebugUnitTest  # unit tests (TEC math, time conversion, band pairing)
```
