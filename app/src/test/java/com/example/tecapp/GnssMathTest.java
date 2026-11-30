package com.example.tecapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.location.GnssMeasurement;
import android.location.GnssStatus;

import org.junit.Test;

import java.time.Instant;

public class GnssMathTest {

    private static final double F_L1 = 1575.42e6;
    private static final double F_L5 = 1176.45e6;

    // ---------------------------------------------------------------- TEC

    @Test
    public void relativeTec_recoversInjectedIonosphere() {
        double tecu = 12.5;
        double range = 2.2e7;
        // The ionosphere advances carrier phase by 40.3·TEC/f².
        double adr1 = range - GnssMath.IONO_CONSTANT * tecu * GnssMath.TECU / (F_L1 * F_L1);
        double adr2 = range - GnssMath.IONO_CONSTANT * tecu * GnssMath.TECU / (F_L5 * F_L5);
        assertEquals(tecu, GnssMath.relativeTecu(adr1, F_L1, adr2, F_L5), 1e-6);
    }

    @Test
    public void relativeTec_matchesOriginalCycleFormula() {
        double adr1 = 1234.567, adr2 = 1230.0;
        double c = GnssMath.SPEED_OF_LIGHT;
        double p1 = GnssMath.carrierPhaseCycles(adr1, F_L1);
        double p2 = GnssMath.carrierPhaseCycles(adr2, F_L5);
        double original = (p1 * F_L5 - p2 * F_L1) * (c / 40.3) * (F_L1 * F_L5)
                / (F_L1 * F_L1 - F_L5 * F_L5) * 1e-16;
        assertEquals(original, GnssMath.relativeTecu(adr1, F_L1, adr2, F_L5), 1e-9);
    }

    @Test
    public void pseudorangeTec_recoversInjectedIonosphere() {
        double tecu = 12.5;
        double range = 2.2e7;
        double tRxNanos = 1e9;
        // The ionosphere delays the code by 40.3·TEC/f².
        double p1 = range + GnssMath.IONO_CONSTANT * tecu * GnssMath.TECU / (F_L1 * F_L1);
        double p2 = range + GnssMath.IONO_CONSTANT * tecu * GnssMath.TECU / (F_L5 * F_L5);
        double sat1 = tRxNanos - p1 / GnssMath.SPEED_OF_LIGHT * 1e9;
        double sat2 = tRxNanos - p2 / GnssMath.SPEED_OF_LIGHT * 1e9;
        double dp = GnssMath.pseudorangeDifferenceMeters(sat1, 0, sat2, 0);
        assertEquals(p2 - p1, dp, 1e-4);
        assertEquals(tecu, GnssMath.pseudorangeTecu(p1, F_L1, p2, F_L5), 1e-6);
    }

    @Test
    public void relativeTec_sameFrequencyIsNaN() {
        assertTrue(Double.isNaN(GnssMath.relativeTecu(1, F_L1, 2, F_L1)));
    }

    // ---------------------------------------------------------------- time

    @Test
    public void gpsEpochMapsToUnixEpochOffset() {
        assertEquals(GnssMath.GPS_EPOCH_UNIX_MILLIS, GnssMath.gpsNanosToUnixMillis(0, 0));
    }

    @Test
    public void gpsTimeConvertsToUtcWithLeapSeconds() {
        long utcMillis = Instant.parse("2026-03-21T17:38:51.415Z").toEpochMilli();
        long gpsNanos = (utcMillis - GnssMath.GPS_EPOCH_UNIX_MILLIS + 18_000L) * 1_000_000L + 123_456L;
        assertEquals(utcMillis, GnssMath.gpsNanosToUnixMillis(gpsNanos, 18));
    }

    @Test
    public void subSecondEpochsAreNotRoundedTogether() {
        // Epochs 0.90 s and 1.02 s apart from a whole second must stay distinct and keep their order.
        long base = 1_400_000_000L * 1_000_000_000L;
        long a = GnssMath.gpsNanosToUnixMillis(base + 900_000_000L, 18);
        long b = GnssMath.gpsNanosToUnixMillis(base + 1_020_000_000L, 18);
        assertEquals(120, b - a);
    }

    // ---------------------------------------------------------------- bands

    @Test
    public void classifiesSupportedBands() {
        assertSame(GnssMath.Band.L1, GnssMath.classifyBand(GnssStatus.CONSTELLATION_GPS, F_L1));
        assertSame(GnssMath.Band.L5, GnssMath.classifyBand(GnssStatus.CONSTELLATION_GPS, F_L5));
        assertSame(GnssMath.Band.L5, GnssMath.classifyBand(GnssStatus.CONSTELLATION_QZSS, F_L5));
        assertSame(GnssMath.Band.E1, GnssMath.classifyBand(GnssStatus.CONSTELLATION_GALILEO, F_L1));
        assertSame(GnssMath.Band.E5a, GnssMath.classifyBand(GnssStatus.CONSTELLATION_GALILEO, F_L5));
        assertSame(GnssMath.Band.B1I, GnssMath.classifyBand(GnssStatus.CONSTELLATION_BEIDOU, 1561.098e6));
        assertSame(GnssMath.Band.B1C, GnssMath.classifyBand(GnssStatus.CONSTELLATION_BEIDOU, F_L1));
        assertSame(GnssMath.Band.B2a, GnssMath.classifyBand(GnssStatus.CONSTELLATION_BEIDOU, F_L5));
        assertTrue(GnssMath.Band.L5.isF2);
        assertFalse(GnssMath.Band.L1.isF2);
    }

    @Test
    public void rejectsUnsupportedSignals() {
        assertNull(GnssMath.classifyBand(GnssStatus.CONSTELLATION_GLONASS, 1602e6));
        assertNull(GnssMath.classifyBand(GnssStatus.CONSTELLATION_SBAS, F_L1));
        assertNull(GnssMath.classifyBand(GnssStatus.CONSTELLATION_GPS, 1227.60e6)); // L2
        assertNull(GnssMath.classifyBand(GnssStatus.CONSTELLATION_GPS, 0));
    }

    @Test
    public void unreportedFrequencyMeansPrimarySignal() {
        assertSame(GnssMath.Band.L1, GnssMath.classifyBand(GnssStatus.CONSTELLATION_GPS,
                GnssMath.primaryFrequencyHz(GnssStatus.CONSTELLATION_GPS)));
        assertSame(GnssMath.Band.E1, GnssMath.classifyBand(GnssStatus.CONSTELLATION_GALILEO,
                GnssMath.primaryFrequencyHz(GnssStatus.CONSTELLATION_GALILEO)));
        assertSame(GnssMath.Band.B1I, GnssMath.classifyBand(GnssStatus.CONSTELLATION_BEIDOU,
                GnssMath.primaryFrequencyHz(GnssStatus.CONSTELLATION_BEIDOU)));
        assertNull(GnssMath.classifyBand(GnssStatus.CONSTELLATION_GLONASS,
                GnssMath.primaryFrequencyHz(GnssStatus.CONSTELLATION_GLONASS)));
    }

    @Test
    public void satelliteIds() {
        assertEquals("G05", GnssMath.satelliteId(GnssStatus.CONSTELLATION_GPS, 5));
        assertEquals("E12", GnssMath.satelliteId(GnssStatus.CONSTELLATION_GALILEO, 12));
        assertEquals("C30", GnssMath.satelliteId(GnssStatus.CONSTELLATION_BEIDOU, 30));
    }

    // ---------------------------------------------------------------- record pairing

    private static SignalMeasurement signal(GnssMath.Band band, double cn0, boolean validPhase, double adr) {
        SignalMeasurement s = new SignalMeasurement();
        s.freqBand = band.name();
        s.isF2 = band.isF2;
        s.freq = band.centerHz;
        s.cn0 = cn0;
        s.adrMeters = adr;
        s.carrierPhaseState = validPhase ? GnssMeasurement.ADR_STATE_VALID : 0;
        return s;
    }

    @Test
    public void pairsBothBandsAndComputesTec() {
        RecordEntry e = new RecordEntry("G05", "t", 1);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10));
        e.offer(signal(GnssMath.Band.L5, 35, true, 9));
        e.calcTec();
        assertEquals(GnssMath.relativeTecu(10, F_L1, 9, F_L5), e.tec, 1e-12);
    }

    @Test
    public void duplicateSameBandSignalDoesNotBecomeF2() {
        // e.g. GPS L1 C/A + L1C on the same satellite: both are f1, so no divide-by-zero TEC.
        RecordEntry e = new RecordEntry("G05", "t", 1);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10));
        e.offer(signal(GnssMath.Band.L1, 45, true, 11));
        assertNull(e.f2);
        assertEquals(45, e.f1.cn0, 0);
        e.calcTec();
        assertEquals(RecordEntry.MISSING, e.tec, 0);
    }

    @Test
    public void prefersValidCarrierPhaseOverHigherCn0() {
        RecordEntry e = new RecordEntry("G05", "t", 1);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10));
        e.offer(signal(GnssMath.Band.L1, 50, false, 11));
        assertEquals(40, e.f1.cn0, 0);
    }

    @Test
    public void noTecWithoutValidPhaseOnBothBands() {
        RecordEntry e = new RecordEntry("G05", "t", 1);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10));
        e.offer(signal(GnssMath.Band.L5, 35, false, 9));
        e.calcTec();
        assertEquals(RecordEntry.MISSING, e.tec, 0);
    }

    @Test
    public void pseudorangeTecNeedsFullSatelliteTimeOnBothBands() {
        RecordEntry e = new RecordEntry("G05", "t", 1);
        SignalMeasurement l1 = signal(GnssMath.Band.L1, 40, true, 10);
        SignalMeasurement l5 = signal(GnssMath.Band.L5, 35, true, 9);
        int tow = GnssMeasurement.STATE_CODE_LOCK | GnssMeasurement.STATE_TOW_DECODED;
        l1.state = tow; l1.timeOffset = 0; l1.satTime = 1e9;
        l5.state = tow; l5.timeOffset = 0; l5.satTime = 1e9 - 1; // P5 − P1 = 1 ns ≈ 0.3 m
        e.offer(l1);
        e.offer(l5);
        e.calcTec();
        assertEquals(GnssMath.pseudorangeTecu(0, F_L1, 0.299792458, F_L5), e.prTec, 1e-6);

        l5.state = GnssMeasurement.STATE_CODE_LOCK | GnssMeasurement.STATE_MSEC_AMBIGUOUS;
        e.calcTec();
        assertEquals(RecordEntry.MISSING, e.prTec, 0);
        assertTrue(e.tec != RecordEntry.MISSING); // carrier-phase TEC doesn't depend on it
    }

    @Test
    public void missingStateIsNotTreatedAsValid() {
        // -999 has the ADR_STATE_VALID bit set when cast to int; it must still count as invalid.
        assertFalse(new SignalMeasurement().hasValidCarrierPhase());
    }

    @Test
    public void trailingColumnsArePositionPrTecAndReceiverLocation() {
        RecordEntry e = new RecordEntry("G05", "2026-01-01 00:00:00.000", 1);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10));
        String clockEmpty = ",,,,,,,,,,,,,,,"; // no clock: 15 empty cells
        assertTrue(RecordEntry.csvHeader().endsWith(
                ",gpsTimeNanos,azimuth,elevation,prTEC,latitude,longitude,altitude,locationAccuracy"
                        + ",clockTimeNanos,clockTimeUncertaintyNanos,clockFullBiasNanos,clockBiasNanos"
                        + ",clockBiasUncertaintyNanos,clockDriftNanosPerSecond,clockDriftUncertaintyNanosPerSecond"
                        + ",clockLeapSecond,clockDiscontinuityCount,clockElapsedRealtimeNanos"
                        + ",clockElapsedRealtimeUncertaintyNanos,isbReferenceConstellation"
                        + ",isbReferenceCarrierFrequencyHz,isbReferenceCodeType,isFullTracking"));
        assertTrue(e.toCsvRow().endsWith(",1,,,,,,," + clockEmpty)); // nothing known yet: empty fields
        e.setPosition(new SatPosition("G05", 123.5f, 45.25f));
        e.setReceiverLocation(42.35, -71.1, 12.5, 3.0);
        assertTrue(e.toCsvRow(), e.toCsvRow().endsWith(",1,123.5,45.25,,42.35,-71.1,12.5,3.0" + clockEmpty));
    }

    @Test
    public void clockColumnsKeepFullPrecision() {
        RecordEntry e = new RecordEntry("G05", "2026-01-01 00:00:00.000", 1);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10));
        EpochClock k = new EpochClock();
        k.timeNanos = 11105000000L;
        k.fullBiasNanos = -1480019112481364510L; // 19 digits: must not go through a double
        k.biasNanos = 0.25;
        k.discontinuityCount = 152;
        k.isbReferenceCodeType = "C";
        k.isFullTracking = 1;
        k.driftNanosPerSecond = Double.NaN; // not finite: empty
        e.clock = k;
        String row = e.toCsvRow();
        assertTrue(row, row.endsWith(",11105000000,,-1480019112481364510,0.25,,,,,152,,,,,C,1"));
        assertEquals(RecordEntry.csvHeader().split(",", -1).length, row.split(",", -1).length);
    }

    @Test
    public void missingValuesAreWrittenAsEmptyFields() {
        RecordEntry e = new RecordEntry("G05", "2026-01-01 00:00:00.000", RecordEntry.MISSING_TIME);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10)); // no f2 band at all
        e.calcTec();
        String row = e.toCsvRow();
        assertFalse(row, row.contains("-999"));
        assertFalse(row, row.contains("??"));
        assertTrue(row, row.startsWith("G05,2026-01-01 00:00:00.000,,L1,"));
        assertEquals(RecordEntry.csvHeader().split(",", -1).length, row.split(",", -1).length);
    }

    @Test
    public void csvRowMatchesHeaderWidth() {
        RecordEntry e = new RecordEntry("G05", "2026-01-01 00:00:00.000", 1);
        e.offer(signal(GnssMath.Band.L1, 40, true, 10));
        int headerCols = RecordEntry.csvHeader().split(",", -1).length;
        assertEquals(headerCols, e.toCsvRow().split(",", -1).length);
        assertTrue(RecordEntry.csvHeader().startsWith("satellite,timestamp,TEC,f1_freqBand"));
    }

    // ---------------------------------------------------------------- export

    private static java.util.Map<RecordingExporter.Variant, String> exportAll(String csv) throws java.io.IOException {
        java.util.Map<RecordingExporter.Variant, java.util.List<java.io.Writer>> outputs = new java.util.LinkedHashMap<>();
        java.util.Map<RecordingExporter.Variant, java.io.StringWriter> sw = new java.util.LinkedHashMap<>();
        for (RecordingExporter.Variant v : RecordingExporter.Variant.values()) {
            java.io.StringWriter w = new java.io.StringWriter();
            sw.put(v, w);
            outputs.put(v, java.util.Collections.singletonList(w));
        }
        RecordingExporter.export(new java.io.BufferedReader(new java.io.StringReader(csv)), outputs);
        java.util.Map<RecordingExporter.Variant, String> out = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<RecordingExporter.Variant, java.io.StringWriter> e : sw.entrySet()) out.put(e.getKey(), e.getValue().toString());
        return out;
    }

    private static java.util.Map<String, String> row(String fileText) {
        String[] lines = fileText.split("\n");
        assertEquals(2, lines.length);
        String[] h = lines[0].split(",", -1), v = lines[1].split(",", -1);
        assertEquals(h.length, v.length);
        java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i < h.length; i++) m.put(h[i], v[i]);
        return m;
    }

    @Test
    public void exportWritesFullCoarseAndNoLocationVariants() throws java.io.IOException {
        RecordEntry e = new RecordEntry("G05", "2026-01-01 00:00:00.000", 1);
        SignalMeasurement l1 = signal(GnssMath.Band.L1, 40, true, 10);
        l1.satTime = 123456789;
        l1.pseudorangeRate = -321.5;
        e.offer(l1);
        e.calcTec();
        e.setPosition(new SatPosition("G05", 123.6f, 45.4f));
        e.setReceiverLocation(42.3719, -71.1024, 12.5, 3.0);
        String csv = RecordEntry.csvHeader() + "\n" + e.toCsvRow() + "\n";
        java.util.Map<RecordingExporter.Variant, String> out = exportAll(csv);

        assertEquals(csv, out.get(RecordingExporter.Variant.FULL));

        java.util.Map<String, String> coarse = row(out.get(RecordingExporter.Variant.COARSE));
        assertEquals("42.4", coarse.get("latitude"));
        assertEquals("-71.1", coarse.get("longitude"));
        assertEquals("0", coarse.get("altitude"));
        assertEquals("124", coarse.get("azimuth"));
        assertEquals("45", coarse.get("elevation"));
        assertFalse(coarse.containsKey("locationAccuracy"));
        for (String c : RecordingExporter.PRECISE_RANGING_COLUMNS) assertFalse(c, coarse.containsKey(c));
        assertTrue(coarse.containsKey("TEC"));
        assertTrue(coarse.containsKey("f1_cn0"));
        assertTrue(coarse.containsKey("f1_carrierPhaseState"));

        java.util.Map<String, String> noLoc = row(out.get(RecordingExporter.Variant.NO_LOCATION));
        for (String c : new String[]{"latitude", "longitude", "altitude", "locationAccuracy"}) assertFalse(c, noLoc.containsKey(c));
        for (String c : RecordingExporter.PRECISE_RANGING_COLUMNS) assertFalse(c, noLoc.containsKey(c));
        assertEquals("124", noLoc.get("azimuth"));
        assertFalse(out.get(RecordingExporter.Variant.NO_LOCATION).contains("42.37"));
        assertFalse(out.get(RecordingExporter.Variant.NO_LOCATION).contains("-321.5"));
    }

    @Test
    public void roundingKeepsEmptyAndAvoidsNegativeZero() {
        assertEquals("", RecordingExporter.roundTo("", 0.1, "%.1f"));
        assertEquals("0.0", RecordingExporter.roundTo("-0.04", 0.1, "%.1f"));
        assertEquals("-0.1", RecordingExporter.roundTo("-0.06", 0.1, "%.1f"));
        assertEquals("200", RecordingExporter.roundTo("151", 100, "%.0f"));
    }

    @Test
    public void variantIsRecognisedFromFileStem() {
        assertSame(RecordingExporter.Variant.COARSE, RecordingExporter.Variant.ofStem("IONOWATCH_2026-01-01_00-00-00_coarse"));
        assertSame(RecordingExporter.Variant.NO_LOCATION, RecordingExporter.Variant.ofStem("IONOWATCH_2026-01-01_00-00-00_nolocation"));
        assertSame(RecordingExporter.Variant.FULL, RecordingExporter.Variant.ofStem("IONOWATCH_2026-01-01_00-00-00"));
    }

    // ---------------------------------------------------------------- encryption

    /** Mirror of tools/ionowatch_crypto.py decrypt, to check the format round-trips. */
    private static byte[] decryptForTest(byte[] blob, java.security.PrivateKey priv, String[] nameOut) throws Exception {
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(blob));
        byte[] magic = new byte[RecordingEncryptor.MAGIC.length];
        in.readFully(magic);
        assertTrue(java.util.Arrays.equals(RecordingEncryptor.MAGIC, magic));
        assertEquals(RecordingEncryptor.VERSION, in.readUnsignedByte());
        in.readFully(new byte[8]);
        byte[] name = new byte[in.readUnsignedShort()];
        in.readFully(name);
        nameOut[0] = new String(name, java.nio.charset.StandardCharsets.UTF_8);
        byte[] wrapped = new byte[in.readUnsignedShort()];
        in.readFully(wrapped);
        byte[] nonce = new byte[12];
        in.readFully(nonce);
        int headerLen = blob.length - in.available();
        javax.crypto.Cipher rsa = javax.crypto.Cipher.getInstance("RSA/ECB/OAEPPadding");
        rsa.init(javax.crypto.Cipher.DECRYPT_MODE, priv, new javax.crypto.spec.OAEPParameterSpec("SHA-256", "MGF1",
                java.security.spec.MGF1ParameterSpec.SHA256, javax.crypto.spec.PSource.PSpecified.DEFAULT));
        byte[] aes = rsa.doFinal(wrapped);
        javax.crypto.Cipher gcm = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        gcm.init(javax.crypto.Cipher.DECRYPT_MODE, new javax.crypto.spec.SecretKeySpec(aes, "AES"),
                new javax.crypto.spec.GCMParameterSpec(128, nonce));
        gcm.updateAAD(java.util.Arrays.copyOf(blob, headerLen));
        return gcm.doFinal(blob, headerLen, blob.length - headerLen);
    }

    @Test
    public void encryptionRoundTripsAndDetectsTampering() throws Exception {
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance("RSA");
        kpg.initialize(3072);
        java.security.KeyPair kp = kpg.generateKeyPair();
        String pem = "-----BEGIN PUBLIC KEY-----\n"
                + java.util.Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(kp.getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----\n";
        java.security.PublicKey pub = RecordingEncryptor.parsePublicKey(pem);
        assertTrue(pub != null);

        byte[] plain = new byte[200_000];
        new java.util.Random(7).nextBytes(plain);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        RecordingEncryptor.encrypt(pub, "IONOWATCH_x_coarse.csv.gz", new java.io.ByteArrayInputStream(plain), out);
        byte[] blob = out.toByteArray();

        String[] name = new String[1];
        assertTrue(java.util.Arrays.equals(plain, decryptForTest(blob, kp.getPrivate(), name)));
        assertEquals("IONOWATCH_x_coarse.csv.gz", name[0]);

        blob[blob.length - 100] ^= 1;
        try {
            decryptForTest(blob, kp.getPrivate(), name);
            throw new AssertionError("tampered file decrypted");
        } catch (javax.crypto.AEADBadTagException expected) {
            // GCM authentication caught the change
        }
    }

    @Test
    public void placeholderOrWeakKeyIsRejected() throws Exception {
        assertNull(RecordingEncryptor.parsePublicKey("NOT CONFIGURED"));
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance("RSA");
        kpg.initialize(1024);
        String weak = "-----BEGIN PUBLIC KEY-----\n"
                + java.util.Base64.getEncoder().encodeToString(kpg.generateKeyPair().getPublic().getEncoded())
                + "\n-----END PUBLIC KEY-----";
        assertNull(RecordingEncryptor.parsePublicKey(weak));
    }
}
