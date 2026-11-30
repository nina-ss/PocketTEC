package com.example.tecapp;

import android.location.GnssStatus;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A satellite's direction from the receiver, as reported by the GNSS chipset (computed from
 * broadcast ephemeris/almanac and the current fix). Approximate, but plenty for sky plots and
 * elevation masks.
 */
final class SatPosition {

    final String id;          // e.g. "G05"; first char is the constellation
    final float azimuthDeg;   // 0 = north, clockwise
    final float elevationDeg; // 0 = horizon, 90 = zenith

    SatPosition(String id, float azimuthDeg, float elevationDeg) {
        this.id = id;
        this.azimuthDeg = azimuthDeg;
        this.elevationDeg = elevationDeg;
    }

    /** Positions of supported satellites in a status update, one per satellite, keyed by id. */
    static Map<String, SatPosition> fromStatus(GnssStatus status) {
        // GnssStatus lists each signal separately; keep one position per satellite.
        Map<String, SatPosition> bySatellite = new LinkedHashMap<>();
        for (int i = 0; i < status.getSatelliteCount(); i++) {
            int constellation = status.getConstellationType(i);
            if (!GnssMath.isSupportedConstellation(constellation)) continue;
            float az = status.getAzimuthDegrees(i);
            float el = status.getElevationDegrees(i);
            // Without orbit data the chipset reports 0/0, which isn't a real position.
            boolean hasOrbit = status.hasEphemerisData(i) || status.hasAlmanacData(i);
            if (el < 0 || (!hasOrbit && az == 0 && el == 0)) continue;
            String id = GnssMath.satelliteId(constellation, status.getSvid(i));
            bySatellite.put(id, new SatPosition(id, az, el));
        }
        return bySatellite;
    }
}
