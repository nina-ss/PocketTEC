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




    @RequiresPermission(Manifest.permission.ACCESS_FINE_LOCATION)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        TextView disp_cn0 = findViewById(R.id.disp_cn0);

        chart = findViewById(R.id.lineChart);
        setupChart();

        //cn0Data.put("Sensor A", new double[]{10, 15, 13, 20, 25, 30});
        //cn0Data.put("Sensor B", new double[]{5, 7, 9, 12, 10, 8});
        //cn0Data.put("Sensor C", new double[]{2, 4, 6, 8, 10, 12});

        plotData(cn0Data);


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
                //left shift

                for (double[] value : cn0Data.values()) {
                    for(int i = 0; i < value.length - 1; i ++) {
                        value[i] =value[i+1];
                    }
                    value[chartLength - 1] = Double.NaN;
                }


                String cn0_str = "";
                for (GnssMeasurement measurement : eventArgs.getMeasurements()) {
                    double cn0 = 0;
                    String cn0Rounded = "";
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        cn0 = measurement.getBasebandCn0DbHz();
                        cn0Rounded = String.format("%.3f",cn0);
                    }
                    int constelNum = measurement.getConstellationType();
                    int Svid = measurement.getSvid();

                    char[] constellations = {'?','G','S','R','J','C','E','I'};

                    String satellite = String.format(constellations[constelNum] + "%02d", Svid);

                    cn0_str += satellite + ": " + cn0Rounded + " dB-Hz" + "\n";
                    disp_cn0.setText(cn0_str);


                    if(!cn0Data.containsKey(satellite)){
                        double[] newData = new double[chartLength];
                        Arrays.fill(newData, Double.NaN);
                        cn0Data.put(satellite, newData);

                    }

                    Objects.requireNonNull(cn0Data.get(satellite))[chartLength - 1] = cn0;
                    System.out.println(satellite);

                }
                plotData(cn0Data);



            }
        });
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
}