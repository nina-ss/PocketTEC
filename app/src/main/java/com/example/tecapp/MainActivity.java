package com.example.tecapp;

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

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;

public class MainActivity extends Activity {
    private static final int REQ_CODE = 1234;
    private LocationManager locationManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        // Request runtime permission if not granted
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_CODE);
            return;
        }

        // Register GNSS measurement callback
        locationManager.registerGnssMeasurementsCallback(new GnssMeasurementsEvent.Callback() {
            @Override
            public void onGnssMeasurementsReceived(@NonNull GnssMeasurementsEvent eventArgs) {
                for (GnssMeasurement measurement : eventArgs.getMeasurements()) {
                    double cn0 = 0;
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        cn0 = measurement.getBasebandCn0DbHz();
                    }
                    System.out.println("Baseband C/N0 = " + cn0 + " dB-Hz");
                }
            }
        });
    }
}
