package com.example.tecapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "Share a recording": pick one of this app's exported recordings, choose how much location it
 * keeps, optionally encrypt it for the IonoWatch team, and hand the compact file to Android's
 * share sheet with the team's email address pre-filled. The app itself sends nothing.
 */
final class RecordingSharer {

    private static final String TAG = "RecordingSharer";

    /** A file in MediaStore. */
    static final class StoredFile {
        final Uri uri;
        final String name;

        StoredFile(Uri uri, String name) {
            this.uri = uri;
            this.name = name;
        }
    }

    /** One recording, with the compact (.csv.gz) file of each variant that exists. */
    static final class Recording {
        final String baseName; // e.g. IONOWATCH_2026-11-28_11-36-51
        String relativePath;   // e.g. Documents/IonoWatch/IONOWATCH_2026-11-28_11-36-51/
        final Map<RecordingExporter.Variant, StoredFile> files = new EnumMap<>(RecordingExporter.Variant.class);

        Recording(String baseName) {
            this.baseName = baseName;
        }

        /** "2026-11-28 11:36:51" from the file name. */
        String label() {
            String s = baseName.startsWith(GnssRecordingService.FILE_PREFIX)
                    ? baseName.substring(GnssRecordingService.FILE_PREFIX.length()) : baseName;
            int split = s.indexOf('_');
            return split < 0 ? s : s.substring(0, split) + " " + s.substring(split + 1).replace('-', ':');
        }
    }

    private static final RecordingExporter.Variant[] VARIANT_ORDER = {
            RecordingExporter.Variant.COARSE, RecordingExporter.Variant.NO_LOCATION, RecordingExporter.Variant.FULL};

    private RecordingSharer() {}

    static void start(Activity activity) {
        List<Recording> recordings = list(activity);
        if (recordings.isEmpty()) {
            new AlertDialog.Builder(activity)
                    .setMessage(R.string.share_no_recordings)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }
        String[] labels = new String[recordings.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = recordings.get(i).label();
        new AlertDialog.Builder(activity)
                .setTitle(R.string.share_pick_recording)
                .setItems(labels, (d, which) -> pickVariant(activity, recordings.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void pickVariant(Activity activity, Recording r) {
        String[] options = {
                activity.getString(R.string.share_coarse_location),
                activity.getString(R.string.share_without_location),
                activity.getString(R.string.share_with_location)};
        new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.share_pick_variant, r.label()))
                .setItems(options, (d, which) -> {
                    StoredFile file = r.files.get(VARIANT_ORDER[which]);
                    if (file == null) {
                        Toast.makeText(activity, R.string.share_missing_variant, Toast.LENGTH_LONG).show();
                    } else {
                        pickEncryption(activity, r, file);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void pickEncryption(Activity activity, Recording r, StoredFile file) {
        PublicKey key = teamPublicKey(activity);
        if (key == null) {
            // No team key built into this version: share as is.
            share(activity, r, file, false);
            return;
        }
        String[] options = {
                activity.getString(R.string.share_encrypt),
                activity.getString(R.string.share_dont_encrypt)};
        new AlertDialog.Builder(activity)
                .setTitle(R.string.share_encrypt_title)
                .setItems(options, (d, which) -> {
                    if (which == 0) encryptThenShare(activity, r, file, key);
                    else share(activity, r, file, false);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Saves an encrypted copy next to the recording, then shares it. Runs off the UI thread. */
    private static void encryptThenShare(Activity activity, Recording r, StoredFile file, PublicKey key) {
        ContentResolver resolver = activity.getContentResolver();
        new Thread(() -> {
            String name = file.name + RecordingEncryptor.EXTENSION;
            Uri out = null;
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, r.relativePath);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                out = resolver.insert(GnssRecordingService.COLLECTION, values);
                if (out == null) throw new IOException("MediaStore insert failed");
                try (InputStream in = resolver.openInputStream(file.uri);
                     OutputStream os = resolver.openOutputStream(out)) {
                    if (in == null || os == null) throw new IOException("could not open streams");
                    RecordingEncryptor.encrypt(key, file.name, in, os);
                }
                values.clear();
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(out, values, null, null);
                StoredFile encrypted = new StoredFile(out, name);
                activity.runOnUiThread(() -> share(activity, r, encrypted, true));
            } catch (IOException | GeneralSecurityException | RuntimeException e) {
                Log.e(TAG, "Encryption failed", e);
                if (out != null) resolver.delete(out, null, null);
                activity.runOnUiThread(() ->
                        Toast.makeText(activity, R.string.share_encrypt_failed, Toast.LENGTH_LONG).show());
            }
        }, "EncryptRecording").start();
    }

    private static void share(Activity activity, Recording r, StoredFile file, boolean encrypted) {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType(encrypted ? "application/octet-stream" : "application/gzip")
                .putExtra(Intent.EXTRA_STREAM, file.uri)
                // Same message as "Email us", plus a line naming the attachment.
                .putExtra(Intent.EXTRA_EMAIL, new String[]{ContactEmail.address(activity)})
                .putExtra(Intent.EXTRA_SUBJECT, ContactEmail.subject(activity))
                .putExtra(Intent.EXTRA_TEXT, ContactEmail.body(activity, file.name))
                .putExtra(Intent.EXTRA_TITLE, file.name)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // ClipData lets the share sheet itself read the file's name and size for its preview.
        send.setClipData(ClipData.newUri(activity.getContentResolver(), file.name, file.uri));
        try {
            activity.startActivity(Intent.createChooser(send, activity.getString(R.string.share_chooser)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.help_cant_open, Toast.LENGTH_SHORT).show();
        }
    }

    /** The team's public key built into the app, or null if this build has none. */
    static PublicKey teamPublicKey(Activity activity) {
        try (InputStream in = activity.getResources().openRawResource(R.raw.ionowatch_public_key)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            return RecordingEncryptor.parsePublicKey(buf.toString(StandardCharsets.US_ASCII.name()));
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * This app's compact exports in Documents/IonoWatch, newest first. Android only lists files the
     * app created itself (no storage permission needed), so recordings from before a reinstall
     * don't appear; they can still be shared from the Files app.
     */
    static List<Recording> list(Activity activity) {
        Map<String, Recording> byBase = new LinkedHashMap<>();
        String[] projection = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH};
        String selection = MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ? AND "
                + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
        String[] args = {GnssRecordingService.EXPORT_DIR + "%", GnssRecordingService.FILE_PREFIX + "%.csv.gz"};
        try (Cursor c = activity.getContentResolver().query(GnssRecordingService.COLLECTION,
                projection, selection, args, MediaStore.MediaColumns.DISPLAY_NAME + " DESC")) {
            if (c == null) return new ArrayList<>();
            while (c.moveToNext()) {
                String name = c.getString(1);
                Uri uri = ContentUris.withAppendedId(GnssRecordingService.COLLECTION, c.getLong(0));
                String stem = name.substring(0, name.length() - ".csv.gz".length());
                RecordingExporter.Variant variant = RecordingExporter.Variant.ofStem(stem);
                String base = stem.substring(0, stem.length() - variant.suffix.length());
                Recording r = byBase.computeIfAbsent(base, Recording::new);
                r.relativePath = c.getString(2);
                r.files.put(variant, new StoredFile(uri, name));
            }
        }
        return new ArrayList<>(byBase.values());
    }
}
