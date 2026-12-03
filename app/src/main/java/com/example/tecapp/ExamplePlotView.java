package com.example.tecapp;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Small illustrative plots for the "?" screen, drawn from synthetic data (not a recording).
 * Pick one with {@code app:example="cp_pr|slip|elevation|daily|multipath|iono_waves"}.
 */
public class ExamplePlotView extends View {

    static final int CP_PR = 0, SLIP = 1, ELEVATION = 2, DAILY = 3, MULTIPATH = 4, IONO_WAVES = 5;

    private final int blue, green, orange;

    private static final class Series {
        final float[] x, y; // NaN in y breaks the line
        final int color;
        final boolean dashed, rightAxis;
        final String label;

        Series(float[] x, float[] y, int color, boolean dashed, boolean rightAxis, String label) {
            this.x = x; this.y = y; this.color = color;
            this.dashed = dashed; this.rightAxis = rightAxis; this.label = label;
        }
    }

    /** Shaded x range (or a dashed vertical line if x0 == x1) with a label at the top. */
    private static final class Band {
        final float x0, x1;
        final String label;

        Band(float x0, float x1, String label) { this.x0 = x0; this.x1 = x1; this.label = label; }
    }

    /** Text at (tx, ty) in data coordinates, with an optional leader line to (ax, ay). */
    private static final class Note {
        final float tx, ty, ax, ay;
        final String text;
        final Paint.Align align;

        Note(float tx, float ty, float ax, float ay, String text, Paint.Align align) {
            this.tx = tx; this.ty = ty; this.ax = ax; this.ay = ay; this.text = text; this.align = align;
        }
    }

    private final List<Series> series = new ArrayList<>();
    private final List<Band> bands = new ArrayList<>();
    private final List<Note> notes = new ArrayList<>();
    private float xMin, xMax, xStep, yMin, yMax, yStep;
    private float y2Min = Float.NaN, y2Max, y2Step;
    private String xLabel = "", yLabel = "", y2Label = "";

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bandPaint = new Paint();
    private final Paint notePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public ExamplePlotView(Context context, AttributeSet attrs) {
        super(context, attrs);
        blue = context.getColor(R.color.plot_blue);
        green = context.getColor(R.color.plot_green);
        orange = context.getColor(R.color.plot_orange);
        gridPaint.setStrokeWidth(dp(1));
        gridPaint.setColor(context.getColor(R.color.chart_grid));
        textPaint.setColor(context.getColor(R.color.text_secondary));
        textPaint.setTextSize(sp(10));
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dp(2));
        linePaint.setStrokeJoin(Paint.Join.ROUND);
        bandPaint.setColor(context.getColor(R.color.plot_band));
        notePaint.setColor(context.getColor(R.color.text_primary));
        notePaint.setTextSize(sp(11));
        notePaint.setStrokeWidth(dp(1));

        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.ExamplePlotView);
        int example = a.getInt(R.styleable.ExamplePlotView_example, CP_PR);
        a.recycle();
        build(example);
    }

    // -------------------------------------------------------------------------
    // Examples (synthetic, chosen to look like real phone data)
    // -------------------------------------------------------------------------

    private void build(int example) {
        switch (example) {
            case SLIP: buildSlip(); break;
            case ELEVATION: buildElevation(); break;
            case DAILY: buildDaily(); break;
            case MULTIPATH: buildWaves(true); break;
            case IONO_WAVES: buildWaves(false); break;
            default: buildCpPr(); break;
        }
    }

    /** Noisy but absolute pseudorange TEC vs smooth but offset carrier-phase TEC, and CP leveled to PR. */
    private void buildCpPr() {
        axes(0, 60, 15, -20, 50, 10, s(R.string.plot_minutes), s(R.string.plot_tecu));
        int n = 121;
        float[] x = new float[n], pr = new float[n], cp = new float[n], leveled = new float[n];
        Random r = new Random(4);
        double sumDiff = 0;
        for (int i = 0; i < n; i++) {
            x[i] = 60f * i / (n - 1);
            float tec = 25 + 6 * x[i] / 60 + 1.5f * (float) Math.sin(x[i] / 9);
            pr[i] = tec + (float) r.nextGaussian() * 5;
            cp[i] = tec - 40 + (float) r.nextGaussian() * 0.05f;
            sumDiff += pr[i] - cp[i];
        }
        float offset = (float) (sumDiff / n);
        for (int i = 0; i < n; i++) leveled[i] = cp[i] + offset;
        series.add(new Series(x, pr, orange, false, false, s(R.string.plot_pr_tec)));
        series.add(new Series(x, cp, blue, false, false, s(R.string.plot_cp_tec)));
        series.add(new Series(x, leveled, green, true, false, s(R.string.plot_cp_leveled)));
        notes.add(new Note(1, 45, Float.NaN, Float.NaN, s(R.string.plot_pr_note), Paint.Align.LEFT));
        notes.add(new Note(1, -3, Float.NaN, Float.NaN, s(R.string.plot_cp_note), Paint.Align.LEFT));
    }

    /** Loss of lock starts a new arc with a new offset; a cycle slip is a jump within an arc. */
    private void buildSlip() {
        axes(0, 60, 15, 0, 25, 5, s(R.string.plot_minutes), s(R.string.plot_tecu));
        int n = 61;
        float[] x = new float[n], y = new float[n];
        Random r = new Random(2);
        for (int i = 0; i < n; i++) {
            x[i] = i;
            float tec = 10 + 0.08f * i + (float) r.nextGaussian() * 0.04f;
            if (i <= 25) y[i] = tec + 2;
            else if (i < 30) y[i] = Float.NaN;
            else y[i] = tec - 6 + (i >= 45 ? 9 : 0);
        }
        series.add(new Series(x, y, blue, false, false, s(R.string.plot_tec_one_sat)));
        bands.add(new Band(25.5f, 29.5f, s(R.string.plot_lock_lost)));
        notes.add(new Note(31, 3, 31, 6.2f, s(R.string.plot_new_offset), Paint.Align.LEFT));
        notes.add(new Note(47, 20, 45, 12, s(R.string.plot_slip_step), Paint.Align.CENTER));
    }

    /** One 6-hour pass under a constant ionosphere: slant TEC mirrors elevation. */
    private void buildElevation() {
        axes(0, 6, 1, 0, 40, 10, s(R.string.plot_hours), s(R.string.plot_tecu));
        y2Min = 0; y2Max = 90; y2Step = 30; y2Label = s(R.string.plot_elevation_deg);
        int n = 121;
        float vtec = 12;
        float[] x = new float[n], slant = new float[n], vert = new float[n], el = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = 6f * i / (n - 1);
            el[i] = 10 + 65 * (float) Math.sin(Math.PI * x[i] / 6);
            slant[i] = vtec * mapping(el[i]);
            vert[i] = vtec;
        }
        series.add(new Series(x, slant, blue, false, false, s(R.string.plot_slant_tec)));
        series.add(new Series(x, vert, green, true, false, s(R.string.plot_vertical_tec)));
        series.add(new Series(x, el, orange, true, true, s(R.string.plot_elevation)));
        notes.add(new Note(0.6f, 37, Float.NaN, Float.NaN, s(R.string.plot_rising), Paint.Align.LEFT));
        notes.add(new Note(5.4f, 37, Float.NaN, Float.NaN, s(R.string.plot_setting), Paint.Align.RIGHT));
    }

    /** Typical vertical TEC over a day at mid-latitude. */
    private void buildDaily() {
        axes(0, 24, 6, 0, 30, 10, s(R.string.plot_local_hour), s(R.string.plot_tecu));
        int n = 97;
        float[] x = new float[n], y = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = 24f * i / (n - 1);
            float d = (x[i] - 14) / 4.5f;
            y[i] = 6 + 19 * (float) Math.exp(-d * d);
        }
        series.add(new Series(x, y, green, false, false, s(R.string.plot_vertical_tec)));
        bands.add(new Band(6, 6, s(R.string.plot_sunrise)));
        bands.add(new Band(18, 18, s(R.string.plot_sunset)));
        notes.add(new Note(14, 26.5f, Float.NaN, Float.NaN, s(R.string.plot_peak), Paint.Align.CENTER));
    }

    /**
     * Waves in leveled TEC with both bands' C/N0 on the right axis. Multipath: short-period waves
     * that also show in f1 C/N0 (not f2). Ionosphere: longer waves, C/N0 flat on both bands.
     */
    private void buildWaves(boolean multipath) {
        axes(0, 40, 10, -1, 3, 1, s(R.string.plot_minutes), s(R.string.plot_tecu));
        y2Min = 0; y2Max = 50; y2Step = 10; y2Label = s(R.string.plot_cn0_dbhz);
        int n = 241;
        float period = multipath ? 4 : 12; // minutes
        float[] x = new float[n], tec = new float[n], cn1 = new float[n], cn2 = new float[n];
        Random r = new Random(multipath ? 5 : 6);
        for (int i = 0; i < n; i++) {
            x[i] = 40f * i / (n - 1);
            double phase = 2 * Math.PI * x[i] / period;
            tec[i] = 0.35f * (float) Math.sin(phase) + (float) r.nextGaussian() * 0.02f;
            cn1[i] = 40 + (multipath ? 3.5f * (float) Math.sin(phase + 0.6) : 0)
                    + (float) r.nextGaussian() * 0.5f;
            cn2[i] = 31 + (float) r.nextGaussian() * 0.5f;
        }
        series.add(new Series(x, tec, blue, false, false, s(R.string.plot_tec_short)));
        series.add(new Series(x, cn1, orange, false, true, s(R.string.plot_f1_cn0)));
        series.add(new Series(x, cn2, green, false, true, s(R.string.plot_f2_cn0)));
        notes.add(new Note(20, 0.75f, Float.NaN, Float.NaN,
                s(multipath ? R.string.plot_waves_in_cn0 : R.string.plot_cn0_flat), Paint.Align.CENTER));
    }

    /** Thin-shell slant/vertical factor at 350 km. */
    private static float mapping(float elevationDeg) {
        double k = 6371.0 / (6371.0 + 350.0) * Math.cos(Math.toRadians(elevationDeg));
        return (float) (1 / Math.sqrt(1 - k * k));
    }

    private void axes(float xMin, float xMax, float xStep, float yMin, float yMax, float yStep,
                      String xLabel, String yLabel) {
        this.xMin = xMin; this.xMax = xMax; this.xStep = xStep;
        this.yMin = yMin; this.yMax = yMax; this.yStep = yStep;
        this.xLabel = xLabel; this.yLabel = yLabel;
    }

    // -------------------------------------------------------------------------
    // Drawing
    // -------------------------------------------------------------------------

    private float left, right, top, bottom;

    private float px(float x) { return left + (x - xMin) / (xMax - xMin) * (right - left); }
    private float py(float y) { return bottom - (y - yMin) / (yMax - yMin) * (bottom - top); }
    private float py2(float y) { return bottom - (y - y2Min) / (y2Max - y2Min) * (bottom - top); }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float line = textPaint.getTextSize();
        boolean twoAxes = !Float.isNaN(y2Min);

        // Legend row, then a units row, then the plot, then x ticks and the x label.
        float legendY = line;
        drawLegend(canvas, legendY);
        float unitsY = legendY + line + dp(6);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(yLabel, 0, unitsY, textPaint);
        if (twoAxes) {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(y2Label, getWidth(), unitsY, textPaint);
        }

        left = Math.max(textPaint.measureText(fmt(yMin)), textPaint.measureText(fmt(yMax))) + dp(6);
        right = getWidth() - (twoAxes ? textPaint.measureText(fmt(y2Max)) + dp(6)
                : textPaint.measureText(fmt(xMax)) / 2 + dp(2)); // room for the last x tick
        top = unitsY + dp(8);
        bottom = getHeight() - 2 * line - dp(8);
        if (right <= left || bottom <= top) return;

        // Shaded bands / marker lines.
        for (Band b : bands) {
            textPaint.setTextAlign(Paint.Align.CENTER);
            float mid = (px(b.x0) + px(b.x1)) / 2;
            if (b.x0 == b.x1) {
                gridPaint.setPathEffect(new DashPathEffect(new float[]{dp(3), dp(3)}, 0));
                canvas.drawLine(mid, top, mid, bottom, gridPaint);
                gridPaint.setPathEffect(null);
            } else {
                canvas.drawRect(px(b.x0), top, px(b.x1), bottom, bandPaint);
            }
            canvas.drawText(b.label, clampText(mid, b.label), top + line, textPaint);
        }

        // Grid and tick labels.
        textPaint.setTextAlign(Paint.Align.RIGHT);
        for (float y = yMin; y <= yMax + 1e-3f; y += yStep) {
            canvas.drawLine(left, py(y), right, py(y), gridPaint);
            canvas.drawText(fmt(y), left - dp(4), py(y) + line / 3, textPaint);
        }
        if (twoAxes) {
            textPaint.setTextAlign(Paint.Align.LEFT);
            for (float y = y2Min; y <= y2Max + 1e-3f; y += y2Step) {
                canvas.drawText(fmt(y), right + dp(4), py2(y) + line / 3, textPaint);
            }
        }
        textPaint.setTextAlign(Paint.Align.CENTER);
        for (float x = xMin; x <= xMax + 1e-3f; x += xStep) {
            canvas.drawText(fmt(x), px(x), bottom + line + dp(3), textPaint);
        }
        canvas.drawText(xLabel, (left + right) / 2, bottom + 2 * line + dp(6), textPaint);

        // Data, clipped to the plot area.
        canvas.save();
        canvas.clipRect(left, top, right, bottom);
        for (Series s : series) {
            linePaint.setColor(s.color);
            linePaint.setPathEffect(s.dashed ? new DashPathEffect(new float[]{dp(5), dp(4)}, 0) : null);
            path.reset();
            boolean pen = false;
            for (int i = 0; i < s.x.length; i++) {
                if (Float.isNaN(s.y[i])) { pen = false; continue; }
                float sx = px(s.x[i]);
                float sy = s.rightAxis ? py2(s.y[i]) : py(s.y[i]);
                if (pen) path.lineTo(sx, sy); else path.moveTo(sx, sy);
                pen = true;
            }
            canvas.drawPath(path, linePaint);
        }
        canvas.restore();

        // Annotations.
        for (Note n : notes) {
            float tx = px(n.tx), ty = py(n.ty);
            if (!Float.isNaN(n.ax)) {
                // Leader from the text edge nearest the anchor (above or below the text).
                float edge = py(n.ay) < ty ? ty - notePaint.getTextSize() : ty + dp(3);
                canvas.drawLine(px(n.ax), edge, px(n.ax), py(n.ay), notePaint);
                canvas.drawCircle(px(n.ax), py(n.ay), dp(2.5f), notePaint);
            }
            notePaint.setTextAlign(n.align);
            canvas.drawText(n.text, tx, ty, notePaint);
        }
    }

    private void drawLegend(Canvas canvas, float baseline) {
        float x = 0;
        float swatch = dp(14);
        textPaint.setTextAlign(Paint.Align.LEFT);
        for (Series s : series) {
            linePaint.setColor(s.color);
            linePaint.setPathEffect(s.dashed ? new DashPathEffect(new float[]{dp(3), dp(2)}, 0) : null);
            float mid = baseline - textPaint.getTextSize() / 3;
            canvas.drawLine(x, mid, x + swatch, mid, linePaint);
            x += swatch + dp(4);
            canvas.drawText(s.label, x, baseline, textPaint);
            x += textPaint.measureText(s.label) + dp(12);
        }
    }

    /** Keeps a centered label inside the plot area. */
    private float clampText(float center, String text) {
        float half = textPaint.measureText(text) / 2;
        return Math.max(left + half, Math.min(right - half, center));
    }

    private static String fmt(float v) {
        return Math.abs(v - Math.round(v)) < 1e-3
                ? String.valueOf(Math.round(v))
                : String.format(Locale.US, "%.1f", v);
    }

    private String s(int res) {
        return getContext().getString(res);
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
