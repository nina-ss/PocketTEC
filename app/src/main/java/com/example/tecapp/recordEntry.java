package com.example.tecapp;

public class recordEntry {
    String satellite = "??";
    String timestamp = "??";
    //f1 fields
    String f1_freqBand = "??";
    double f1_freq = -999;
    String f1_codeType = "??";
    double f1_carrierPhase = -999;
    double f1_pseudorangeRate = -999;
    double f1_cn0 = -999;
    double f1_basebandCn0 = -999;
    double f1_carrierPhaseUncertainty = -999;
    double f1_carrierPhaseState = -999;
    double f1_PseudorangeRateUncertainty = -999;
    double f1_IFB = -999;
    double f1_IFBUncertainty = -999;
    double f1_multipath = -999;
    double f1_satTime = -999;
    double f1_satTimeUncertainty = -999;
    double f1_satIFB = -999;
    double f1_satIFBUncertainty = -999;
    double f1_SNRdB = -999;
    double f1_state = -999;
    double f1_timeOffset = -999;

    //f2 fields
    String f2_freqBand = "??";
    double f2_freq = -999;
    String f2_codeType = "??";
    double f2_carrierPhase = -999;
    double f2_pseudorangeRate = -999;
    double f2_cn0 = -999;
    double f2_basebandCn0 = -999;
    double f2_carrierPhaseUncertainty = -999;
    double f2_carrierPhaseState = -999;
    double f2_PseudorangeRateUncertainty = -999;
    double f2_IFB = -999;
    double f2_IFBUncertainty = -999;
    double f2_multipath = -999;
    double f2_satTime = -999;
    double f2_satTimeUncertainty = -999;
    double f2_satIFB = -999;
    double f2_satIFBUncertainty = -999;
    double f2_SNRdB = -999;
    double f2_state = -999;
    double f2_timeOffset = -999;
    boolean F2_first;

    double TEC;

    recordEntry(boolean isF2, String satellite, String timestamp, String freqBand, double freq, String codeType, double carrierPhase,
                double pseudorangeRate, double cn0, double basebandCn0, double carrierPhaseUncertainty,
                double carrierPhaseState, double PseudorangeRateUncertainty, double IFB, double IFBUncertainty,
                double multipath, double satTime, double satTimeUncertainty, double satIFB, double satIFBUncertainty,
                double SNRdB, double state, double timeOffset) {
        this.satellite = satellite;
        this.timestamp = timestamp;
        this.F2_first = isF2;
        if (isF2) {
            this.f2_freqBand = freqBand;
            this.f2_freq = freq;
            this.f2_codeType = codeType;
            this.f2_carrierPhase = carrierPhase;
            this.f2_pseudorangeRate = pseudorangeRate;
            this.f2_cn0 = cn0;
            this.f2_basebandCn0 = basebandCn0;
            this.f2_carrierPhaseUncertainty = carrierPhaseUncertainty;
            this.f2_carrierPhaseState = carrierPhaseState;
            this.f2_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
            this.f2_IFB = IFB;
            this.f2_IFBUncertainty = IFBUncertainty;
            this.f2_multipath = multipath;
            this.f2_satTime = satTime;
            this.f2_satTimeUncertainty = satTimeUncertainty;
            this.f2_satIFB = satIFB;
            this.f2_satIFBUncertainty = satIFBUncertainty;
            this.f2_SNRdB = SNRdB;
            this.f2_state = state;
            this.f2_timeOffset = timeOffset;
        } else {

            this.f1_freqBand = freqBand;
            this.f1_freq = freq;
            this.f1_codeType = codeType;
            this.f1_carrierPhase = carrierPhase;
            this.f1_pseudorangeRate = pseudorangeRate;
            this.f1_cn0 = cn0;
            this.f1_basebandCn0 = basebandCn0;
            this.f1_carrierPhaseUncertainty = carrierPhaseUncertainty;
            this.f1_carrierPhaseState = carrierPhaseState;
            this.f1_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
            this.f1_IFB = IFB;
            this.f1_IFBUncertainty = IFBUncertainty;
            this.f1_multipath = multipath;
            this.f1_satTime = satTime;
            this.f1_satTimeUncertainty = satTimeUncertainty;
            this.f1_satIFB = satIFB;
            this.f1_satIFBUncertainty = satIFBUncertainty;
            this.f1_SNRdB = SNRdB;
            this.f1_state = state;
            this.f1_timeOffset = timeOffset;
        }
    }

    void addF2(String freqBand, double freq, String codeType, double carrierPhase,
               double pseudorangeRate, double cn0, double basebandCn0, double carrierPhaseUncertainty,
               double carrierPhaseState, double PseudorangeRateUncertainty, double IFB, double IFBUncertainty,
               double multipath, double satTime, double satTimeUncertainty, double satIFB, double satIFBUncertainty,
               double SNRdB, double state, double timeOffset) {
        if (!this.F2_first) {
            this.f2_freqBand = freqBand;
            this.f2_freq = freq;
            this.f2_codeType = codeType;
            this.f2_carrierPhase = carrierPhase;
            this.f2_pseudorangeRate = pseudorangeRate;
            this.f2_cn0 = cn0;
            this.f2_basebandCn0 = basebandCn0;
            this.f2_carrierPhaseUncertainty = carrierPhaseUncertainty;
            this.f2_carrierPhaseState = carrierPhaseState;
            this.f2_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
            this.f2_IFB = IFB;
            this.f2_IFBUncertainty = IFBUncertainty;
            this.f2_multipath = multipath;
            this.f2_satTime = satTime;
            this.f2_satTimeUncertainty = satTimeUncertainty;
            this.f2_satIFB = satIFB;
            this.f2_satIFBUncertainty = satIFBUncertainty;
            this.f2_SNRdB = SNRdB;
            this.f2_state = state;
            this.f2_timeOffset = timeOffset;
        } else {
            this.f1_freqBand = freqBand;
            this.f1_freq = freq;
            this.f1_codeType = codeType;
            this.f1_carrierPhase = carrierPhase;
            this.f1_pseudorangeRate = pseudorangeRate;
            this.f1_cn0 = cn0;
            this.f1_basebandCn0 = basebandCn0;
            this.f1_carrierPhaseUncertainty = carrierPhaseUncertainty;
            this.f1_carrierPhaseState = carrierPhaseState;
            this.f1_PseudorangeRateUncertainty = PseudorangeRateUncertainty;
            this.f1_IFB = IFB;
            this.f1_IFBUncertainty = IFBUncertainty;
            this.f1_multipath = multipath;
            this.f1_satTime = satTime;
            this.f1_satTimeUncertainty = satTimeUncertainty;
            this.f1_satIFB = satIFB;
            this.f1_satIFBUncertainty = satIFBUncertainty;
            this.f1_SNRdB = SNRdB;
            this.f1_state = state;
            this.f1_timeOffset = timeOffset;
        }

    }

    void calcTEC() {
        this.TEC = (f1_carrierPhase * f2_freq - f2_carrierPhase * f1_freq) * (3e8 / 40.3) * (f1_freq * f2_freq) / (f1_freq * f1_freq - f2_freq * f2_freq) * 1e-16;
    }

}
