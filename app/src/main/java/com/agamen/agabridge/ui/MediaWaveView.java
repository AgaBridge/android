package com.agamen.agabridge.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** Playback indicator, independent of audio capture or microphone access. */
public final class MediaWaveView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean playing;

    public MediaWaveView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(KaroTheme.accent(context));
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setPlaying(boolean value) {
        if (playing != value) {
            playing = value;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        float center = getHeight() / 2f;
        float step = getWidth() / 25f;
        paint.setStrokeWidth(step * .57f);
        double phase = playing ? android.os.SystemClock.uptimeMillis() / 205.0 : 0;
        for (int i = 0; i < 21; i++) {
            float x = (i + 2.5f) * step;
            float amp = (float)Math.abs(Math.sin(i*.52 + phase) * Math.cos(i*.21 - phase*.42));
            float h = center * (.08f + .68f * amp);
            paint.setAlpha(i < 13 ? 255 : 145);
            canvas.drawLine(x, center - h, x, center + h, paint);
        }
        if (playing && isShown() && getWindowVisibility() == VISIBLE) postInvalidateDelayed(60);
    }
}
