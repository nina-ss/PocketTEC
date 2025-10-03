package com.example.tecapp;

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

public class MainActivity extends Activity {
    private static final int REQ_CODE = 1234;
    private static final String TAG = "MyActivityTag";
    private LocationManager locationManager;


    @RequiresPermission(Manifest.permission.ACCESS_FINE_LOCATION)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        //Log.v(TAG, "Hello World!");

        TextView disp_cn0 = findViewById(R.id.disp_cn0);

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

                    //System.out.println(satellite + ": " + cn0 + " dB-Hz");

                    cn0_str += satellite + ": " + cn0Rounded + " dB-Hz" + "\n";
                    String cn0_dispStr = cn0_str;
                    runOnUiThread(() -> disp_cn0.setText(cn0_dispStr));
                }
            }
        });
    }
}
