package com.agamen.agabridge.ui;

import static com.agamen.brand.Language.uiText;
import com.agamen.agabridge.R;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.annotation.Nullable;

/**
 * Nokta izgarali, dokunma halkali ve coklu dokunus destekli koyu touchpad yuzeyi.
 */
public class TouchpadView extends View {
    private final int themeAccent = KaroTheme.accent(getContext());
    public interface Listener {
        void onMove(int dx, int dy);

        void onClick(String button);

        void onButtonDown(String button);

        void onButtonUp(String button);

        void onScroll(int dy, int dx);

        void onBlockedTouch();
    }

    private static final long LONG_PRESS_MS = 420L;
    private static final long DOUBLE_TAP_DRAG_WINDOW_MS = 260L;
    private static final long MOVE_FLUSH_INTERVAL_MS = 16L;
    private static final long RIPPLE_DURATION_MS = 280L;
    private static final long LABEL_DURATION_MS = 650L;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF surfaceRect = new RectF();
    private final RectF arcRect = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private Listener listener;
    private boolean interactive = false;
    private float sensitivity = 1.0f;

    private final float touchSlop;
    private final float cornerRadius;
    private final float dotSpacing;
    private final float dotRadius;

    private boolean fingerDown = false;
    private boolean movedBeyondSlop = false;
    private boolean twoFingerMode = false;
    private boolean hadTwoFingers = false;
    private boolean rightClickFired = false;
    private boolean dragHolding = false;

    private float downX;
    private float downY;
    private float lastX;
    private float lastY;
    private float touchX;
    private float touchY;
    private float lastTwoMidX;
    private float lastTwoMidY;
    private long downTimeMs;
    private long lastTapUpTimeMs;

    private float moveAccX;
    private float moveAccY;
    private float scrollAccX;
    private float scrollAccY;
    private long lastFlushMs;

    private boolean rippleActive = false;
    private float rippleX;
    private float rippleY;
    private int rippleColor;
    private long rippleStartMs;

    private String transientLabel = "";
    private long transientLabelUntilMs = 0L;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (!fingerDown || movedBeyondSlop || twoFingerMode || hadTwoFingers || dragHolding || !interactive) {
                return;
            }
            rightClickFired = true;
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            triggerRipple(touchX, touchY, 0xFFFFB47C);
            showTransientLabel(uiText(R.string.ui_right_click));
            if (listener != null) {
                listener.onClick("RIGHT");
            }
            invalidate();
        }
    };

    private final Runnable animTickRunnable = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();
            boolean keepRunning = false;
            if (fingerDown && !movedBeyondSlop && !twoFingerMode && !rightClickFired && !dragHolding && interactive) {
                keepRunning = true;
            }
            if (rippleActive && (now - rippleStartMs) < RIPPLE_DURATION_MS) {
                keepRunning = true;
            } else {
                rippleActive = false;
            }
            if (!transientLabel.isEmpty() && now < transientLabelUntilMs) {
                keepRunning = true;
            } else if (!transientLabel.isEmpty()) {
                transientLabel = "";
            }
            invalidate();
            if (keepRunning) {
                handler.postDelayed(this, 16L);
            }
        }
    };

    public TouchpadView(Context context) {
        this(context, null);
    }

    public TouchpadView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public TouchpadView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = getResources().getDisplayMetrics().density;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        this.cornerRadius = 20f * density;
        this.dotSpacing = 24f * density;
        this.dotRadius = 1.35f * density;

        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(0xFF151412);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.2f * density);
        borderPaint.setColor(0xFF48413A);

        dotPaint.setStyle(Paint.Style.FILL);
        dotPaint.setColor(0x22FFFFFF);

        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(2f * density);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStrokeWidth(3f * density);
        arcPaint.setColor(themeAccent);

        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(2.4f * density);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(13f * density);
        textPaint.setColor(0xFFB1A79F);

        badgeTextPaint.setTextAlign(Paint.Align.CENTER);
        badgeTextPaint.setTextSize(12f * density);
        badgeTextPaint.setFakeBoldText(true);
        badgeTextPaint.setColor(0xFFFFF9F3);
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    public void setInteractive(boolean interactive) {
        this.interactive = interactive;
        if (!interactive) {
            cancelTouchState();
        }
        invalidate();
    }

    public void setSensitivity(float sensitivity) {
        this.sensitivity = Math.max(0.4f, Math.min(3.0f, sensitivity));
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!interactive) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && listener != null) {
                listener.onBlockedTouch();
            }
            return true;
        }

        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                fingerDown = true;
                movedBeyondSlop = false;
                twoFingerMode = false;
                hadTwoFingers = false;
                rightClickFired = false;
                downX = event.getX();
                downY = event.getY();
                lastX = downX;
                lastY = downY;
                touchX = downX;
                touchY = downY;
                moveAccX = 0f;
                moveAccY = 0f;
                scrollAccX = 0f;
                scrollAccY = 0f;
                downTimeMs = SystemClock.uptimeMillis();
                lastFlushMs = downTimeMs;

                if ((downTimeMs - lastTapUpTimeMs) <= DOUBLE_TAP_DRAG_WINDOW_MS) {
                    dragHolding = true;
                    showTransientLabel(uiText(R.string.ui_dragging));
                    if (listener != null) {
                        listener.onButtonDown("LEFT");
                    }
                } else {
                    dragHolding = false;
                    handler.removeCallbacks(longPressRunnable);
                    handler.postDelayed(longPressRunnable, LONG_PRESS_MS);
                }
                startAnimLoop();
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                if (event.getPointerCount() >= 2) {
                    twoFingerMode = true;
                    hadTwoFingers = true;
                    handler.removeCallbacks(longPressRunnable);
                    if (dragHolding && listener != null) {
                        listener.onButtonUp("LEFT");
                        dragHolding = false;
                    }
                    lastTwoMidX = (event.getX(0) + event.getX(1)) * 0.5f;
                    lastTwoMidY = (event.getY(0) + event.getY(1)) * 0.5f;
                    touchX = lastTwoMidX;
                    touchY = lastTwoMidY;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!fingerDown) {
                    return true;
                }
                if (event.getPointerCount() >= 2) {
                    twoFingerMode = true;
                    hadTwoFingers = true;
                    handler.removeCallbacks(longPressRunnable);
                    float midX = (event.getX(0) + event.getX(1)) * 0.5f;
                    float midY = (event.getY(0) + event.getY(1)) * 0.5f;
                    float dx = midX - lastTwoMidX;
                    float dy = midY - lastTwoMidY;
                    lastTwoMidX = midX;
                    lastTwoMidY = midY;
                    touchX = midX;
                    touchY = midY;
                    scrollAccX += dx;
                    scrollAccY += dy;
                    flushScrollIfDue(false);
                    invalidate();
                    return true;
                }

                if (twoFingerMode) {
                    return true;
                }

                float curX = event.getX();
                float curY = event.getY();
                touchX = curX;
                touchY = curY;

                if (!movedBeyondSlop) {
                    float dist = (float) Math.hypot(curX - downX, curY - downY);
                    if (dist > touchSlop) {
                        movedBeyondSlop = true;
                        handler.removeCallbacks(longPressRunnable);
                    }
                }

                if (movedBeyondSlop) {
                    float dx = (curX - lastX) * sensitivity;
                    float dy = (curY - lastY) * sensitivity;
                    moveAccX += dx;
                    moveAccY += dy;
                    flushMoveIfDue(false);
                }
                lastX = curX;
                lastY = curY;
                invalidate();
                return true;
            case MotionEvent.ACTION_POINTER_UP:
                flushScrollIfDue(true);
                if (event.getPointerCount() <= 2) {
                    twoFingerMode = false;
                    int remainingIdx = event.getActionIndex() == 0 ? 1 : 0;
                    if (remainingIdx < event.getPointerCount()) {
                        lastX = event.getX(remainingIdx);
                        lastY = event.getY(remainingIdx);
                        touchX = lastX;
                        touchY = lastY;
                    }
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
                handler.removeCallbacks(longPressRunnable);
                flushMoveIfDue(true);
                flushScrollIfDue(true);

                if (dragHolding) {
                    if (listener != null) {
                        listener.onButtonUp("LEFT");
                    }
                    dragHolding = false;
                } else if (!movedBeyondSlop && !rightClickFired && !hadTwoFingers) {
                    lastTapUpTimeMs = SystemClock.uptimeMillis();
                    triggerRipple(touchX, touchY, themeAccent);
                    if (listener != null) {
                        listener.onClick("LEFT");
                    }
                }
                fingerDown = false;
                twoFingerMode = false;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancelTouchState();
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void cancelTouchState() {
        handler.removeCallbacks(longPressRunnable);
        if (dragHolding && listener != null) {
            listener.onButtonUp("LEFT");
        }
        fingerDown = false;
        twoFingerMode = false;
        hadTwoFingers = false;
        dragHolding = false;
        rightClickFired = false;
        moveAccX = 0f;
        moveAccY = 0f;
        scrollAccX = 0f;
        scrollAccY = 0f;
    }

    private void flushMoveIfDue(boolean force) {
        long now = SystemClock.uptimeMillis();
        if (!force && (now - lastFlushMs) < MOVE_FLUSH_INTERVAL_MS) {
            return;
        }
        int sendX = Math.round(moveAccX);
        int sendY = Math.round(moveAccY);
        if (sendX != 0 || sendY != 0) {
            moveAccX -= sendX;
            moveAccY -= sendY;
            lastFlushMs = now;
            if (listener != null) {
                listener.onMove(sendX, sendY);
            }
        }
    }

    private void flushScrollIfDue(boolean force) {
        long now = SystemClock.uptimeMillis();
        if (!force && (now - lastFlushMs) < MOVE_FLUSH_INTERVAL_MS) {
            return;
        }
        int sendY = Math.round(scrollAccY);
        int sendX = Math.round(scrollAccX);
        if (Math.abs(sendY) >= 4 || Math.abs(sendX) >= 4 || (force && (sendY != 0 || sendX != 0))) {
            scrollAccY -= sendY;
            scrollAccX -= sendX;
            lastFlushMs = now;
            if (listener != null) {
                listener.onScroll(sendY, sendX);
            }
        }
    }

    private void triggerRipple(float x, float y, int color) {
        rippleActive = true;
        rippleX = x;
        rippleY = y;
        rippleColor = color;
        rippleStartMs = SystemClock.uptimeMillis();
        startAnimLoop();
    }

    private void showTransientLabel(String label) {
        transientLabel = label;
        transientLabelUntilMs = SystemClock.uptimeMillis() + LABEL_DURATION_MS;
        startAnimLoop();
    }

    private void startAnimLoop() {
        handler.removeCallbacks(animTickRunnable);
        handler.post(animTickRunnable);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }

        float inset = borderPaint.getStrokeWidth() * 0.5f;
        surfaceRect.set(inset, inset, w - inset, h - inset);
        canvas.drawRoundRect(surfaceRect, cornerRadius, cornerRadius, bgPaint);

        borderPaint.setColor(interactive && fingerDown ? ((themeAccent & 0x00FFFFFF) | 0x66000000) : 0xFF48413A);
        canvas.drawRoundRect(surfaceRect, cornerRadius, cornerRadius, borderPaint);

        dotPaint.setColor(interactive ? 0x24FFFFFF : 0x10FFFFFF);
        float startX = ((w % dotSpacing) * 0.5f) + dotSpacing * 0.5f;
        float startY = ((h % dotSpacing) * 0.5f) + dotSpacing * 0.5f;
        for (float x = startX; x < w - dotSpacing * 0.3f; x += dotSpacing) {
            for (float y = startY; y < h - dotSpacing * 0.3f; y += dotSpacing) {
                canvas.drawCircle(x, y, dotRadius, dotPaint);
            }
        }

        float density = getResources().getDisplayMetrics().density;

        if (!interactive) {
            canvas.drawText(uiText(R.string.ui_enable_remote_mouse_on_your_computer), w * 0.5f, h * 0.5f, textPaint);
            return;
        }

        if (fingerDown) {
            float glowRadius = 56f * density;
            int glowColor = rightClickFired ? 0x44FFB47C : (dragHolding ? 0x4422C55E : ((themeAccent & 0x00FFFFFF) | 0x40000000));
            glowPaint.setShader(new RadialGradient(
                    touchX, touchY, glowRadius,
                    new int[]{glowColor, 0x00000000},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawCircle(touchX, touchY, glowRadius, glowPaint);

            float ringRadius = (twoFingerMode ? 28f : 22f) * density;
            ringPaint.setColor(rightClickFired ? 0xFFFFB47C : (dragHolding ? 0xFF22C55E : ((themeAccent & 0x00FFFFFF) | 0xAA000000)));
            canvas.drawCircle(touchX, touchY, ringRadius, ringPaint);

            if (!movedBeyondSlop && !twoFingerMode && !rightClickFired && !dragHolding) {
                long elapsed = Math.min(LONG_PRESS_MS, SystemClock.uptimeMillis() - downTimeMs);
                float sweep = (elapsed / (float) LONG_PRESS_MS) * 360f;
                arcRect.set(touchX - ringRadius, touchY - ringRadius, touchX + ringRadius, touchY + ringRadius);
                canvas.drawArc(arcRect, -90f, sweep, false, arcPaint);
            }
        }

        if (rippleActive) {
            long elapsed = SystemClock.uptimeMillis() - rippleStartMs;
            float progress = Math.min(1f, elapsed / (float) RIPPLE_DURATION_MS);
            float radius = (18f + progress * 34f) * density;
            int alpha = Math.round((1f - progress) * 200f);
            ripplePaint.setColor((alpha << 24) | (rippleColor & 0x00FFFFFF));
            canvas.drawCircle(rippleX, rippleY, radius, ripplePaint);
        }

        if (!transientLabel.isEmpty() && SystemClock.uptimeMillis() < transientLabelUntilMs) {
            canvas.drawText(transientLabel, w * 0.5f, 28f * density, badgeTextPaint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(longPressRunnable);
        handler.removeCallbacks(animTickRunnable);
    }
}
