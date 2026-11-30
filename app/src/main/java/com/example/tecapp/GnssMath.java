package com.example.tecapp;

import android.location.GnssStatus;

import java.util.Locale;

/**
 * Pure GNSS helper math with no Android runtime dependencies, so it can be unit tested on the JVM.
 */
final class GnssMath {

    static final double SPEED_OF_LIGHT = 299_792_458.0; // m/s
    static final double IONO_CONSTANT = 40.3;           // m^3/s^2
    static final double TECU = 1e16;                    // electrons/m^2 per TEC unit

    /** GPS epoch (1980-01-06T00:00:00Z) expressed as Unix milliseconds. */
    static final long GPS_EPOCH_UNIX_MILLIS = 315_964_800_000L;

    /** GPS−UTC offset, used only when the receiver does not report it. Correct since 2017-01-01. */
    static final int DEFAULT_LEAP_SECONDS = 18;

    /** Reported carrier frequencies are nominal; this only needs to separate neighbouring bands. */
    private static final double BAND_TOLERANCE_HZ = 5e6;

    /** Frequency bands we record. {@code isF2} marks the lower-frequency signal of the TEC pair. */
    enum Band {
        L1(1575.42e6, false), L5(1176.45e6, true),   // GPS, QZSS
        E1(1575.42e6, false), E5a(1176.45e6, true),  // Galileo
        B1I(1561.098e6, false), B1C(1575.42e6, false), B2a(1176.45e6, true); // BeiDou

        final double centerHz;
        final boolean isF2;

        Band(double centerHz, boolean isF2) {
            this.centerHz = centerHz;
            this.isF2 = isF2;
        }
    }

    private GnssMath() {}

    /** Returns the band of a signal, or null for unsupported constellations or bands (e.g. GLONASS, L2). */
    static Band classifyBand(int constellation, double freqHz) {
        switch (constellation) {
            case GnssStatus.CONSTELLATION_GPS:
            case GnssStatus.CONSTELLATION_QZSS:
                return match(freqHz, Band.L1, Band.L5);
            case GnssStatus.CONSTELLATION_GALILEO:
                return match(freqHz, Band.E1, Band.E5a);
            case GnssStatus.CONSTELLATION_BEIDOU:
                return match(freqHz, Band.B1I, Band.B1C, Band.B2a);
            default:
                return null;
        }
    }

    /** Constellations the app records and displays: GPS, QZSS, Galileo, BeiDou. */
    static boolean isSupportedConstellation(int constellation) {
        return constellation == GnssStatus.CONSTELLATION_GPS
                || constellation == GnssStatus.CONSTELLATION_QZSS
                || constellation == GnssStatus.CONSTELLATION_GALILEO
                || constellation == GnssStatus.CONSTELLATION_BEIDOU;
    }

    /**
     * Carrier frequency to assume when a measurement doesn't report one. Per the GnssMeasurement
     * docs, an unset frequency means the constellation's primary signal (e.g. GPS L1).
     */
    static double primaryFrequencyHz(int constellation) {
        switch (constellation) {
            case GnssStatus.CONSTELLATION_GPS:
            case GnssStatus.CONSTELLATION_QZSS:
            case GnssStatus.CONSTELLATION_GALILEO:
                return Band.L1.centerHz;
            case GnssStatus.CONSTELLATION_BEIDOU:
                return Band.B1I.centerHz;
            default:
                return Double.NaN;
        }
    }

    private static Band match(double freqHz, Band... candidates) {
        for (Band b : candidates) {
            if (Math.abs(freqHz - b.centerHz) <= BAND_TOLERANCE_HZ) return b;
        }
        return null;
    }

    /** RINEX-style satellite id, e.g. "G05", "E12". */
    static String satelliteId(int constellation, int svid) {
        char c;
        switch (constellation) {
            case GnssStatus.CONSTELLATION_GPS:     c = 'G'; break;
            case GnssStatus.CONSTELLATION_SBAS:    c = 'S'; break;
            case GnssStatus.CONSTELLATION_GLONASS: c = 'R'; break;
            case GnssStatus.CONSTELLATION_QZSS:    c = 'J'; break;
            case GnssStatus.CONSTELLATION_BEIDOU:  c = 'C'; break;
            case GnssStatus.CONSTELLATION_GALILEO: c = 'E'; break;
            case GnssStatus.CONSTELLATION_IRNSS:   c = 'I'; break;
            default:                               c = '?'; break;
        }
        return String.format(Locale.US, "%c%02d", c, svid);
    }

    /** Carrier phase in cycles from accumulated delta range in meters. */
    static double carrierPhaseCycles(double adrMeters, double freqHz) {
        return adrMeters * freqHz / SPEED_OF_LIGHT;
    }

    /**
     * Geometry-free carrier-phase TEC in TECU:
     * ADR1 − ADR2 = 40.3·TEC·(1/f2² − 1/f1²).
     * The phase ambiguity is not resolved, so this is relative TEC (meaningful as changes over an
     * unbroken lock), not absolute TEC. Returns NaN if the two frequencies are equal.
     */
    static double relativeTecu(double adr1Meters, double f1Hz, double adr2Meters, double f2Hz) {
        return geometryFreeTecu(adr1Meters - adr2Meters, f1Hz, f2Hz);
    }

    /**
     * Geometry-free pseudorange (code) TEC in TECU: the code is delayed by 40.3·TEC/f², so
     * P2 − P1 = 40.3·TEC·(1/f2² − 1/f1²). Absolute, but noisy and offset by the satellite and
     * receiver inter-signal biases (not corrected here). Returns NaN if the frequencies are equal.
     */
    static double pseudorangeTecu(double p1Meters, double f1Hz, double p2Meters, double f2Hz) {
        return geometryFreeTecu(p2Meters - p1Meters, f1Hz, f2Hz);
    }

    /**
     * P2 − P1 in meters for two signals of one satellite in the same epoch, from their received
     * satellite times and time offsets (ns). P = c·(tRx + timeOffset − satTime), and the receiver
     * time tRx is shared, so it cancels.
     */
    static double pseudorangeDifferenceMeters(double satTime1Nanos, double timeOffset1Nanos,
                                              double satTime2Nanos, double timeOffset2Nanos) {
        return ((timeOffset2Nanos - timeOffset1Nanos) - (satTime2Nanos - satTime1Nanos))
                * 1e-9 * SPEED_OF_LIGHT;
    }

    /** TECU for a geometry-free f1/f2 difference in meters. */
    private static double geometryFreeTecu(double differenceMeters, double f1Hz, double f2Hz) {
        double f1s = f1Hz * f1Hz;
        double f2s = f2Hz * f2Hz;
        if (f1s == f2s) return Double.NaN;
        return differenceMeters * f1s * f2s / (IONO_CONSTANT * (f1s - f2s)) / TECU;
    }

    /** Converts GPS time (ns since GPS epoch) to Unix milliseconds in UTC. */
    static long gpsNanosToUnixMillis(long gpsNanos, int leapSeconds) {
        return GPS_EPOCH_UNIX_MILLIS + Math.floorDiv(gpsNanos, 1_000_000L) - leapSeconds * 1000L;
    }
}
