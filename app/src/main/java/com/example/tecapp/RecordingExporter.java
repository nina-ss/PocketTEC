package com.example.tecapp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Turns a recording (the full CSV, with exact location) into its shareable variants. Pure Java so
 * it can be unit tested; the service supplies the output streams (plain and gzipped).
 */
final class RecordingExporter {

    /** Lat/lon rounding of the coarse variant, in degrees (0.1° ≈ 11 km). */
    static final double COARSE_LATLON_DEG = 0.1;
    /** Altitude rounding of the coarse variant, in meters. */
    static final double COARSE_ALTITUDE_M = 100;

    /**
     * Raw measurements that let a specialist recompute the receiver position precisely, so the
     * coarse and no-location variants leave them out: full pseudoranges (satTime) give a position
     * to a few meters, and Doppler / carrier phase to roughly tens of meters to a few kilometers.
     * TEC, prTEC, C/N0 and tracking state don't constrain the position and are kept.
     */
    static final List<String> PRECISE_RANGING_COLUMNS = Collections.unmodifiableList(Arrays.asList(
            "f1_satTime", "f2_satTime", "f1_satTimeUncertainty", "f2_satTimeUncertainty",
            "f1_dopplerShift", "f2_dopplerShift",
            "f1_PseudorangeRateUncertainty", "f2_PseudorangeRateUncertainty",
            "f1_carrierPhase", "f2_carrierPhase",
            "f1_carrierPhaseUncertainty", "f2_carrierPhaseUncertainty"));

    /** One shareable version of a recording. */
    enum Variant {
        /** Everything, including the exact location. */
        FULL(""),
        /** Location rounded to ~11 km, precise ranging removed, az/el in whole degrees. */
        COARSE("_coarse"),
        /** No location at all, precise ranging removed, az/el in whole degrees. */
        NO_LOCATION("_nolocation");

        /** File-name suffix, e.g. IONOWATCH_…_coarse.csv. */
        final String suffix;

        Variant(String suffix) {
            this.suffix = suffix;
        }

        /** Columns this variant removes. */
        Set<String> dropped() {
            Set<String> drop = new HashSet<>();
            if (this == FULL) return drop;
            drop.addAll(PRECISE_RANGING_COLUMNS);
            drop.add("locationAccuracy");
            if (this == NO_LOCATION) drop.addAll(Arrays.asList("latitude", "longitude", "altitude"));
            return drop;
        }

        /** Per-column value changes (rounding) for this variant. */
        Map<String, UnaryOperator<String>> rounding() {
            Map<String, UnaryOperator<String>> r = new LinkedHashMap<>();
            if (this == FULL) return r;
            // Phones may report fractional az/el; whole degrees only constrain the location to a region.
            r.put("azimuth", v -> roundTo(v, 1, "%.0f"));
            r.put("elevation", v -> roundTo(v, 1, "%.0f"));
            if (this == COARSE) {
                r.put("latitude", v -> roundTo(v, COARSE_LATLON_DEG, "%.1f"));
                r.put("longitude", v -> roundTo(v, COARSE_LATLON_DEG, "%.1f"));
                r.put("altitude", v -> roundTo(v, COARSE_ALTITUDE_M, "%.0f"));
            }
            return r;
        }

        /** Variant for a file-name stem (without .csv/.csv.gz), or FULL if it has no known suffix. */
        static Variant ofStem(String stem) {
            for (Variant v : values()) if (v != FULL && stem.endsWith(v.suffix)) return v;
            return FULL;
        }
    }

    private RecordingExporter() {}

    /** Rounds a numeric field to a multiple of {@code step}; empty stays empty. */
    static String roundTo(String value, double step, String format) {
        if (value == null || value.isEmpty()) return value;
        try {
            double rounded = Math.round(Double.parseDouble(value) / step) * step;
            return String.format(Locale.US, format, rounded + 0.0); // + 0.0 turns -0.0 into 0.0
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /**
     * Copies {@code in} line by line to every variant's writers, each with its columns dropped and
     * rounded. Does not close anything.
     */
    static void export(BufferedReader in, Map<Variant, List<Writer>> outputs) throws IOException {
        String header = in.readLine();
        if (header == null) return;
        String[] columns = header.split(",", -1);
        Map<Variant, Transform> transforms = new LinkedHashMap<>();
        for (Variant v : outputs.keySet()) transforms.put(v, new Transform(v, columns));

        for (Map.Entry<Variant, List<Writer>> e : outputs.entrySet()) {
            String out = transforms.get(e.getKey()).header(columns) + "\n";
            for (Writer w : e.getValue()) w.write(out);
        }
        String line;
        while ((line = in.readLine()) != null) {
            if (line.isEmpty()) continue;
            String[] fields = line.split(",", -1);
            for (Map.Entry<Variant, List<Writer>> e : outputs.entrySet()) {
                String out = transforms.get(e.getKey()).row(fields) + "\n";
                for (Writer w : e.getValue()) w.write(out);
            }
        }
    }

    /** Column plan for one variant, resolved against the file's header. */
    private static final class Transform {
        private final boolean[] keep;
        private final List<UnaryOperator<String>> change = new ArrayList<>();

        Transform(Variant v, String[] columns) {
            Set<String> drop = v.dropped();
            Map<String, UnaryOperator<String>> rounding = v.rounding();
            keep = new boolean[columns.length];
            for (int i = 0; i < columns.length; i++) {
                keep[i] = !drop.contains(columns[i]);
                change.add(rounding.get(columns[i]));
            }
        }

        String header(String[] columns) {
            return join(columns, false);
        }

        String row(String[] fields) {
            return join(fields, true);
        }

        private String join(String[] fields, boolean apply) {
            StringBuilder sb = new StringBuilder();
            boolean first = true;
            for (int i = 0; i < fields.length; i++) {
                if (i < keep.length && !keep[i]) continue;
                String f = fields[i];
                if (apply && i < change.size() && change.get(i) != null) f = change.get(i).apply(f);
                if (!first) sb.append(',');
                sb.append(f);
                first = false;
            }
            return sb.toString();
        }
    }
}
