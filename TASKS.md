# PocketTEC task list

## Open
- [ ] **Before publishing:** choose a real app ID (e.g. `org.pockettec.app`). Google Play rejects `com.example.*`, and the ID can't change after publishing. Check the name on the stores.

## Later / nice to have
- Live plot colors follow list order, so they don't match the sky plot's constellation colors.
- The share dialogs use the default system dialog style, not the app's theme.
- Recordings from before the rename (`TECAPP_…` in Download) don't appear in "Share a recording"; share them from the Files app.

## Done
- El/Az plot modes; single-satellite picker.
- Per-row receiver location.
- Each recording saved as one full .csv in `Documents/PocketTEC/`; an "Access recordings" button opens the folder; sharing can remove the location from the copy sent.
- Compact format documented in the app and the README.
- Beta notice; privacy card. The manifest removes network permissions.
- Renamed to IonoWatch, then PocketTEC; contact by email (pockettec@protonmail.com) with recording sharing.
- CSV includes AGC and the raw GnssClock fields. Checked against GNSSLogger: every shared field is identical.
