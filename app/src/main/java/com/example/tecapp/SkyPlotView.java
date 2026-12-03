package com.example.tecapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Polar sky plot: north up, east right, horizon at the outer ring, zenith at the centre.
 * Radius is linear in zenith angle (90° − elevation).
 */
public class SkyPlotView extends View {

    /** Constellation prefixes in legend order, with their names and colors. */
    private static final char[] PREFIXES = {'G', 'E', 'C', 'J'};
    private static final String[] NAMES = {"GPS", "Galileo", "BeiDou", "QZSS"};
    private final int[] colors;
    private final int otherColor;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint satPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint satLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint legendPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private List<SatPosition> satellites = new ArrayList<>();
    private char filter = 0;
    /** If set, only this satellite (e.g. "G05") is drawn. */
    private String onlySatellite = null;
    private String emptyText = "";

    public SkyPlotView(Context context, AttributeSet attrs) {
        super(context, attrs);
        colors = new int[]{context.getColor(R.color.plot_blue), context.getColor(R.color.plot_green),
                context.getColor(R.color.plot_orange), context.getColor(R.color.plot_purple)};
        otherColor = context.getColor(R.color.text_primary);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(dp(1));
        gridPaint.setColor(context.getColor(R.color.chart_grid));

        labelPaint.setColor(context.getColor(R.color.text_secondary));
        labelPaint.setTextSize(sp(11));
        labelPaint.setTextAlign(Paint.Align.CENTER);

        legendPaint.set(labelPaint);
        legendPaint.setTextAlign(Paint.Align.LEFT);

        satLabelPaint.setColor(context.getColor(R.color.text_primary));
        satLabelPaint.setTextSize(sp(10));
    }

    void setSatellites(List<SatPosition> satellites) {
        this.satellites = satellites;
        invalidate();
    }

    /** Draw only this satellite (e.g. "G05"), or all if null. */
    void setOnlySatellite(String id) {
        this.onlySatellite = id;
        invalidate();
    }

    /** Satellite-id prefix to show (G, E, C, J), or 0 for all. */
    void setFilter(char filter) {
        this.filter = filter;
        invalidate();
    }

    void setEmptyText(String emptyText) {
        this.emptyText = emptyText;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float legendHeight = sp(11) + dp(8);
        float labelRoom = sp(11) + dp(4); // space outside the horizon ring for N/E/S/W
        float cx = getWidth() / 2f;
        float cy = legendHeight + (getHeight() - legendHeight) / 2f;
        float radius = Math.min(getWidth(), getHeight() - legendHeight) / 2f - labelRoom;
        if (radius <= 0) return;

        drawLegend(canvas);

        // Elevation rings at 0°, 30°, 60°, plus N–S and E–W lines.
        for (int el = 0; el < 90; el += 30) {
            float r = radius * (90 - el) / 90f;
            canvas.drawCircle(cx, cy, r, gridPaint);
            if (el > 0) canvas.drawText(el + "°", cx + dp(12), cy - r + sp(11) + dp(2), labelPaint);
        }
        canvas.drawLine(cx - radius, cy, cx + radius, cy, gridPaint);
        canvas.drawLine(cx, cy - radius, cx, cy + radius, gridPaint);

        // Cardinal labels just outside the horizon ring; baselines adjusted so text is centred.
        float centreShift = -(labelPaint.descent() + labelPaint.ascent()) / 2f;
        canvas.drawText("N", cx, cy - radius - dp(4), labelPaint);
        canvas.drawText("S", cx, cy + radius + dp(4) - labelPaint.ascent(), labelPaint);
        canvas.drawText("E", cx + radius + labelRoom / 2f, cy + centreShift, labelPaint);
        canvas.drawText("W", cx - radius - labelRoom / 2f, cy + centreShift, labelPaint);

        int shown = 0;
        float dot = dp(5);
        for (SatPosition s : satellites) {
            if (filter != 0 && s.id.charAt(0) != filter) continue;
            if (onlySatellite != null && !onlySatellite.equals(s.id)) continue;
            double r = radius * (90 - s.elevationDeg) / 90.0;
            double az = Math.toRadians(s.azimuthDeg);
            float x = (float) (cx + r * Math.sin(az));
            float y = (float) (cy - r * Math.cos(az));
            satPaint.setColor(colorFor(s.id.charAt(0)));
            canvas.drawCircle(x, y, dot, satPaint);
            canvas.drawText(s.id, x + dot + dp(2), y + dot, satLabelPaint);
            shown++;
        }

        if (shown == 0 && !emptyText.isEmpty()) {
            canvas.drawText(emptyText, cx, cy + radius / 2f, labelPaint);
        }
    }

    private void drawLegend(Canvas canvas) {
        float x = 0;
        float y = sp(11);
        float dot = dp(4);
        for (int i = 0; i < PREFIXES.length; i++) {
            if (filter != 0 && filter != PREFIXES[i]) continue;
            satPaint.setColor(colors[i]);
            canvas.drawCircle(x + dot, y - dot, dot, satPaint);
            x += dot * 2 + dp(4);
            canvas.drawText(NAMES[i], x, y, legendPaint);
            x += legendPaint.measureText(NAMES[i]) + dp(12);
        }
    }

    private int colorFor(char prefix) {
        for (int i = 0; i < PREFIXES.length; i++) if (PREFIXES[i] == prefix) return colors[i];
        return otherColor;
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }
}
