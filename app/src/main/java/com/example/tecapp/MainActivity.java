package com.example.tecapp;

import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.util.Log;
import android.os.Build;
import android.os.Bundle;

import android.os.PowerManager;
import android.provider.Settings;
import android.net.Uri;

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
import androidx.core.content.ContextCompat;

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
    Map<String, double[]> cn0Data = new HashMap<>();

    int chartLength = 10;

    Map<String, recordEntry> unFilledEntries = new HashMap<>();
    boolean isRecording = false;
    String fileName;

    private BroadcastReceiver gnssReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // This fires whenever the service sends new data
            // You can update the chart or TextView here in the future
        }
    };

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

        // Toggle Button Actions

        Button exportButton = findViewById(R.id.btn_export_csv);
        exportButton.setOnClickListener(v -> {
            GradientDrawable buttonBackground = (GradientDrawable) exportButton.getBackground();
            isRecording = !isRecording;
            if (isRecording) {

                buttonBackground.setColor(Color.parseColor("#560582"));
                exportButton.setText("End Recording and Export CSV");
                exportButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.end_record_resized, 0, 0, 0);

                String dateAndTime = new SimpleDateFormat("yyyy:MM:dd:HH:mm:ss", Locale.getDefault())
                        .format(new Date());
                fileName = "TECAPP_" + dateAndTime + ".csv";

                // Start the foreground service instead of writing directly
                Intent intent = new Intent(this, GnssRecordingService.class);
                intent.setAction(GnssRecordingService.ACTION_START);
                intent.putExtra(GnssRecordingService.EXTRA_FILENAME, fileName);
                ContextCompat.startForegroundService(this, intent);

            } else {

                // Stop the foreground service — it handles the CSV export internally
                Intent intent = new Intent(this, GnssRecordingService.class);
                intent.setAction(GnssRecordingService.ACTION_STOP);
                startService(intent);

                buttonBackground.setColor(Color.parseColor("#825681"));
                exportButton.setText("START RECORD");
                exportButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.start_record_resized, 0, 0, 0);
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

    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(gnssReceiver, new IntentFilter(GnssRecordingService.ACTION_DATA),
                    RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(gnssReceiver, new IntentFilter(GnssRecordingService.ACTION_DATA));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(gnssReceiver);
    }

    private boolean approx(double val, double target, double tol) {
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
        int[] colors = {Color.RED, Color.BLUE, Color.GREEN, Color.MAGENTA, Color.CYAN};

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
}

