package com.example.tecapp;

import java.util.Locale;

/**
 * One CSV row: one satellite at one receiver epoch, holding its f1 (L1/E1/B1) and f2 (L5/E5a/B2a)
 * signals. Both signals come from the same GnssMeasurementsEvent, so they share the same epoch.
 */
final class RecordEntry {

    static final double MISSING = SignalMeasurement.MISSING;
    static final long MISSING_TIME = -999;

    /** Written for a band the satellite did not report this epoch. */
    private static final SignalMeasurement EMPTY = new SignalMeasurement();

    final String satellite;
    final String timestamp;
    final long gpsTimeNanos;
    /** Raw receiver clock of this epoch; null in tests or if unavailable. */
    EpochClock clock;
    SignalMeasurement f1;
    SignalMeasurement f2;
    double tec = MISSING;
    double prTec = MISSING;     // pseudorange TEC, TECU
    double azimuth = MISSING;   // degrees, from the chipset's satellite status
    double elevation = MISSING; // degrees
    // Receiver location from the phone's latest GPS fix (WGS 84); missing until the first fix.
    double latitude = MISSING;          // degrees
    double longitude = MISSING;         // degrees
    double altitude = MISSING;          // m above the WGS 84 ellipsoid
    double locationAccuracy = MISSING;  // m, horizontal (68 % confidence)

    RecordEntry(String satellite, String timestamp, long gpsTimeNanos) {
        this.satellite = satellite;
        this.timestamp = timestamp;
        this.gpsTimeNanos = gpsTimeNanos;
    }

    /** Adds a signal to its band slot, keeping the better one if the band is already filled. */
    void offer(SignalMeasurement s) {
        if (s.isF2) {
            if (f2 == null || s.isBetterThan(f2)) f2 = s;
        } else {
            if (f1 == null || s.isBetterThan(f1)) f1 = s;
        }
    }

    void setReceiverLocation(double lat, double lon, double alt, double accuracy) {
        latitude = lat;
        longitude = lon;
        altitude = alt;
        locationAccuracy = accuracy;
    }

    void setPosition(SatPosition p) {
        azimuth = p.azimuthDeg;
        elevation = p.elevationDeg;
    }

    /**
     * Above this, a pseudorange TEC is a decoding mismatch between the two bands (e.g. a
     * millisecond off is ~2 million TECU), not the ionosphere.
     */
    private static final double MAX_PLAUSIBLE_PR_TECU = 1000;

    /**
     * Computes relative carrier-phase TEC if both bands have continuously tracked carrier phase,
     * and pseudorange TEC if both bands have a full satellite time.
     */
    void calcTec() {
        tec = MISSING;
        prTec = MISSING;
        if (f1 == null || f2 == null) return;
        if (f1.hasValidCarrierPhase() && f2.hasValidCarrierPhase()) {
            double t = GnssMath.relativeTecu(f1.adrMeters, f1.freq, f2.adrMeters, f2.freq);
            if (Double.isFinite(t)) tec = t;
        }
        if (f1.hasFullSatTime() && f2.hasFullSatTime()) {
            double dp = GnssMath.pseudorangeDifferenceMeters(
                    f1.satTime, f1.timeOffset, f2.satTime, f2.timeOffset);
            double t = GnssMath.pseudorangeTecu(0, f1.freq, dp, f2.freq);
            if (Double.isFinite(t) && Math.abs(t) <= MAX_PLAUSIBLE_PR_TECU) prTec = t;
        }
    }

    /** Primary signal C/N0 for the live chart: f1 if present, otherwise f2. */
    double displayCn0() {
        return f1 != null ? f1.cn0 : f2 != null ? f2.cn0 : MISSING;
    }

    static String csvHeader() {
        StringBuilder sb = new StringBuilder("satellite,timestamp,TEC");
        SignalMeasurement.appendCsvHeader(sb, "f1_");
        SignalMeasurement.appendCsvHeader(sb, "f2_");
        sb.append(",gpsTimeNanos,azimuth,elevation,prTEC");
        sb.append(",latitude,longitude,altitude,locationAccuracy");
        EpochClock.appendCsvHeader(sb);
        return sb.toString();
    }

    String toCsvRow() {
        StringBuilder sb = new StringBuilder(512);
        sb.append(satellite).append(',').append(timestamp);
        SignalMeasurement.csv(sb, tec);
        (f1 != null ? f1 : EMPTY).appendCsv(sb);
        (f2 != null ? f2 : EMPTY).appendCsv(sb);
        sb.append(',');
        if (gpsTimeNanos != MISSING_TIME) sb.append(gpsTimeNanos);
        SignalMeasurement.csv(sb, azimuth);
        SignalMeasurement.csv(sb, elevation);
        SignalMeasurement.csv(sb, prTec);
        SignalMeasurement.csv(sb, latitude);
        SignalMeasurement.csv(sb, longitude);
        SignalMeasurement.csv(sb, altitude);
        SignalMeasurement.csv(sb, locationAccuracy);
        EpochClock.appendCsv(sb, clock);
        return sb.toString();
    }

    private static final String PREVIEW_FORMAT = "%-4s %-9s %-9s %s";

    /** Column header for the on-screen live preview. */
    static String previewHeader() {
        return String.format(Locale.US, PREVIEW_FORMAT, "SAT", "F1", "F2", "TEC");
    }

    /** One line for the on-screen live preview. */
    String previewLine() {
        return String.format(Locale.US, PREVIEW_FORMAT,
                satellite, describe(f1), describe(f2),
                tec == MISSING ? "--" : String.format(Locale.US, "%.2f", tec));
    }

    private static String describe(SignalMeasurement s) {
        return s == null ? "--" : String.format(Locale.US, "%s %.1f", s.freqBand, s.cn0);
    }
}
