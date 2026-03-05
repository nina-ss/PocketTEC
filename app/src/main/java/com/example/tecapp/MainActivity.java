package com.example.tecapp;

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
public class MainActivity extends Activity {
    private static final int REQ_CODE = 1234;
    private static final String TAG = "MyActivityTag";
    private LocationManager locationManager;

    private LineChart chart;
    Map<String,double[]> cn0Data = new HashMap<>();

    int chartLength = 10;

    private final List<recordEntry> exportList = new ArrayList<>(); //list for CSV export

    static class recordEntry {
        String satellite;
        String timestamp;
        String freqBand;
        double freq;

        double cn0;

        recordEntry(String satellite, String timestamp, String freqBand, double freq, double cn0) {
            this.satellite = satellite;
            this.timestamp = timestamp;
            this.freqBand = freqBand;
            this.freq = freq;
            this.cn0 = cn0;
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
        exportButton.setOnClickListener(v -> exportCsv());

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
                //Map<String, Integer> map = new HashMap<>();
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault());
                String cn0_str = "";
                for (GnssMeasurement measurement : eventArgs.getMeasurements()) {
                    double cn0 = 0;
                    double freq = 0;
                    double pseudorangeRate = 0;
                    double deltaRangeMeters = 0;
                    double deltaRangeMetersUncertainty = 0;
                    LocalTime currentTime = LocalTime.now();;
                    String cn0Rounded = "";
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        cn0 = measurement.getBasebandCn0DbHz();
                        freq = measurement.getCarrierFrequencyHz();
                        pseudorangeRate = measurement.getPseudorangeRateMetersPerSecond();
                        deltaRangeMeters = measurement.getAccumulatedDeltaRangeMeters();
                        deltaRangeMetersUncertainty = measurement.getAccumulatedDeltaRangeUncertaintyMeters();

                         currentTime = LocalTime.now();

                        cn0Rounded = String.format("%.3f",cn0);
                    }
                    int constelNum = measurement.getConstellationType();
                    int Svid = measurement.getSvid();

                    double freqTol = 1E+7;

                    String freqBand = "??";

                    char[] constellations = {'?','G','S','R','J','C','E','I'};

                    String satellite = String.format(constellations[constelNum] + "%02d", Svid);

                    boolean keepSatellite = true;
                    if(constelNum == 2 || constelNum == 3 || constelNum == 7){
                        keepSatellite = false;
                    }
                    else if (constelNum == 1){ //GPS frequency labels
                        if(approx(freq, 1.58E+09,freqTol)){
                            freqBand = "L1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "L5";
                        }
                    }
                    else if(constelNum == 5){ //QZSS frequency labels
                        if(approx(freq, 1.58E+09,freqTol)){
                            freqBand = "L1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "L5";
                        }
                    }
                    else if(constelNum == 6){ //BeiDou frequency labels
                        if(approx(freq, 1.56E+09,freqTol)){
                            freqBand = "B1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "B2a";
                        }
                    }
                    else if(constelNum == 7){ //Galileo frequency labels
                        if(approx(freq, 1.58E+09,freqTol)){
                            freqBand = "E1";
                        }
                        else if(approx(freq, 1.18E+09,freqTol)){
                            freqBand = "E5a";
                        }
                    }


                    // printing data to screen for debugging
                    cn0_str += satellite + ": " +
                            cn0Rounded + " dB-Hz" +
                            " Freqeuncy: " + freq +
                            " FreqBand: " + freqBand +
                            " Pseudorange: " + String.format("%.3f",pseudorangeRate) +
                            " DRM: " + String.format("%.3f",deltaRangeMeters) +
                            " DRMU: " + String.format("%.3f",deltaRangeMetersUncertainty) +
                            " LocalTime: " + currentTime.format(formatter) +
                            "\n";
                    disp_cn0.setText(cn0_str);


                    if(!cn0Data.containsKey(satellite) && keepSatellite){ // Removes R S and I types
                        double[] newData = new double[chartLength];
                        Arrays.fill(newData, Double.NaN);
                        cn0Data.put(satellite, newData);
                    }

                    Objects.requireNonNull(cn0Data.get(satellite))[chartLength - 1] = cn0;
                    System.out.println(satellite);

                    long now = System.currentTimeMillis(); // timestamp in ms
                    exportList.add(new recordEntry(satellite, currentTime.format(formatter), freqBand, freq, cn0)); //store this measurement for CSV export


                    plotData(cn0Data);
                }
                exportList.add(new recordEntry("END OF FOR", null, "", 0, 0));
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
    private void exportCsv() {
        if (exportList.isEmpty()) {
            Toast.makeText(this, "No data to export yet", Toast.LENGTH_SHORT).show();
            return;
        }

        // Use app-specific external storage: no extra permission needed
        File dir = getExternalFilesDir(null);
        if (dir == null) {
            Toast.makeText(this, "Cannot access storage", Toast.LENGTH_SHORT).show();
            return;
        }

        // Unique file name
        File file = new File(dir, "TEC_Info_" + System.currentTimeMillis() + ".csv");

        try (FileOutputStream fos = new FileOutputStream(file);
             OutputStreamWriter writer = new OutputStreamWriter(fos)) {

            // Header
            writer.write("timestamp_ms,satellite,cn0_db_hz\n");

            // Rows
            for (recordEntry r : exportList) {
                writer.write(r.satellite + "," + r.timestamp + "," + r.freqBand + "," + r.freq + "," + r.cn0 + "\n");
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

}