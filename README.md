# PocketTEC (beta)

Android app for recording raw dual-frequency GNSS measurements and computing relative
Total Electron Content (TEC).

## Download

**[Download the latest APK](https://github.com/nina-ss/PocketTEC/releases)** (Android 12+), or see
**[nina-ss.github.io/PocketTEC](https://nina-ss.github.io/PocketTEC/)** for install steps and the
Google Play beta sign-up.

## Requirements

- Android 12 (API 31) or newer
- A phone with dual-frequency GNSS (L1 + L5) that supports raw measurements
- Precise location permission; recording works best outdoors with a clear sky view

## Usage

Press **Start recording**. Recording continues in a foreground service (with a notification)
while the screen is off. Press **Stop & export CSV**, or **Stop Recording** in the notification,
to save the recording to **Documents/PocketTEC** (see Output files).
If the app is killed mid-recording, the partial file is exported the next time you record.

## Output files

Each recording is saved to `Documents/PocketTEC/` as `POCKETTEC_<date>_<time>.csv` (includes the user's exact location).

## License

MIT. See [LICENSE](LICENSE).

## Privacy policy

Check out our privacy policy [here](https://nina-ss.github.io/PocketTEC/privacy.html).
