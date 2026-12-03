package com.example.tecapp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Copies a recording without the receiver's location, for "Share a recording". Pure Java so it
 * can be unit tested.
 */
final class LocationFilter {

    /**
     * The receiver position, plus the raw measurements a specialist could recompute it from: full
     * pseudoranges (satTime) give it to a few meters, Doppler and carrier phase to roughly tens of
     * meters to a few km. TEC, prTEC, C/N0 and tracking state don't constrain it and are kept.
     */
    static final List<String> DROPPED_COLUMNS = Collections.unmodifiableList(Arrays.asList(
            "latitude", "longitude", "altitude", "locationAccuracy",
            "f1_satTime", "f2_satTime", "f1_satTimeUncertainty", "f2_satTimeUncertainty",
            "f1_dopplerShift", "f2_dopplerShift",
            "f1_PseudorangeRateUncertainty", "f2_PseudorangeRateUncertainty",
            "f1_carrierPhase", "f2_carrierPhase",
            "f1_carrierPhaseUncertainty", "f2_carrierPhaseUncertainty"));

    /** Rounded to whole degrees: fractional az/el of several satellites could pin down the position. */
    static final List<String> WHOLE_DEGREE_COLUMNS = Arrays.asList("azimuth", "elevation");

    private LocationFilter() {}

    /** Copies {@code in} to {@code out} with the location columns removed. Does not close either. */
    static void write(BufferedReader in, Writer out) throws IOException {
        String header = in.readLine();
        if (header == null) return;
        String[] columns = header.split(",", -1);
        boolean[] keep = new boolean[columns.length];
        boolean[] round = new boolean[columns.length];
        for (int i = 0; i < columns.length; i++) {
            keep[i] = !DROPPED_COLUMNS.contains(columns[i]);
            round[i] = WHOLE_DEGREE_COLUMNS.contains(columns[i]);
        }
        out.write(join(columns, keep, null));
        String line;
        while ((line = in.readLine()) != null) {
            if (!line.isEmpty()) out.write(join(line.split(",", -1), keep, round));
        }
    }

    private static String join(String[] fields, boolean[] keep, boolean[] round) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (int i = 0; i < fields.length; i++) {
            if (i < keep.length && !keep[i]) continue;
            if (!first) sb.append(',');
            first = false;
            sb.append(round != null && i < round.length && round[i] ? wholeDegrees(fields[i]) : fields[i]);
        }
        return sb.append('\n').toString();
    }

    /** "123.6" -> "124"; empty stays empty. */
    static String wholeDegrees(String value) {
        if (value.isEmpty()) return value;
        try {
            return String.format(Locale.US, "%.0f", Math.round(Double.parseDouble(value)) + 0.0);
        } catch (NumberFormatException e) {
            return "";
        }
    }
}
