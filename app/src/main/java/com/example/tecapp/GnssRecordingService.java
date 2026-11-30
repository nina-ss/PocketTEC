package com.example.tecapp;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.GnssMeasurementRequest;
import android.location.GnssMeasurementsEvent;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.zip.GZIPOutputStream;

/**
 * Foreground service that records GNSS measurements to a CSV file and, when recording stops,
 * exports it to Documents/IonoWatch in three versions (full, coarse location, no location),
 * each as plain and gzipped CSV. GNSS callbacks and file I/O run on a background thread.
 */
public class GnssRecordingService extends Service {

    public static final String ACTION_START = "com.example.tecapp.action.START";
    public static final String ACTION_STOP = "com.example.tecapp.action.STOP";
    /** Sent when recording starts or stops. */
    public static final String ACTION_STATE = "com.example.tecapp.RECORDING_STATE";

    public static final String EXTRA_RECORDING = "recording";

    private static final String CHANNEL_ID = "gnss_recording_channel";
    private static final int NOTIF_ID = 1;
    private static final String TAG = "GnssRecordingService";
    static final String FILE_PREFIX = "IONOWATCH_";
    /**
     * Exported recordings go to Documents/IonoWatch/<recording name>/. (Not Downloads: the Files
     * app's Downloads screen hides the IonoWatch level and shows one tab per recording folder.)
     */
    static final String EXPORT_DIR = Environment.DIRECTORY_DOCUMENTS + "/IonoWatch/";
    /** MediaStore collection for any file type in shared storage (Documents isn't a media folder). */
    static final Uri COLLECTION = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    private static final DateTimeFormatter FILE_NAME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.US);

    private static volatile boolean recording = false;

    /** Whether a recording is in progress. Lets the UI restore its state after being recreated. */
    public static boolean isRecording() {
        return recording;
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private LocationManager locationManager;
    private HandlerThread workerThread;
    private Handler worker;
    private File tempFile;
    // Used on the worker thread only, once recording has started.
    private BufferedWriter writer;
    /** Latest satellite azimuth/elevation by id. Worker thread only. */
    private Map<String, SatPosition> satPositions = Collections.emptyMap();
    /** Latest GPS fix, written on every row. Worker thread only. */
    private Location latestFix;

    private final GnssStatus.Callback statusCallback = new GnssStatus.Callback() {
        @Override
        public void onSatelliteStatusChanged(GnssStatus status) {
            satPositions = SatPosition.fromStatus(status);
        }
    };

    /**
     * 1 Hz GPS fixes: written on every row, and requesting them keeps the GNSS engine navigating
     * (continuous tracking, and satellite status for azimuth/elevation).
     */
    private final LocationListener fixListener = location -> latestFix = location;

    private final GnssMeasurementsEvent.Callback gnssCallback = new GnssMeasurementsEvent.Callback() {
        @Override
        public void onGnssMeasurementsReceived(GnssMeasurementsEvent event) {
            handleEvent(event);
        }
    };

    // -------------------------------------------------------------------------
    // Service lifecycle
    // -------------------------------------------------------------------------

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_START.equals(action)) {
            startRecording();
        } else if (ACTION_STOP.equals(action)) {
            stopRecording();
        } else if (!recording) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        if (recording) {
            // Destroyed without an explicit stop: save what we have.
            recording = false;
            unregisterGnss();
            workerThread.quitSafely();
            try {
                workerThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            closeWriter();
            exportRecording(tempFile);
            broadcastState();
        }
        super.onDestroy();
    }

    // -------------------------------------------------------------------------
    // Start / stop
    // -------------------------------------------------------------------------

    private void startRecording() {
        if (recording) {
            promoteToForeground(); // satisfy the startForegroundService() contract; nothing else to do
            return;
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Location permission not granted; cannot record");
            stopSelf();
            return;
        }
        if (!promoteToForeground()) {
            stopSelf();
            return;
        }

        String fileName = FILE_PREFIX + LocalDateTime.now().format(FILE_NAME_FORMAT) + ".csv";
        tempFile = new File(getFilesDir(), fileName);
        try {
            writer = new BufferedWriter(new FileWriter(tempFile));
            writer.write(RecordEntry.csvHeader());
            writer.write('\n');
        } catch (IOException e) {
            Log.e(TAG, "Could not create " + tempFile, e);
            closeWriter();
            toast(getString(R.string.error_create_file));
            stopForegroundAndSelf();
            return;
        }

        workerThread = new HandlerThread("GnssRecording");
        workerThread.start();
        worker = new Handler(workerThread.getLooper());
        satPositions = Collections.emptyMap();
        latestFix = null;

        locationManager = getSystemService(LocationManager.class);
        Executor workerExecutor = worker::post;
        boolean registered;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Ask the chipset not to duty-cycle, so carrier phase isn't reset between epochs.
            GnssMeasurementRequest request = new GnssMeasurementRequest.Builder()
                    .setFullTracking(true)
                    .build();
            registered = locationManager.registerGnssMeasurementsCallback(request, workerExecutor, gnssCallback);
        } else {
            registered = locationManager.registerGnssMeasurementsCallback(gnssCallback, worker);
        }
        if (!registered) {
            Log.e(TAG, "registerGnssMeasurementsCallback failed");
            closeWriter();
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
            workerThread.quitSafely();
            toast(getString(R.string.error_gnss_unsupported));
            stopForegroundAndSelf();
            return;
        }

        locationManager.registerGnssStatusCallback(workerExecutor, statusCallback);
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f,
                fixListener, workerThread.getLooper());

        recording = true;
        broadcastState();
        worker.post(this::recoverOrphanedRecordings);
    }

    private void stopRecording() {
        if (!recording) {
            stopForegroundAndSelf();
            return;
        }
        recording = false;
        unregisterGnss();
        broadcastState();

        File file = tempFile;
        // Queued after any epochs already posted, so every received epoch is written before closing.
        worker.post(() -> {
            closeWriter();
            boolean ok = exportRecording(file);
            mainHandler.post(() -> {
                Toast.makeText(this,
                        ok ? getString(R.string.export_ok, file.getName()) : getString(R.string.export_failed),
                        Toast.LENGTH_LONG).show();
                stopForegroundAndSelf();
            });
        });
        workerThread.quitSafely();
    }

    private void unregisterGnss() {
        locationManager.unregisterGnssMeasurementsCallback(gnssCallback);
        locationManager.unregisterGnssStatusCallback(statusCallback);
        locationManager.removeUpdates(fixListener);
    }

    private boolean promoteToForeground() {
        createNotificationChannel();
        try {
            startForeground(NOTIF_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Could not start foreground service", e);
            return false;
        }
    }

    private void stopForegroundAndSelf() {
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    // -------------------------------------------------------------------------
    // Measurement handling (worker thread)
    // -------------------------------------------------------------------------

    private void handleEvent(GnssMeasurementsEvent event) {
        if (writer == null) return;

        GnssEpoch epoch = GnssEpoch.from(event);
        StringBuilder rows = new StringBuilder();
        for (RecordEntry entry : epoch.entries) {
            SatPosition position = satPositions.get(entry.satellite);
            if (position != null) entry.setPosition(position);
            Location fix = latestFix;
            if (fix != null) {
                entry.setReceiverLocation(fix.getLatitude(), fix.getLongitude(),
                        fix.hasAltitude() ? fix.getAltitude() : RecordEntry.MISSING,
                        fix.hasAccuracy() ? fix.getAccuracy() : RecordEntry.MISSING);
            }
            rows.append(entry.toCsvRow()).append('\n');
        }
        try {
            writer.write(rows.toString());
            writer.flush(); // ~1 Hz; limits data loss if the process dies
        } catch (IOException e) {
            Log.e(TAG, "Error writing CSV", e);
        }
    }

    private void closeWriter() {
        if (writer == null) return;
        try {
            writer.close();
        } catch (IOException e) {
            Log.e(TAG, "Error closing CSV", e);
        }
        writer = null;
    }

    // -------------------------------------------------------------------------
    // Export
    // -------------------------------------------------------------------------

    /**
     * Exports a recording to Documents/IonoWatch/<name>/ as six files (full, coarse location and
     * no location, each plain and gzipped) and deletes the internal copy. All or nothing: on
     * failure, every partial file is removed and the internal copy is kept for a retry.
     */
    private boolean exportRecording(File file) {
        String base = file.getName().replaceFirst("\\.csv$", "");
        String folder = EXPORT_DIR + base + "/";

        ContentResolver resolver = getContentResolver();
        List<Uri> uris = new ArrayList<>();
        List<Writer> opened = new ArrayList<>();
        Map<RecordingExporter.Variant, List<Writer>> outputs = new LinkedHashMap<>();
        try {
            for (RecordingExporter.Variant variant : RecordingExporter.Variant.values()) {
                List<Writer> writers = new ArrayList<>();
                for (boolean gz : new boolean[]{false, true}) {
                    String name = base + variant.suffix + (gz ? ".csv.gz" : ".csv");
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    values.put(MediaStore.MediaColumns.MIME_TYPE, gz ? "application/gzip" : "text/csv");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri uri = resolver.insert(COLLECTION, values);
                    if (uri == null) throw new IOException("MediaStore insert failed for " + name);
                    uris.add(uri);
                    OutputStream out = resolver.openOutputStream(uri);
                    if (out == null) throw new IOException("openOutputStream returned null for " + name);
                    if (gz) out = new GZIPOutputStream(out, 64 * 1024);
                    Writer w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8), 64 * 1024);
                    opened.add(w);
                    writers.add(w);
                }
                outputs.put(variant, writers);
            }
            try (BufferedReader in = new BufferedReader(new FileReader(file))) {
                RecordingExporter.export(in, outputs);
            }
            for (Writer w : opened) w.close();
            opened.clear();
        } catch (IOException e) {
            Log.e(TAG, "Export failed for " + file.getName(), e);
            for (Writer w : opened) {
                try { w.close(); } catch (IOException ignored) { }
            }
            for (Uri uri : uris) resolver.delete(uri, null, null);
            return false;
        }
        for (Uri uri : uris) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(uri, values, null, null);
        }
        if (!file.delete()) Log.w(TAG, "Could not delete " + file);
        return true;
    }

    /** Exports recordings left in internal storage by an earlier session that was killed. */
    private void recoverOrphanedRecordings() {
        File[] files = getFilesDir().listFiles((dir, name) ->
                name.startsWith(FILE_PREFIX) && name.endsWith(".csv"));
        if (files == null) return;
        int recovered = 0;
        for (File f : files) {
            if (f.equals(tempFile)) continue;
            if (exportRecording(f)) recovered++;
        }
        if (recovered > 0) toast(getResources().getQuantityString(R.plurals.recovered_recordings, recovered, recovered));
    }

    // -------------------------------------------------------------------------
    // Notification / UI helpers
    // -------------------------------------------------------------------------

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        PendingIntent stopPi = PendingIntent.getService(this, 0,
                new Intent(this, GnssRecordingService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent openPi = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.notif_recording))
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentIntent(openPi)
                .addAction(new Notification.Action.Builder(null, getString(R.string.notif_stop), stopPi).build())
                .setOngoing(true)
                .build();
    }

    private void broadcastState() {
        sendBroadcast(new Intent(ACTION_STATE)
                .setPackage(getPackageName())
                .putExtra(EXTRA_RECORDING, recording));
    }

    private void toast(String message) {
        mainHandler.post(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }
}
