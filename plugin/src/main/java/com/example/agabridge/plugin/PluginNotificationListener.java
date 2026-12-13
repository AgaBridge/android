package com.example.agabridge.plugin;

import android.app.Notification;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import androidx.annotation.Nullable;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Telefondaki uygulama bildirimlerini dinleyip imza korumali kopru uzerinden ana AgaBridge uygulamasina iletir.
 * Ayrica tarayici ve medya bildirimlerindeki degisiklikleri PluginBridgeService'e anlik bildirir.
 */
public class PluginNotificationListener extends NotificationListenerService {
    private static volatile PluginNotificationListener activeInstance;

    private static final long DEDUP_WINDOW_MS = 3000L;
    private static final Set<String> IGNORED_PACKAGES = new HashSet<>(Arrays.asList(
            PluginContract.MAIN_PACKAGE,
            PluginContract.PLUGIN_PACKAGE,
            "android",
            "com.android.systemui",
            "com.android.providers.downloads",
            "com.google.android.gms"
    ));

    private String lastSignature = "";
    private long lastSentMs = 0L;

    @Nullable
    public static StatusBarNotification[] getActiveNotificationsSafe() {
        PluginNotificationListener inst = activeInstance;
        if (inst == null) {
            return null;
        }
        try {
            return inst.getActiveNotifications();
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        super.onDestroy();
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        activeInstance = this;
        PluginBridgeService.notifyStatusChanged();
        PluginBridgeService.notifyMediaMightHaveChanged();
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        if (activeInstance == this) {
            activeInstance = null;
        }
        PluginBridgeService.notifyStatusChanged();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        Notification n = sbn.getNotification();
        if (n != null && isPotentialMediaNotification(n)) {
            PluginBridgeService.notifyMediaMightHaveChanged();
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        String pkg = sbn.getPackageName();
        if (pkg == null || IGNORED_PACKAGES.contains(pkg)) {
            return;
        }
        Notification notification = sbn.getNotification();
        if (notification == null) {
            return;
        }
        if (isPotentialMediaNotification(notification)) {
            PluginBridgeService.notifyMediaMightHaveChanged();
        }
        int flags = notification.flags;
        if ((flags & Notification.FLAG_ONGOING_EVENT) != 0
                || (flags & Notification.FLAG_FOREGROUND_SERVICE) != 0
                || (flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return;
        }
        if (Notification.CATEGORY_CALL.equals(notification.category)) {
            return;
        }

        Bundle extras = notification.extras;
        if (extras == null) {
            return;
        }
        String title = extractText(extras.getCharSequence(Notification.EXTRA_TITLE));
        String bigText = extractText(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        String body = !bigText.isEmpty() ? bigText : extractText(extras.getCharSequence(Notification.EXTRA_TEXT));
        if (title.isEmpty() && body.isEmpty()) {
            return;
        }

        String appName = resolveAppName(pkg);
        long now = System.currentTimeMillis();
        String sig = pkg + "|" + title + "|" + body;
        if (sig.equals(lastSignature) && (now - lastSentMs) < DEDUP_WINDOW_MS) {
            return;
        }
        lastSignature = sig;
        lastSentMs = now;

        PluginBridgeService.forwardNotification("APP_NOTIFICATION", title, body, appName);
    }

    static boolean isPotentialMediaNotification(Notification notification) {
        if (notification == null) {
            return false;
        }
        if (Notification.CATEGORY_TRANSPORT.equals(notification.category)) {
            return true;
        }
        Bundle extras = notification.extras;
        if (extras != null) {
            if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) {
                return true;
            }
            String template = extras.getString(Notification.EXTRA_TEMPLATE);
            if (template != null && template.contains("MediaStyle")) {
                return true;
            }
        }
        int flags = notification.flags;
        boolean ongoing = (flags & Notification.FLAG_ONGOING_EVENT) != 0
                || (flags & Notification.FLAG_FOREGROUND_SERVICE) != 0;
        return ongoing && notification.actions != null && notification.actions.length > 0;
    }

    private String resolveAppName(String packageName) {
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            CharSequence label = pm.getApplicationLabel(info);
            if (label != null && label.length() > 0) {
                return label.toString().trim();
            }
        } catch (Exception ignored) {
        }
        return packageName;
    }

    private static String extractText(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }
}
