package com.example.tecapp;

import android.Manifest;
import android.app.Activity;
import android.provider.DocumentsContract;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Setup screen: privacy, permission/location status with shortcuts to the right Settings pages,
 * and full GNSS tracking. Statuses refresh on return.
 */
public class HelpActivity extends ThemedActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_help);
        EdgeToEdge.apply(this, findViewById(R.id.help_root));

        findViewById(R.id.btn_help_done).setOnClickListener(v -> finish());

        findViewById(R.id.btn_app_settings).setOnClickListener(v -> open(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))));

        findViewById(R.id.btn_location_settings).setOnClickListener(v -> open(
                new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));

        findViewById(R.id.btn_notification_settings).setOnClickListener(v -> open(
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // The user may have just changed something in Settings.
        refreshStatus();
    }

    private void refreshStatus() {
        boolean fine = granted(Manifest.permission.ACCESS_FINE_LOCATION);
        boolean coarse = granted(Manifest.permission.ACCESS_COARSE_LOCATION);
        setStatus(R.id.status_location, fine,
                fine ? R.string.help_location_allowed
                        : coarse ? R.string.help_location_approximate : R.string.help_location_denied);

        boolean locationOn = getSystemService(LocationManager.class).isLocationEnabled();
        setStatus(R.id.status_location_on, locationOn,
                locationOn ? R.string.help_location_on_ok : R.string.help_location_on_off);

        boolean notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || granted(Manifest.permission.POST_NOTIFICATIONS);
        setStatus(R.id.status_notifications, notifications,
                notifications ? R.string.help_notifications_ok : R.string.help_notifications_denied);
    }

    private void setStatus(int viewId, boolean ok, int textRes) {
        TextView view = findViewById(viewId);
        view.setText(getString(ok ? R.string.status_ok : R.string.status_bad, getString(textRes)));
        view.setTextColor(getColor(ok ? R.color.status_ok : R.color.recording));
    }

    private boolean granted(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    /** Opens Documents/PocketTEC in the Files app, or says where it is if that fails. */
    static void openRecordingsFolder(Activity activity) {
        Uri folder = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",
                "primary:" + GnssRecordingService.EXPORT_DIR.replaceAll("/$", ""));
        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(folder, DocumentsContract.Document.MIME_TYPE_DIR)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(activity, R.string.help_folder_location, Toast.LENGTH_LONG).show();
        }
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.help_cant_open, Toast.LENGTH_SHORT).show();
        }
    }
}
