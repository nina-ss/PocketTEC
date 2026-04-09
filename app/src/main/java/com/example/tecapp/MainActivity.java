package com.example.tecapp;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.os.Build;
import android.os.Bundle;

import android.location.GnssMeasurementsEvent;
import android.location.GnssMeasurement;
import android.location.GnssStatus;
import android.location.LocationManager;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.app.Activity;
import android.widget.TextView;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.RequiresPermission;
import androidx.core.app.ActivityCompat;

import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Random;

//imports for making plot
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

//imports for writing data to output
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;

//imports for local time
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import androidx.appcompat.app.AppCompatActivity;
import android.os.Bundle;
import android.os.Handler;

import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet;

import android.graphics.drawable.GradientDrawable;

import android.content.ContentValues;
import android.os.Environment;
import android.provider.MediaStore;
import android.net.Uri;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int REQ_CODE = 1234;
    private static final String TAG = "MyActivityTag";
    private LocationManager locationManager;

    private LineChart chart;
    Map<String,double[]> cn0Data = new HashMap<>();

    int chartLength = 10;

    Map<String,recordEntry> unFilledEntries = new HashMap<>();
    private List<recordEntry> exportList = new ArrayList<>(); //list for CSV export

    boolean isRecording = false;

    static class recordEntry {
        String satellite = "??";
        String timestamp = "??";
        //f1 fields
        String f1_freqBand = "??";
        double f1_freq = -999;
        String f1_codeType = "??";
        double f1_carrierPhase = -999;
        double f1_pseudorangeRate = -999;
        double f1_cn0 = -999;
        double f1_basebandCn0 = -999;
        double f1_carrierPhaseUncertainty = -999;
        double f1_carrierPhaseState = -999;
        double f1_PseudorangeRateUncertainty = -999;
        double f1_IFB = -999;
        double f1_IFBUncertainty = -999;
        double f1_multipath = -999;
        double f1_satTime = -999;
        double f1_satTimeUncertainty = -999;
        double f1_satIFB = -999;
        double f1_satIFBUncertainty = -999;
        double f1_SNRdB = -999;
        double f1_state = -999;
        double f1_timeOffset = -999;

        //f2 fields
        String f2_freqBand = "??";
        double f2_freq = -999;
        String f2_codeType = "??";
        double f2_carrierPhase = -999;
        double f2_pseudorangeRate = -999;
        double f2_cn0 = -999;
        double f2_basebandCn0 = -999;
        double f2_carrierPhaseUncertainty = -999;
        double f2_carrierPhaseState = -999;
        double f2_PseudorangeRateUncertainty = -999;
        double f2_IFB = -999;
        double f2_IFBUncertainty = -999;
        double f2_multipath = -999;
        double f2_satTime = -999;
        double f2_satTimeUncertainty = -999;
        double f2_satIFB = -999;
        double f2_satIFBUncertainty = -999;
        double f2_SNRdB = -999;
        double f2_state = -999;
        double f2_timeOffset = -999;
        boolean F2_first;

        recordEntry(boolean isF2, String satellite, String timestamp, String freqBand, double freq, String codeType, double carrierPhase,
        double pseudorangeRate, double cn0, double basebandCn0, double carrierPhaseUncertainty,
        double carrierPhaseState, double PseudorangeRateUncertainty, double IFB, double IFBUncertainty,
        double multipath, double satTime, double satTimeUncertainty, double satIFB, double satIFBUncertainty,
        double SNRdB, double state, double timeOffset) {
            this.satellite = satellite;
            this.timestamp = timestamp;
            this.F2_first = isF2;
            if(isF2){
                this.f2_freqBand = freqBand;
                this.f2_freq = freq;
                this.f2_codeType = codeType;
                this.f2_carrierPhase = carrierPhase;
                this.f2_pseudorangeRate = pseudorangeRate;
                this.f2_cn0 = cn0;
                this.f2_basebandCn0 = basebandCn0;
                this.f2_carrierPhaseUncertainty = carrierPhaseUncertainty;
                this.f2_carrierPhaseState = carrierPhaseState;
                this.f2_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
                this.f2_IFB = IFB;
                this.f2_IFBUncertainty = IFBUncertainty;
                this.f2_multipath = multipath;
                this.f2_satTime = satTime;
                this.f2_satTimeUncertainty = satTimeUncertainty;
                this.f2_satIFB = satIFB;
                this.f2_satIFBUncertainty = satIFBUncertainty;
                this.f2_SNRdB = SNRdB;
                this.f2_state = state;
                this.f2_timeOffset = timeOffset;
            }
            else {

                this.f1_freqBand = freqBand;
                this.f1_freq = freq;
                this.f1_codeType = codeType;
                this.f1_carrierPhase = carrierPhase;
                this.f1_pseudorangeRate = pseudorangeRate;
                this.f1_cn0 = cn0;
                this.f1_basebandCn0 = basebandCn0;
                this.f1_carrierPhaseUncertainty = carrierPhaseUncertainty;
                this.f1_carrierPhaseState = carrierPhaseState;
                this.f1_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
                this.f1_IFB = IFB;
                this.f1_IFBUncertainty = IFBUncertainty;
                this.f1_multipath = multipath;
                this.f1_satTime = satTime;
                this.f1_satTimeUncertainty = satTimeUncertainty;
                this.f1_satIFB = satIFB;
                this.f1_satIFBUncertainty = satIFBUncertainty;
                this.f1_SNRdB = SNRdB;
                this.f1_state = state;
                this.f1_timeOffset = timeOffset;
            }
        }

        void addF2(String freqBand, double freq, String codeType, double carrierPhase,
       double pseudorangeRate, double cn0, double basebandCn0, double carrierPhaseUncertainty,
       double carrierPhaseState, double PseudorangeRateUncertainty, double IFB, double IFBUncertainty,
       double multipath, double satTime, double satTimeUncertainty, double satIFB, double satIFBUncertainty,
       double SNRdB, double state, double timeOffset){
            if(!this.F2_first){
                this.f2_freqBand = freqBand;
                this.f2_freq = freq;
                this.f2_codeType = codeType;
                this.f2_carrierPhase = carrierPhase;
                this.f2_pseudorangeRate = pseudorangeRate;
                this.f2_cn0 = cn0;
                this.f2_basebandCn0 = basebandCn0;
                this.f2_carrierPhaseUncertainty = carrierPhaseUncertainty;
                this.f2_carrierPhaseState = carrierPhaseState;
                this.f2_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
                this.f2_IFB = IFB;
                this.f2_IFBUncertainty = IFBUncertainty;
                this.f2_multipath = multipath;
                this.f2_satTime = satTime;
                this.f2_satTimeUncertainty = satTimeUncertainty;
                this.f2_satIFB = satIFB;
                this.f2_satIFBUncertainty = satIFBUncertainty;
                this.f2_SNRdB = SNRdB;
                this.f2_state = state;
                this.f2_timeOffset = timeOffset;
            }
            else {
                this.f1_freqBand = freqBand;
                this.f1_freq = freq;
                this.f1_codeType = codeType;
                this.f1_carrierPhase = carrierPhase;
                this.f1_pseudorangeRate = pseudorangeRate;
                this.f1_cn0 = cn0;
                this.f1_basebandCn0 = basebandCn0;
                this.f1_carrierPhaseUncertainty = carrierPhaseUncertainty;
                this.f1_carrierPhaseState = carrierPhaseState;
                this.f1_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
                this.f1_IFB = IFB;
                this.f1_IFBUncertainty = IFBUncertainty;
                this.f1_multipath = multipath;
                this.f1_satTime = satTime;
                this.f1_satTimeUncertainty = satTimeUncertainty;
                this.f1_satIFB = satIFB;
                this.f1_satIFBUncertainty = satIFBUncertainty;
                this.f1_SNRdB = SNRdB;
                this.f1_state = state;
                this.f1_timeOffset = timeOffset;
            }

        }

    }

    @RequiresPermission(Manifest.permission.ACCESS_FINE_LOCATION)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        TextView disp_cn0 = findViewById(R.id.disp_cn0);

        chart = findViewById(R.id.lineChart);
        setupChart();

        plotData(cn0Data);

        Button exportButton = findViewById(R.id.btn_export_csv);
        exportButton.setOnClickListener(v -> {
            GradientDrawable buttonBackground = (GradientDrawable) exportButton.getBackground();
            isRecording = !isRecording;
            if(isRecording){
                buttonBackground.setColor(Color.parseColor("#560582"));
                exportButton.setText("Export to CSV");
                exportButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.end_record_resized,0,0,0);
            }
            else{
                //exportCsv();
                saveCsvToDownloads(exportList);
                exportList = new ArrayList<>();
                buttonBackground.setColor(Color.parseColor("#825681"));
                exportButton.setText("START RECORD");
                exportButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.start_record_resized,0,0,0);
            }


        });

        // Request runtime permission if not granted
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_CODE);
            return;
        }
        // Display CN0
        // Register GNSS measurement callback
        locationManager.registerGnssMeasurementsCallback(new GnssMeasurementsEvent.Callback() {
            @Override
            public void onGnssMeasurementsReceived(@NonNull GnssMeasurementsEvent eventArgs) {

                //left shift so graph changes with time
                for (double[] value : cn0Data.values()) {
                    for(int i = 0; i < value.length - 1; i ++) {
                        value[i] =value[i+1];
                    }
                    value[chartLength - 1] = Double.NaN;
                }
                //initializations before Data gathering
                Map<String, Integer> incompleteSatellitePairs = new HashMap<>();
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault());
                String cn0_str = "";
                double freqTol = 1E+7;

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
                    String timeStamp = "";

                    LocalTime currentTime = LocalTime.now();;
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

                        cn0Rounded = String.format("%.3f",cn0);
                    }

                    int constelNum = measurement.getConstellationType();
                    int Svid = measurement.getSvid();

                    String freqBand = "??";

                    char[] constellations = {'?','G','S','R','J','C','E','I'};

                    String satellite = String.format(constellations[constelNum] + "%02d", Svid);

                    // Labeling frequency bands based on frequencies, removing unneeded satellites
                    boolean keepSatellite = true;
                    boolean isF2 = false;
                    if(constelNum == 2 || constelNum == 3 || constelNum == 7){
                        keepSatellite = false;
                    }
                    else if (constelNum == 1){ //GPS frequency labels
                        if(approx(freq, 1.58E+09,freqTol)){
                            freqBand = "L1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "L5";
                            isF2 = true;
                        }
                    }
                    else if(constelNum == 4){ //QZSS frequency labels
                        if(approx(freq, 1.58E+09,freqTol)){
                            freqBand = "L1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "L5";
                            isF2 = true;
                        }
                    }
                    else if(constelNum == 5){ //BeiDou frequency labels
                        if(approx(freq, 1.56E+09,freqTol)){
                            freqBand = "B1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "B2a";
                            isF2 = true;
                        }
                    }
                    else if(constelNum == 6){ //Galileo frequency labels
                        if(approx(freq, 1.58E+09,freqTol)){
                            freqBand = "E1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "E5a";
                            isF2 = true;
                        }
                    }
                    
                    // printing data to screen for debugging
                    cn0_str += satellite + ": " +
                            cn0Rounded + " dB-Hz" +
                            " Freqeuncy: " + freq +
                            " FreqBand: " + freqBand +
                            " Pseudorange: " + String.format("%.3f",dopplerShift) +
                            " DRM: " + String.format("%.3f",carrierPhase) +
                            " DRMU: " + String.format("%.3f",deltaRangeMetersUncertainty) +
                            " LocalTime: " + timeStamp +
                            "\n";
                    disp_cn0.setText("Real-Time Data Preview: \n" + cn0_str);

                    // Initialize new satellites to null
                    if(!cn0Data.containsKey(satellite) && keepSatellite){ // Removes R S and I types
                        double[] newData = new double[chartLength];
                        Arrays.fill(newData, Double.NaN);
                        cn0Data.put(satellite, newData);
                    }

                    Objects.requireNonNull(cn0Data.get(satellite))[chartLength - 1] = cn0;
                    /*
                    try {
                        Objects.requireNonNull(cn0Data.get(satellite))[chartLength - 1] = cn0;
                    } catch (NullPointerException e) {
                        // suppress or log minimally
                        System.out.println("requireNonNull Problem");
                    }
                    */



                    //Created Record Entries for output csv file
                    if(unFilledEntries.containsKey(satellite)){
                        recordEntry entry = unFilledEntries.get(satellite);
                        if(entry != null && timeStamp.equals(entry.timestamp)){
                            // add all F2 values to entry
                            entry.addF2(freqBand, freq, codeType, carrierPhase, dopplerShift, cn0, basebandCn0, deltaRangeMetersUncertainty,
                            deltaRangeState, pseudorangeRateUncertainty, IFB, IFB_Uncertainty, multipath, satTime, satTimeUncertainty, satIFB,
                            satIFB_Uncertainty, SNR_dB, state, timeOffset);
                        }

                        if(isRecording) {
                            exportList.add(entry); // add to export list
                        }
                        unFilledEntries.remove(satellite); // removes satellite from "unfilled entries" once 2nd occurance has been sensed
                    }
                    else{
                        unFilledEntries.put(satellite,
                                new recordEntry(isF2, satellite, timeStamp, freqBand, freq, codeType, carrierPhase, dopplerShift, cn0, basebandCn0, deltaRangeMetersUncertainty,
                                        deltaRangeState, pseudorangeRateUncertainty, IFB, IFB_Uncertainty, multipath, satTime, satTimeUncertainty, satIFB,
                                        satIFB_Uncertainty, SNR_dB, state, timeOffset)
                        );
                    }


                    //plotData(cn0Data);
                }
                // exportList.add(new recordEntry("END OF FOR", null, "", 0, 0));
                incompleteSatellitePairs.clear();
            }
        });
    }

    private boolean approx(double val, double target, double tol){
        return (Math.abs(val - target)) <= tol;
    }
    private void setupChart() {
        chart.getDescription().setEnabled(false);
        chart.setTouchEnabled(true);
        chart.setDragEnabled(true);
        chart.setScaleEnabled(true);
        chart.setDrawGridBackground(false);
        chart.setPinchZoom(true);
        chart.setBackgroundColor(android.graphics.Color.WHITE);

        LineData data = new LineData();
        chart.setData(data);

        Legend legend = chart.getLegend();
        legend.setForm(Legend.LegendForm.LINE);

        XAxis xAxis = chart.getXAxis();
        xAxis.setDrawGridLines(false);
        xAxis.setAvoidFirstLastClipping(true);
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawGridLines(true);

        chart.getAxisRight().setEnabled(false);
    }

    float xValue = 0f;
    private void plotData(Map<String, double[]> dataMap) {
        LineData lineData = new LineData();
        int[] colors = { Color.RED, Color.BLUE, Color.GREEN, Color.MAGENTA, Color.CYAN };

        int colorIndex = 0;
        for (Map.Entry<String, double[]> entry : dataMap.entrySet()) {
            String label = entry.getKey();
            double[] yValues = entry.getValue();

            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < yValues.length; i++) {
                entries.add(new Entry(i, (float) yValues[i]));
                xValue += 1f;
            }

            LineDataSet dataSet = new LineDataSet(entries, label);
            dataSet.setLineWidth(2f);
            dataSet.setDrawCircles(false);
            dataSet.setDrawValues(false);
            dataSet.setColor(colors[colorIndex % colors.length]);
            dataSet.setAxisDependency(YAxis.AxisDependency.LEFT);

            lineData.addDataSet(dataSet);
            colorIndex++;
        }

        chart.setData(lineData);
        chart.invalidate(); // refresh chart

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

    private void writeCSV(Context context, List<String[]> data, String fileName, boolean appendMode) {
        File file = new File(context.getFilesDir(), fileName);

        try (FileWriter fw = new FileWriter(file);
             BufferedWriter bw = new BufferedWriter(fw)) {

            for (String[] row : data) {
                bw.write(String.join(",", row));
                bw.newLine();
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }








    private void exportCsv() {
        if (exportList.isEmpty()) {
            Toast.makeText(this, "No data to export yet", Toast.LENGTH_SHORT).show();
            return;
        }

        // Use app-specific external storage: no extra permission needed
        //File dir = getExternalFilesDir(null);

        File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (downloadsDir == null) {
            Toast.makeText(this, "Cannot access storage", Toast.LENGTH_SHORT).show();
            return;
        }

        // Unique file name
        String dateAndTime = new SimpleDateFormat("yyyy:MM:dd:HH:mm:ss", Locale.getDefault())
                .format(new Date());

        File file = new File(downloadsDir, "TEC_APP_" + dateAndTime + ".csv");

        try (FileOutputStream fos = new FileOutputStream(file);
             OutputStreamWriter writer = new OutputStreamWriter(fos)) {

            // Header
            writer.write("satellite,timestamp," +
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
                    "f2_SNRdB,f2_state,f2_timeOffset" +
                    "\n");

            // Rows
            for (recordEntry r : exportList) {
                writer.write(r.satellite + "," + r.timestamp
                        + "," + r.f1_freqBand + "," + r.f1_freq + "," + r.f1_codeType  + "," + r.f1_carrierPhase  + "," + r.f1_pseudorangeRate
                        + "," + r.f1_cn0  + "," + r.f1_basebandCn0  + "," + r.f1_carrierPhaseUncertainty
                        + "," + r.f1_carrierPhaseState  + "," + r.f1_PseudorangeRateUncertainty
                        + "," + r.f1_IFB  + "," + r.f1_IFBUncertainty  + "," + r.f1_multipath  + "," + r.f1_satTime
                        + "," + r.f1_satTimeUncertainty  + "," + r.f1_satIFB  + "," + r.f1_satIFBUncertainty
                        + "," + r.f1_SNRdB  + "," + r.f1_state  + "," + r.f1_timeOffset
                        + "," + r. f2_freqBand + "," + r.f2_freq + "," + r. f2_codeType  + "," + r. f2_carrierPhase  + "," + r. f2_pseudorangeRate
                        + "," + r. f2_cn0  + "," + r. f2_basebandCn0  + "," + r. f2_carrierPhaseUncertainty
                        + "," + r. f2_carrierPhaseState  + "," + r. f2_PseudorangeRateUncertainty
                        + "," + r. f2_IFB  + "," + r. f2_IFBUncertainty  + "," + r. f2_multipath  + "," + r. f2_satTime
                        + "," + r. f2_satTimeUncertainty  + "," + r. f2_satIFB  + "," + r. f2_satIFBUncertainty
                        + "," + r. f2_SNRdB  + "," + r. f2_state  + "," + r. f2_timeOffset
                        + "\n");
            }

            writer.flush();

            Toast.makeText(this,
                    "CSV saved:\n" + file.getAbsolutePath(),
                    Toast.LENGTH_LONG).show();

        } catch (IOException e) {
            Log.e(TAG, "Error writing CSV", e);
            Toast.makeText(this, "Error writing file", Toast.LENGTH_SHORT).show();
        }
    }

    public void saveCsvToDownloads(List<recordEntry> exportList) {
        String dateAndTime = new SimpleDateFormat("yyyy:MM:dd:HH:mm:ss", Locale.getDefault())
                .format(new Date());

        String fileName = "TEC_APP_" + dateAndTime;

        String csvData = "satellite,timestamp," +
                "f1_freqBand,f1_freq,f1_codeType,f1_carrierPhase,f1_pseudorangeRate," +
                "f1_cn0,f1_basebandCn0,f1_carrierPhaseUncertainty," +
                "f1_carrierPhaseState,f1_PseudorangeRateUncertainty," +
                "f1_IFB,f1_IFBUncertainty,f1_multipath,f1_satTime," +
                "f1_satTimeUncertainty,f1_satIFB,f1_satIFBUncertainty," +
                "f1_SNRdB,f1_state,f1_timeOffset," +
                "f2_freqBand,f2_freq,f2_codeType,f2_carrierPhase,f2_pseudorangeRate," +
                "f2_cn0,f2_basebandCn0,f2_carrierPhaseUncertainty," +
                "f2_carrierPhaseState,f2_PseudorangeRateUncertainty," +
                "f2_IFB,f2_IFBUncertainty,f2_multipath,f2_satTime," +
                "f2_satTimeUncertainty,f2_satIFB,f2_satIFBUncertainty," +
                "f2_SNRdB,f2_state,f2_timeOffset" +
                "\n";

        for (recordEntry r : exportList) {
            csvData += r.satellite + "," + r.timestamp
                    + "," + r.f1_freqBand + "," + r.f1_freq + "," + r.f1_codeType  + "," + r.f1_carrierPhase  + "," + r.f1_pseudorangeRate
                    + "," + r.f1_cn0  + "," + r.f1_basebandCn0  + "," + r.f1_carrierPhaseUncertainty
                    + "," + r.f1_carrierPhaseState  + "," + r.f1_PseudorangeRateUncertainty
                    + "," + r.f1_IFB  + "," + r.f1_IFBUncertainty  + "," + r.f1_multipath  + "," + r.f1_satTime
                    + "," + r.f1_satTimeUncertainty  + "," + r.f1_satIFB  + "," + r.f1_satIFBUncertainty
                    + "," + r.f1_SNRdB  + "," + r.f1_state  + "," + r.f1_timeOffset
                    + "," + r. f2_freqBand + "," + r.f2_freq + "," + r. f2_codeType  + "," + r. f2_carrierPhase  + "," + r. f2_pseudorangeRate
                    + "," + r. f2_cn0  + "," + r. f2_basebandCn0  + "," + r. f2_carrierPhaseUncertainty
                    + "," + r. f2_carrierPhaseState  + "," + r. f2_PseudorangeRateUncertainty
                    + "," + r. f2_IFB  + "," + r. f2_IFBUncertainty  + "," + r. f2_multipath  + "," + r. f2_satTime
                    + "," + r. f2_satTimeUncertainty  + "," + r. f2_satIFB  + "," + r. f2_satIFBUncertainty
                    + "," + r. f2_SNRdB  + "," + r. f2_state  + "," + r. f2_timeOffset
                    + "\n";
        }

        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
        values.put(MediaStore.Downloads.MIME_TYPE, "text/csv");
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);

        Uri uri = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        }

        if (uri != null) {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                out.write(csvData.getBytes());

                Toast.makeText(this,
                        "CSV saved in downloads\n",
                        Toast.LENGTH_LONG).show();

            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

}

