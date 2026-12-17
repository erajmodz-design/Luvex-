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

public class CurvesView extends View {

    public interface OnCurveChangeListener {
        void onCurveChanged(int channel, float value);
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curvePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curvePath = new Path();
    private final RectF rect = new RectF();

    private final float[] values = {0f, 0f, 0f, 0f}; // RGB, R, G, B in [-1, 1]
    private int activeChannel = 0;
    private OnCurveChangeListener listener;

    private final int[] channelColors = {
            0xFFFFFFFF, // RGB
            0xFFFF453A, // Red
            0xFF32D74B, // Green
            0xFF0A84FF  // Blue
    };

    public CurvesView(Context context) {
        super(context);
        init();
    }

    public CurvesView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CurvesView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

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

        dotStrokePaint.setColor(0xFFE59A38);
        dotStrokePaint.setStyle(Paint.Style.STROKE);
        dotStrokePaint.setStrokeWidth(2.2f * d);
    }

    public void setOnCurveChangeListener(OnCurveChangeListener listener) {
        this.listener = listener;
    }

    public void setActiveChannel(int channel) {
        if (channel >= 0 && channel < 4) {
            this.activeChannel = channel;
            invalidate();
        }
    }

    public void setChannelValue(int channel, float value) {
        if (channel >= 0 && channel < 4) {
            this.values[channel] = Math.max(-1f, Math.min(1f, value));
            invalidate();
        }
    }

    public float getChannelValue(int channel) {
        if (channel >= 0 && channel < 4) return values[channel];
        return 0f;
    }

    public void resetAll() {
        for (int i = 0; i < 4; i++) values[i] = 0f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d = getResources().getDisplayMetrics().density;
        float pad = 10f * d;
        float w = getWidth();
        float h = getHeight();
        if (w <= pad * 2 || h <= pad * 2) return;

        rect.set(pad, pad, w - pad, h - pad);
        float r = 10f * d;
        canvas.drawRoundRect(rect, r, r, bgPaint);
        canvas.drawRoundRect(rect, r, r, borderPaint);

        // 4x4 grid
        for (int i = 1; i < 4; i++) {
            float gx = rect.left + rect.width() * (i / 4f);
            float gy = rect.top + rect.height() * (i / 4f);
            canvas.drawLine(gx, rect.top, gx, rect.bottom, gridPaint);
            canvas.drawLine(rect.left, gy, rect.right, gy, gridPaint);
        }

        // Diagonal baseline
        canvas.drawLine(rect.left, rect.bottom, rect.right, rect.top, basePaint);

        // Draw inactive channel curves faintly first
        for (int ch = 0; ch < 4; ch++) {
            if (ch == activeChannel) continue;
            if (Math.abs(values[ch]) < 0.01f) continue;
            drawCurveFor(canvas, ch, 90);
        }

        // Draw active channel curve brightly
        drawCurveFor(canvas, activeChannel, 255);

        // Draw draggable midpoint dot
        float v = values[activeChannel];
        float cx = rect.left + rect.width() * 0.5f;
        float cy = rect.bottom - rect.height() * (0.5f + v * 0.40f);
        dotStrokePaint.setColor(channelColors[activeChannel]);
        canvas.drawCircle(cx, cy, 7.5f * d, dotPaint);
        canvas.drawCircle(cx, cy, 7.5f * d, dotStrokePaint);
    }

    private void drawCurveFor(Canvas canvas, int ch, int alpha) {
        float v = values[ch];
        int baseColor = channelColors[ch];
        curvePaint.setColor(Color.argb(alpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor)));

        float startX = rect.left;
        float startY = rect.bottom;
        float endX = rect.right;
        float endY = rect.top;
        float ctrlX = rect.left + rect.width() * 0.5f;
        float ctrlY = rect.bottom - rect.height() * (0.5f + v * 0.80f);

        curvePath.reset();
        curvePath.moveTo(startX, startY);
        curvePath.quadTo(ctrlX, ctrlY, endX, endY);
        canvas.drawPath(curvePath, curvePaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            float d = getResources().getDisplayMetrics().density;
            float pad = 10f * d;
            float usableH = Math.max(1f, getHeight() - pad * 2f);
            float normY = 1f - ((event.getY() - pad) / usableH); // 0 bottom, 1 top
            float val = (normY - 0.5f) / 0.40f;
            if (val < -1f) val = -1f;
            if (val > 1f) val = 1f;
            values[activeChannel] = val;
            invalidate();
            if (listener != null) listener.onCurveChanged(activeChannel, val);
            return true;
        }
        return super.onTouchEvent(event);
    }
}
