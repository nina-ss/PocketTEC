package com.example.tecapp;

import android.location.GnssMeasurement;

/** One satellite signal on one frequency band, at one epoch. Unavailable values stay at the sentinels. */
final class SignalMeasurement {

    static final double MISSING = -999;
    static final String MISSING_TEXT = "??";

    /** CSV column names (without the f1_/f2_ prefix), in output order. */
    private static final String[] COLUMNS = {
            "freqBand", "freq", "codeType", "carrierPhase", "dopplerShift",
            "cn0", "basebandCn0", "carrierPhaseUncertainty",
            "carrierPhaseState", "PseudorangeRateUncertainty",
            "IFB", "IFBUncertainty", "multipath", "satTime",
            "satTimeUncertainty", "satIFB", "satIFBUncertainty",
            "SNRdB", "state", "timeOffset",
            "agcDb"
    };

    String freqBand = MISSING_TEXT;
    boolean isF2;
    double freq = MISSING;
    String codeType = MISSING_TEXT;
    double adrMeters = MISSING;
    double carrierPhase = MISSING;              // cycles
    double pseudorangeRate = MISSING;           // m/s (written as "dopplerShift")
    double cn0 = MISSING;
    double basebandCn0 = MISSING;
    double carrierPhaseUncertainty = MISSING;   // ADR uncertainty, m
    double carrierPhaseState = MISSING;         // ADR state bit field
    double pseudorangeRateUncertainty = MISSING;
    double ifb = MISSING;
    double ifbUncertainty = MISSING;
    double multipath = MISSING;
    double satTime = MISSING;
    double satTimeUncertainty = MISSING;
    double satIfb = MISSING;
    double satIfbUncertainty = MISSING;
    double snrDb = MISSING;
    double state = MISSING;
    double timeOffset = MISSING;
    double agcDb = MISSING;                     // automatic gain control level, dB

    /** @param freqHz the reported carrier frequency, or the assumed primary one if unreported */
    @SuppressWarnings("deprecation") // per-signal AGC is deprecated (API 33) but still reported
    static SignalMeasurement from(GnssMeasurement m, GnssMath.Band band, double freqHz) {
        SignalMeasurement s = new SignalMeasurement();
        s.freqBand = band.name();
        s.isF2 = band.isF2;
        s.freq = freqHz;
        if (m.hasCodeType()) s.codeType = m.getCodeType();
        s.adrMeters = m.getAccumulatedDeltaRangeMeters();
        s.carrierPhase = GnssMath.carrierPhaseCycles(s.adrMeters, s.freq);
        s.carrierPhaseUncertainty = m.getAccumulatedDeltaRangeUncertaintyMeters();
        s.carrierPhaseState = m.getAccumulatedDeltaRangeState();
        s.pseudorangeRate = m.getPseudorangeRateMetersPerSecond();
        s.pseudorangeRateUncertainty = m.getPseudorangeRateUncertaintyMetersPerSecond();
        s.cn0 = m.getCn0DbHz();
        if (m.hasBasebandCn0DbHz()) s.basebandCn0 = m.getBasebandCn0DbHz();
        if (m.hasFullInterSignalBiasNanos()) s.ifb = m.getFullInterSignalBiasNanos();
        if (m.hasFullInterSignalBiasUncertaintyNanos()) s.ifbUncertainty = m.getFullInterSignalBiasUncertaintyNanos();
        s.multipath = m.getMultipathIndicator();
        s.satTime = m.getReceivedSvTimeNanos();
        s.satTimeUncertainty = m.getReceivedSvTimeUncertaintyNanos();
        if (m.hasSatelliteInterSignalBiasNanos()) s.satIfb = m.getSatelliteInterSignalBiasNanos();
        if (m.hasSatelliteInterSignalBiasUncertaintyNanos()) s.satIfbUncertainty = m.getSatelliteInterSignalBiasUncertaintyNanos();
        if (m.hasSnrInDb()) s.snrDb = m.getSnrInDb();
        s.state = m.getState();
        s.timeOffset = m.getTimeOffsetNanos();
        if (m.hasAutomaticGainControlLevelDb()) s.agcDb = m.getAutomaticGainControlLevelDb();
        return s;
    }

    /** True if the carrier phase is tracked continuously (valid, no reset, no cycle slip). */
    boolean hasValidCarrierPhase() {
        if (carrierPhaseState == MISSING) return false;
        int st = (int) carrierPhaseState;
        return (st & GnssMeasurement.ADR_STATE_VALID) != 0
                && (st & (GnssMeasurement.ADR_STATE_RESET | GnssMeasurement.ADR_STATE_CYCLE_SLIP)) == 0;
    }

    /** True if satTime is a full, unambiguous time of week, so a pseudorange can be formed. */
    boolean hasFullSatTime() {
        if (state == MISSING || satTime == MISSING || timeOffset == MISSING) return false;
        int st = (int) state;
        return (st & (GnssMeasurement.STATE_TOW_DECODED | GnssMeasurement.STATE_TOW_KNOWN)) != 0
                && (st & GnssMeasurement.STATE_MSEC_AMBIGUOUS) == 0;
    }

    /** When a satellite reports two signals on the same band, keep the one with valid phase, then higher C/N0. */
    boolean isBetterThan(SignalMeasurement other) {
        boolean mine = hasValidCarrierPhase();
        if (mine != other.hasValidCarrierPhase()) return mine;
        return cn0 > other.cn0;
    }

    static void appendCsvHeader(StringBuilder sb, String prefix) {
        for (String col : COLUMNS) sb.append(',').append(prefix).append(col);
    }

    void appendCsv(StringBuilder sb) {
        csv(sb, freqBand);
        csv(sb, freq);
        csv(sb, codeType);
        csv(sb, carrierPhase);
        csv(sb, pseudorangeRate);
        csv(sb, cn0);
        csv(sb, basebandCn0);
        csv(sb, carrierPhaseUncertainty);
        csv(sb, carrierPhaseState);
        csv(sb, pseudorangeRateUncertainty);
        csv(sb, ifb);
        csv(sb, ifbUncertainty);
        csv(sb, multipath);
        csv(sb, satTime);
        csv(sb, satTimeUncertainty);
        csv(sb, satIfb);
        csv(sb, satIfbUncertainty);
        csv(sb, snrDb);
        csv(sb, state);
        csv(sb, timeOffset);
        csv(sb, agcDb);
    }

    // Missing values are written as empty fields, which pandas, MATLAB and Excel all read as missing.

    /** Appends ",value", or just "," if the value is missing. */
    static void csv(StringBuilder sb, double value) {
        sb.append(',');
        if (value != MISSING && !Double.isNaN(value)) sb.append(value);
    }

    /** Appends ",text", or just "," if the text is missing. */
    static void csv(StringBuilder sb, String text) {
        sb.append(',');
        if (text != null && !MISSING_TEXT.equals(text)) sb.append(text);
    }
}
