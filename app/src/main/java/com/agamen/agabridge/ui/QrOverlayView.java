package com.agamen.agabridge.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;

/**
 * QR tarama ekrani icin karartilmis dis alan, kare pencere ve 4 kose cizgisi cizer.
 */
public class QrOverlayView extends View {
    private final int themeAccent = KaroTheme.accent(getContext());
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scanLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path scrimPath = new Path();
    private final RectF frameRect = new RectF();

    private float scanProgress = 0f;
    private float scanDirection = 1f;

    public QrOverlayView(Context context) {
        super(context);
        init();
    }

    public QrOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public QrOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        scrimPaint.setColor(0xAA151412);
        scrimPaint.setStyle(Paint.Style.FILL);

        cornerPaint.setColor(Color.WHITE);
        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(dp(4f));
        cornerPaint.setStrokeCap(Paint.Cap.ROUND);
        cornerPaint.setStrokeJoin(Paint.Join.ROUND);

        scanLinePaint.setColor(((themeAccent & 0x00FFFFFF) | 0xCC000000));
        scanLinePaint.setStyle(Paint.Style.STROKE);
        scanLinePaint.setStrokeWidth(dp(2.5f));
        scanLinePaint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) {
            return;
        }

        float boxSize = Math.min(w, h) * 0.68f;
        float left = (w - boxSize) / 2f;
        float top = (h - boxSize) / 2f;
        float right = left + boxSize;
        float bottom = top + boxSize;
        float boxRadius = dp(18f);

        frameRect.set(left, top, right, bottom);

        scrimPath.reset();
        scrimPath.setFillType(Path.FillType.EVEN_ODD);
        scrimPath.addRect(0f, 0f, w, h, Path.Direction.CW);
        scrimPath.addRoundRect(frameRect, boxRadius, boxRadius, Path.Direction.CW);
        canvas.drawPath(scrimPath, scrimPaint);

        drawCornerBrackets(canvas, left, top, right, bottom, boxRadius, dp(30f));

        float lineY = top + dp(14f) + (boxSize - dp(28f)) * scanProgress;
        canvas.drawLine(left + dp(18f), lineY, right - dp(18f), lineY, scanLinePaint);

        scanProgress += 0.015f * scanDirection;
        if (scanProgress >= 1f) {
            scanProgress = 1f;
            scanDirection = -1f;
        } else if (scanProgress <= 0f) {
            scanProgress = 0f;
            scanDirection = 1f;
        }
        postInvalidateOnAnimation();
    }

    private void drawCornerBrackets(Canvas canvas, float l, float t, float r, float b, float radius, float arm) {
        Path corners = new Path();

        // Sol ust
        corners.moveTo(l, t + arm);
        corners.lineTo(l, t + radius);
        corners.quadTo(l, t, l + radius, t);
        corners.lineTo(l + arm, t);

        // Sag ust
        corners.moveTo(r - arm, t);
        corners.lineTo(r - radius, t);
        corners.quadTo(r, t, r, t + radius);
        corners.lineTo(r, t + arm);

        // Sag alt
        corners.moveTo(r, b - arm);
        corners.lineTo(r, b - radius);
        corners.quadTo(r, b, r - radius, b);
        corners.lineTo(r - arm, b);

        // Sol alt
        corners.moveTo(l + arm, b);
        corners.lineTo(l + radius, b);
        corners.quadTo(l, b, l, b - radius);
        corners.lineTo(l, b - arm);

        canvas.drawPath(corners, cornerPaint);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
