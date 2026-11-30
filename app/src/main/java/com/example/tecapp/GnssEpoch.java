package com.example.tecapp;

import android.location.GnssClock;
import android.location.GnssMeasurement;
import android.location.GnssMeasurementsEvent;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * One receiver epoch: every supported satellite in a single GnssMeasurementsEvent, with its f1/f2
 * signals paired and TEC computed. Used by both the recorder (CSV rows) and the live screen.
 */
final class GnssEpoch {

    private static final DateTimeFormatter UTC_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).withZone(ZoneOffset.UTC);

    /** UTC, "yyyy-MM-dd HH:mm:ss.SSS". */
    final String timestamp;
    /** GPS time in ns, or {@link RecordEntry#MISSING_TIME} before the receiver has resolved it. */
    final long gpsNanos;
    /** One entry per satellite, sorted by satellite id. */
    final List<RecordEntry> entries;

    private GnssEpoch(String timestamp, long gpsNanos, List<RecordEntry> entries) {
        this.timestamp = timestamp;
        this.gpsNanos = gpsNanos;
        this.entries = entries;
    }

    static GnssEpoch from(GnssMeasurementsEvent event) {
        // One timestamp per epoch, taken from the GNSS receiver clock. Every signal in this event
        // shares it, so L1 and L5 of the same satellite always get the same timestamp.
        GnssClock clock = event.getClock();
        long gpsNanos;
        long unixMillis;
        if (clock.hasFullBiasNanos()) {
            gpsNanos = clock.getTimeNanos() - clock.getFullBiasNanos()
                    - (clock.hasBiasNanos() ? Math.round(clock.getBiasNanos()) : 0);
            int leap = clock.hasLeapSecond() ? clock.getLeapSecond() : GnssMath.DEFAULT_LEAP_SECONDS;
            unixMillis = GnssMath.gpsNanosToUnixMillis(gpsNanos, leap);
        } else {
            // Receiver hasn't resolved GPS time yet: fall back to a single wall-clock read per epoch.
            gpsNanos = RecordEntry.MISSING_TIME;
            unixMillis = System.currentTimeMillis();
        }
        String timestamp = UTC_FORMAT.format(Instant.ofEpochMilli(unixMillis));

        EpochClock rawClock = EpochClock.from(event);
        Map<String, RecordEntry> bySatellite = new TreeMap<>();
        for (GnssMeasurement m : event.getMeasurements()) {
            double freq = m.hasCarrierFrequencyHz()
                    ? m.getCarrierFrequencyHz()
                    : GnssMath.primaryFrequencyHz(m.getConstellationType());
            GnssMath.Band band = GnssMath.classifyBand(m.getConstellationType(), freq);
            if (band == null) continue; // unsupported constellation or band
            String sat = GnssMath.satelliteId(m.getConstellationType(), m.getSvid());
            RecordEntry entry = bySatellite.get(sat);
            if (entry == null) {
                entry = new RecordEntry(sat, timestamp, gpsNanos);
                entry.clock = rawClock;
                bySatellite.put(sat, entry);
            }
            entry.offer(SignalMeasurement.from(m, band, freq));
        }
        for (RecordEntry entry : bySatellite.values()) entry.calcTec();

        return new GnssEpoch(timestamp, gpsNanos, new ArrayList<>(bySatellite.values()));
    }

    /** "HH:mm:ss" part of the timestamp, for the status line. */
    String timeOfDay() {
        return timestamp.substring(11, 19);
    }

    /** Number of satellites that pass the filter. */
    int count(Predicate<String> satelliteFilter) {
        int n = 0;
        for (RecordEntry e : entries) if (satelliteFilter.test(e.satellite)) n++;
        return n;
    }

    /** Monospace table for the on-screen preview, limited to satellites that pass the filter. */
    String previewTable(Predicate<String> satelliteFilter) {
        StringBuilder sb = new StringBuilder(RecordEntry.previewHeader());
        for (RecordEntry e : entries) {
            if (satelliteFilter.test(e.satellite)) sb.append('\n').append(e.previewLine());
        }
        return sb.toString();
    }
}
