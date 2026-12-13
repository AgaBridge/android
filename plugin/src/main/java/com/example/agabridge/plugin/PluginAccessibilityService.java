package com.example.agabridge.plugin;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.Locale;

/**
 * Bilgisayardan gelen sifreli dokunma, kaydirma, gezinme ve metin komutlarini telefon ekranina uygular.
 */
public class PluginAccessibilityService extends AccessibilityService {
    private static volatile PluginAccessibilityService activeInstance;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public static boolean isServiceEnabled() {
        return activeInstance != null;
    }

    public static void handleRemoteTouchPayload(String payload) {
        PluginAccessibilityService svc = activeInstance;
        if (svc == null || payload == null || payload.isEmpty()) {
            return;
        }
        svc.mainHandler.post(() -> svc.executeCommand(payload));
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        activeInstance = this;
        PluginBridgeService.notifyStatusChanged();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (activeInstance == this) {
            activeInstance = null;
            PluginBridgeService.notifyStatusChanged();
        }
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) {
            activeInstance = null;
            PluginBridgeService.notifyStatusChanged();
        }
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }

    private void executeCommand(String payload) {
        if (payload.startsWith("TEXT|")) {
            insertTextIntoFocusedField(payload.substring(5));
            return;
        }

        String[] parts = payload.split("\\|");
        if (parts.length == 0) {
            return;
        }
        String kind = parts[0].toUpperCase(Locale.ROOT);
        switch (kind) {
            case "TAP":
                if (parts.length >= 3) {
                    performPointGesture(parseNorm(parts[1]), parseNorm(parts[2]), 65L);
                }
                break;
            case "LONG":
                if (parts.length >= 3) {
                    long dur = parts.length >= 4 ? clampLong(parseLongSafe(parts[3], 600L), 350L, 1500L) : 600L;
                    performPointGesture(parseNorm(parts[1]), parseNorm(parts[2]), dur);
                }
                break;
            case "SWIPE":
                if (parts.length >= 5) {
                    long dur = parts.length >= 6 ? clampLong(parseLongSafe(parts[5], 220L), 60L, 1200L) : 220L;
                    performSwipe(
                            parseNorm(parts[1]),
                            parseNorm(parts[2]),
                            parseNorm(parts[3]),
                            parseNorm(parts[4]),
                            dur
                    );
                }
                break;
            case "PATH":
                if (parts.length >= 3) {
                    long dur = clampLong(parseLongSafe(parts[1], 220L), 60L, 1200L);
                    performNormalizedPath(parts[2], dur);
                }
                break;
            case "SCROLL":
                if (parts.length >= 4) {
                    double nx = parseNorm(parts[1]);
                    double ny = parseNorm(parts[2]);
                    int steps = (int) Math.max(-4, Math.min(4, parseLongSafe(parts[3], 1)));
                    if (steps != 0) {
                        double delta = 0.16 * steps;
                        double endY = Math.max(0.05, Math.min(0.95, ny - delta));
                        performSwipe(nx, ny, nx, endY, 160L);
                    }
                }
                break;
            case "ACTION":
                if (parts.length >= 2) {
                    handleGlobalActionCommand(parts[1].toUpperCase(Locale.ROOT));
                }
                break;
            case "KEY":
                if (parts.length >= 2) {
                    handleKeyCommand(parts[1].toUpperCase(Locale.ROOT));
                }
                break;
            default:
                break;
        }
    }

    private void handleGlobalActionCommand(String action) {
        switch (action) {
            case "BACK":
                performGlobalAction(GLOBAL_ACTION_BACK);
                break;
            case "HOME":
                performGlobalAction(GLOBAL_ACTION_HOME);
                break;
            case "RECENTS":
                performGlobalAction(GLOBAL_ACTION_RECENTS);
                break;
            case "NOTIFICATIONS":
                performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
                break;
            case "LOCK":
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
                }
                break;
            default:
                break;
        }
    }

    private void handleKeyCommand(String key) {
        AccessibilityNodeInfo focus = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focus == null) {
            return;
        }
        try {
            if ("ENTER".equals(key)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    focus.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
                }
            } else if ("DEL".equals(key)) {
                String current = readEditableText(focus);
                if (current.isEmpty()) {
                    return;
                }
                int selStart = focus.getTextSelectionStart();
                int selEnd = focus.getTextSelectionEnd();
                String next;
                int nextCursor;
                if (selStart >= 0 && selEnd >= 0 && selStart <= current.length() && selEnd <= current.length()) {
                    int a = Math.min(selStart, selEnd);
                    int b = Math.max(selStart, selEnd);
                    if (a != b) {
                        next = current.substring(0, a) + current.substring(b);
                        nextCursor = a;
                    } else if (a > 0) {
                        next = current.substring(0, a - 1) + current.substring(a);
                        nextCursor = a - 1;
                    } else {
                        return;
                    }
                } else {
                    next = current.substring(0, current.length() - 1);
                    nextCursor = next.length();
                }
                applyTextAndCursor(focus, next, nextCursor);
            }
        } finally {
            recycleQuietly(focus);
        }
    }

    private void insertTextIntoFocusedField(String textToInsert) {
        if (textToInsert == null || textToInsert.isEmpty()) {
            return;
        }
        AccessibilityNodeInfo focus = findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (focus == null) {
            return;
        }
        try {
            String current = readEditableText(focus);
            int selStart = focus.getTextSelectionStart();
            int selEnd = focus.getTextSelectionEnd();
            String next;
            int nextCursor;
            if (selStart >= 0 && selEnd >= 0 && selStart <= current.length() && selEnd <= current.length()) {
                int a = Math.min(selStart, selEnd);
                int b = Math.max(selStart, selEnd);
                next = current.substring(0, a) + textToInsert + current.substring(b);
                nextCursor = a + textToInsert.length();
            } else {
                next = current + textToInsert;
                nextCursor = next.length();
            }
            applyTextAndCursor(focus, next, nextCursor);
        } finally {
            recycleQuietly(focus);
        }
    }

    private static String readEditableText(AccessibilityNodeInfo node) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && node.isShowingHintText()) {
            return "";
        }
        CharSequence cs = node.getText();
        return cs != null ? cs.toString() : "";
    }

    private static void applyTextAndCursor(AccessibilityNodeInfo node, String newText, int cursorPos) {
        Bundle setArgs = new Bundle();
        setArgs.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, newText);
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)) {
            int clamped = Math.max(0, Math.min(newText.length(), cursorPos));
            Bundle selArgs = new Bundle();
            selArgs.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, clamped);
            selArgs.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, clamped);
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs);
        }
    }

    private void performPointGesture(double nx, double ny, long durationMs) {
        Point size = getRealScreenSize();
        float x = toPixelX(nx, size.x);
        float y = toPixelY(ny, size.y);
        Path path = new Path();
        path.moveTo(x, y);
        dispatchSingleStroke(path, durationMs);
    }

    private void performSwipe(double x1, double y1, double x2, double y2, long durationMs) {
        Point size = getRealScreenSize();
        Path path = new Path();
        path.moveTo(toPixelX(x1, size.x), toPixelY(y1, size.y));
        path.lineTo(toPixelX(x2, size.x), toPixelY(y2, size.y));
        dispatchSingleStroke(path, durationMs);
    }

    private void performNormalizedPath(String encodedPoints, long durationMs) {
        String[] tokens = encodedPoints.split(";");
        if (tokens.length < 2) {
            return;
        }
        Point size = getRealScreenSize();
        Path path = new Path();
        boolean started = false;
        for (String token : tokens) {
            String[] xy = token.split(",");
            if (xy.length != 2) {
                continue;
            }
            float px = toPixelX(parseNorm(xy[0]), size.x);
            float py = toPixelY(parseNorm(xy[1]), size.y);
            if (!started) {
                path.moveTo(px, py);
                started = true;
            } else {
                path.lineTo(px, py);
            }
        }
        if (started) {
            dispatchSingleStroke(path, durationMs);
        }
    }

    private void dispatchSingleStroke(Path path, long durationMs) {
        try {
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0L, Math.max(40L, durationMs));
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();
            dispatchGesture(gesture, null, null);
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private Point getRealScreenSize() {
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Rect b = wm.getCurrentWindowMetrics().getBounds();
                return new Point(Math.max(1, b.width()), Math.max(1, b.height()));
            }
            Display display = wm.getDefaultDisplay();
            if (display != null) {
                DisplayMetrics dm = new DisplayMetrics();
                display.getRealMetrics(dm);
                return new Point(Math.max(1, dm.widthPixels), Math.max(1, dm.heightPixels));
            }
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return new Point(Math.max(1, dm.widthPixels), Math.max(1, dm.heightPixels));
    }

    private static float toPixelX(double nx, int width) {
        float raw = (float) (Math.max(0.0, Math.min(1.0, nx)) * Math.max(1, width - 1));
        return Math.max(0f, Math.min(Math.max(0, width - 1), raw));
    }

    private static float toPixelY(double ny, int height) {
        float raw = (float) (Math.max(0.0, Math.min(1.0, ny)) * Math.max(1, height - 1));
        return Math.max(0f, Math.min(Math.max(0, height - 1), raw));
    }

    private static double parseNorm(String s) {
        try {
            double v = Double.parseDouble(s.trim());
            if (Double.isNaN(v) || Double.isInfinite(v)) {
                return 0.5;
            }
            return Math.max(0.0, Math.min(1.0, v));
        } catch (Exception ex) {
            return 0.5;
        }
    }

    private static long parseLongSafe(String s, long fallback) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception ex) {
            return fallback;
        }
    }

    private static long clampLong(long val, long min, long max) {
        return Math.max(min, Math.min(max, val));
    }

    @SuppressWarnings("deprecation")
    private static void recycleQuietly(AccessibilityNodeInfo node) {
        if (node != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                node.recycle();
            } catch (Exception ignored) {
            }
        }
    }
}
