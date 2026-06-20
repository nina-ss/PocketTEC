package com.example.tecapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.location.GnssMeasurement;
import android.location.GnssMeasurementsEvent;
import android.location.LocationManager;
import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public class GnssRecordingService extends Service {

    public static final String ACTION_START    = "ACTION_START";
    public static final String ACTION_STOP     = "ACTION_STOP";
    public static final String ACTION_DATA     = "com.example.tecapp.GNSS_DATA";
    public static final String EXTRA_FILENAME  = "EXTRA_FILENAME";

    private static final String CHANNEL_ID = "gnss_recording_channel";
    private static final int    NOTIF_ID   = 1;
    private static final String TAG        = "GnssRecordingService";

    private LocationManager locationManager;
    private GnssMeasurementsEvent.Callback gnssCallback;

    private Map<String, double[]> cn0Data         = new HashMap<>();
    private Map<String, recordEntry> unFilledEntries = new HashMap<>();
    private int chartLength = 10;
    private String fileName;

    // -------------------------------------------------------------------------
    // Service lifecycle
    // -------------------------------------------------------------------------

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;

        if (ACTION_START.equals(intent.getAction())) {
            fileName = intent.getStringExtra(EXTRA_FILENAME);
            createNotificationChannel();
            startForeground(NOTIF_ID, buildNotification("Recording GNSS data…"));
            createFileInInternalStorage(fileName);
            appendToFileInInternalStorage(fileName, null, true); // write CSV header
            startGnss();

        } else if (ACTION_STOP.equals(intent.getAction())) {
            stopGnss();
            moveCSVToDownloads(this, fileName);
            stopForeground(true);
            stopSelf();
        }

        return START_NOT_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // -------------------------------------------------------------------------
    // GNSS registration
    // -------------------------------------------------------------------------

    private void startGnss() {
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            Log.e(TAG, "Location permission not granted — cannot start GNSS");
            return;
        }

        //TextView disp_cn0 = findViewById(R.id.disp_cn0);

        gnssCallback = new GnssMeasurementsEvent.Callback() {
            @Override
            public void onGnssMeasurementsReceived(@NonNull GnssMeasurementsEvent eventArgs) {

                // Left-shift all cn0 arrays so the chart scrolls with time
                for (double[] value : cn0Data.values()) {
                    for (int i = 0; i < value.length - 1; i++) {
                        value[i] = value[i + 1];
                    }
                    value[chartLength - 1] = Double.NaN;
                }
                //initializations before Data gathering
                Map<String, Integer> incompleteSatellitePairs = new HashMap<>();
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault());
                String cn0_str = "";
                double freqTol = 1E+7;

                // loop runs each time a measurement is received

                for (GnssMeasurement measurement : eventArgs.getMeasurements()) {
                    // initialize all data that we care about
                    double freq = 0;
                    String codeType = "";
                    double carrierPhase = 0;
                    double dopplerShift = 0;
                    double cn0 = 0;
                    double basebandCn0 = 0;
                    double deltaRangeMetersUncertainty = 0;
                    double deltaRangeState = 0;
                    double pseudorangeRateUncertainty = 0;
                    double IFB = 0;
                    double IFB_Uncertainty = 0;
                    double multipath = 0;
                    double satTime = 0;
                    double satTimeUncertainty = 0;
                    double satIFB = 0;
                    double satIFB_Uncertainty = 0;
                    double SNR_dB = 0;
                    double state = 0;
                    double timeOffset = 0;

                    double TEC = 0;
                    String timeStamp = "";

                    LocalTime currentTime = LocalTime.now();

                    // get GNSS measurements
                    String cn0Rounded = "";
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        freq = measurement.getCarrierFrequencyHz();
                        codeType = measurement.getCodeType();
                        carrierPhase = measurement.getAccumulatedDeltaRangeMeters() * freq / 3e8; //carrierPhase (in radians) is equal to deltaRangeMeters * freq / speed_of_light
                        dopplerShift = measurement.getPseudorangeRateMetersPerSecond();
                        cn0 = measurement.getCn0DbHz();
                        basebandCn0 = measurement.getBasebandCn0DbHz();
                        deltaRangeMetersUncertainty = measurement.getAccumulatedDeltaRangeUncertaintyMeters();
                        deltaRangeState = measurement.getAccumulatedDeltaRangeState();
                        pseudorangeRateUncertainty = measurement.getPseudorangeRateUncertaintyMetersPerSecond();
                        IFB = measurement.getFullInterSignalBiasNanos();
                        IFB_Uncertainty = measurement.getFullInterSignalBiasUncertaintyNanos();
                        multipath = measurement.getMultipathIndicator();
                        satTime = measurement.getReceivedSvTimeNanos();
                        satTimeUncertainty = measurement.getReceivedSvTimeUncertaintyNanos();
                        satIFB = measurement.getSatelliteInterSignalBiasNanos();
                        satIFB_Uncertainty = measurement.getSatelliteInterSignalBiasUncertaintyNanos();
                        SNR_dB = measurement.getSnrInDb();
                        state = measurement.getState();
                        timeOffset = measurement.getTimeOffsetNanos();


                        currentTime = LocalTime.now();

                        timeStamp = currentTime.format(formatter);

                        cn0Rounded = String.format("%.3f", cn0);

                    }

                    int constelNum = measurement.getConstellationType();
                    int Svid = measurement.getSvid();

                    String freqBand = "??";

                    char[] constellations = {'?', 'G', 'S', 'R', 'J', 'C', 'E', 'I'};

                    String satellite = String.format(constellations[constelNum] + "%02d", Svid);

                    // Labeling frequency bands based on frequencies, removing unneeded satellites
                    boolean keepSatellite = true;
                    boolean isF2 = false;
                    if (constelNum == 2 || constelNum == 3 || constelNum == 7) {
                        keepSatellite = false;
                    } else if (constelNum == 1) { //GPS frequency labels
                        if (approx(freq, 1.58E+09, freqTol)) {
                            freqBand = "L1";
                        } else if (approx(freq, 1.18E+09, freqTol)) {
                            freqBand = "L5";
                            isF2 = true;
                        }
                    } else if (constelNum == 4) { //QZSS frequency labels
                        if (approx(freq, 1.58E+09, freqTol)) {
                            freqBand = "L1";
                        } else if (approx(freq, 1.18E+09, freqTol)) {
                            freqBand = "L5";
                            isF2 = true;
                        }
                    } else if (constelNum == 5) { //BeiDou frequency labels
                        if (approx(freq, 1.56E+09, freqTol)) {
                            freqBand = "B1";
                        } else if (approx(freq, 1.18E+09, freqTol)) {
                            freqBand = "B2a";
                            isF2 = true;
                        }
                    } else if (constelNum == 6) { //Galileo frequency labels
                        if (approx(freq, 1.58E+09, freqTol)) {
                            freqBand = "E1";
                        } else if (approx(freq, 1.18E+09, freqTol)) {
                            freqBand = "E5a";
                            isF2 = true;
                        }
                    }

                    // printing data to screen for debugging
                    cn0_str += satellite + ": " +
                            cn0Rounded + " dB-Hz" +
                            " Freqeuncy: " + freq +
                            " FreqBand: " + freqBand +
                            " Pseudorange: " + String.format("%.3f", dopplerShift) +
                            " DRM: " + String.format("%.3f", carrierPhase) +
                            " DRMU: " + String.format("%.3f", deltaRangeMetersUncertainty) +
                            " LocalTime: " + timeStamp +
                            "\n";



                    //disp_cn0.setText("Real-Time Data Preview: \n" + cn0_str);

                    // Initialize new satellites to null
                    if (keepSatellite) {
                        if (!cn0Data.containsKey(satellite)) { // Removes R S and I types
                            double[] newData = new double[chartLength];
                            Arrays.fill(newData, Double.NaN);
                            cn0Data.put(satellite, newData);
                        }

                        Objects.requireNonNull(cn0Data.get(satellite))[chartLength - 1] = cn0;
                    }

                    //Created Record Entries for output csv file
                    if (unFilledEntries.containsKey(satellite)) {
                        recordEntry entry = unFilledEntries.get(satellite);
                        if (entry != null && timeStamp.equals(entry.timestamp)) {
                            // add all F2 values to entry
                            entry.addF2(freqBand, freq, codeType, carrierPhase, dopplerShift, cn0, basebandCn0, deltaRangeMetersUncertainty,
                                    deltaRangeState, pseudorangeRateUncertainty, IFB, IFB_Uncertainty, multipath, satTime, satTimeUncertainty, satIFB,
                                    satIFB_Uncertainty, SNR_dB, state, timeOffset);
                            entry.calcTEC();
                        }

                        //appendToFileInInternalStorage(fileName, entry,false);
                        appendToFileInInternalStorage(fileName, entry, false);
                        unFilledEntries.remove(satellite); // removes satellite from "unfilled entries" once 2nd occurance has been sensed
                    } else {
                        unFilledEntries.put(satellite,
                                new recordEntry(isF2, satellite, timeStamp, freqBand, freq, codeType, carrierPhase, dopplerShift, cn0, basebandCn0, deltaRangeMetersUncertainty,
                                        deltaRangeState, pseudorangeRateUncertainty, IFB, IFB_Uncertainty, multipath, satTime, satTimeUncertainty, satIFB,
                                        satIFB_Uncertainty, SNR_dB, state, timeOffset)
                        );
                    }

                    // ---------- broadcast so MainActivity can update UI ----------
                    Intent broadcast = new Intent(ACTION_DATA);
                    broadcast.putExtra("satellite",  satellite);
                    broadcast.putExtra("cn0",        cn0);
                    broadcast.putExtra("freq",       freq);
                    broadcast.putExtra("freqBand",   freqBand);
                    broadcast.putExtra("cn0Rounded", cn0Rounded);
                    broadcast.putExtra("timeStamp",  timeStamp);
                    sendBroadcast(broadcast);
                }
            }
        };

        locationManager.registerGnssMeasurementsCallback(
                gnssCallback, new Handler(Looper.getMainLooper()));
    }

    private void stopGnss() {
        if (locationManager != null && gnssCallback != null) {
            locationManager.unregisterGnssMeasurementsCallback(gnssCallback);
        }
    }

    // -------------------------------------------------------------------------
    // Helpers (copied from MainActivity)
    // -------------------------------------------------------------------------

    private boolean approx(double val, double target, double tol) {
        return Math.abs(val - target) <= tol;
    }

    private void createFileInInternalStorage(String fileName) {
        File file = new File(getFilesDir(), fileName);
        try {
            if (file.createNewFile()) {
                Log.d(TAG, "File created: " + file.getAbsolutePath());
            } else {
                Log.d(TAG, "File already exists: " + file.getAbsolutePath());
            }
        } catch (IOException e) {
            Log.e(TAG, "Error creating file", e);
        }
    }

    private void appendToFileInInternalStorage(String fileName, recordEntry r, boolean appendTitle) {
        File file = new File(getFilesDir(), fileName);
        if (!file.exists()) {
            Log.e(TAG, "File does not exist: " + fileName);
            return;
        }
        try (FileWriter fw = new FileWriter(file, true);
             BufferedWriter bw = new BufferedWriter(fw)) {

            if (appendTitle) {
                bw.write("satellite,timestamp,TEC," +
                        "f1_freqBand,f1_freq,f1_codeType,f1_carrierPhase,f1_dopplerShift," +
                        "f1_cn0,f1_basebandCn0,f1_carrierPhaseUncertainty," +
                        "f1_carrierPhaseState,f1_PseudorangeRateUncertainty," +
                        "f1_IFB,f1_IFBUncertainty,f1_multipath,f1_satTime," +
                        "f1_satTimeUncertainty,f1_satIFB,f1_satIFBUncertainty," +
                        "f1_SNRdB,f1_state,f1_timeOffset," +
                        "f2_freqBand,f2_freq,f2_codeType,f2_carrierPhase,f2_dopplerShift," +
                        "f2_cn0,f2_basebandCn0,f2_carrierPhaseUncertainty," +
                        "f2_carrierPhaseState,f2_PseudorangeRateUncertainty," +
                        "f2_IFB,f2_IFBUncertainty,f2_multipath,f2_satTime," +
                        "f2_satTimeUncertainty,f2_satIFB,f2_satIFBUncertainty," +
                        "f2_SNRdB,f2_state,f2_timeOffset\n");
            } else {
                if (r == null) return;
                bw.write(r.satellite + "," + r.timestamp + "," + r.TEC
                        + "," + r.f1_freqBand + "," + r.f1_freq + "," + r.f1_codeType + "," + r.f1_carrierPhase + "," + r.f1_pseudorangeRate
                        + "," + r.f1_cn0 + "," + r.f1_basebandCn0 + "," + r.f1_carrierPhaseUncertainty
                        + "," + r.f1_carrierPhaseState + "," + r.f1_PseudorangeRateUncertainty
                        + "," + r.f1_IFB + "," + r.f1_IFBUncertainty + "," + r.f1_multipath + "," + r.f1_satTime
                        + "," + r.f1_satTimeUncertainty + "," + r.f1_satIFB + "," + r.f1_satIFBUncertainty
                        + "," + r.f1_SNRdB + "," + r.f1_state + "," + r.f1_timeOffset
                        + "," + r.f2_freqBand + "," + r.f2_freq + "," + r.f2_codeType + "," + r.f2_carrierPhase + "," + r.f2_pseudorangeRate
                        + "," + r.f2_cn0 + "," + r.f2_basebandCn0 + "," + r.f2_carrierPhaseUncertainty
                        + "," + r.f2_carrierPhaseState + "," + r.f2_PseudorangeRateUncertainty
                        + "," + r.f2_IFB + "," + r.f2_IFBUncertainty + "," + r.f2_multipath + "," + r.f2_satTime
                        + "," + r.f2_satTimeUncertainty + "," + r.f2_satIFB + "," + r.f2_satIFBUncertainty
                        + "," + r.f2_SNRdB + "," + r.f2_state + "," + r.f2_timeOffset + "\n");
            }
        } catch (IOException e) {
            Log.e(TAG, "Error appending to file", e);
        }
    }

    private void moveCSVToDownloads(Context context, String fileName) {
        File sourceFile = new File(context.getFilesDir(), fileName);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // API 29+ - use MediaStore
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            values.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
            values.put(MediaStore.Downloads.IS_PENDING, 1);

            ContentResolver resolver = context.getContentResolver();
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);

            try (InputStream in = new FileInputStream(sourceFile);
                 OutputStream out = resolver.openOutputStream(uri)) {

                byte[] buffer = new byte[1024];
                int length;
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                }

                values.clear();
                values.put(MediaStore.Downloads.IS_PENDING, 0);
                resolver.update(uri, values, null, null);

                sourceFile.delete();

                Toast.makeText(this,
                        "CSV saved:\n" + sourceFile.getAbsolutePath(),
                        Toast.LENGTH_LONG).show();

            } catch (IOException e) {
                e.printStackTrace();
            }

        } else {
            // API 26-28 - write directly to Downloads folder
            File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File destFile = new File(downloadsDir, fileName);

            try (InputStream in = new FileInputStream(sourceFile);
                 OutputStream out = new FileOutputStream(destFile)) {

                byte[] buffer = new byte[1024];
                int length;
                while ((length = in.read(buffer)) > 0) {
                    out.write(buffer, 0, length);
                }

                sourceFile.delete();

            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    // -------------------------------------------------------------------------
    // Notification
    // -------------------------------------------------------------------------

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "GNSS Recording", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        Intent stopIntent = new Intent(this, GnssRecordingService.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(
                this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("TEC App")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .addAction(0, "Stop Recording", stopPi)
                .setOngoing(true)
                .build();
    }
}