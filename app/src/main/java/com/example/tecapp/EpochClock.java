package com.example.tecapp;

import android.location.GnssClock;
import android.location.GnssMeasurementsEvent;
import android.os.Build;

/**
 * Every receiver-clock value of one epoch (android.location.GnssClock), plus the event's
 * full-tracking flag, written unchanged at the end of each CSV row. Null fields are values the
 * phone didn't report and are written as empty cells.
 */
final class EpochClock {

    /** CSV column names, in output order. */
    static final String[] COLUMNS = {
            "clockTimeNanos", "clockTimeUncertaintyNanos", "clockFullBiasNanos", "clockBiasNanos",
            "clockBiasUncertaintyNanos", "clockDriftNanosPerSecond", "clockDriftUncertaintyNanosPerSecond",
            "clockLeapSecond", "clockDiscontinuityCount", "clockElapsedRealtimeNanos",
            "clockElapsedRealtimeUncertaintyNanos", "isbReferenceConstellation",
            "isbReferenceCarrierFrequencyHz", "isbReferenceCodeType", "isFullTracking"
    };

    Long timeNanos;
    Double timeUncertaintyNanos;
    Long fullBiasNanos;
    Double biasNanos;
    Double biasUncertaintyNanos;
    Double driftNanosPerSecond;
    Double driftUncertaintyNanosPerSecond;
    Integer leapSecond;
    Integer discontinuityCount;
    Long elapsedRealtimeNanos;
    Double elapsedRealtimeUncertaintyNanos;
    Integer isbReferenceConstellation;
    Double isbReferenceCarrierFrequencyHz;
    String isbReferenceCodeType;
    Integer isFullTracking; // 1 or 0; Android 14+

    static EpochClock from(GnssMeasurementsEvent event) {
        GnssClock c = event.getClock();
        EpochClock k = new EpochClock();
        k.timeNanos = c.getTimeNanos();
        if (c.hasTimeUncertaintyNanos()) k.timeUncertaintyNanos = c.getTimeUncertaintyNanos();
        if (c.hasFullBiasNanos()) k.fullBiasNanos = c.getFullBiasNanos();
        if (c.hasBiasNanos()) k.biasNanos = c.getBiasNanos();
        if (c.hasBiasUncertaintyNanos()) k.biasUncertaintyNanos = c.getBiasUncertaintyNanos();
        if (c.hasDriftNanosPerSecond()) k.driftNanosPerSecond = c.getDriftNanosPerSecond();
        if (c.hasDriftUncertaintyNanosPerSecond()) k.driftUncertaintyNanosPerSecond = c.getDriftUncertaintyNanosPerSecond();
        if (c.hasLeapSecond()) k.leapSecond = c.getLeapSecond();
        k.discontinuityCount = c.getHardwareClockDiscontinuityCount();
        if (c.hasElapsedRealtimeNanos()) k.elapsedRealtimeNanos = c.getElapsedRealtimeNanos();
        if (c.hasElapsedRealtimeUncertaintyNanos()) k.elapsedRealtimeUncertaintyNanos = c.getElapsedRealtimeUncertaintyNanos();
        if (c.hasReferenceConstellationTypeForIsb()) k.isbReferenceConstellation = c.getReferenceConstellationTypeForIsb();
        if (c.hasReferenceCarrierFrequencyHzForIsb()) k.isbReferenceCarrierFrequencyHz = c.getReferenceCarrierFrequencyHzForIsb();
        if (c.hasReferenceCodeTypeForIsb()) k.isbReferenceCodeType = c.getReferenceCodeTypeForIsb();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            k.isFullTracking = event.isFullTracking() ? 1 : 0;
        }
        return k;
    }

    static void appendCsvHeader(StringBuilder sb) {
        for (String col : COLUMNS) sb.append(',').append(col);
    }

    /** Appends all columns; a null clock (or field) gives empty cells. */
    static void appendCsv(StringBuilder sb, EpochClock k) {
        if (k == null) {
            for (int i = 0; i < COLUMNS.length; i++) sb.append(',');
            return;
        }
        put(sb, k.timeNanos);
        put(sb, k.timeUncertaintyNanos);
        put(sb, k.fullBiasNanos);
        put(sb, k.biasNanos);
        put(sb, k.biasUncertaintyNanos);
        put(sb, k.driftNanosPerSecond);
        put(sb, k.driftUncertaintyNanosPerSecond);
        put(sb, k.leapSecond);
        put(sb, k.discontinuityCount);
        put(sb, k.elapsedRealtimeNanos);
        put(sb, k.elapsedRealtimeUncertaintyNanos);
        put(sb, k.isbReferenceConstellation);
        put(sb, k.isbReferenceCarrierFrequencyHz);
        put(sb, k.isbReferenceCodeType);
        put(sb, k.isFullTracking);
    }

    /** Longs are written as integers, so 19-digit values like FullBiasNanos keep every digit. */
    private static void put(StringBuilder sb, Object v) {
        sb.append(',');
        if (v instanceof Double && !Double.isFinite((Double) v)) return;
        if (v != null) sb.append(v);
    }
}
