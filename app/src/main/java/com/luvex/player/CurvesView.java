package com.luvex.player;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;

/**
 * Кривые с несколькими точками. Касание пустого места добавляет точку,
 * точки перетаскиваются, двойное касание по точке её удаляет.
 * Несколько каналов (по умолчанию 4: RGB, R, G, B).
 */
public class CurvesView extends View {

    public interface OnCurveChangeListener {
        void onCurveChanged(int channel);
    }

    private static final int MAX_POINTS = 8;
    private static final int SAMPLES = 48;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curvePath = new Path();
    private final RectF rect = new RectF();

    private int[] channelColors = {0xFFFFFFFF, 0xFFFF453A, 0xFF32D74B, 0xFF0A84FF};
    private ArrayList<float[]>[] pts;
    private int activeChannel = 0;
    private OnCurveChangeListener listener;

    private int dragIndex = -1;
    private long lastTapTime = 0;
    private int lastTapIndex = -1;
    private boolean moved = false;

    public CurvesView(Context context) { super(context); init(); }
    public CurvesView(Context context, AttributeSet attrs) { super(context, attrs); init(); }
    public CurvesView(Context context, AttributeSet attrs, int defStyleAttr) { super(context, attrs, defStyleAttr); init(); }

    private void init() {
        float d = getResources().getDisplayMetrics().density;
        bgPaint.setColor(0xCC121318);
        bgPaint.setStyle(Paint.Style.FILL);
        borderPaint.setColor(0x33FFFFFF);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1f * d);
        gridPaint.setColor(0x22FFFFFF);
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setStrokeWidth(1f * d);
        basePaint.setColor(0x44FFFFFF);
        basePaint.setStyle(Paint.Style.STROKE);
        basePaint.setStrokeWidth(1f * d);
        basePaint.setPathEffect(new DashPathEffect(new float[]{6f * d, 5f * d}, 0f));
        curvePaint.setStyle(Paint.Style.STROKE);
        curvePaint.setStrokeWidth(2.6f * d);
        curvePaint.setStrokeCap(Paint.Cap.ROUND);
        curvePaint.setStrokeJoin(Paint.Join.ROUND);
        dotPaint.setColor(0xFFFFFFFF);
        dotPaint.setStyle(Paint.Style.FILL);
        dotStrokePaint.setStyle(Paint.Style.STROKE);
        dotStrokePaint.setStrokeWidth(2.2f * d);
        setChannels(channelColors);
    }

    @SuppressWarnings("unchecked")
    public void setChannels(int[] colors) {
        channelColors = colors;
        pts = new ArrayList[colors.length];
        for (int i = 0; i < colors.length; i++) pts[i] = defaultPoints();
        activeChannel = 0;
        invalidate();
    }

    private static ArrayList<float[]> defaultPoints() {
        ArrayList<float[]> l = new ArrayList<float[]>();
        l.add(new float[]{0f, 0f});
        l.add(new float[]{1f, 1f});
        return l;
    }

    public void setOnCurveChangeListener(OnCurveChangeListener l) { this.listener = l; }

    public void setActiveChannel(int ch) {
        if (ch >= 0 && ch < pts.length) { activeChannel = ch; invalidate(); }
    }

    public void resetAll() {
        for (int i = 0; i < pts.length; i++) pts[i] = defaultPoints();
        invalidate();
    }

    // ---- математика кривой (монотонная кубическая интерполяция) ----
    private float eval(int ch, float x) {
        ArrayList<float[]> p = pts[ch];
        int n = p.size();
        if (x <= p.get(0)[0]) return p.get(0)[1];
        if (x >= p.get(n - 1)[0]) return p.get(n - 1)[1];
        float[] dx = new float[n - 1], sl = new float[n - 1], m = new float[n];
        for (int i = 0; i < n - 1; i++) {
            dx[i] = p.get(i + 1)[0] - p.get(i)[0];
            sl[i] = (p.get(i + 1)[1] - p.get(i)[1]) / Math.max(1e-4f, dx[i]);
        }
        m[0] = sl[0];
        m[n - 1] = sl[n - 2];
        for (int i = 1; i < n - 1; i++) {
            m[i] = (sl[i - 1] * sl[i] <= 0) ? 0f : (sl[i - 1] + sl[i]) / 2f;
        }
        for (int i = 0; i < n - 1; i++) {
            if (sl[i] == 0f) { m[i] = 0f; m[i + 1] = 0f; continue; }
            float a = m[i] / sl[i], b = m[i + 1] / sl[i];
            float s = a * a + b * b;
            if (s > 9f) {
                float t = 3f / (float) Math.sqrt(s);
                m[i] = t * a * sl[i];
                m[i + 1] = t * b * sl[i];
            }
        }
        int k = 0;
        while (k < n - 2 && x > p.get(k + 1)[0]) k++;
        float h = dx[k];
        float t = (x - p.get(k)[0]) / h;
        float t2 = t * t, t3 = t2 * t;
        float y = (2 * t3 - 3 * t2 + 1) * p.get(k)[1] + (t3 - 2 * t2 + t) * h * m[k]
                + (-2 * t3 + 3 * t2) * p.get(k + 1)[1] + (t3 - t2) * h * m[k + 1];
        return Math.max(0f, Math.min(1f, y));
    }

    /** Среднее отклонение кривой от диагонали, приведённое к [-1, 1]. */
    public float getValue(int ch) {
        float sum = 0f;
        for (int i = 0; i <= 32; i++) {
            float x = i / 32f;
            sum += eval(ch, x) - x;
        }
        float mean = sum / 33f;
        return Math.max(-1f, Math.min(1f, mean * 2.5f));
    }

    /** Наклон (МНК-прямая) кривой; 1 = диагональ. */
    public float getSlope(int ch) {
        float sx = 0, sy = 0, sxx = 0, sxy = 0;
        int n = 33;
        for (int i = 0; i < n; i++) {
            float x = i / 32f, y = eval(ch, x);
            sx += x; sy += y; sxx += x * x; sxy += x * y;
        }
        float den = n * sxx - sx * sx;
        return den == 0 ? 1f : (n * sxy - sx * sy) / den;
    }

    public boolean isModified(int ch) {
        return Math.abs(getValue(ch)) > 0.01f || Math.abs(getSlope(ch) - 1f) > 0.01f;
    }

    // ---- сохранение ----
    public String serialize() {
        StringBuilder b = new StringBuilder();
        for (int c = 0; c < pts.length; c++) {
            if (c > 0) b.append('|');
            for (int i = 0; i < pts[c].size(); i++) {
                if (i > 0) b.append(';');
                b.append(pts[c].get(i)[0]).append(':').append(pts[c].get(i)[1]);
            }
        }
        return b.toString();
    }

    public void deserialize(String s) {
        resetAll();
        if (s == null || s.length() == 0) return;
        try {
            String[] chs = s.split("\\|");
            for (int c = 0; c < chs.length && c < pts.length; c++) {
                ArrayList<float[]> l = new ArrayList<float[]>();
                for (String pt : chs[c].split(";")) {
                    String[] xy = pt.split(":");
                    l.add(new float[]{Float.parseFloat(xy[0]), Float.parseFloat(xy[1])});
                }
                if (l.size() >= 2 && l.size() <= MAX_POINTS) pts[c] = l;
            }
        } catch (Exception e) {
            resetAll();
        }
        invalidate();
    }

    // ---- рисование ----
    private float px(float x) { return rect.left + rect.width() * x; }
    private float py(float y) { return rect.bottom - rect.height() * y; }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float pad = 10f * d;
        float w = getWidth(), h = getHeight();
        if (w <= pad * 2 || h <= pad * 2) return;
        rect.set(pad, pad, w - pad, h - pad);
        float r = 10f * d;
        canvas.drawRoundRect(rect, r, r, bgPaint);
        canvas.drawRoundRect(rect, r, r, borderPaint);
        for (int i = 1; i < 4; i++) {
            float gx = rect.left + rect.width() * (i / 4f);
            float gy = rect.top + rect.height() * (i / 4f);
            canvas.drawLine(gx, rect.top, gx, rect.bottom, gridPaint);
            canvas.drawLine(rect.left, gy, rect.right, gy, gridPaint);
        }
        canvas.drawLine(rect.left, rect.bottom, rect.right, rect.top, basePaint);

        for (int ch = 0; ch < pts.length; ch++) {
            if (ch == activeChannel) continue;
            if (!isModified(ch)) continue;
            drawCurveFor(canvas, ch, 90);
        }
        drawCurveFor(canvas, activeChannel, 255);

        dotStrokePaint.setColor(channelColors[activeChannel]);
        for (float[] p : pts[activeChannel]) {
            canvas.drawCircle(px(p[0]), py(p[1]), 7.5f * d, dotPaint);
            canvas.drawCircle(px(p[0]), py(p[1]), 7.5f * d, dotStrokePaint);
        }
    }

    private void drawCurveFor(Canvas canvas, int ch, int alpha) {
        int c = channelColors[ch];
        curvePaint.setColor(Color.argb(alpha, Color.red(c), Color.green(c), Color.blue(c)));
        curvePath.reset();
        for (int i = 0; i <= SAMPLES; i++) {
            float x = i / (float) SAMPLES;
            float y = eval(ch, x);
            if (i == 0) curvePath.moveTo(px(x), py(y)); else curvePath.lineTo(px(x), py(y));
        }
        canvas.drawPath(curvePath, curvePaint);
    }

    // ---- касания ----
    private int findPoint(float tx, float ty) {
        float d = getResources().getDisplayMetrics().density;
        float best = 26f * d;
        int idx = -1;
        ArrayList<float[]> l = pts[activeChannel];
        for (int i = 0; i < l.size(); i++) {
            float dx = px(l.get(i)[0]) - tx, dy = py(l.get(i)[1]) - ty;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist < best) { best = dist; idx = i; }
        }
        return idx;
    }

    private void notifyChange() {
        invalidate();
        if (listener != null) listener.onCurveChanged(activeChannel);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        ArrayList<float[]> l = pts[activeChannel];
        float nx = (e.getX() - rect.left) / Math.max(1f, rect.width());
        float ny = (rect.bottom - e.getY()) / Math.max(1f, rect.height());
        nx = Math.max(0f, Math.min(1f, nx));
        ny = Math.max(0f, Math.min(1f, ny));
        if (a == MotionEvent.ACTION_DOWN) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            moved = false;
            int idx = findPoint(e.getX(), e.getY());
            long now = System.currentTimeMillis();
            if (idx >= 0) {
                if (idx == lastTapIndex && now - lastTapTime < 320 && idx > 0 && idx < l.size() - 1) {
                    l.remove(idx);
                    dragIndex = -1;
                    lastTapIndex = -1;
                    notifyChange();
                    return true;
                }
                dragIndex = idx;
                lastTapIndex = idx;
                lastTapTime = now;
            } else if (l.size() < MAX_POINTS) {
                int at = 1;
                while (at < l.size() && l.get(at)[0] < nx) at++;
                if (at >= l.size()) at = l.size() - 1;
                l.add(at, new float[]{Math.max(0.02f, Math.min(0.98f, nx)), ny});
                dragIndex = at;
                lastTapIndex = at;
                lastTapTime = now;
                notifyChange();
            }
            return true;
        }
        if (a == MotionEvent.ACTION_MOVE && dragIndex >= 0) {
            moved = true;
            float[] p = l.get(dragIndex);
            p[1] = ny;
            if (dragIndex > 0 && dragIndex < l.size() - 1) {
                float lo = l.get(dragIndex - 1)[0] + 0.02f;
                float hi = l.get(dragIndex + 1)[0] - 0.02f;
                p[0] = Math.max(lo, Math.min(hi, nx));
            }
            notifyChange();
            return true;
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (moved) lastTapIndex = -1;
            dragIndex = -1;
            return true;
        }
        return super.onTouchEvent(e);
    }
}
