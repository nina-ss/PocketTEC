# IonoWatch task list

## Open
- [ ] **Encryption key (Nina):** `pip install cryptography`, then `python3 tools/ionowatch_crypto.py keygen`. Back up the private key and its passphrase, then rebuild. Until then, "Share a recording" skips the encryption question.
- [ ] **Before publishing:** choose a real app ID (e.g. `org.ionowatch.app`). Google Play rejects `com.example.*`, and the ID can't change after publishing. Check the name on the stores.

## Later / nice to have
- Live plot colors follow list order, so they don't match the sky plot's constellation colors.
- The share dialogs use the default system dialog style, not the app's theme.
- Recordings from before the rename (`TECAPP_…` in Download) don't appear in "Share a recording"; share them from the Files app.

## Done
- El/Az plot modes; single-satellite picker.
- Per-row receiver location.
- Full, coarse (0.1°, ~11 km) and no-location exports as .csv and .csv.gz, in `Documents/IonoWatch/<recording>/`.
- Compact format documented in the app and the README.
- Beta notice; privacy card. The manifest removes network permissions.
- Renamed to IonoWatch; contact by email (ionowatch@protonmail.com) with recording sharing and optional encryption.
- CSV includes AGC and the raw GnssClock fields. Checked against GNSSLogger: every shared field is identical.
