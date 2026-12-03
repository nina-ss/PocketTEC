package com.example.tecapp;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.GnssMeasurementRequest;
import android.location.GnssMeasurementsEvent;
import android.location.GnssStatus;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.PopupMenu;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.LegendEntry;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;

import com.github.mikephil.charting.formatter.ValueFormatter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

public class MainActivity extends ThemedActivity {

    /** Permission request made on launch, for the live view only. */
    private static final int REQ_LOCATION = 1233;
    /** Permission request made by the record button; starts recording once granted. */
    private static final int REQ_RECORD = 1234;
    private static final String STATE_ASKED_LOCATION = "askedLocation";
    private static final String STATE_SATELLITE = "satellite";
    /** Display filter: satellite-id prefix to show (G, E, C, J), or 0 for all constellations. */
    private char constellationFilter = 0;
    /** Display filter: a single satellite id (e.g. "G05"), or null for all. */
    private String selectedSatellite = null;
    /** Latest satellite positions, also used to list satellites in the picker. */
    private Map<String, SatPosition> latestPositions = new TreeMap<>();
    /** Time window of the live chart, in seconds: short for C/N0, long enough to see TEC change. */
    private static final int CN0_WINDOW_SECONDS = 10;
    private static final int TEC_WINDOW_SECONDS = 300;
    /** Elevation/azimuth change slowly, so they get a long window sampled every 10 s. */
    private static final int POSITION_WINDOW_SECONDS = 1800;
    private static final long POSITION_SAMPLE_MS = 10_000;
    /** A position line is broken where samples are further apart than this (e.g. app was paused). */
    private static final float POSITION_MAX_GAP_SECONDS = 30;
    /** Plots card modes. */
    private static final int PLOT_CN0 = 0, PLOT_TEC = 1, PLOT_ELEVATION = 2, PLOT_AZIMUTH = 3;
    private int plotMode = PLOT_CN0;
    /** Series colors (light or dark set, from the color resources). */
    private int[] seriesColors;

    private LineChart chart;
    private TextView statusText;
    private TextView previewText;
    private View tableView;
    private SkyPlotView skyPlot;
    private TextView plotUnits;
    private Button satelliteButton;
    private Button recordButton;

    /** A satellite's TEC in one epoch, relative to the start of its current arc. */
    private static final class TecPoint {
        final double tec;
        final int arc;

        TecPoint(double tec, int arc) {
            this.tec = tec;
            this.arc = arc;
        }
    }

    /** One chart sample per live epoch: arrival time, C/N0 and relative TEC per satellite, oldest first. */
    private static final class ChartSample {
        final long elapsedMs;
        final Map<String, Double> cn0 = new TreeMap<>();
        final Map<String, TecPoint> tec = new TreeMap<>();

        ChartSample(long elapsedMs) {
            this.elapsedMs = elapsedMs;
        }
    }

    private final Deque<ChartSample> chartSamples = new ArrayDeque<>();

    /** Satellite positions at one time, for the elevation/azimuth plots. */
    private static final class PositionSample {
        final long elapsedMs;
        final Map<String, SatPosition> positions;

        PositionSample(long elapsedMs, Map<String, SatPosition> positions) {
            this.elapsedMs = elapsedMs;
            this.positions = positions;
        }
    }

    private final Deque<PositionSample> positionSamples = new ArrayDeque<>();
    /** TEC at the start of each satellite's current arc; absent = no arc in progress. */
    private final Map<String, Double> arcStartTec = new HashMap<>();
    /** Arc counter per satellite, so separate arcs are drawn as separate lines. */
    private final Map<String, Integer> arcNumber = new HashMap<>();

    private LocationManager locationManager;
    private boolean liveRegistered = false;
    private boolean liveUnsupported = false;
    private boolean askedForLocation = false;
    /** Most recent live epoch, or null before the first one arrives. */
    private GnssEpoch lastEpoch;

    /**
     * Live GNSS for the on-screen display, active whenever this screen is visible, whether or not
     * a recording is running. The recording service has its own callback for the CSV.
     */
    private final GnssMeasurementsEvent.Callback liveCallback = new GnssMeasurementsEvent.Callback() {
        @Override
        public void onGnssMeasurementsReceived(GnssMeasurementsEvent event) {
            onEpoch(GnssEpoch.from(event));
        }
    };

    /**
     * Satellite azimuth/elevation for the sky plot. The GNSS chipset computes these from broadcast
     * ephemeris/almanac and the current position fix, which is plenty for a sky plot.
     */
    private final GnssStatus.Callback skyCallback = new GnssStatus.Callback() {
        @Override
        public void onSatelliteStatusChanged(GnssStatus status) {
            onSkyStatus(status);
        }
    };

    /**
     * Requesting GPS fixes keeps the GNSS engine navigating, which is what makes the chipset report
     * satellite status (azimuth/elevation) and track continuously. The fixes themselves are unused.
     */
    private final LocationListener fixListener = location -> { };

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateRecordButton(intent.getBooleanExtra(GnssRecordingService.EXTRA_RECORDING, false));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        seriesColors = new int[]{
                getColor(R.color.plot_blue), getColor(R.color.plot_orange), getColor(R.color.plot_green),
                getColor(R.color.plot_red), getColor(R.color.plot_purple), getColor(R.color.plot_cyan),
                getColor(R.color.plot_yellow), getColor(R.color.plot_teal)};
        EdgeToEdge.apply(this, findViewById(R.id.main));

        chart = findViewById(R.id.lineChart);
        statusText = findViewById(R.id.status_text);
        previewText = findViewById(R.id.preview_text);
        tableView = findViewById(R.id.table_view);
        skyPlot = findViewById(R.id.sky_plot);
        skyPlot.setEmptyText(getString(R.string.sky_waiting));
        plotUnits = findViewById(R.id.plot_units);
        satelliteButton = findViewById(R.id.btn_satellite);
        satelliteButton.setOnClickListener(v -> showSatellitePicker());
        recordButton = findViewById(R.id.btn_record);
        Button themeButton = findViewById(R.id.btn_theme);
        boolean dark = isDark(this);
        themeButton.setText(dark ? R.string.theme_to_light : R.string.theme_to_dark);
        themeButton.setOnClickListener(v -> setDark(!dark));

        locationManager = getSystemService(LocationManager.class);
        if (savedInstanceState != null) {
            askedForLocation = savedInstanceState.getBoolean(STATE_ASKED_LOCATION, false);
            selectedSatellite = savedInstanceState.getString(STATE_SATELLITE);
        }

        // The RadioGroup restores its selection after rotation, which re-fires this listener.
        RadioGroup filterGroup = findViewById(R.id.constellation_filter);
        filterGroup.setOnCheckedChangeListener((group, checkedId) -> {
            constellationFilter = prefixFor(checkedId);
            skyPlot.setFilter(constellationFilter);
            // A single satellite from another constellation would leave everything empty.
            if (selectedSatellite != null && constellationFilter != 0
                    && selectedSatellite.charAt(0) != constellationFilter) {
                selectSatellite(null);
            }
            updateLiveText();
            plotData();
        });

        // Table | Sky toggle for the satellites card (also restored after rotation).
        RadioGroup viewToggle = findViewById(R.id.view_toggle);
        viewToggle.setOnCheckedChangeListener((group, checkedId) -> {
            boolean sky = checkedId == R.id.view_sky;
            skyPlot.setVisibility(sky ? View.VISIBLE : View.GONE);
            tableView.setVisibility(sky ? View.GONE : View.VISIBLE);
        });

        // C/N0 | TEC toggle for the plots card (also restored after rotation).
        RadioGroup plotToggle = findViewById(R.id.plot_toggle);
        plotToggle.setOnCheckedChangeListener((group, checkedId) -> {
            plotMode = checkedId == R.id.plot_tec ? PLOT_TEC
                    : checkedId == R.id.plot_el ? PLOT_ELEVATION
                    : checkedId == R.id.plot_az ? PLOT_AZIMUTH : PLOT_CN0;
            plotUnits.setText(plotMode == PLOT_TEC ? R.string.plot_units_tec
                    : plotMode == PLOT_ELEVATION ? R.string.plot_units_el
                    : plotMode == PLOT_AZIMUTH ? R.string.plot_units_az : R.string.plot_units_cn0);
            configureAxes();
            plotData();
        });

        findViewById(R.id.btn_setup).setOnClickListener(
                v -> startActivity(new Intent(this, HelpActivity.class)));
        findViewById(R.id.btn_learn).setOnClickListener(
                v -> startActivity(new Intent(this, LearnActivity.class)));
        findViewById(R.id.btn_recordings).setOnClickListener(v -> HelpActivity.openRecordingsFolder(this));
        findViewById(R.id.btn_contact).setOnClickListener(
                v -> startActivity(new Intent(this, ContactActivity.class)));

        setupChart();
        selectSatellite(selectedSatellite); // restores the picker label and sky plot after rotation
        recordButton.setOnClickListener(v -> {
            if (GnssRecordingService.isRecording()) {
                stopRecording();
            } else {
                startRecordingWithPermissions();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(GnssRecordingService.ACTION_STATE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, filter); // the service targets this package only
        }

        if (hasLocationPermission()) {
            startLiveGnss();
        } else if (!askedForLocation) {
            // Ask once on launch so satellites show up straight away. If declined, the record
            // button asks again.
            askedForLocation = true;
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
        }
        updateRecordButton(GnssRecordingService.isRecording());
    }

    @Override
    protected void onPause() {
        super.onPause();
        unregisterReceiver(stateReceiver);
        stopLiveGnss();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ASKED_LOCATION, askedForLocation);
        outState.putString(STATE_SATELLITE, selectedSatellite);
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void startLiveGnss() {
        if (liveRegistered) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        // Full tracking (no duty cycling) only while this screen is visible; Android drops the
        // request when the callback is unregistered in onPause.
        GnssMeasurementRequest request = new GnssMeasurementRequest.Builder().setFullTracking(true).build();
        liveRegistered = locationManager.registerGnssMeasurementsCallback(request, getMainExecutor(), liveCallback);
        locationManager.registerGnssStatusCallback(getMainExecutor(), skyCallback);
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f,
                fixListener, Looper.getMainLooper());
        liveUnsupported = !liveRegistered;
        updateLiveText();
    }

    private void stopLiveGnss() {
        if (!liveRegistered) return;
        locationManager.unregisterGnssMeasurementsCallback(liveCallback);
        locationManager.unregisterGnssStatusCallback(skyCallback);
        locationManager.removeUpdates(fixListener);
        liveRegistered = false;
        // Epochs are missed while paused, so continuity can't be assumed: every arc restarts.
        arcStartTec.clear();
    }

    // -------------------------------------------------------------------------
    // Recording control
    // -------------------------------------------------------------------------

    private void startRecordingWithPermissions() {
        List<String> missing = new ArrayList<>();
        if (!hasLocationPermission()) {
            // Android 12+ requires coarse to be requested together with fine.
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (missing.isEmpty()) {
            startRecording();
        } else {
            requestPermissions(missing.toArray(new String[0]), REQ_RECORD);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        // The live view itself starts from onResume, which runs right after this.
        if (requestCode != REQ_RECORD) return;
        // Notification permission is optional; precise location is required for raw GNSS.
        if (hasLocationPermission()) {
            startRecording();
        } else {
            Toast.makeText(this, R.string.location_permission_required, Toast.LENGTH_LONG).show();
        }
    }

    private void startRecording() {
        startForegroundService(new Intent(this, GnssRecordingService.class)
                .setAction(GnssRecordingService.ACTION_START));
        updateRecordButton(true);
    }

    private void stopRecording() {
        startService(new Intent(this, GnssRecordingService.class)
                .setAction(GnssRecordingService.ACTION_STOP));
        updateRecordButton(false);
    }

    private void updateRecordButton(boolean isRecording) {
        GradientDrawable background = (GradientDrawable) recordButton.getBackground().mutate();
        background.setColor(getColor(isRecording ? R.color.record_active : R.color.record_idle));
        recordButton.setText(isRecording ? R.string.stop_record : R.string.start_record);
        updateLiveText();
    }

    // -------------------------------------------------------------------------
    // Live display
    // -------------------------------------------------------------------------

    private void onEpoch(GnssEpoch epoch) {
        lastEpoch = epoch;
        updateLiveText();

        // Place each epoch at its actual arrival time, so skipped epochs show as gaps in time.
        ChartSample sample = new ChartSample(SystemClock.elapsedRealtime());
        for (RecordEntry entry : epoch.entries) sample.cn0.put(entry.satellite, entry.displayCn0());
        addRelativeTec(epoch, sample);
        chartSamples.addLast(sample);
        long cutoff = sample.elapsedMs - TEC_WINDOW_SECONDS * 1000L;
        while (chartSamples.peekFirst().elapsedMs < cutoff) chartSamples.removeFirst();
        plotData();
    }

    /**
     * Relative TEC for the TEC plot: each arc of continuous carrier phase starts at 0. An arc ends
     * when TEC is missing (loss of lock or a flagged cycle slip) or the satellite drops out.
     */
    private void addRelativeTec(GnssEpoch epoch, ChartSample sample) {
        Map<String, Double> stillTracked = new HashMap<>();
        for (RecordEntry entry : epoch.entries) {
            if (entry.tec == RecordEntry.MISSING) continue;
            Double start = arcStartTec.get(entry.satellite);
            if (start == null) {
                start = entry.tec;
                arcNumber.merge(entry.satellite, 1, Integer::sum);
            }
            stillTracked.put(entry.satellite, start);
            sample.tec.put(entry.satellite,
                    new TecPoint(entry.tec - start, arcNumber.get(entry.satellite)));
        }
        arcStartTec.clear();
        arcStartTec.putAll(stillTracked);
    }

    private void onSkyStatus(GnssStatus status) {
        Map<String, SatPosition> positions = SatPosition.fromStatus(status);
        latestPositions = positions;
        skyPlot.setSatellites(new ArrayList<>(positions.values()));

        long now = SystemClock.elapsedRealtime();
        PositionSample last = positionSamples.peekLast();
        if (positions.isEmpty() || (last != null && now - last.elapsedMs < POSITION_SAMPLE_MS)) return;
        positionSamples.addLast(new PositionSample(now, positions));
        while (positionSamples.peekFirst().elapsedMs < now - POSITION_WINDOW_SECONDS * 1000L) {
            positionSamples.removeFirst();
        }
        if (plotMode == PLOT_ELEVATION || plotMode == PLOT_AZIMUTH) plotData();
    }

    /** Satellite-id prefix for a filter segment (see {@link GnssMath#satelliteId}). */
    private static char prefixFor(int segmentId) {
        if (segmentId == R.id.filter_gps) return 'G';
        if (segmentId == R.id.filter_galileo) return 'E';
        if (segmentId == R.id.filter_beidou) return 'C';
        if (segmentId == R.id.filter_qzss) return 'J';
        return 0;
    }

    private boolean passesFilter(String satellite) {
        if (selectedSatellite != null) return selectedSatellite.equals(satellite);
        return constellationFilter == 0 || satellite.charAt(0) == constellationFilter;
    }

    /** Lists satellites currently in view (measurements or positions) for the chosen constellation. */
    private void showSatellitePicker() {
        TreeSet<String> ids = new TreeSet<>(latestPositions.keySet());
        if (lastEpoch != null) for (RecordEntry e : lastEpoch.entries) ids.add(e.satellite);
        if (selectedSatellite != null) ids.add(selectedSatellite);
        PopupMenu menu = new PopupMenu(this, satelliteButton);
        menu.getMenu().add(R.string.satellite_all_menu);
        for (String id : ids) {
            if (constellationFilter == 0 || id.charAt(0) == constellationFilter) menu.getMenu().add(id);
        }
        if (ids.isEmpty()) {
            Toast.makeText(this, R.string.satellite_none_in_view, Toast.LENGTH_SHORT).show();
            return;
        }
        menu.setOnMenuItemClickListener(item -> {
            String id = item.getTitle().toString();
            selectSatellite(ids.contains(id) ? id : null);
            return true;
        });
        menu.show();
    }

    private void selectSatellite(String id) {
        selectedSatellite = id;
        satelliteButton.setText(id == null ? getString(R.string.satellite_all)
                : getString(R.string.satellite_one, id));
        skyPlot.setOnlySatellite(id);
        updateLiveText();
        plotData();
    }

    /** Status line and satellite table, from the recording state and the latest live epoch. */
    private void updateLiveText() {
        boolean recording = GnssRecordingService.isRecording();
        statusText.setTextColor(getColor(recording ? R.color.recording : R.color.text_secondary));
        int inView = lastEpoch == null ? 0 : lastEpoch.entries.size();
        int satellites = lastEpoch == null ? 0 : lastEpoch.count(this::passesFilter);

        if (!hasLocationPermission()) {
            statusText.setText(R.string.status_no_permission);
            previewText.setText(R.string.preview_no_permission);
        } else if (liveUnsupported) {
            statusText.setText(recording ? R.string.status_waiting : R.string.status_unsupported);
            previewText.setText(R.string.error_gnss_unsupported);
        } else if (inView == 0) {
            statusText.setText(recording ? R.string.status_waiting : R.string.status_searching);
            previewText.setText(R.string.preview_waiting);
        } else if (satellites == 0) {
            // Satellites are in view, just none from the selected constellation.
            statusText.setText(getResources().getQuantityString(
                    recording ? R.plurals.status_recording : R.plurals.status_live,
                    0, 0, lastEpoch.timeOfDay()));
            previewText.setText(selectedSatellite != null
                    ? getString(R.string.satellite_not_in_view, selectedSatellite)
                    : getString(R.string.preview_none_for_filter));
        } else {
            statusText.setText(getResources().getQuantityString(
                    recording ? R.plurals.status_recording : R.plurals.status_live,
                    satellites, satellites, lastEpoch.timeOfDay()));
            previewText.setText(lastEpoch.previewTable(this::passesFilter));
        }
    }

    private void setupChart() {
        int textColor = getColor(R.color.text_secondary);
        int gridColor = getColor(R.color.chart_grid);

        chart.getDescription().setEnabled(false);
        chart.setTouchEnabled(true);
        chart.setDragEnabled(true);
        chart.setScaleEnabled(true);
        chart.setPinchZoom(true);
        chart.setDrawGridBackground(false);
        chart.setBackgroundColor(Color.TRANSPARENT);
        chart.setNoDataText(getString(R.string.chart_no_data));
        chart.setNoDataTextColor(textColor);

        Legend legend = chart.getLegend();
        legend.setForm(Legend.LegendForm.CIRCLE);
        legend.setTextColor(textColor);
        legend.setWordWrapEnabled(true);

        // Time axis: relative to the newest epoch, fixed to the window so it doesn't jump.
        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setAxisMaximum(0f);
        xAxis.setGranularity(1f);
        xAxis.setLabelCount(6, true); // every 2 s (C/N0) or every minute (TEC)
        xAxis.setTextColor(textColor);
        xAxis.setAxisLineColor(gridColor);
        xAxis.setGridColor(gridColor);
        xAxis.setDrawGridLines(true);
        xAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                int seconds = Math.round(value);
                if (seconds == 0) return getString(R.string.chart_now);
                return plotMode != PLOT_CN0 ? String.format(Locale.US, "%d min", Math.round(seconds / 60f))
                        : String.format(Locale.US, "%d s", seconds);
            }
        });
        configureAxes();

        YAxis yAxis = chart.getAxisLeft();
        yAxis.setTextColor(textColor);
        yAxis.setGridColor(gridColor);
        yAxis.setAxisLineColor(gridColor);
        yAxis.setDrawGridLines(true);
        chart.getAxisRight().setEnabled(false);
    }

    private int windowSeconds() {
        switch (plotMode) {
            case PLOT_TEC: return TEC_WINDOW_SECONDS;
            case PLOT_ELEVATION:
            case PLOT_AZIMUTH: return POSITION_WINDOW_SECONDS;
            default: return CN0_WINDOW_SECONDS;
        }
    }

    /** Time window for the mode, and a fixed y range for angles (auto for C/N0 and TEC). */
    private void configureAxes() {
        chart.getXAxis().setAxisMinimum(-windowSeconds());
        YAxis y = chart.getAxisLeft();
        if (plotMode == PLOT_ELEVATION) {
            y.setAxisMinimum(0f);
            y.setAxisMaximum(90f);
            y.setLabelCount(4, true);   // 0, 30, 60, 90
        } else if (plotMode == PLOT_AZIMUTH) {
            y.setAxisMinimum(0f);
            y.setAxisMaximum(360f);
            y.setLabelCount(5, true);   // 0, 90, 180, 270, 360
        } else {
            y.resetAxisMinimum();
            y.resetAxisMaximum();
            y.setLabelCount(6, false);
        }
    }

    private void plotData() {
        // Regroup the window's samples into lines, x = seconds before the newest sample.
        // C/N0: one line per satellite. TEC: one line per satellite arc, so arcs aren't joined.
        Map<String, Map<Integer, List<Entry>>> series = new TreeMap<>();
        boolean anyInWindow = false;
        if (plotMode == PLOT_ELEVATION || plotMode == PLOT_AZIMUTH) {
            anyInWindow = positionLines(series);
        } else if (!chartSamples.isEmpty()) {
            long newest = chartSamples.peekLast().elapsedMs;
            long cutoff = newest - windowSeconds() * 1000L;
            for (ChartSample sample : chartSamples) {
                if (sample.elapsedMs < cutoff) continue;
                float x = (sample.elapsedMs - newest) / 1000f;
                if (plotMode == PLOT_TEC) {
                    anyInWindow |= !sample.tec.isEmpty();
                    for (Map.Entry<String, TecPoint> e : sample.tec.entrySet()) {
                        if (passesFilter(e.getKey())) {
                            line(series, e.getKey(), e.getValue().arc).add(new Entry(x, (float) e.getValue().tec));
                        }
                    }
                } else {
                    anyInWindow |= !sample.cn0.isEmpty();
                    for (Map.Entry<String, Double> e : sample.cn0.entrySet()) {
                        if (passesFilter(e.getKey())) {
                            line(series, e.getKey(), 0).add(new Entry(x, e.getValue().floatValue()));
                        }
                    }
                }
            }
        }

        LineData lineData = new LineData();
        List<LegendEntry> legendEntries = new ArrayList<>();
        int colorIndex = 0;
        for (Map.Entry<String, Map<Integer, List<Entry>>> sat : series.entrySet()) {
            int color = seriesColors[colorIndex++ % seriesColors.length];
            for (List<Entry> entries : sat.getValue().values()) {
                LineDataSet dataSet = new LineDataSet(entries, sat.getKey());
                dataSet.setLineWidth(2f);
                // Straight segments between epochs: curve smoothing would invent values between samples.
                dataSet.setMode(LineDataSet.Mode.LINEAR);
                dataSet.setHighlightEnabled(false);
                dataSet.setDrawCircles(false);
                dataSet.setDrawValues(false);
                dataSet.setColor(color);
                dataSet.setAxisDependency(YAxis.AxisDependency.LEFT);
                lineData.addDataSet(dataSet);
            }
            // One legend entry per satellite, however many arcs it has.
            LegendEntry legendEntry = new LegendEntry();
            legendEntry.label = sat.getKey();
            legendEntry.form = Legend.LegendForm.CIRCLE;
            legendEntry.formColor = color;
            legendEntries.add(legendEntry);
        }
        chart.getLegend().setCustom(legendEntries);

        // Empty because of the filter, not because nothing is in view: say so.
        int emptyText = anyInWindow && constellationFilter != 0 ? R.string.preview_none_for_filter
                : plotMode == PLOT_TEC ? R.string.chart_no_tec
                : plotMode == PLOT_CN0 ? R.string.chart_no_data : R.string.chart_no_position;
        chart.setNoDataText(anyInWindow && selectedSatellite != null
                ? getString(R.string.satellite_not_in_view, selectedSatellite) : getString(emptyText));
        chart.setData(lineData.getDataSetCount() > 0 ? lineData : null);
        chart.invalidate();
    }

    /**
     * Elevation or azimuth lines from the position samples. A line is split where samples are far
     * apart in time and, for azimuth, where it wraps through north (359° → 0°).
     * Returns whether any satellite had a position in the window.
     */
    private boolean positionLines(Map<String, Map<Integer, List<Entry>>> series) {
        if (positionSamples.isEmpty()) return false;
        boolean azimuth = plotMode == PLOT_AZIMUTH;
        long newest = positionSamples.peekLast().elapsedMs;
        Map<String, Integer> segment = new TreeMap<>();
        Map<String, Entry> previous = new TreeMap<>();
        boolean any = false;
        for (PositionSample sample : positionSamples) {
            float x = (sample.elapsedMs - newest) / 1000f;
            for (SatPosition p : sample.positions.values()) {
                any = true;
                if (!passesFilter(p.id)) continue;
                float y = azimuth ? p.azimuthDeg : p.elevationDeg;
                Entry prev = previous.get(p.id);
                int seg = segment.getOrDefault(p.id, 0);
                if (prev != null && (x - prev.getX() > POSITION_MAX_GAP_SECONDS
                        || (azimuth && Math.abs(y - prev.getY()) > 180))) {
                    seg++;
                    segment.put(p.id, seg);
                }
                Entry entry = new Entry(x, y);
                line(series, p.id, seg).add(entry);
                previous.put(p.id, entry);
            }
        }
        return any;
    }

    private static List<Entry> line(Map<String, Map<Integer, List<Entry>>> series, String satellite, int arc) {
        return series.computeIfAbsent(satellite, k -> new TreeMap<>())
                .computeIfAbsent(arc, k -> new ArrayList<>());
    }
}
