package com.example.tecapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPOutputStream;

/**
 * "Share a recording": pick one of this app's recordings, choose whether to keep the location,
 * and hand a gzipped copy to Android's share sheet with the team's email address pre-filled.
 * The copy is made in the app's private cache (see {@link ShareProvider}), so a no-location
 * version is never saved with the recordings. The app itself sends nothing.
 */
final class RecordingSharer {

    private static final String TAG = "RecordingSharer";
    private static final String NO_LOCATION_SUFFIX = "_nolocation";

    /** A saved recording (a CSV in Documents/IonoWatch). */
    static final class Recording {
        final Uri uri;
        final String baseName; // e.g. IONOWATCH_2026-11-28_11-36-51

        Recording(Uri uri, String baseName) {
            this.uri = uri;
            this.baseName = baseName;
        }

        /** "2026-11-28 11:36:51" from the file name. */
        String label() {
            String s = baseName.substring(GnssRecordingService.FILE_PREFIX.length());
            int split = s.indexOf('_');
            return split < 0 ? s : s.substring(0, split) + " " + s.substring(split + 1).replace('-', ':');
        }
    }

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
                .setItems(labels, (d, which) -> pickLocation(activity, recordings.get(which)))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void pickLocation(Activity activity, Recording r) {
        String[] options = {
                activity.getString(R.string.share_with_location),
                activity.getString(R.string.share_without_location)};
        new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.share_pick_location, r.label()))
                .setItems(options, (d, which) -> prepareThenShare(activity, r, which == 1))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Writes the gzipped share copy to the cache off the UI thread, then shares it. */
    private static void prepareThenShare(Activity activity, Recording r, boolean dropLocation) {
        new Thread(() -> {
            File dir = ShareProvider.dir(activity);
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
                f.delete();
            File out = new File(dir, r.baseName + (dropLocation ? NO_LOCATION_SUFFIX : "") + ".csv.gz");
            try (InputStream in = activity.getContentResolver().openInputStream(r.uri);
                 OutputStream gz = new GZIPOutputStream(new FileOutputStream(out), 64 * 1024)) {
                if (in == null) throw new IOException("could not open " + r.uri);
                if (dropLocation) {
                    Writer w = new BufferedWriter(new OutputStreamWriter(gz, StandardCharsets.UTF_8), 64 * 1024);
                    LocationFilter.write(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)), w);
                    w.flush();
                } else {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) gz.write(buf, 0, n);
                }
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "Could not prepare " + out.getName(), e);
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                activity.runOnUiThread(() ->
                        Toast.makeText(activity, R.string.share_failed, Toast.LENGTH_LONG).show());
                return;
            }
            activity.runOnUiThread(() -> share(activity, out));
        }, "PrepareShare").start();
    }

    private static void share(Activity activity, File file) {
        Uri uri = ShareProvider.uriFor(activity, file);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("application/gzip")
                .putExtra(Intent.EXTRA_STREAM, uri)
                // Same message as "Email us", plus a line naming the attachment.
                .putExtra(Intent.EXTRA_EMAIL, new String[]{ContactEmail.address(activity)})
                .putExtra(Intent.EXTRA_SUBJECT, ContactEmail.subject(activity))
                .putExtra(Intent.EXTRA_TEXT, ContactEmail.body(activity, file.getName()))
                .putExtra(Intent.EXTRA_TITLE, file.getName())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        // ClipData lets the share sheet itself read the file's name and size for its preview.
        send.setClipData(ClipData.newUri(activity.getContentResolver(), file.getName(), uri));
        try {
            activity.startActivity(Intent.createChooser(send, activity.getString(R.string.share_chooser)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, R.string.help_cant_open, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * This app's recordings in Documents/IonoWatch, newest first. Android only lists files the app
     * created itself (no storage permission needed), so recordings from before a reinstall don't
     * appear; they can still be shared from the Files app.
     */
    static List<Recording> list(Activity activity) {
        List<Recording> recordings = new ArrayList<>();
        String[] projection = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME};
        String selection = MediaStore.MediaColumns.RELATIVE_PATH + " = ? AND "
                + MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
        String[] args = {GnssRecordingService.EXPORT_DIR, GnssRecordingService.FILE_PREFIX + "%.csv"};
        try (Cursor c = activity.getContentResolver().query(GnssRecordingService.COLLECTION,
                projection, selection, args, MediaStore.MediaColumns.DISPLAY_NAME + " DESC")) {
            if (c == null) return recordings;
            while (c.moveToNext()) {
                String base = c.getString(1).substring(0, c.getString(1).length() - ".csv".length());
                recordings.add(new Recording(
                        ContentUris.withAppendedId(GnssRecordingService.COLLECTION, c.getLong(0)), base));
            }
        }
        return recordings;
    }
}
