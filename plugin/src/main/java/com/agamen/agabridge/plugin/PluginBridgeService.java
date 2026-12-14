package com.agamen.agabridge.plugin;

import android.Manifest;
import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.os.SystemClock;
import android.provider.ContactsContract;
import android.service.notification.StatusBarNotification;
import android.telephony.TelephonyManager;
import android.util.Base64;
import android.view.KeyEvent;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONObject;

/**
 * Ana AgaBridge uygulamasinin baglandigi imza korumali kopru servisi.
 * Dokunma komutlarini, telefon bildirim/aramalarini ve telefon medya senkronizasyonunu yonetir.
 */
public class PluginBridgeService extends Service {
    private static volatile PluginBridgeService activeInstance;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Messenger incomingMessenger;
    private Messenger clientMessenger;
    private boolean desktopConnected = false;

    // Gelen arama takibi
    private BroadcastReceiver phoneStateReceiver;
    private boolean callRinging = false;
    private boolean callAnswered = false;
    private boolean ringingNotified = false;
    private String lastCallerDisplay = "";
    private Runnable pendingUnknownRingRunnable;

    // Telefon medyasi takibi
    private String lastSentPhoneMediaSig = "";
    private String lastSentPhoneArtKey = "";
    private long lastSentPhonePosMs = -1L;
    private long lastSentPhoneWallMs = 0L;
    private MediaSessionManager phoneMediaSessionManager;
    private MediaSessionManager.OnActiveSessionsChangedListener activeSessionsListener;
    private final List<MediaController> observedMediaControllers = new ArrayList<>();
    private MediaController activeTargetController;
    private PendingIntent activeNotifPlayPauseIntent;
    private PendingIntent activeNotifNextIntent;
    private PendingIntent activeNotifPrevIntent;
    private boolean usingAudioFallback = false;
    private int consecutiveAudioFallbackHits = 0;

    private final Runnable debouncedMediaRefreshRunnable = () -> {
        if (desktopConnected && clientMessenger != null) {
            pushPhoneMediaStateIfChanged(false);
        }
    };

    private final MediaController.Callback observedMediaCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(@Nullable PlaybackState state) {
            pushPhoneMediaStateIfChanged(false);
        }

        @Override
        public void onMetadataChanged(@Nullable MediaMetadata metadata) {
            pushPhoneMediaStateIfChanged(false);
        }

        @Override
        public void onSessionDestroyed() {
            notifyMediaMightHaveChanged();
        }
    };

    private final Runnable phoneMediaPollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!desktopConnected || clientMessenger == null) {
                return;
            }
            ensurePhoneMediaSessionListenerRegistered();
            pushPhoneMediaStateIfChanged(false);
            mainHandler.postDelayed(this, 1800L);
        }
    };

    public static void notifyMediaMightHaveChanged() {
        PluginBridgeService svc = activeInstance;
        if (svc == null) {
            return;
        }
        svc.mainHandler.removeCallbacks(svc.debouncedMediaRefreshRunnable);
        svc.mainHandler.postDelayed(svc.debouncedMediaRefreshRunnable, 160L);
    }

    public static void notifyStatusChanged() {
        PluginBridgeService svc = activeInstance;
        if (svc != null) {
            svc.mainHandler.post(svc::sendCurrentStatusToClient);
        }
    }

    public static void forwardNotification(String kind, String title, String body, String app) {
        PluginBridgeService svc = activeInstance;
        if (svc == null) {
            return;
        }
        svc.mainHandler.post(() -> svc.sendNotificationToClient(kind, title, body, app));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        incomingMessenger = new Messenger(new IncomingHandler(Looper.getMainLooper()));
        registerPhoneStateReceiver();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return incomingMessenger.getBinder();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        clientMessenger = null;
        desktopConnected = false;
        stopPhoneMediaLoop();
        return true;
    }

    @Override
    public void onDestroy() {
        stopPhoneMediaLoop();
        if (pendingUnknownRingRunnable != null) {
            mainHandler.removeCallbacks(pendingUnknownRingRunnable);
            pendingUnknownRingRunnable = null;
        }
        unregisterPhoneStateReceiver();
        if (activeInstance == this) {
            activeInstance = null;
        }
        super.onDestroy();
    }

    private final class IncomingHandler extends Handler {
        IncomingHandler(Looper looper) {
            super(looper);
        }

        @Override
        public void handleMessage(@NonNull Message msg) {
            switch (msg.what) {
                case PluginContract.MSG_REGISTER_CLIENT:
                    clientMessenger = msg.replyTo;
                    desktopConnected = (msg.arg1 == 1);
                    sendCurrentStatusToClient();
                    if (desktopConnected) {
                        startPhoneMediaLoop();
                    } else {
                        stopPhoneMediaLoop();
                    }
                    break;
                case PluginContract.MSG_UNREGISTER_CLIENT:
                    clientMessenger = null;
                    desktopConnected = false;
                    stopPhoneMediaLoop();
                    break;
                case PluginContract.MSG_SET_CONNECTED:
                    desktopConnected = (msg.arg1 == 1);
                    if (desktopConnected) {
                        sendCurrentStatusToClient();
                        startPhoneMediaLoop();
                    } else {
                        stopPhoneMediaLoop();
                    }
                    break;
                case PluginContract.MSG_SCREEN_TOUCH:
                    if (!desktopConnected) {
                        break;
                    }
                    Bundle touchData = msg.getData();
                    if (touchData != null) {
                        String payload = touchData.getString(PluginContract.KEY_PAYLOAD, "");
                        PluginAccessibilityService.handleRemoteTouchPayload(payload);
                    }
                    break;
                case PluginContract.MSG_MEDIA_COMMAND:
                    Bundle mediaData = msg.getData();
                    if (mediaData != null) {
                        handleMediaCommand(mediaData.getString(PluginContract.KEY_COMMAND, ""));
                    }
                    break;
                case PluginContract.MSG_REFRESH_MEDIA:
                    if (desktopConnected) {
                        lastSentPhoneMediaSig = "";
                        lastSentPhoneArtKey = "";
                        ensurePhoneMediaSessionListenerRegistered();
                        pushPhoneMediaStateIfChanged(true);
                    }
                    break;
                case PluginContract.MSG_QUERY_STATUS:
                    sendCurrentStatusToClient();
                    break;
                default:
                    super.handleMessage(msg);
                    break;
            }
        }
    }

    private void sendCurrentStatusToClient() {
        Messenger target = clientMessenger;
        if (target == null) {
            return;
        }
        boolean touchEnabled = PluginAccessibilityService.isServiceEnabled();
        boolean notifEnabled = NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());
        boolean callsEnabled = hasCallPermissions(this);

        Message msg = Message.obtain(null, PluginContract.MSG_PLUGIN_STATUS);
        Bundle b = new Bundle();
        b.putBoolean(PluginContract.KEY_TOUCH_ENABLED, touchEnabled);
        b.putBoolean(PluginContract.KEY_NOTIF_ENABLED, notifEnabled);
        b.putBoolean(PluginContract.KEY_CALLS_ENABLED, callsEnabled);
        msg.setData(b);
        sendQuietly(target, msg);
    }

    private void sendNotificationToClient(String kind, String title, String body, String app) {
        Messenger target = clientMessenger;
        if (target == null || !desktopConnected) {
            return;
        }
        Message msg = Message.obtain(null, PluginContract.MSG_FORWARD_NOTIFICATION);
        Bundle b = new Bundle();
        b.putString(PluginContract.KEY_KIND, kind == null ? "APP_NOTIFICATION" : kind);
        b.putString(PluginContract.KEY_TITLE, title == null ? "" : title);
        b.putString(PluginContract.KEY_BODY, body == null ? "" : body);
        b.putString(PluginContract.KEY_APP, app == null ? "" : app);
        msg.setData(b);
        sendQuietly(target, msg);
    }

    private void sendPhoneMediaJsonToClient(String json) {
        Messenger target = clientMessenger;
        if (target == null || !desktopConnected || json == null) {
            return;
        }
        Message msg = Message.obtain(null, PluginContract.MSG_PHONE_MEDIA_STATE);
        Bundle b = new Bundle();
        b.putString(PluginContract.KEY_JSON, json);
        msg.setData(b);
        sendQuietly(target, msg);
    }

    private void sendQuietly(Messenger target, Message msg) {
        try {
            target.send(msg);
        } catch (RemoteException ex) {
            clientMessenger = null;
            desktopConnected = false;
            stopPhoneMediaLoop();
        }
    }

    static boolean hasCallPermissions(Context ctx) {
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE)
                == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALL_LOG)
                == PackageManager.PERMISSION_GRANTED;
    }

    // ---- Telefon Medya Senkronizasyonu ve Kontrolu ----

    private static final class NotificationMediaInfo {
        final String packageName;
        final String title;
        final String subtitle;
        final Bitmap artwork;
        final boolean hasPlayAction;
        final boolean hasPauseAction;
        final PendingIntent playPauseIntent;
        final PendingIntent nextIntent;
        final PendingIntent prevIntent;
        final boolean isExplicitMedia;

        NotificationMediaInfo(
                String packageName,
                String title,
                String subtitle,
                Bitmap artwork,
                boolean hasPlayAction,
                boolean hasPauseAction,
                PendingIntent playPauseIntent,
                PendingIntent nextIntent,
                PendingIntent prevIntent,
                boolean isExplicitMedia
        ) {
            this.packageName = packageName;
            this.title = title;
            this.subtitle = subtitle;
            this.artwork = artwork;
            this.hasPlayAction = hasPlayAction;
            this.hasPauseAction = hasPauseAction;
            this.playPauseIntent = playPauseIntent;
            this.nextIntent = nextIntent;
            this.prevIntent = prevIntent;
            this.isExplicitMedia = isExplicitMedia;
        }

        boolean isLikelyPlaying(boolean systemAudioActive) {
            if (hasPauseAction && !hasPlayAction) {
                return true;
            }
            if (hasPlayAction && !hasPauseAction) {
                return false;
            }
            return systemAudioActive;
        }
    }

    private void handleMediaCommand(String command) {
        if (command == null || command.trim().isEmpty()) {
            return;
        }
        String trimmed = command.trim();
        String cmd = trimmed.toUpperCase(Locale.ROOT);

        // 1. Aktif MediaController varsa dogrudan onun uzerinden yonet
        MediaController controller = activeTargetController;
        if (controller == null && activeNotifPlayPauseIntent == null && !usingAudioFallback) {
            controller = selectBestMediaController(collectAllMediaControllers(PluginNotificationListener.getActiveNotificationsSafe()));
        }
        if (controller != null) {
            try {
                MediaController.TransportControls controls = controller.getTransportControls();
                if (cmd.startsWith("SEEK:")) {
                    long targetMs = Math.max(0L, Long.parseLong(trimmed.substring(5).trim()));
                    controls.seekTo(targetMs);
                } else if ("PLAY_PAUSE".equals(cmd)) {
                    PlaybackState ps = controller.getPlaybackState();
                    if (isActivelyPlaying(ps)) {
                        controls.pause();
                    } else {
                        controls.play();
                    }
                } else if ("NEXT".equals(cmd)) {
                    controls.skipToNext();
                } else if ("PREVIOUS".equals(cmd)) {
                    controls.skipToPrevious();
                }
                mainHandler.postDelayed(() -> pushPhoneMediaStateIfChanged(true), 300L);
                return;
            } catch (Exception ignored) {
            }
        }

        // 2. Bildirim tabanli tarayici/medya aksiyonu (PendingIntent) varsa tetikle
        PendingIntent pendingAction = null;
        if ("PLAY_PAUSE".equals(cmd)) {
            pendingAction = activeNotifPlayPauseIntent;
        } else if ("NEXT".equals(cmd)) {
            pendingAction = activeNotifNextIntent;
        } else if ("PREVIOUS".equals(cmd)) {
            pendingAction = activeNotifPrevIntent;
        }
        if (pendingAction != null) {
            try {
                pendingAction.send();
                mainHandler.postDelayed(() -> pushPhoneMediaStateIfChanged(true), 350L);
                return;
            } catch (Exception ignored) {
            }
        }

        // 3. Genel sistem medya tusu yedeği (tarayici / arkaplan sesi icin)
        int keyCode = -1;
        if ("PLAY_PAUSE".equals(cmd)) {
            keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        } else if ("NEXT".equals(cmd)) {
            keyCode = KeyEvent.KEYCODE_MEDIA_NEXT;
        } else if ("PREVIOUS".equals(cmd)) {
            keyCode = KeyEvent.KEYCODE_MEDIA_PREVIOUS;
        }
        if (keyCode != -1) {
            dispatchSystemMediaKey(keyCode);
            mainHandler.postDelayed(() -> pushPhoneMediaStateIfChanged(true), 350L);
        }
    }

    private void dispatchSystemMediaKey(int keyCode) {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Exception ignored) {
        }
    }

    private void startPhoneMediaLoop() {
        mainHandler.removeCallbacks(phoneMediaPollRunnable);
        mainHandler.removeCallbacks(debouncedMediaRefreshRunnable);
        lastSentPhoneMediaSig = "";
        lastSentPhoneArtKey = "";
        lastSentPhonePosMs = -1L;
        consecutiveAudioFallbackHits = 0;
        ensurePhoneMediaSessionListenerRegistered();
        mainHandler.postDelayed(phoneMediaPollRunnable, 350L);
    }

    private void stopPhoneMediaLoop() {
        mainHandler.removeCallbacks(phoneMediaPollRunnable);
        mainHandler.removeCallbacks(debouncedMediaRefreshRunnable);
        unregisterPhoneMediaSessionListener();
        activeTargetController = null;
        activeNotifPlayPauseIntent = null;
        activeNotifNextIntent = null;
        activeNotifPrevIntent = null;
        usingAudioFallback = false;
        consecutiveAudioFallbackHits = 0;
        lastSentPhoneMediaSig = "";
        lastSentPhoneArtKey = "";
        lastSentPhonePosMs = -1L;
    }

    private void ensurePhoneMediaSessionListenerRegistered() {
        if (activeSessionsListener != null) {
            return;
        }
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) {
                return;
            }
            ComponentName listenerComp = new ComponentName(this, PluginNotificationListener.class);
            activeSessionsListener = controllers -> {
                rebindObservedMediaControllers(collectAllMediaControllers(PluginNotificationListener.getActiveNotificationsSafe()));
                pushPhoneMediaStateIfChanged(false);
            };
            msm.addOnActiveSessionsChangedListener(activeSessionsListener, listenerComp, mainHandler);
            phoneMediaSessionManager = msm;
            rebindObservedMediaControllers(collectAllMediaControllers(PluginNotificationListener.getActiveNotificationsSafe()));
        } catch (SecurityException ignored) {
            activeSessionsListener = null;
        } catch (Exception ignored) {
            activeSessionsListener = null;
        }
    }

    private void unregisterPhoneMediaSessionListener() {
        detachAllObservedMediaControllers();
        if (phoneMediaSessionManager != null && activeSessionsListener != null) {
            try {
                phoneMediaSessionManager.removeOnActiveSessionsChangedListener(activeSessionsListener);
            } catch (Exception ignored) {
            }
        }
        activeSessionsListener = null;
        phoneMediaSessionManager = null;
    }

    private void rebindObservedMediaControllers(@Nullable List<MediaController> controllers) {
        if (controllers == null || controllers.isEmpty()) {
            detachAllObservedMediaControllers();
            return;
        }
        if (sameControllerTokens(observedMediaControllers, controllers)) {
            return;
        }
        detachAllObservedMediaControllers();
        for (MediaController c : controllers) {
            if (c == null) {
                continue;
            }
            try {
                c.registerCallback(observedMediaCallback, mainHandler);
                observedMediaControllers.add(c);
            } catch (Exception ignored) {
            }
        }
    }

    private static boolean sameControllerTokens(List<MediaController> a, List<MediaController> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            MediaSession.Token ta = a.get(i).getSessionToken();
            MediaSession.Token tb = b.get(i).getSessionToken();
            if (ta == null || !ta.equals(tb)) {
                return false;
            }
        }
        return true;
    }

    private void detachAllObservedMediaControllers() {
        for (MediaController c : observedMediaControllers) {
            try {
                c.unregisterCallback(observedMediaCallback);
            } catch (Exception ignored) {
            }
        }
        observedMediaControllers.clear();
    }

    private static boolean isActivelyPlaying(@Nullable PlaybackState ps) {
        if (ps == null) {
            return false;
        }
        int s = ps.getState();
        return s == PlaybackState.STATE_PLAYING
                || s == PlaybackState.STATE_BUFFERING
                || s == PlaybackState.STATE_CONNECTING
                || s == PlaybackState.STATE_FAST_FORWARDING
                || s == PlaybackState.STATE_REWINDING;
    }

    private static boolean hasTitleMetadata(@Nullable MediaMetadata meta) {
        if (meta == null) {
            return false;
        }
        String t = firstNonEmpty(
                meta.getString(MediaMetadata.METADATA_KEY_TITLE),
                meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        );
        return !t.isEmpty();
    }

    @Nullable
    private static MediaController selectBestMediaController(@Nullable List<MediaController> controllers) {
        if (controllers == null || controllers.isEmpty()) {
            return null;
        }
        MediaController best = null;
        int bestScore = -1;
        for (MediaController c : controllers) {
            if (c == null) {
                continue;
            }
            PlaybackState ps = c.getPlaybackState();
            int state = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
            boolean hasMeta = hasTitleMetadata(c.getMetadata());
            int score;
            if (state == PlaybackState.STATE_PLAYING) {
                score = hasMeta ? 100 : 90;
            } else if (isActivelyPlaying(ps)) {
                score = hasMeta ? 80 : 70;
            } else if (state == PlaybackState.STATE_PAUSED) {
                score = hasMeta ? 50 : 40;
            } else if (hasMeta && state != PlaybackState.STATE_STOPPED && state != PlaybackState.STATE_ERROR) {
                score = 25;
            } else if (hasMeta) {
                score = 15;
            } else {
                score = 1;
            }
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    private List<MediaController> collectAllMediaControllers(@Nullable StatusBarNotification[] activeNotifs) {
        Map<MediaSession.Token, MediaController> byToken = new LinkedHashMap<>();
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm != null) {
                List<MediaController> sessions = msm.getActiveSessions(
                        new ComponentName(this, PluginNotificationListener.class)
                );
                if (sessions != null) {
                    for (MediaController c : sessions) {
                        if (c != null && c.getSessionToken() != null) {
                            byToken.put(c.getSessionToken(), c);
                        }
                    }
                }
            }
        } catch (SecurityException ignored) {
        } catch (Exception ignored) {
        }

        // Tarayicilarin ve bazi uygulamalarin bildirimde tasidigi MediaSession tokenlarini da havuza ekle
        if (activeNotifs != null) {
            for (StatusBarNotification sbn : activeNotifs) {
                if (sbn == null || sbn.getNotification() == null) {
                    continue;
                }
                MediaSession.Token token = extractMediaSessionToken(sbn.getNotification());
                if (token != null && !byToken.containsKey(token)) {
                    try {
                        byToken.put(token, new MediaController(this, token));
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        List<MediaController> result = new ArrayList<>(byToken.values());
        rebindObservedMediaControllers(result);
        return result;
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private static MediaSession.Token extractMediaSessionToken(@Nullable Notification notification) {
        if (notification == null || notification.extras == null) {
            return null;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token.class);
            }
            Object raw = notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION);
            return (raw instanceof MediaSession.Token) ? (MediaSession.Token) raw : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Nullable
    private StatusBarNotification findMatchingNotification(
            @Nullable StatusBarNotification[] activeNotifs,
            @Nullable MediaController controller
    ) {
        if (activeNotifs == null || controller == null) {
            return null;
        }
        MediaSession.Token targetToken = controller.getSessionToken();
        String targetPkg = controller.getPackageName();
        StatusBarNotification pkgFallback = null;
        for (StatusBarNotification sbn : activeNotifs) {
            if (sbn == null || sbn.getNotification() == null) {
                continue;
            }
            MediaSession.Token tok = extractMediaSessionToken(sbn.getNotification());
            if (targetToken != null && targetToken.equals(tok)) {
                return sbn;
            }
            if (pkgFallback == null
                    && targetPkg != null
                    && targetPkg.equals(sbn.getPackageName())
                    && PluginNotificationListener.isPotentialMediaNotification(sbn.getNotification())) {
                pkgFallback = sbn;
            }
        }
        return pkgFallback;
    }

    @Nullable
    private NotificationMediaInfo findBestNotificationMedia(
            @Nullable StatusBarNotification[] activeNotifs,
            boolean systemAudioActive
    ) {
        if (activeNotifs == null || activeNotifs.length == 0) {
            return null;
        }
        NotificationMediaInfo best = null;
        int bestScore = -1;
        for (StatusBarNotification sbn : activeNotifs) {
            if (sbn == null || sbn.getNotification() == null) {
                continue;
            }
            String pkg = sbn.getPackageName();
            if (pkg == null
                    || PluginContract.MAIN_PACKAGE.equals(pkg)
                    || PluginContract.PLUGIN_PACKAGE.equals(pkg)
                    || "android".equals(pkg)
                    || "com.android.systemui".equals(pkg)) {
                continue;
            }
            Notification n = sbn.getNotification();
            if (!PluginNotificationListener.isPotentialMediaNotification(n)) {
                continue;
            }
            NotificationMediaInfo info = parseNotificationMedia(pkg, n);
            if (info == null) {
                continue;
            }
            boolean playing = info.isLikelyPlaying(systemAudioActive);
            int score = 0;
            if (info.isExplicitMedia) score += 30;
            if (playing) score += 50;
            if (!info.title.isEmpty()) score += 15;
            if (info.playPauseIntent != null) score += 10;
            if (score > bestScore) {
                bestScore = score;
                best = info;
            }
        }
        return best;
    }

    @Nullable
    private NotificationMediaInfo parseNotificationMedia(String pkg, Notification n) {
        Bundle extras = n.extras;
        String template = extras != null ? extras.getString(Notification.EXTRA_TEMPLATE) : null;
        boolean explicitMedia = extractMediaSessionToken(n) != null
                || Notification.CATEGORY_TRANSPORT.equals(n.category)
                || (template != null && template.contains("MediaStyle"));

        boolean hasPlay = false;
        boolean hasPause = false;
        PendingIntent playPauseIntent = null;
        PendingIntent nextIntent = null;
        PendingIntent prevIntent = null;

        if (n.actions != null) {
            for (Notification.Action act : n.actions) {
                if (act == null || act.title == null || act.actionIntent == null) {
                    continue;
                }
                String label = act.title.toString().trim().toLowerCase(Locale.forLanguageTag("tr"));
                if (label.contains("pause") || label.contains("duraklat") || label.equals("stop") || label.equals("durdur")) {
                    hasPause = true;
                    if (playPauseIntent == null) {
                        playPauseIntent = act.actionIntent;
                    }
                } else if (label.contains("play") || label.contains("oynat") || label.contains("devam") || label.contains("resume")) {
                    hasPlay = true;
                    if (playPauseIntent == null) {
                        playPauseIntent = act.actionIntent;
                    }
                } else if (label.contains("next") || label.contains("sonraki") || label.contains("ileri")) {
                    if (nextIntent == null) {
                        nextIntent = act.actionIntent;
                    }
                } else if (label.contains("prev") || label.contains("önceki") || label.contains("onceki") || label.contains("geri")) {
                    if (prevIntent == null) {
                        prevIntent = act.actionIntent;
                    }
                }
            }
        }

        if (!explicitMedia && !hasPlay && !hasPause && nextIntent == null && prevIntent == null) {
            return null;
        }

        String title = "";
        String subtitle = "";
        if (extras != null) {
            title = charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE));
            subtitle = firstNonEmpty(
                    charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT)),
                    charSeqToString(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
            );
        }
        if (title.isEmpty() && !explicitMedia) {
            return null;
        }
        Bitmap art = extractNotificationLargeIcon(n);
        return new NotificationMediaInfo(
                pkg,
                title,
                subtitle,
                art,
                hasPlay,
                hasPause,
                playPauseIntent,
                nextIntent,
                prevIntent,
                explicitMedia
        );
    }

    private boolean isMediaAudioOutputActive() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                List<AudioPlaybackConfiguration> configs = am.getActivePlaybackConfigurations();
                if (configs != null && !configs.isEmpty()) {
                    for (AudioPlaybackConfiguration cfg : configs) {
                        if (cfg == null) {
                            continue;
                        }
                        AudioAttributes attrs = cfg.getAudioAttributes();
                        if (attrs != null && attrs.getUsage() == AudioAttributes.USAGE_MEDIA) {
                            return am.isMusicActive();
                        }
                    }
                }
            }
            return am.isMusicActive();
        } catch (Exception ignored) {
            return false;
        }
    }

    @Nullable
    private Bitmap extractNotificationLargeIcon(@Nullable Notification n) {
        if (n == null) {
            return null;
        }
        try {
            Icon icon = n.getLargeIcon();
            if (icon != null) {
                Drawable d = icon.loadDrawable(this);
                if (d instanceof BitmapDrawable) {
                    Bitmap bmp = ((BitmapDrawable) d).getBitmap();
                    if (bmp != null && !bmp.isRecycled()) {
                        return bmp;
                    }
                }
                if (d != null) {
                    int w = d.getIntrinsicWidth() > 0 ? Math.min(256, d.getIntrinsicWidth()) : 128;
                    int h = d.getIntrinsicHeight() > 0 ? Math.min(256, d.getIntrinsicHeight()) : 128;
                    Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas canvas = new Canvas(bmp);
                    d.setBounds(0, 0, w, h);
                    d.draw(canvas);
                    return bmp;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String charSeqToString(@Nullable CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    private static String firstNonEmpty(@Nullable String... values) {
        if (values == null) {
            return "";
        }
        for (String v : values) {
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }

    private void pushPhoneMediaStateIfChanged(boolean force) {
        if (!desktopConnected || clientMessenger == null) {
            return;
        }
        StatusBarNotification[] activeNotifs = PluginNotificationListener.getActiveNotificationsSafe();
        List<MediaController> allControllers = collectAllMediaControllers(activeNotifs);
        MediaController controller = selectBestMediaController(allControllers);
        boolean systemAudioActive = isMediaAudioOutputActive();
        NotificationMediaInfo notifCandidate = findBestNotificationMedia(activeNotifs, systemAudioActive);

        boolean controllerPlaying = controller != null && isActivelyPlaying(controller.getPlaybackState());
        boolean notifPlaying = notifCandidate != null && notifCandidate.isLikelyPlaying(systemAudioActive);

        boolean active = false;
        boolean playing = false;
        String title = "";
        String artist = "";
        String album = "";
        String player = "";
        long durationMs = 0L;
        long positionMs = 0L;
        Bitmap artBmp = null;

        boolean wasAudioFallback = usingAudioFallback;
        activeTargetController = null;
        activeNotifPlayPauseIntent = null;
        activeNotifNextIntent = null;
        activeNotifPrevIntent = null;
        usingAudioFallback = false;

        // Karar sirasi:
        // 1) Aktif oynatan MediaController (Spotify, YouTube, Chrome/Brave MediaSession vb.)
        // 2) Oynatan medya bildirimi (MediaSession bildirmeyen veya bos birakan tarayicilar)
        // 3) Sistem ses cikisi aktifse (arka planda gizli calan tarayici / web oynatici)
        // 4) Duraklatilmis MediaController veya medya bildirimi
        if (controller != null && controllerPlaying) {
            activeTargetController = controller;
            consecutiveAudioFallbackHits = 0;
            PlaybackState ps = controller.getPlaybackState();
            playing = true;
            if (ps != null) {
                long basePos = Math.max(0L, ps.getPosition());
                if (ps.getState() == PlaybackState.STATE_PLAYING && ps.getLastPositionUpdateTime() > 0L) {
                    long delta = Math.max(0L, SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime());
                    float speed = ps.getPlaybackSpeed() > 0f ? ps.getPlaybackSpeed() : 1f;
                    positionMs = basePos + (long) (delta * speed);
                } else {
                    positionMs = basePos;
                }
            }
            MediaMetadata meta = controller.getMetadata();
            if (meta != null) {
                title = firstNonEmpty(
                        meta.getString(MediaMetadata.METADATA_KEY_TITLE),
                        meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                );
                artist = firstNonEmpty(
                        meta.getString(MediaMetadata.METADATA_KEY_ARTIST),
                        meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                        meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                        meta.getString(MediaMetadata.METADATA_KEY_AUTHOR),
                        meta.getString(MediaMetadata.METADATA_KEY_WRITER)
                );
                album = firstNonEmpty(
                        meta.getString(MediaMetadata.METADATA_KEY_ALBUM),
                        meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION)
                );
                durationMs = Math.max(0L, meta.getLong(MediaMetadata.METADATA_KEY_DURATION));
                if (durationMs > 0 && positionMs > durationMs) {
                    positionMs = durationMs;
                }
                artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (artBmp == null) {
                    artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
                }
                if (artBmp == null) {
                    artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                }
            }
            // Tarayici MediaController'i bos metadata donduyse ayni oturumun/paketin bildiriminden zenginlestir
            StatusBarNotification matchSbn = findMatchingNotification(activeNotifs, controller);
            if (matchSbn != null && matchSbn.getNotification() != null) {
                Bundle extras = matchSbn.getNotification().extras;
                if (extras != null) {
                    if (title.isEmpty()) {
                        title = charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE));
                    }
                    if (artist.isEmpty()) {
                        artist = firstNonEmpty(
                                charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT)),
                                charSeqToString(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
                        );
                    }
                }
                if (artBmp == null) {
                    artBmp = extractNotificationLargeIcon(matchSbn.getNotification());
                }
            }
            player = resolvePackageLabel(controller.getPackageName());
            if (title.isEmpty()) {
                title = player + " medyası";
            }
            active = true;
        } else if (notifCandidate != null && notifPlaying) {
            consecutiveAudioFallbackHits = 0;
            activeNotifPlayPauseIntent = notifCandidate.playPauseIntent;
            activeNotifNextIntent = notifCandidate.nextIntent;
            activeNotifPrevIntent = notifCandidate.prevIntent;
            active = true;
            playing = true;
            player = resolvePackageLabel(notifCandidate.packageName);
            title = notifCandidate.title.isEmpty() ? (player + " medyası") : notifCandidate.title;
            artist = notifCandidate.subtitle;
            artBmp = notifCandidate.artwork;
        } else if (systemAudioActive) {
            consecutiveAudioFallbackHits++;
            if (consecutiveAudioFallbackHits >= 2 || wasAudioFallback || force) {
                usingAudioFallback = true;
                active = true;
                playing = true;
                if (notifCandidate != null) {
                    activeNotifPlayPauseIntent = notifCandidate.playPauseIntent;
                    activeNotifNextIntent = notifCandidate.nextIntent;
                    activeNotifPrevIntent = notifCandidate.prevIntent;
                    player = resolvePackageLabel(notifCandidate.packageName);
                    title = notifCandidate.title.isEmpty() ? (player + " ses oynatıyor") : notifCandidate.title;
                    artist = notifCandidate.subtitle;
                    artBmp = notifCandidate.artwork;
                } else {
                    player = "Telefon Medya";
                    title = "Telefonda medya oynatılıyor";
                    artist = "Tarayıcı veya arka plan sesi";
                }
            }
        } else if (controller != null) {
            consecutiveAudioFallbackHits = 0;
            activeTargetController = controller;
            PlaybackState ps = controller.getPlaybackState();
            int state = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
            if (ps != null) {
                positionMs = Math.max(0L, ps.getPosition());
            }
            MediaMetadata meta = controller.getMetadata();
            if (meta != null) {
                title = firstNonEmpty(
                        meta.getString(MediaMetadata.METADATA_KEY_TITLE),
                        meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                );
                artist = firstNonEmpty(
                        meta.getString(MediaMetadata.METADATA_KEY_ARTIST),
                        meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
                        meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                        meta.getString(MediaMetadata.METADATA_KEY_AUTHOR)
                );
                album = firstNonEmpty(
                        meta.getString(MediaMetadata.METADATA_KEY_ALBUM),
                        meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION)
                );
                durationMs = Math.max(0L, meta.getLong(MediaMetadata.METADATA_KEY_DURATION));
                if (durationMs > 0 && positionMs > durationMs) {
                    positionMs = durationMs;
                }
                artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (artBmp == null) {
                    artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
                }
                if (artBmp == null) {
                    artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                }
            }
            StatusBarNotification matchSbn = findMatchingNotification(activeNotifs, controller);
            if (matchSbn != null && matchSbn.getNotification() != null) {
                Bundle extras = matchSbn.getNotification().extras;
                if (extras != null) {
                    if (title.isEmpty()) {
                        title = charSeqToString(extras.getCharSequence(Notification.EXTRA_TITLE));
                    }
                    if (artist.isEmpty()) {
                        artist = firstNonEmpty(
                                charSeqToString(extras.getCharSequence(Notification.EXTRA_TEXT)),
                                charSeqToString(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
                        );
                    }
                }
                if (artBmp == null) {
                    artBmp = extractNotificationLargeIcon(matchSbn.getNotification());
                }
            }
            player = resolvePackageLabel(controller.getPackageName());
            active = state == PlaybackState.STATE_PAUSED || !title.isEmpty();
        } else if (notifCandidate != null) {
            consecutiveAudioFallbackHits = 0;
            activeNotifPlayPauseIntent = notifCandidate.playPauseIntent;
            activeNotifNextIntent = notifCandidate.nextIntent;
            activeNotifPrevIntent = notifCandidate.prevIntent;
            player = resolvePackageLabel(notifCandidate.packageName);
            title = notifCandidate.title;
            artist = notifCandidate.subtitle;
            artBmp = notifCandidate.artwork;
            active = !title.isEmpty();
        } else {
            consecutiveAudioFallbackHits = 0;
        }

        String artKey = active ? (title + "|" + artist + "|" + album + "|" + (artBmp != null ? (artBmp.getWidth() + "x" + artBmp.getHeight()) : "0")) : "";
        boolean artSame = !force && !artKey.isEmpty() && artKey.equals(lastSentPhoneArtKey);
        long now = System.currentTimeMillis();
        long expectedPos = playing && lastSentPhonePosMs >= 0L
                ? lastSentPhonePosMs + Math.max(0L, now - lastSentPhoneWallMs)
                : lastSentPhonePosMs;
        boolean significantSeek = active && durationMs > 0 && Math.abs(positionMs - expectedPos) > 2500L;

        String sig = active + "|" + playing + "|" + title + "|" + artist + "|" + album + "|" + player + "|" + durationMs + "|" + artKey;
        if (!force && sig.equals(lastSentPhoneMediaSig) && !significantSeek) {
            if (playing) {
                lastSentPhonePosMs = positionMs;
                lastSentPhoneWallMs = now;
            }
            return;
        }

        try {
            JSONObject obj = new JSONObject();
            obj.put("active", active);
            obj.put("playing", playing);
            obj.put("title", title);
            obj.put("artist", artist);
            obj.put("album", album);
            obj.put("player", player);
            obj.put("durationMs", durationMs);
            obj.put("positionMs", positionMs);
            obj.put("artKeep", artSame);
            if (!artSame) {
                obj.put("artB64", active && artBmp != null ? encodeBitmapThumbBase64(artBmp, 128) : "");
            }
            lastSentPhoneMediaSig = sig;
            lastSentPhoneArtKey = artKey;
            lastSentPhonePosMs = positionMs;
            lastSentPhoneWallMs = now;
            sendPhoneMediaJsonToClient(obj.toString());
        } catch (Exception ignored) {
        }
    }

    private static String encodeBitmapThumbBase64(Bitmap src, int targetSize) {
        try {
            int w = src.getWidth();
            int h = src.getHeight();
            if (w <= 0 || h <= 0) {
                return "";
            }
            int side = Math.min(w, h);
            int x = (w - side) / 2;
            int y = (h - side) / 2;
            Bitmap square = Bitmap.createBitmap(src, x, y, side, side);
            Bitmap scaled = Bitmap.createScaledBitmap(square, targetSize, targetSize, true);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 76, baos);
            if (square != src) square.recycle();
            if (scaled != square && scaled != src) scaled.recycle();
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception ignored) {
            return "";
        }
    }

    private String resolvePackageLabel(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return "Telefon";
        }
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            CharSequence label = pm.getApplicationLabel(info);
            if (label != null && label.length() > 0) {
                return label.toString().trim();
            }
        } catch (Exception ignored) {
        }
        return pkg;
    }

    // ---- Gelen Arama Takibi ----

    private void registerPhoneStateReceiver() {
        if (phoneStateReceiver != null) {
            return;
        }
        phoneStateReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent != null && TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) {
                    handlePhoneStateIntent(intent);
                }
            }
        };
        try {
            IntentFilter filter = new IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
            ContextCompat.registerReceiver(this, phoneStateReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
        } catch (Exception ignored) {
            phoneStateReceiver = null;
        }
    }

    private void unregisterPhoneStateReceiver() {
        if (phoneStateReceiver != null) {
            try {
                unregisterReceiver(phoneStateReceiver);
            } catch (Exception ignored) {
            }
            phoneStateReceiver = null;
        }
    }

    @SuppressWarnings("deprecation")
    private void handlePhoneStateIntent(Intent intent) {
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        if (state == null) {
            return;
        }
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            callRinging = true;
            callAnswered = false;
            String rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
            String number = (rawNumber == null) ? "" : rawNumber.trim();
            if (!number.isEmpty()) {
                if (pendingUnknownRingRunnable != null) {
                    mainHandler.removeCallbacks(pendingUnknownRingRunnable);
                    pendingUnknownRingRunnable = null;
                }
                String display = resolveCallerDisplay(number);
                lastCallerDisplay = display;
                if (!ringingNotified) {
                    ringingNotified = true;
                    sendNotificationToClient("CALL_RINGING", "Gelen Arama", display, "Telefon");
                }
            } else if (!ringingNotified && pendingUnknownRingRunnable == null) {
                pendingUnknownRingRunnable = () -> {
                    pendingUnknownRingRunnable = null;
                    if (callRinging && !ringingNotified) {
                        ringingNotified = true;
                        lastCallerDisplay = "Bilinmeyen numara";
                        sendNotificationToClient("CALL_RINGING", "Gelen Arama", lastCallerDisplay, "Telefon");
                    }
                };
                mainHandler.postDelayed(pendingUnknownRingRunnable, 350L);
            }
        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            callAnswered = true;
            if (pendingUnknownRingRunnable != null) {
                mainHandler.removeCallbacks(pendingUnknownRingRunnable);
                pendingUnknownRingRunnable = null;
            }
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            if (pendingUnknownRingRunnable != null) {
                mainHandler.removeCallbacks(pendingUnknownRingRunnable);
                pendingUnknownRingRunnable = null;
            }
            if (callRinging && !callAnswered) {
                String caller = (lastCallerDisplay == null || lastCallerDisplay.isEmpty())
                        ? "Bilinmeyen numara"
                        : lastCallerDisplay;
                sendNotificationToClient("CALL_MISSED", "Cevapsız Arama", caller, "Telefon");
            }
            callRinging = false;
            callAnswered = false;
            ringingNotified = false;
            lastCallerDisplay = "";
        }
    }

    private String resolveCallerDisplay(String number) {
        if (number == null || number.trim().isEmpty()) {
            return "Bilinmeyen numara";
        }
        String cleanNumber = number.trim();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            return cleanNumber;
        }
        Cursor cursor = null;
        try {
            Uri lookupUri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(cleanNumber)
            );
            cursor = getContentResolver().query(
                    lookupUri,
                    new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME},
                    null,
                    null,
                    null
            );
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) {
                    return name.trim() + " (" + cleanNumber + ")";
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return cleanNumber;
    }
}
