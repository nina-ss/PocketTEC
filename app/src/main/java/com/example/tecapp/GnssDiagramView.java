package com.example.tecapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * Not-to-scale sketch for the "?" screen: a GNSS satellite, the ionosphere shell above a curved
 * Earth, a phone on the ground, and the signal path, with the part inside the ionosphere (what
 * TEC counts) highlighted.
 */
public class GnssDiagramView extends View {

    private final int signal, pathInIono, ionoOuter, ionoPeak, earth, satellite, surface;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strong = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public GnssDiagramView(Context context, AttributeSet attrs) {
        super(context, attrs);
        signal = context.getColor(R.color.plot_blue);
        pathInIono = context.getColor(R.color.plot_orange);
        ionoOuter = (signal & 0x00FFFFFF) | 0x26000000; // the signal blue, faint
        ionoPeak = (signal & 0x00FFFFFF) | 0x33000000;
        earth = context.getColor(R.color.diagram_earth);
        satellite = context.getColor(R.color.diagram_satellite);
        surface = context.getColor(R.color.surface);
        stroke.setStyle(Paint.Style.STROKE);
        label.setColor(context.getColor(R.color.text_secondary));
        label.setTextSize(sp(10));
        strong.setColor(context.getColor(R.color.text_primary));
        strong.setTextSize(sp(11));
        setContentDescription(context.getString(R.string.diagram_description));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Earth: a large circle whose top just shows at the bottom of the view.
        float cx = w / 2, groundTop = h - dp(30), r = 2.2f * w, cy = groundTop + r;
        float ionoLow = r + dp(34), ionoPeakLow = r + dp(52), ionoPeakHigh = r + dp(72), ionoHigh = r + dp(96);

        fill.setColor(ionoOuter);
        canvas.drawCircle(cx, cy, ionoHigh, fill);
        fill.setColor(ionoPeak);
        canvas.drawCircle(cx, cy, ionoPeakHigh, fill);
        fill.setColor(surface);
        canvas.drawCircle(cx, cy, ionoPeakLow, fill);
        fill.setColor(ionoOuter);
        canvas.drawCircle(cx, cy, ionoPeakLow, fill);
        fill.setColor(surface);
        canvas.drawCircle(cx, cy, ionoLow, fill);
        fill.setColor(earth);
        canvas.drawCircle(cx, cy, r, fill);

        // Phone on the ground, satellite in the top right.
        float px = w * 0.2f, py = surfaceY(px, cx, cy, r);
        float sx = w * 0.8f, sy = dp(30);

        // Signal path: full line, then the stretch inside the ionosphere highlighted.
        stroke.setColor(signal);
        stroke.setStrokeWidth(dp(1.5f));
        stroke.setPathEffect(new DashPathEffect(new float[]{dp(5), dp(4)}, 0));
        canvas.drawLine(sx, sy, px, py, stroke);
        stroke.setPathEffect(null);
        float tIn = exitT(px, py, sx, sy, cx, cy, ionoLow);
        float tOut = exitT(px, py, sx, sy, cx, cy, ionoHigh);
        float ax = px + tIn * (sx - px), ay = py + tIn * (sy - py);
        float bx = px + tOut * (sx - px), by = py + tOut * (sy - py);
        stroke.setColor(pathInIono);
        stroke.setStrokeWidth(dp(4));
        stroke.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(ax, ay, bx, by, stroke);
        stroke.setStrokeCap(Paint.Cap.BUTT);

        drawSatellite(canvas, sx, sy);
        drawPhone(canvas, px, py);

        // Labels.
        label.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(s(R.string.diagram_sat), sx - dp(28), sy - dp(2), label);
        canvas.drawText(s(R.string.diagram_sat_alt), sx - dp(28), sy + sp(11), label);

        label.setTextAlign(Paint.Align.LEFT);
        float ionoLabelX = dp(4);
        canvas.drawText(s(R.string.diagram_iono), ionoLabelX,
                surfaceY(ionoLabelX, cx, cy, (ionoPeakLow + ionoPeakHigh) / 2) + sp(4), label);

        label.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(s(R.string.diagram_earth), cx, h - dp(8), label);
        canvas.drawText(s(R.string.diagram_rx), px, py + sp(13), label);

        // "TEC = electrons along this path", to the right of the highlighted stretch.
        float mx = (ax + bx) / 2, my = (ay + by) / 2;
        strong.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(s(R.string.diagram_tec), mx + dp(14), my + sp(4), strong);
        canvas.drawLine(mx + dp(4), my, mx + dp(11), my, strong);

        label.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(s(R.string.diagram_signal), (sx + mx) / 2 + dp(10), (sy + my) / 2 + dp(6), label);

        label.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(s(R.string.diagram_not_to_scale), w, h - dp(8), label);
    }

    private void drawSatellite(Canvas canvas, float x, float y) {
        float body = dp(7), panelW = dp(14), panelH = dp(6);
        fill.setColor(signal);
        rect.set(x - body - panelW, y - panelH / 2, x - body, y + panelH / 2);
        canvas.drawRect(rect, fill);
        rect.set(x + body, y - panelH / 2, x + body + panelW, y + panelH / 2);
        canvas.drawRect(rect, fill);
        fill.setColor(satellite);
        rect.set(x - body, y - body, x + body, y + body);
        canvas.drawRoundRect(rect, dp(2), dp(2), fill);
    }

    private void drawPhone(Canvas canvas, float x, float y) {
        float pw = dp(9), ph = dp(16);
        fill.setColor(satellite);
        rect.set(x - pw / 2, y - ph, x + pw / 2, y);
        canvas.drawRoundRect(rect, dp(2), dp(2), fill);
        fill.setColor(earth);
        rect.set(x - pw / 2 + dp(1.5f), y - ph + dp(2.5f), x + pw / 2 - dp(1.5f), y - dp(3));
        canvas.drawRect(rect, fill);
    }

    /** y of the top of a circle (center cx, cy, radius r) at x. */
    private static float surfaceY(float x, float cx, float cy, float r) {
        float dx = x - cx;
        return cy - (float) Math.sqrt(Math.max(0, r * r - dx * dx));
    }

    /** Fraction t along (x0,y0)→(x1,y1), starting inside the circle, where the line leaves it. */
    private static float exitT(float x0, float y0, float x1, float y1, float cx, float cy, float r) {
        double dx = x1 - x0, dy = y1 - y0, fx = x0 - cx, fy = y0 - cy;
        double a = dx * dx + dy * dy, b = 2 * (fx * dx + fy * dy), c = fx * fx + fy * fy - (double) r * r;
        double disc = b * b - 4 * a * c;
        if (disc < 0) return 0;
        return (float) Math.max(0, Math.min(1, (-b + Math.sqrt(disc)) / (2 * a)));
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
