package com.agamen.agabridge.ui;

import static com.agamen.brand.Language.uiText;
import com.agamen.agabridge.R;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import androidx.annotation.Nullable;
import com.agamen.agabridge.model.GamepadProfile;
import com.agamen.agabridge.model.GamepadProfile.ControlElement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Profil tabanli, coklu dokunus destekli ve surukle-birak duzenleyicili Gamepad yuzeyi.
 */
public class GamepadView extends View {
    private final int themeAccent = KaroTheme.accent(getContext());
    public interface Listener {
        void onButtonChanged(String buttonName, boolean pressed);

        void onAxesChanged(int lx, int ly, int rx, int ry, int lt, int rt);

        void onHatChanged(int hx, int hy);

        void onShortcutTriggered(String comboPayload);

        void onBlockedTouch();
    }

    public interface EditListener {
        void onElementSelected(@Nullable ControlElement element);
    }

    private static final class RenderedElement {
        final ControlElement source;
        final RectF rect = new RectF();
        float centerX;
        float centerY;
        float radius;
        int activeCount = 0;
        int axisX = 0;
        int axisY = 0;
        int hatX = 0;
        int hatY = 0;

        RenderedElement(ControlElement source) {
            this.source = source;
        }
    }

    private static final class ActivePointer {
        final RenderedElement target;
        float lastX;
        float lastY;
        float dragOffsetX;
        float dragOffsetY;
        long lastMoveTimeMs;

        ActivePointer(RenderedElement target, float x, float y) {
            this.target = target;
            this.lastX = x;
            this.lastY = y;
            this.dragOffsetX = x - target.centerX;
            this.dragOffsetY = y - target.centerY;
            this.lastMoveTimeMs = SystemClock.uptimeMillis();
        }
    }

    private static final long AXIS_FLUSH_INTERVAL_MS = 16L;
    private static final long LOOK_DECAY_MS = 38L;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneFillActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zoneBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stickBasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stickKnobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lookAreaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editGridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editGuidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editSelectPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editGlowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editBadgeBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint editBadgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lockTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final List<RenderedElement> renderedElements = new ArrayList<>();
    private final SparseArray<ActivePointer> activePointers = new SparseArray<>();
    private final Map<String, Integer> buttonHoldCounts = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private GamepadProfile profile = GamepadProfile.createConsolePreset();
    private Listener listener;
    private EditListener editListener;
    private boolean interactive = false;
    private boolean editMode = false;
    private ControlElement selectedEditElement = null;
    private float lookSensitivity = 1.0f;

    private int ltValue = 0;
    private int rtValue = 0;
    private int lookAxisX = 0;
    private int lookAxisY = 0;
    private float smoothLookX = 0f;
    private float smoothLookY = 0f;
    private boolean axesDirty = false;
    private long lastAxisFlushMs = 0L;

    private final Runnable lookDecayRunnable = new Runnable() {
        @Override
        public void run() {
            if (lookAxisX != 0 || lookAxisY != 0) {
                smoothLookX *= 0.35f;
                smoothLookY *= 0.35f;
                if (Math.hypot(smoothLookX, smoothLookY) < 1500.0) {
                    smoothLookX = 0f;
                    smoothLookY = 0f;
                    lookAxisX = 0;
                    lookAxisY = 0;
                } else {
                    lookAxisX = Math.round(smoothLookX);
                    lookAxisY = Math.round(smoothLookY);
                    handler.postDelayed(this, 24L);
                }
                axesDirty = true;
                flushAxesIfDue(true);
                invalidate();
            }
        }
    };

    public GamepadView(Context context) {
        this(context, null);
    }

    public GamepadView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public GamepadView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = getResources().getDisplayMetrics().density;

        bgPaint.setColor(0xFF151412);

        zoneBgPaint.setStyle(Paint.Style.FILL);
        zoneBgPaint.setColor(0xFF242220);

        zoneFillActivePaint.setStyle(Paint.Style.FILL);
        zoneFillActivePaint.setColor(themeAccent);

        zoneBorderPaint.setStyle(Paint.Style.STROKE);
        zoneBorderPaint.setStrokeWidth(1.4f * density);
        zoneBorderPaint.setColor(0xFF48413A);

        stickBasePaint.setStyle(Paint.Style.FILL);
        stickBasePaint.setColor(0xFF191816);

        stickKnobPaint.setStyle(Paint.Style.FILL);
        stickKnobPaint.setColor(0xFF35312D);

        lookAreaPaint.setStyle(Paint.Style.STROKE);
        lookAreaPaint.setStrokeWidth(1.2f * density);
        lookAreaPaint.setColor(0x44D0C5BB);
        lookAreaPaint.setPathEffect(new DashPathEffect(new float[]{8f * density, 6f * density}, 0f));

        editGridPaint.setStyle(Paint.Style.FILL);
        editGridPaint.setColor(0x1EFFFFFF);

        editGuidePaint.setStyle(Paint.Style.STROKE);
        editGuidePaint.setStrokeWidth(1.0f * density);
        editGuidePaint.setColor(0x28FFFFFF);
        editGuidePaint.setPathEffect(new DashPathEffect(new float[]{6f * density, 6f * density}, 0f));

        editSelectPaint.setStyle(Paint.Style.STROKE);
        editSelectPaint.setStrokeWidth(2.4f * density);
        editSelectPaint.setColor(themeAccent);

        editGlowPaint.setStyle(Paint.Style.FILL);
        editGlowPaint.setColor(((themeAccent & 0x00FFFFFF) | 0x2A000000));

        editBadgeBgPaint.setStyle(Paint.Style.FILL);
        editBadgeBgPaint.setColor(0xE6242220);

        editBadgeTextPaint.setTextAlign(Paint.Align.CENTER);
        editBadgeTextPaint.setTextSize(10.5f * density);
        editBadgeTextPaint.setFakeBoldText(true);
        editBadgeTextPaint.setColor(0xFFFFF9F3);

        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTextSize(12.5f * density);
        labelPaint.setFakeBoldText(true);
        labelPaint.setColor(0xFFFFF9F3);

        subLabelPaint.setTextAlign(Paint.Align.CENTER);
        subLabelPaint.setTextSize(10f * density);
        subLabelPaint.setColor(0xFFD0C5BB);

        lockTextPaint.setTextAlign(Paint.Align.CENTER);
        lockTextPaint.setTextSize(13f * density);
        lockTextPaint.setColor(0xFFFFB47C);

        rebuildElements(getWidth(), getHeight());
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    public void setEditListener(@Nullable EditListener editListener) {
        this.editListener = editListener;
    }

    public void setProfile(GamepadProfile profile) {
        if (profile == null) {
            return;
        }
        resetAllControls();
        this.profile = profile;
        this.selectedEditElement = null;
        if (editListener != null) {
            editListener.onElementSelected(null);
        }
        rebuildElements(getWidth(), getHeight());
        invalidate();
    }

    public GamepadProfile getProfile() {
        return profile;
    }

    public void setEditMode(boolean editMode) {
        if (this.editMode == editMode) {
            return;
        }
        resetAllControls();
        this.editMode = editMode;
        this.selectedEditElement = null;
        if (editListener != null) {
            editListener.onElementSelected(null);
        }
        invalidate();
    }

    public boolean isEditMode() {
        return editMode;
    }

    @Nullable
    public ControlElement getSelectedEditElement() {
        return selectedEditElement;
    }

    public void addElementToProfile(ControlElement element) {
        if (profile == null || element == null) {
            return;
        }
        profile.getElements().add(element);
        selectedEditElement = element;
        if (editListener != null) {
            editListener.onElementSelected(element);
        }
        rebuildElements(getWidth(), getHeight());
        invalidate();
    }

    public void removeSelectedElement() {
        if (profile == null || selectedEditElement == null) {
            return;
        }
        profile.getElements().remove(selectedEditElement);
        selectedEditElement = null;
        if (editListener != null) {
            editListener.onElementSelected(null);
        }
        rebuildElements(getWidth(), getHeight());
        invalidate();
    }

    public void scaleSelectedElement(float delta) {
        if (selectedEditElement == null) {
            return;
        }
        selectedEditElement.scale = Math.max(0.35f, Math.min(3.5f, selectedEditElement.scale + delta));
        rebuildElements(getWidth(), getHeight());
        invalidate();
    }

    public void refreshProfileLayout() {
        rebuildElements(getWidth(), getHeight());
        if (editListener != null) {
            editListener.onElementSelected(selectedEditElement);
        }
        invalidate();
    }

    public void setInteractive(boolean interactive) {
        this.interactive = interactive;
        if (!interactive && !editMode) {
            resetAllControls();
        }
        invalidate();
    }

    public void setLookSensitivity(float sensitivity) {
        this.lookSensitivity = Math.max(0.2f, Math.min(12.0f, sensitivity));
    }

    public float getLookSensitivity() {
        return lookSensitivity;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rebuildElements(w, h);
    }

    private void rebuildElements(int w, int h) {
        renderedElements.clear();
        if (w <= 0 || h <= 0 || profile == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        float minDim = Math.min(w, h);

        for (ControlElement el : profile.getElements()) {
            RenderedElement re = new RenderedElement(el);
            re.centerX = el.normX * w;
            re.centerY = el.normY * h;
            float s = el.scale;

            if (GamepadProfile.KIND_STICK_L.equals(el.kind) || GamepadProfile.KIND_STICK_R.equals(el.kind)) {
                re.radius = Math.min(minDim * 0.24f, w * 0.11f) * s;
                re.rect.set(re.centerX - re.radius, re.centerY - re.radius, re.centerX + re.radius, re.centerY + re.radius);
            } else if (GamepadProfile.KIND_DPAD.equals(el.kind)) {
                re.radius = Math.min(minDim * 0.21f, w * 0.095f) * s;
                re.rect.set(re.centerX - re.radius, re.centerY - re.radius, re.centerX + re.radius, re.centerY + re.radius);
            } else if (GamepadProfile.KIND_TOUCH_LOOK.equals(el.kind)) {
                float boxW = w * 0.28f * s;
                float boxH = h * 0.56f * s;
                re.rect.set(re.centerX - boxW * 0.5f, re.centerY - boxH * 0.5f, re.centerX + boxW * 0.5f, re.centerY + boxH * 0.5f);
            } else if (el.circle) {
                re.radius = Math.min(27f * density, minDim * 0.095f) * s;
                re.rect.set(re.centerX - re.radius, re.centerY - re.radius, re.centerX + re.radius, re.centerY + re.radius);
            } else {
                String lbl = el.label != null ? el.label : "";
                float minTextW = labelPaint.measureText(lbl) + 26f * density;
                float baseBw = Math.max((GamepadProfile.KIND_SHORTCUT.equals(el.kind) ? 86f : 76f) * density, minTextW);
                float bw = baseBw * s;
                float bh = 36f * density * s;
                re.rect.set(re.centerX - bw * 0.5f, re.centerY - bh * 0.5f, re.centerX + bw * 0.5f, re.centerY + bh * 0.5f);
            }
            renderedElements.add(re);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (editMode) {
            return handleEditTouch(event);
        }
        if (!interactive) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && listener != null) {
                listener.onBlockedTouch();
            }
            return true;
        }
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }

        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int idx = event.getActionIndex();
                int pointerId = event.getPointerId(idx);
                bindPointer(pointerId, event.getX(idx), event.getY(idx));
                flushAxesIfDue(true);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int pointerId = event.getPointerId(i);
                    ActivePointer bound = activePointers.get(pointerId);
                    if (bound != null) {
                        updatePointer(bound, event.getX(i), event.getY(i));
                    }
                }
                flushAxesIfDue(false);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int idx = event.getActionIndex();
                releasePointer(event.getPointerId(idx));
                flushAxesIfDue(true);
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                resetAllControls();
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private boolean handleEditTouch(MotionEvent event) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        float w = Math.max(1f, getWidth());
        float h = Math.max(1f, getHeight());

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float x = event.getX();
                float y = event.getY();
                RenderedElement hit = findHitElement(x, y, true);
                activePointers.clear();
                if (hit != null) {
                    selectedEditElement = hit.source;
                    activePointers.put(event.getPointerId(0), new ActivePointer(hit, x, y));
                } else {
                    selectedEditElement = null;
                }
                if (editListener != null) {
                    editListener.onElementSelected(selectedEditElement);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                ActivePointer dragging = activePointers.get(event.getPointerId(0));
                if (dragging != null) {
                    float nx = clampFloat((event.getX() - dragging.dragOffsetX) / w, 0.03f, 0.97f);
                    float ny = clampFloat((event.getY() - dragging.dragOffsetY) / h, 0.04f, 0.96f);
                    dragging.target.source.normX = nx;
                    dragging.target.source.normY = ny;
                    rebuildElements(getWidth(), getHeight());
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activePointers.clear();
                return true;
            default:
                return true;
        }
    }

    @Nullable
    private RenderedElement findHitElement(float x, float y, boolean includeLook) {
        for (int i = renderedElements.size() - 1; i >= 0; i--) {
            RenderedElement re = renderedElements.get(i);
            if (!includeLook && GamepadProfile.KIND_TOUCH_LOOK.equals(re.source.kind)) {
                continue;
            }
            if (isPointInElement(re, x, y)) {
                return re;
            }
        }
        if (includeLook) {
            return null;
        }
        for (int i = renderedElements.size() - 1; i >= 0; i--) {
            RenderedElement re = renderedElements.get(i);
            if (GamepadProfile.KIND_TOUCH_LOOK.equals(re.source.kind) && re.rect.contains(x, y)) {
                return re;
            }
        }
        return null;
    }

    private static boolean isPointInElement(RenderedElement re, float x, float y) {
        if (GamepadProfile.KIND_STICK_L.equals(re.source.kind)
                || GamepadProfile.KIND_STICK_R.equals(re.source.kind)
                || GamepadProfile.KIND_DPAD.equals(re.source.kind)) {
            return hitCircle(re.centerX, re.centerY, re.radius * 1.15f, x, y);
        }
        if (re.source.circle) {
            return hitCircle(re.centerX, re.centerY, re.radius * 1.12f, x, y);
        }
        return re.rect.contains(x, y);
    }

    private void bindPointer(int pointerId, float x, float y) {
        RenderedElement hit = findHitElement(x, y, false);
        if (hit == null) {
            return;
        }
        activePointers.put(pointerId, new ActivePointer(hit, x, y));
        String kind = hit.source.kind;
        if (GamepadProfile.KIND_STICK_L.equals(kind) || GamepadProfile.KIND_STICK_R.equals(kind)) {
            hit.activeCount++;
            updateStick(hit, x, y);
        } else if (GamepadProfile.KIND_DPAD.equals(kind)) {
            hit.activeCount++;
            updateDpad(hit, x, y);
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } else if (GamepadProfile.KIND_TOUCH_LOOK.equals(kind)) {
            hit.activeCount++;
        } else if (GamepadProfile.KIND_SHORTCUT.equals(kind)) {
            hit.activeCount++;
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (listener != null) {
                listener.onShortcutTriggered(hit.source.code);
            }
        } else {
            pressButtonElement(hit);
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    private void updatePointer(ActivePointer pointer, float x, float y) {
        RenderedElement el = pointer.target;
        String kind = el.source.kind;
        if (GamepadProfile.KIND_STICK_L.equals(kind) || GamepadProfile.KIND_STICK_R.equals(kind)) {
            updateStick(el, x, y);
        } else if (GamepadProfile.KIND_DPAD.equals(kind)) {
            updateDpad(el, x, y);
        } else if (GamepadProfile.KIND_TOUCH_LOOK.equals(kind)) {
            long now = SystemClock.uptimeMillis();
            float dtMs = Math.max(6f, Math.min(45f, now - pointer.lastMoveTimeMs));
            float dx = x - pointer.lastX;
            float dy = y - pointer.lastY;
            pointer.lastX = x;
            pointer.lastY = y;
            pointer.lastMoveTimeMs = now;

            float density = getResources().getDisplayMetrics().density;
            float dxDp = dx / density;
            float dyDp = dy / density;
            float distDp = (float) Math.hypot(dxDp, dyDp);
            if (distDp < 0.25f) {
                return;
            }

            float vx = dxDp / dtMs;
            float vy = dyDp / dtMs;
            float speedDpPerMs = (float) Math.hypot(vx, vy);
            float refFullSpeed = 1.6f / lookSensitivity;
            float speedNorm = Math.min(1f, speedDpPerMs / Math.max(0.02f, refFullSpeed));
            double curvedMag = 0.14 + 0.86 * Math.pow(speedNorm, 0.72);
            double scale = (curvedMag * 32767.0) / Math.max(0.0001f, speedDpPerMs);

            float targetRx = (float) (vx * scale);
            float targetRy = (float) (vy * scale);
            smoothLookX = smoothLookX * 0.40f + targetRx * 0.60f;
            smoothLookY = smoothLookY * 0.40f + targetRy * 0.60f;

            int rx = clampInt(Math.round(smoothLookX), -32767, 32767);
            int ry = clampInt(Math.round(smoothLookY), -32767, 32767);
            if (rx != lookAxisX || ry != lookAxisY) {
                lookAxisX = rx;
                lookAxisY = ry;
                axesDirty = true;
            }
            handler.removeCallbacks(lookDecayRunnable);
            handler.postDelayed(lookDecayRunnable, LOOK_DECAY_MS);
        }
    }

    private void releasePointer(int pointerId) {
        ActivePointer bound = activePointers.get(pointerId);
        if (bound == null) {
            return;
        }
        activePointers.remove(pointerId);
        RenderedElement el = bound.target;
        if (el.activeCount > 0) {
            el.activeCount--;
        }
        String kind = el.source.kind;
        if (GamepadProfile.KIND_STICK_L.equals(kind) || GamepadProfile.KIND_STICK_R.equals(kind)) {
            if (el.activeCount == 0) {
                el.axisX = 0;
                el.axisY = 0;
                axesDirty = true;
            }
        } else if (GamepadProfile.KIND_DPAD.equals(kind)) {
            if (el.activeCount == 0 && (el.hatX != 0 || el.hatY != 0)) {
                el.hatX = 0;
                el.hatY = 0;
                if (listener != null) {
                    listener.onHatChanged(0, 0);
                }
            }
        } else if (GamepadProfile.KIND_TOUCH_LOOK.equals(kind)) {
            handler.removeCallbacks(lookDecayRunnable);
            smoothLookX = 0f;
            smoothLookY = 0f;
            if (lookAxisX != 0 || lookAxisY != 0) {
                lookAxisX = 0;
                lookAxisY = 0;
                axesDirty = true;
            }
        } else if (!GamepadProfile.KIND_SHORTCUT.equals(kind)) {
            releaseButtonElement(el);
        }
    }

    private void pressButtonElement(RenderedElement el) {
        el.activeCount++;
        String kind = el.source.kind;
        if (GamepadProfile.KIND_TRIGGER_LT.equals(kind)) {
            ltValue = 255;
            axesDirty = true;
            return;
        }
        if (GamepadProfile.KIND_TRIGGER_RT.equals(kind)) {
            rtValue = 255;
            axesDirty = true;
            return;
        }
        int prev = buttonHoldCounts.containsKey(el.source.code) ? buttonHoldCounts.get(el.source.code) : 0;
        buttonHoldCounts.put(el.source.code, prev + 1);
        if (prev == 0 && listener != null) {
            listener.onButtonChanged(el.source.code, true);
        }
    }

    private void releaseButtonElement(RenderedElement el) {
        String kind = el.source.kind;
        if (GamepadProfile.KIND_TRIGGER_LT.equals(kind)) {
            ltValue = hasActiveTrigger(GamepadProfile.KIND_TRIGGER_LT) ? 255 : 0;
            axesDirty = true;
            return;
        }
        if (GamepadProfile.KIND_TRIGGER_RT.equals(kind)) {
            rtValue = hasActiveTrigger(GamepadProfile.KIND_TRIGGER_RT) ? 255 : 0;
            axesDirty = true;
            return;
        }
        int prev = buttonHoldCounts.containsKey(el.source.code) ? buttonHoldCounts.get(el.source.code) : 0;
        int next = Math.max(0, prev - 1);
        buttonHoldCounts.put(el.source.code, next);
        if (prev > 0 && next == 0 && listener != null) {
            listener.onButtonChanged(el.source.code, false);
        }
    }

    private boolean hasActiveTrigger(String triggerKind) {
        for (RenderedElement el : renderedElements) {
            if (triggerKind.equals(el.source.kind) && el.activeCount > 0) {
                return true;
            }
        }
        return false;
    }

    private void updateStick(RenderedElement stick, float x, float y) {
        float dx = x - stick.centerX;
        float dy = y - stick.centerY;
        float dist = (float) Math.hypot(dx, dy);
        float maxDist = Math.max(1f, stick.radius);
        if (dist > maxDist) {
            float scale = maxDist / dist;
            dx *= scale;
            dy *= scale;
        }
        int nx = clampInt(Math.round((dx / maxDist) * 32767f), -32767, 32767);
        int ny = clampInt(Math.round((dy / maxDist) * 32767f), -32767, 32767);
        if (nx != stick.axisX || ny != stick.axisY) {
            stick.axisX = nx;
            stick.axisY = ny;
            axesDirty = true;
        }
    }

    private void updateDpad(RenderedElement dpad, float x, float y) {
        float dx = x - dpad.centerX;
        float dy = y - dpad.centerY;
        float threshold = dpad.radius * 0.25f;
        int nx = Math.abs(dx) > threshold ? (dx > 0 ? 1 : -1) : 0;
        int ny = Math.abs(dy) > threshold ? (dy > 0 ? 1 : -1) : 0;
        if (nx != dpad.hatX || ny != dpad.hatY) {
            dpad.hatX = nx;
            dpad.hatY = ny;
            if (listener != null) {
                listener.onHatChanged(nx, ny);
            }
        }
    }

    private void flushAxesIfDue(boolean force) {
        if (!axesDirty) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (!force && (now - lastAxisFlushMs) < AXIS_FLUSH_INTERVAL_MS) {
            return;
        }
        axesDirty = false;
        lastAxisFlushMs = now;

        int lx = 0;
        int ly = 0;
        int rx = 0;
        int ry = 0;
        boolean hasStickR = false;
        for (RenderedElement el : renderedElements) {
            if (GamepadProfile.KIND_STICK_L.equals(el.source.kind)) {
                lx = el.axisX;
                ly = el.axisY;
            } else if (GamepadProfile.KIND_STICK_R.equals(el.source.kind)) {
                rx = el.axisX;
                ry = el.axisY;
                hasStickR = true;
            }
        }
        if (!hasStickR) {
            rx = lookAxisX;
            ry = lookAxisY;
        }
        if (listener != null) {
            listener.onAxesChanged(lx, ly, rx, ry, ltValue, rtValue);
        }
    }

    private void resetAllControls() {
        handler.removeCallbacks(lookDecayRunnable);
        activePointers.clear();
        for (RenderedElement el : renderedElements) {
            el.activeCount = 0;
            el.axisX = 0;
            el.axisY = 0;
            el.hatX = 0;
            el.hatY = 0;
        }
        for (Map.Entry<String, Integer> entry : buttonHoldCounts.entrySet()) {
            if (entry.getValue() > 0 && listener != null) {
                listener.onButtonChanged(entry.getKey(), false);
            }
        }
        buttonHoldCounts.clear();
        smoothLookX = 0f;
        smoothLookY = 0f;
        lookAxisX = 0;
        lookAxisY = 0;
        ltValue = 0;
        rtValue = 0;
        if (listener != null) {
            listener.onHatChanged(0, 0);
            listener.onAxesChanged(0, 0, 0, 0, 0, 0);
        }
    }

    private static boolean hitCircle(float cx, float cy, float r, float x, float y) {
        float dx = x - cx;
        float dy = y - cy;
        return (dx * dx + dy * dy) <= (r * r);
    }

    private static int clampInt(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    private static float clampFloat(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint);
        float density = getResources().getDisplayMetrics().density;
        float alphaScale = (interactive || editMode) ? 1.0f : 0.42f;

        if (editMode) {
            float step = 28f * density;
            for (float gx = step * 0.5f; gx < w; gx += step) {
                for (float gy = step * 0.5f; gy < h; gy += step) {
                    canvas.drawCircle(gx, gy, 1.15f * density, editGridPaint);
                }
            }
            boolean alignCenterX = selectedEditElement != null && Math.abs(selectedEditElement.normX - 0.5f) < 0.015f;
            boolean alignCenterY = selectedEditElement != null && Math.abs(selectedEditElement.normY - 0.5f) < 0.015f;
            editGuidePaint.setColor(alignCenterX ? ((themeAccent & 0x00FFFFFF) | 0xAA000000) : 0x26FFFFFF);
            canvas.drawLine(w * 0.5f, 0f, w * 0.5f, h, editGuidePaint);
            editGuidePaint.setColor(alignCenterY ? ((themeAccent & 0x00FFFFFF) | 0xAA000000) : 0x26FFFFFF);
            canvas.drawLine(0f, h * 0.5f, w, h * 0.5f, editGuidePaint);
        }

        // Kamera alanini once ciz (arka planda kalsin)
        for (RenderedElement el : renderedElements) {
            if (GamepadProfile.KIND_TOUCH_LOOK.equals(el.source.kind)) {
                lookAreaPaint.setAlpha(Math.round((editMode ? 120 : 65) * alphaScale));
                canvas.drawRoundRect(el.rect, 18f * density, 18f * density, lookAreaPaint);
                subLabelPaint.setAlpha(Math.round(140 * alphaScale));
                canvas.drawText(uiText(R.string.ui_camera_area_drag), el.centerX, el.centerY + 4f * density, subLabelPaint);
                if (editMode && el.source == selectedEditElement) {
                    drawSelectionHighlight(canvas, el, density);
                }
            }
        }

        for (RenderedElement el : renderedElements) {
            String kind = el.source.kind;
            if (GamepadProfile.KIND_TOUCH_LOOK.equals(kind)) {
                continue;
            }
            if (editMode && el.source == selectedEditElement) {
                float glowPad = 7f * density;
                RectF glow = new RectF(el.rect.left - glowPad, el.rect.top - glowPad, el.rect.right + glowPad, el.rect.bottom + glowPad);
                if (el.source.circle || GamepadProfile.KIND_STICK_L.equals(kind) || GamepadProfile.KIND_STICK_R.equals(kind)) {
                    canvas.drawCircle(el.centerX, el.centerY, el.radius + glowPad, editGlowPaint);
                } else {
                    canvas.drawRoundRect(glow, 16f * density, 16f * density, editGlowPaint);
                }
            }
            if (GamepadProfile.KIND_STICK_L.equals(kind) || GamepadProfile.KIND_STICK_R.equals(kind)) {
                drawStick(canvas, el, alphaScale, density);
            } else if (GamepadProfile.KIND_DPAD.equals(kind)) {
                drawDpad(canvas, el, alphaScale, density);
            } else {
                drawButton(canvas, el, alphaScale, density);
            }
            if (editMode && el.source == selectedEditElement) {
                drawSelectionHighlight(canvas, el, density);
            }
        }

        if (editMode && selectedEditElement == null) {
            String hint = uiText(R.string.ui_tap_or_drag_an_item_or_choose_add);
            float textW = editBadgeTextPaint.measureText(hint);
            float bw = textW + 24f * density;
            float bh = 26f * density;
            float cx = w * 0.5f;
            float cy = h - 22f * density;
            RectF pill = new RectF(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f);
            canvas.drawRoundRect(pill, 13f * density, 13f * density, editBadgeBgPaint);
            zoneBorderPaint.setColor(0xFF48413A);
            canvas.drawRoundRect(pill, 13f * density, 13f * density, zoneBorderPaint);
            editBadgeTextPaint.setColor(0xFFD0C5BB);
            float ty = cy - ((editBadgeTextPaint.descent() + editBadgeTextPaint.ascent()) * 0.5f);
            canvas.drawText(hint, cx, ty, editBadgeTextPaint);
        } else if (!interactive && !editMode) {
            canvas.drawText(uiText(R.string.ui_enable_gamepad_on_your_computer), w * 0.5f, h * 0.5f, lockTextPaint);
        }
    }

    private void drawSelectionHighlight(Canvas canvas, RenderedElement el, float density) {
        String kind = el.source.kind;
        float pad = 4f * density;
        RectF sel = new RectF(el.rect.left - pad, el.rect.top - pad, el.rect.right + pad, el.rect.bottom + pad);
        if (el.source.circle || GamepadProfile.KIND_STICK_L.equals(kind) || GamepadProfile.KIND_STICK_R.equals(kind)) {
            canvas.drawCircle(el.centerX, el.centerY, el.radius + pad, editSelectPaint);
        } else {
            canvas.drawRoundRect(sel, 15f * density, 15f * density, editSelectPaint);
        }
        String badge = String.format(java.util.Locale.US, "%.2fx", el.source.scale);
        float bw = editBadgeTextPaint.measureText(badge) + 14f * density;
        float bh = 18f * density;
        float bx = el.centerX;
        float by = el.rect.bottom + pad + bh * 0.5f + 4f * density;
        if (by + bh * 0.5f > getHeight() - 6f * density) {
            by = el.rect.top - pad - bh * 0.5f - 4f * density;
        }
        RectF badgeRect = new RectF(bx - bw * 0.5f, by - bh * 0.5f, bx + bw * 0.5f, by + bh * 0.5f);
        canvas.drawRoundRect(badgeRect, 9f * density, 9f * density, editBadgeBgPaint);
        canvas.drawRoundRect(badgeRect, 9f * density, 9f * density, editSelectPaint);
        editBadgeTextPaint.setColor(0xFFFFF9F3);
        float ty = by - ((editBadgeTextPaint.descent() + editBadgeTextPaint.ascent()) * 0.5f);
        canvas.drawText(badge, bx, ty, editBadgeTextPaint);
    }

    private void drawStick(Canvas canvas, RenderedElement stick, float alphaScale, float density) {
        int accent = controlColor(stick.source.colorHex);
        stickBasePaint.setAlpha(Math.round(255 * alphaScale));
        zoneBorderPaint.setColor(stick.activeCount > 0 ? accent : withAlpha(accent, Math.round(95 * alphaScale)));
        canvas.drawCircle(stick.centerX, stick.centerY, stick.radius, stickBasePaint);
        canvas.drawCircle(stick.centerX, stick.centerY, stick.radius, zoneBorderPaint);

        float knobR = stick.radius * 0.44f;
        float offsetX = (stick.axisX / 32767f) * (stick.radius - knobR * 0.65f);
        float offsetY = (stick.axisY / 32767f) * (stick.radius - knobR * 0.65f);
        stickKnobPaint.setColor(stick.activeCount > 0 ? accent : 0xFF35312D);
        stickKnobPaint.setAlpha(Math.round(255 * alphaScale));
        canvas.drawCircle(stick.centerX + offsetX, stick.centerY + offsetY, knobR, stickKnobPaint);

        subLabelPaint.setAlpha(Math.round(220 * alphaScale));
        canvas.drawText(stick.source.label, stick.centerX + offsetX, stick.centerY + offsetY + 4f * density, subLabelPaint);
    }

    private void drawDpad(Canvas canvas, RenderedElement dpad, float alphaScale, float density) {
        float r = dpad.radius;
        float arm = r * 0.36f;
        int accent = controlColor(dpad.source.colorHex);
        drawDpadArm(canvas, dpad.centerX - arm, dpad.centerY - r, dpad.centerX + arm, dpad.centerY - arm * 0.7f, dpad.hatY < 0, accent, alphaScale, density);
        drawDpadArm(canvas, dpad.centerX - arm, dpad.centerY + arm * 0.7f, dpad.centerX + arm, dpad.centerY + r, dpad.hatY > 0, accent, alphaScale, density);
        drawDpadArm(canvas, dpad.centerX - r, dpad.centerY - arm, dpad.centerX - arm * 0.7f, dpad.centerY + arm, dpad.hatX < 0, accent, alphaScale, density);
        drawDpadArm(canvas, dpad.centerX + arm * 0.7f, dpad.centerY - arm, dpad.centerX + r, dpad.centerY + arm, dpad.hatX > 0, accent, alphaScale, density);
    }

    private void drawDpadArm(
            Canvas canvas,
            float left,
            float top,
            float right,
            float bottom,
            boolean active,
            int accent,
            float alphaScale,
            float density
    ) {
        RectF r = new RectF(left, top, right, bottom);
        if (active) {
            zoneFillActivePaint.setColor(withAlpha(accent, Math.round(220 * alphaScale)));
            canvas.drawRoundRect(r, 8f * density, 8f * density, zoneFillActivePaint);
        } else {
            zoneBgPaint.setAlpha(Math.round(255 * alphaScale));
            canvas.drawRoundRect(r, 8f * density, 8f * density, zoneBgPaint);
        }
        zoneBorderPaint.setColor(withAlpha(accent, Math.round(105 * alphaScale)));
        canvas.drawRoundRect(r, 8f * density, 8f * density, zoneBorderPaint);
    }

    private int controlColor(int original) {
        return original == 0 || (profile.isBuiltIn() && original == 0xFF3B82F6) ? themeAccent : original;
    }

    private void drawButton(Canvas canvas, RenderedElement el, float alphaScale, float density) {
        boolean active = el.activeCount > 0;
        int accent = controlColor(el.source.colorHex);
        if (active) {
            zoneFillActivePaint.setColor(withAlpha(accent, 200));
        }
        zoneBgPaint.setAlpha(Math.round(255 * alphaScale));
        zoneBorderPaint.setColor(active ? accent : withAlpha(accent, Math.round(125 * alphaScale)));

        if (el.source.circle) {
            canvas.drawCircle(el.centerX, el.centerY, el.radius, active ? zoneFillActivePaint : zoneBgPaint);
            canvas.drawCircle(el.centerX, el.centerY, el.radius, zoneBorderPaint);
        } else {
            float corner = 14f * density;
            canvas.drawRoundRect(el.rect, corner, corner, active ? zoneFillActivePaint : zoneBgPaint);
            canvas.drawRoundRect(el.rect, corner, corner, zoneBorderPaint);
        }

        labelPaint.setColor(active && android.graphics.Color.luminance(accent) > .45f
                ? 0xFF291A11 : 0xFFFFF9F3);
        labelPaint.setAlpha(Math.round(255 * alphaScale));
        float textY = el.centerY - ((labelPaint.descent() + labelPaint.ascent()) * 0.5f);
        canvas.drawText(el.source.label, el.centerX, textY, labelPaint);
    }

    private static int withAlpha(int color, int alpha) {
        return ((Math.max(0, Math.min(255, alpha))) << 24) | (color & 0x00FFFFFF);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(lookDecayRunnable);
    }
}
