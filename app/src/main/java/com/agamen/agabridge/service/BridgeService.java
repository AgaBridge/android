package com.agamen.agabridge.service;

import static com.agamen.brand.Language.uiText;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Binder;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.telephony.TelephonyManager;
import android.util.Base64;
import android.webkit.MimeTypeMap;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import com.agamen.agabridge.ClipboardTrampolineActivity;
import com.agamen.agabridge.MainActivity;
import com.agamen.agabridge.R;
import com.agamen.agabridge.model.ClipboardEntry;
import com.agamen.agabridge.model.NotificationEntry;
import com.agamen.agabridge.model.ReceivedFileEntry;
import com.agamen.agabridge.network.DiscoveryListener;
import com.agamen.agabridge.network.LanSyncClient;
import com.agamen.agabridge.protocol.PairingPayload;
import com.agamen.agabridge.protocol.FileReceipts.Result;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Uygulama alta alinsa bile baglantiyi, kalici pano gecmisini ve dosya alimini yoneten arka plan servisi.
 */
public class BridgeService extends Service implements LanSyncClient.Listener, DiscoveryListener.Listener {
    public interface UiListener {
        void onStateChanged();

        void onHistoryChanged();

        void onFilesChanged();

        void onNotificationsChanged();

        void onMediaStateChanged();

        void onScreenMirrorStateChanged();

        void onScreenMirrorStartRequested(int maxSize, int bitrateKbps, int fps);

        void onFileProgress(String fileName, int percent);

        void onFileSendProgress(String fileName, int percent);

        void onClipboardCopiedFromDesktop(String text);

        void onToastMessage(String message);

        default void onBluetoothAuthRejected(String btAddress, String btName, String reason) {
        }
    }

    public static final String ACTION_DISCONNECT = "com.agamen.agabridge.ACTION_DISCONNECT";
    public static final String ACTION_RECONNECT = "com.agamen.agabridge.ACTION_RECONNECT";
    public static final String ACTION_ENSURE_FOREGROUND = "com.agamen.agabridge.ACTION_ENSURE_FOREGROUND";
    public static final String ACTION_SEND_CLIPBOARD = "com.agamen.agabridge.ACTION_SEND_CLIPBOARD";
    public static final String EXTRA_CLIPBOARD_TEXT = "clipboard_text";
    public static final String EXTRA_START_SCREEN_MIRROR = "start_screen_mirror";
    public static final String EXTRA_MIRROR_MAX_SIZE = "mirror_max_size";
    public static final String EXTRA_MIRROR_BITRATE = "mirror_bitrate";
    public static final String EXTRA_MIRROR_FPS = "mirror_fps";

    private static final String CHANNEL_ID = "agabridge_sync_channel";
    private static final String REMOTE_NOTIFY_CHANNEL_ID = "agabridge_remote_notifications";
    private static final int NOTIFICATION_ID = 1001;
    private static final int MIRROR_REQUEST_NOTIF_ID = 1003;
    private static volatile BridgeService activeInstance;

    private static final String PREFS_NAME = "agabridge_prefs";
    private static final String KEY_HOST = "last_host";
    private static final String KEY_PORT = "last_port";
    private static final String KEY_TOKEN = "last_token";
    private static final String KEY_PEER_NAME = "last_peer_name";
    private static final String KEY_LAST_TRANSPORT = "last_transport";
    private static final String KEY_BT_ADDRESS = "last_bt_address";
    private static final String KEY_BT_NAME = "last_bt_name";
    private static final String KEY_AUTO_CONNECT = "auto_connect";
    private static final String KEY_SHOW_LATENCY = "show_latency";
    private static final String KEY_SHOW_DESKTOP_NOTIF_ALERTS = "show_desktop_notif_alerts";
    private static final String KEY_FORWARD_PHONE_NOTIFS = "forward_phone_notifs";
    private static final String KEY_HISTORY_JSON = "clipboard_history_json";
    private static final String KEY_FILES_JSON = "received_files_json";
    private static final String KEY_NOTIFICATIONS_JSON = "notifications_history_json";
    private static final int MAX_HISTORY = 50;
    private static final int MAX_FILES = 30;
    private static final int MAX_NOTIFICATIONS = 50;
    private static final int MAX_CONCURRENT_TRANSFERS = 8;
    private static final long MAX_INCOMING_FILE_BYTES = 2L * 1024L * 1024L * 1024L;

    private static final class IncomingFileSession {
        final String fileName;
        final String mimeType;
        final long totalBytes;
        final File localFile;
        final OutputStream outputStream;
        long receivedBytes = 0;
        long lastProgressNotifyMs = 0;

        IncomingFileSession(String fileName, String mimeType, long totalBytes, File localFile, OutputStream outputStream) {
            this.fileName = fileName;
            this.mimeType = mimeType;
            this.totalBytes = totalBytes;
            this.localFile = localFile;
            this.outputStream = outputStream;
        }
    }

    private final IBinder binder = new BridgeBinder();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.atomic.AtomicInteger remoteNotifyId = new java.util.concurrent.atomic.AtomicInteger(2000);
    private final ExecutorService exportExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService fileSendExecutor = Executors.newSingleThreadExecutor();
    private final List<ClipboardEntry> history = new ArrayList<>();
    private final List<ReceivedFileEntry> receivedFiles = new ArrayList<>();
    private final List<NotificationEntry> notificationHistory = new ArrayList<>();
    private final Object transferLock = new Object();
    private final Map<String, IncomingFileSession> activeTransfers = new ConcurrentHashMap<>();

    private SharedPreferences prefs;
    private LanSyncClient syncClient;
    private DiscoveryListener discoveryListener;
    private PluginBridgeClient pluginClient;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback wifiCallback;

    private UiListener uiListener;
    private String connectedPeerName = "";
    private String pendingTransport = "WIFI";
    private String pendingHost = "";
    private int pendingPort = 8765;
    private String pendingBtAddress = "";
    private String pendingBtName = "";
    private String lastDiscoveredHost = "";
    private int lastDiscoveredPort = 8765;
    private String lastDiscoveredName = "";
    private long lastDiscoveredEpochMs = 0L;
    private volatile boolean userRequestedReconnect = false;
    private boolean attemptedDiscoveredFallback = false;
    private boolean attemptedCrossTransportFallback = false;
    private String pendingClipboardText = null;
    private String statusSubtitle = uiText(R.string.ui_waiting_for_desktop_128);
    private volatile boolean remoteMouseEnabled = false;
    private volatile boolean remoteGamepadEnabled = false;
    private volatile boolean screenMirrorPending = false;
    private volatile boolean showLatency = true;
    private volatile boolean showDesktopNotificationAlerts = true;
    private volatile boolean forwardPhoneNotifications = true;
    private volatile boolean explicitlyDisconnected = false;
    private volatile boolean mediaActive = false;
    private volatile boolean mediaPlaying = false;
    private volatile String mediaTitle = "";
    private volatile String mediaArtist = "";
    private volatile String mediaAlbum = "";
    private volatile String mediaPlayer = "";
    private volatile long mediaDurationMs = 0L;
    private volatile long mediaPositionMs = 0L;
    private volatile long mediaLastSyncWallMs = 0L;
    private volatile Bitmap mediaArtwork = null;
    private volatile double lastLatencyMs = -1.0;
    private volatile String activeSendFileName = "";
    private volatile int activeSendPercent = -1;

    private int phoneBatteryPercent = -1;
    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updatePhoneBattery(intent);
        }
    };

    private void updatePhoneBattery(Intent intent) {
        if (intent == null || !Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) {
            return;
        }
        int percent = PhoneBatteryLevel.percent(
                intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1));
        if (percent >= 0 && phoneBatteryPercent != percent) {
            phoneBatteryPercent = percent;
            syncClient.sendBatteryPercent(percent);
        }
    }

    private final Runnable latencyPingRunnable = new Runnable() {
        @Override
        public void run() {
            if (uiListener != null && isConnected() && showLatency && syncClient != null) {
                syncClient.sendPing(String.valueOf(System.nanoTime()));
                mainHandler.postDelayed(this, 1500L);
            }
        }
    };

    public class BridgeBinder extends Binder {
        public BridgeService getService() {
            return BridgeService.this;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstance = this;
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        showLatency = prefs.getBoolean(KEY_SHOW_LATENCY, true);
        showDesktopNotificationAlerts = prefs.getBoolean(KEY_SHOW_DESKTOP_NOTIF_ALERTS, true);
        forwardPhoneNotifications = prefs.getBoolean(KEY_FORWARD_PHONE_NOTIFS, true);
        syncClient = new LanSyncClient(this);
        // Protected system broadcast. Its sticky value also supplies the initial level.
        updatePhoneBattery(registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED)));
        discoveryListener = new DiscoveryListener(this, this);
        pluginClient = new PluginBridgeClient(this, new PluginBridgeClient.Listener() {
            @Override
            public void onPluginStatusChanged(boolean installed, boolean touchEnabled, boolean notifEnabled, boolean callsEnabled) {
                if (isConnected() && syncClient != null) {
                    syncClient.sendScreenControl("STATE|TOUCH|" + (touchEnabled ? "1" : "0"));
                }
                notifyScreenMirrorChangedUi();
                notifyStateChanged();
            }

            @Override
            public void onNotificationForwarded(String kind, String title, String body, String app) {
                sendDesktopNotification(kind, title, body, app);
            }

            @Override
            public void onPhoneMediaStateForwarded(String jsonPayload) {
                if (isConnected() && syncClient != null && jsonPayload != null && !jsonPayload.isEmpty()) {
                    syncClient.sendMediaState(jsonPayload);
                }
            }
        });

        createNotificationChannel();
        loadHistoryFromPrefs();
        loadFilesFromPrefs();
        loadNotificationsFromPrefs();

        startForeground(NOTIFICATION_ID, buildNotification(uiText(R.string.ui_preparing_desktop_connection)));
        discoveryListener.start();
        registerWifiCallback();
        pluginClient.ensureBound();
        attemptAutoConnectIfNeeded();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISCONNECT.equals(intent.getAction())) {
            disconnectExplicitly();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_RECONNECT.equals(intent.getAction())) {
            explicitlyDisconnected = false;
            startForeground(NOTIFICATION_ID, buildNotification(buildNotificationText()));
            reconnectSaved();
            return START_STICKY;
        }
        if (intent != null && ACTION_ENSURE_FOREGROUND.equals(intent.getAction())) {
            explicitlyDisconnected = false;
            startForeground(NOTIFICATION_ID, buildNotification(buildNotificationText()));
            return START_STICKY;
        }
        explicitlyDisconnected = false;
        if (discoveryListener != null) {
            discoveryListener.ensureStarted();
        }
        startForeground(NOTIFICATION_ID, buildNotification(buildNotificationText()));
        if (intent != null && ACTION_SEND_CLIPBOARD.equals(intent.getAction())) {
            String text = intent.getStringExtra(EXTRA_CLIPBOARD_TEXT);
            if (text != null && !text.trim().isEmpty()) {
                if (isConnected()) {
                    sendClipboardText(text);
                    Toast.makeText(this, uiText(R.string.ui_sent_to_desktop), Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, uiText(R.string.ui_connect_to_a_computer_first), Toast.LENGTH_SHORT).show();
                }
            }
            return START_STICKY;
        }
        attemptAutoConnectIfNeeded();
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        super.onDestroy();
        mainHandler.removeCallbacks(latencyPingRunnable);
        unregisterReceiver(batteryReceiver);
        if (pluginClient != null) {
            pluginClient.unbind();
        }
        closeAllIncomingFiles();
        exportExecutor.shutdownNow();
        fileSendExecutor.shutdownNow();
        unregisterWifiCallback();
        if (discoveryListener != null) {
            discoveryListener.stop();
        }
        if (syncClient != null) {
            syncClient.shutdown();
        }
    }

    @Override
    public void onTimeout(int startId) {
        handleForegroundServiceTimeout(startId);
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        handleForegroundServiceTimeout(startId);
    }

    private void handleForegroundServiceTimeout(int startId) {
        userRequestedReconnect = false;
        connectedPeerName = "";
        remoteMouseEnabled = false;
        remoteGamepadEnabled = false;
        resetMediaState();
        lastLatencyMs = -1.0;
        mainHandler.removeCallbacks(latencyPingRunnable);
        if (pluginClient != null) {
            pluginClient.setDesktopConnected(false);
        }
        stopScreenMirror();
        closeAllIncomingFiles();
        if (syncClient != null) {
            syncClient.disconnect();
        }
        statusSubtitle = uiText(R.string.ui_background_time_expired_open_agabridge_to_continue);
        notifyStateChanged();
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Exception ignored) {
        }
        stopSelf(startId);
    }

    public void setUiListener(@Nullable UiListener listener) {
        this.uiListener = listener;
        restartLatencyLoopIfNeeded();
        if (listener != null && activeSendPercent >= 0 && !activeSendFileName.isEmpty()) {
            listener.onFileSendProgress(activeSendFileName, activeSendPercent);
        }
    }

    public boolean isConnected() {
        return syncClient != null && syncClient.isConnected();
    }

    public boolean isConnectingOrConnected() {
        return syncClient != null && syncClient.isConnectingOrConnected();
    }

    public boolean isBluetoothConnection() {
        return isConnected() && syncClient != null && syncClient.isBluetoothTransport();
    }

    public String getLastBluetoothAddress() {
        return prefs.getString(KEY_BT_ADDRESS, "");
    }

    public String getLastBluetoothName() {
        return prefs.getString(KEY_BT_NAME, "");
    }

    public void cancelConnecting() {
        userRequestedReconnect = false;
        if (syncClient != null) {
            syncClient.cancelPendingConnect();
        }
        statusSubtitle = uiText(R.string.ui_connection_canceled);
        updateNotification();
        notifyStateChanged();
    }

    public boolean isScreenMirrorActive() {
        return ScreenMirrorService.isStreaming();
    }

    public boolean isScreenMirrorPending() {
        return screenMirrorPending;
    }

    public boolean isPluginInstalled() {
        return pluginClient != null && pluginClient.isPluginInstalled();
    }

    public boolean isPluginBound() {
        return pluginClient != null && pluginClient.isBound();
    }

    public boolean isTouchAccessibilityEnabled() {
        return pluginClient != null && pluginClient.isTouchEnabled();
    }

    public boolean isNotificationAccessEnabled() {
        return pluginClient != null && pluginClient.isNotificationAccessEnabled();
    }

    public boolean isCallPermissionEnabled() {
        return pluginClient != null && pluginClient.isCallPermissionEnabled();
    }

    public void refreshPluginConnection() {
        if (pluginClient != null) {
            pluginClient.ensureBound();
        }
    }

    public void startScreenMirrorWithConsent(int resultCode, @Nullable Intent resultData, int maxSize, int bitrateKbps, int fps) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(MIRROR_REQUEST_NOTIF_ID);
        }
        if (resultCode != Activity.RESULT_OK || resultData == null) {
            screenMirrorPending = false;
            if (syncClient != null && isConnected()) {
                syncClient.sendScreenControl("STATE|ERROR|Ekran paylaşımı izni verilmedi.");
            }
            notifyScreenMirrorChangedUi();
            return;
        }
        if (syncClient == null || !isConnected() || isBluetoothConnection()) {
            screenMirrorPending = false;
            if (syncClient != null && isConnected()) {
                syncClient.sendScreenControl("STATE|ERROR|Ekran yansıtma yalnızca Wi-Fi bağlantısında çalışır.");
            }
            notifyToast(uiText(R.string.ui_mirroring_requires_wi_fi_132));
            notifyScreenMirrorChangedUi();
            return;
        }
        LanSyncClient.StreamAuthInfo auth = syncClient.createVideoStreamAuth();
        if (auth == null) {
            screenMirrorPending = false;
            syncClient.sendScreenControl("STATE|ERROR|Güvenli video kanalı hazırlanamadı.");
            notifyScreenMirrorChangedUi();
            return;
        }
        screenMirrorPending = false;
        Intent svc = new Intent(this, ScreenMirrorService.class);
        svc.setAction(ScreenMirrorService.ACTION_START);
        svc.putExtra(ScreenMirrorService.EXTRA_RESULT_CODE, resultCode);
        svc.putExtra(ScreenMirrorService.EXTRA_RESULT_DATA, resultData);
        svc.putExtra(ScreenMirrorService.EXTRA_MAX_SIZE, maxSize);
        svc.putExtra(ScreenMirrorService.EXTRA_BITRATE_KBPS, bitrateKbps);
        svc.putExtra(ScreenMirrorService.EXTRA_FPS, fps);
        svc.putExtra(ScreenMirrorService.EXTRA_HOST, auth.host);
        svc.putExtra(ScreenMirrorService.EXTRA_PORT, auth.port);
        svc.putExtra(ScreenMirrorService.EXTRA_AUTH_PROOF, auth.authProof);
        svc.putExtra(ScreenMirrorService.EXTRA_AES_KEY, auth.videoAesKey);
        svc.putExtra(ScreenMirrorService.EXTRA_IV_PREFIX, auth.videoIvPrefix);
        svc.putExtra(ScreenMirrorService.EXTRA_STREAM_NONCE, auth.streamNonce);
        ContextCompat.startForegroundService(this, svc);
        notifyScreenMirrorChangedUi();
    }

    public void cancelScreenMirrorPending() {
        screenMirrorPending = false;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(MIRROR_REQUEST_NOTIF_ID);
        }
        if (syncClient != null && isConnected()) {
            syncClient.sendScreenControl("STATE|ERROR|Ekran paylaşımı isteği iptal edildi.");
        }
        notifyScreenMirrorChangedUi();
    }

    public void stopScreenMirror() {
        screenMirrorPending = false;
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(MIRROR_REQUEST_NOTIF_ID);
        }
        try {
            stopService(new Intent(this, ScreenMirrorService.class));
        } catch (Exception ignored) {
        }
        if (syncClient != null && isConnected()) {
            syncClient.sendScreenControl("STATE|STOPPED|Ekran yansıtma durduruldu.");
        }
        notifyScreenMirrorChangedUi();
    }

    public String getConnectedPeerName() {
        return connectedPeerName;
    }

    public String getStatusSubtitle() {
        return statusSubtitle;
    }

    public boolean isRemoteMouseEnabled() {
        return isConnected() && remoteMouseEnabled;
    }

    public void sendMouseEvent(String payload) {
        if (!isConnected() || !remoteMouseEnabled || syncClient == null) {
            return;
        }
        syncClient.sendMouseEvent(payload);
    }

    public void sendKeyEvent(String payload) {
        if (!isConnected() || !remoteMouseEnabled || syncClient == null) {
            return;
        }
        syncClient.sendKeyEvent(payload);
    }

    public boolean isRemoteGamepadEnabled() {
        return isConnected() && remoteGamepadEnabled;
    }

    public void sendGamepadEvent(String payload) {
        if (!isConnected() || !remoteGamepadEnabled || syncClient == null) {
            return;
        }
        syncClient.sendGamepadEvent(payload);
    }

    public void sendShortcutCombo(String comboPayload) {
        if (!isConnected() || (!remoteGamepadEnabled && !remoteMouseEnabled) || syncClient == null) {
            return;
        }
        syncClient.sendKeyEvent(comboPayload);
    }

    public boolean isShowLatency() {
        return showLatency;
    }

    public boolean isShowDesktopNotificationAlerts() {
        return showDesktopNotificationAlerts;
    }

    public void setShowDesktopNotificationAlerts(boolean show) {
        this.showDesktopNotificationAlerts = show;
        prefs.edit().putBoolean(KEY_SHOW_DESKTOP_NOTIF_ALERTS, show).apply();
    }

    public boolean isForwardPhoneNotifications() {
        return forwardPhoneNotifications;
    }

    public void setForwardPhoneNotifications(boolean forward) {
        this.forwardPhoneNotifications = forward;
        prefs.edit().putBoolean(KEY_FORWARD_PHONE_NOTIFS, forward).apply();
    }

    public void setShowLatency(boolean show) {
        this.showLatency = show;
        prefs.edit().putBoolean(KEY_SHOW_LATENCY, show).apply();
        if (!show) {
            lastLatencyMs = -1.0;
        }
        restartLatencyLoopIfNeeded();
        notifyStateChanged();
    }

    public double getLastLatencyMs() {
        return lastLatencyMs;
    }

    private void restartLatencyLoopIfNeeded() {
        mainHandler.removeCallbacks(latencyPingRunnable);
        if (uiListener != null && isConnected() && showLatency) {
            mainHandler.post(latencyPingRunnable);
        }
    }

    private void ensureServiceStartedForeground() {
        explicitlyDisconnected = false;
        try {
            Intent intent = new Intent(this, BridgeService.class);
            intent.setAction(ACTION_ENSURE_FOREGROUND);
            ContextCompat.startForegroundService(this, intent);
        } catch (Exception ignored) {
            try {
                startForeground(NOTIFICATION_ID, buildNotification(buildNotificationText()));
            } catch (Exception ignored2) {
            }
        }
    }

    public boolean hasSavedPairing() {
        boolean hasToken = !prefs.getString(KEY_TOKEN, "").isEmpty();
        boolean hasWifi = !prefs.getString(KEY_HOST, "").isEmpty();
        boolean hasBt = !prefs.getString(KEY_BT_ADDRESS, "").isEmpty();
        return hasToken && (hasWifi || hasBt);
    }

    public boolean hasSavedToken() {
        return !prefs.getString(KEY_TOKEN, "").isEmpty();
    }

    public String getSavedHost() {
        return prefs.getString(KEY_HOST, "");
    }

    public int getSavedPort() {
        return prefs.getInt(KEY_PORT, 8765);
    }

    public List<ClipboardEntry> getHistorySnapshot() {
        return Collections.unmodifiableList(new ArrayList<>(history));
    }

    public List<ReceivedFileEntry> getReceivedFilesSnapshot() {
        return Collections.unmodifiableList(new ArrayList<>(receivedFiles));
    }

    private boolean hasBluetoothConnectPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return true;
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Nullable
    private BluetoothAdapter getBluetoothAdapter() {
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        if (bm != null && bm.getAdapter() != null) {
            return bm.getAdapter();
        }
        return BluetoothAdapter.getDefaultAdapter();
    }

    @SuppressLint("MissingPermission")
    private boolean tryReconnectSavedBluetooth(String token, String peer, boolean notifyIfUnavailable) {
        String btAddr = prefs.getString(KEY_BT_ADDRESS, "");
        if (btAddr.isEmpty() || token.isEmpty()) {
            return false;
        }
        if (!hasBluetoothConnectPermission()) {
            return false;
        }
        BluetoothAdapter adapter = getBluetoothAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            if (notifyIfUnavailable) {
                notifyToast(uiText(R.string.ui_bluetooth_is_off_turn_it_on_to_connect));
            }
            return false;
        }
        try {
            BluetoothDevice device = adapter.getRemoteDevice(btAddr);
            ensureServiceStartedForeground();
            pendingTransport = "BT";
            pendingBtAddress = btAddr;
            pendingBtName = prefs.getString(KEY_BT_NAME, peer);
            statusSubtitle = (pendingBtName.isEmpty() ? peer : pendingBtName) + uiText(R.string.ui_connecting_via_bluetooth);
            notifyStateChanged();
            updateNotification();
            syncClient.connectBluetooth(adapter, device, "", token);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public void attemptAutoConnectIfNeeded() {
        if (syncClient == null || syncClient.isConnectingOrConnected()) {
            return;
        }
        boolean autoConnect = prefs.getBoolean(KEY_AUTO_CONNECT, false);
        String lastTransport = prefs.getString(KEY_LAST_TRANSPORT, "WIFI");
        String host = prefs.getString(KEY_HOST, "");
        int port = prefs.getInt(KEY_PORT, 8765);
        String token = prefs.getString(KEY_TOKEN, "");
        String peer = prefs.getString(KEY_PEER_NAME, uiText(R.string.ui_desktop));

        if (!autoConnect || token.isEmpty()) {
            return;
        }
        if ("BT".equals(lastTransport) && tryReconnectSavedBluetooth(token, peer, false)) {
            return;
        }
        String targetHost = host;
        int targetPort = port;
        if (!lastDiscoveredHost.isEmpty() && (System.currentTimeMillis() - lastDiscoveredEpochMs) <= 30_000L) {
            targetHost = lastDiscoveredHost;
            targetPort = lastDiscoveredPort;
        }
        if (!targetHost.isEmpty()) {
            ensureServiceStartedForeground();
            pendingTransport = "WIFI";
            pendingHost = targetHost;
            pendingPort = targetPort;
            statusSubtitle = peer + uiText(R.string.ui_connecting_135);
            notifyStateChanged();
            updateNotification();
            syncClient.connect(targetHost, targetPort, "", token);
        }
    }

    public void connectWithQr(PairingPayload payload) {
        ensureServiceStartedForeground();
        userRequestedReconnect = false;
        attemptedDiscoveredFallback = false;
        attemptedCrossTransportFallback = false;
        pendingTransport = "WIFI";
        pendingHost = payload.getHost();
        pendingPort = payload.getPort();
        statusSubtitle = payload.getDeviceName() + uiText(R.string.ui_connecting_135);
        notifyStateChanged();
        updateNotification();
        syncClient.connect(payload.getHost(), payload.getPort(), payload.getPairingCode(), payload.getToken());
    }

    public void connectManual(String host, int port, String code) {
        ensureServiceStartedForeground();
        userRequestedReconnect = false;
        attemptedDiscoveredFallback = false;
        attemptedCrossTransportFallback = false;
        String savedToken = prefs.getString(KEY_TOKEN, "");
        String cleanCode = code == null ? "" : code.trim();
        pendingTransport = "WIFI";
        pendingHost = host;
        pendingPort = port;
        statusSubtitle = host + uiText(R.string.ui_connecting_135);
        notifyStateChanged();
        updateNotification();
        syncClient.connect(host, port, cleanCode, savedToken);
    }

    @SuppressLint("MissingPermission")
    public void connectBluetooth(BluetoothDevice device, String pairingCode) {
        String cleanDigits = pairingCode == null ? "" : pairingCode.replaceAll("[^0-9]", "");
        connectBluetoothWithToken(device, pairingCode, "", cleanDigits.length() < 6);
    }

    @SuppressLint("MissingPermission")
    public void connectBluetoothWithToken(BluetoothDevice device, String pairingCode, String explicitToken) {
        String cleanDigits = pairingCode == null ? "" : pairingCode.replaceAll("[^0-9]", "");
        connectBluetoothWithToken(device, pairingCode, explicitToken, cleanDigits.length() < 6);
    }

    @SuppressLint("MissingPermission")
    public void connectBluetoothWithToken(
            BluetoothDevice device,
            String pairingCode,
            String explicitToken,
            boolean allowSavedTokenFallback
    ) {
        if (device == null) {
            return;
        }
        if (!hasBluetoothConnectPermission()) {
            notifyToast(uiText(R.string.ui_bluetooth_connection_permission_required));
            return;
        }
        ensureServiceStartedForeground();
        userRequestedReconnect = false;
        attemptedDiscoveredFallback = false;
        attemptedCrossTransportFallback = false;
        String cleanCode = pairingCode == null ? "" : pairingCode.trim();
        String codeDigits = cleanCode.replaceAll("[^0-9]", "");
        String savedToken = prefs.getString(KEY_TOKEN, "");
        String tokenToUse;
        if (explicitToken != null && !explicitToken.trim().isEmpty()) {
            tokenToUse = explicitToken.trim();
        } else if (codeDigits.length() >= 6) {
            // Kullanici yeni 6 haneli kod girdiyse eski oturum tokeni yerine girilen kod dogrulanmali.
            tokenToUse = "";
        } else if (allowSavedTokenFallback) {
            tokenToUse = savedToken;
        } else {
            tokenToUse = "";
        }
        pendingTransport = "BT";
        pendingBtAddress = device.getAddress() != null ? device.getAddress() : "";
        String devName = "";
        try {
            if (device.getName() != null) {
                devName = device.getName().trim();
            }
        } catch (SecurityException ignored) {
        }
        pendingBtName = devName.isEmpty() ? pendingBtAddress : devName;
        statusSubtitle = pendingBtName + uiText(R.string.ui_connecting_via_bluetooth);
        notifyStateChanged();
        updateNotification();
        syncClient.connectBluetooth(getBluetoothAdapter(), device, cleanCode, tokenToUse);
    }

    public void reconnectSaved() {
        ensureServiceStartedForeground();
        userRequestedReconnect = true;
        attemptedDiscoveredFallback = false;
        attemptedCrossTransportFallback = false;
        if (discoveryListener != null) {
            discoveryListener.ensureStarted();
        }
        String lastTransport = prefs.getString(KEY_LAST_TRANSPORT, "WIFI");
        String host = prefs.getString(KEY_HOST, "");
        int port = prefs.getInt(KEY_PORT, 8765);
        String token = prefs.getString(KEY_TOKEN, "");
        String peer = prefs.getString(KEY_PEER_NAME, uiText(R.string.ui_desktop));

        if ("BT".equals(lastTransport) && tryReconnectSavedBluetooth(token, peer, host.isEmpty())) {
            if (discoveryListener != null) {
                discoveryListener.sendProbe();
            }
            return;
        }

        // Yakin zamanda UDP ile kesfedilen guncel bir IP varsa eski DHCP IP yerine onu onceliklendir.
        String targetHost = host;
        int targetPort = port;
        if (!lastDiscoveredHost.isEmpty() && (System.currentTimeMillis() - lastDiscoveredEpochMs) <= 30_000L) {
            targetHost = lastDiscoveredHost;
            targetPort = lastDiscoveredPort;
        }

        if (targetHost.isEmpty() || token.isEmpty()) {
            if (tryReconnectSavedBluetooth(token, peer, false)) {
                return;
            }
            if (discoveryListener != null) {
                discoveryListener.sendProbe();
            }
            notifyToast(uiText(R.string.ui_searching_for_desktop));
            return;
        }
        pendingTransport = "WIFI";
        pendingHost = targetHost;
        pendingPort = targetPort;
        statusSubtitle = peer + uiText(R.string.ui_connecting_135);
        notifyStateChanged();
        updateNotification();
        syncClient.connect(targetHost, targetPort, "", token);
        if (discoveryListener != null) {
            discoveryListener.sendProbe();
        }
    }

    public void disconnectExplicitly() {
        explicitlyDisconnected = true;
        userRequestedReconnect = false;
        prefs.edit().putBoolean(KEY_AUTO_CONNECT, false).apply();
        connectedPeerName = "";
        remoteMouseEnabled = false;
        remoteGamepadEnabled = false;
        resetMediaState();
        lastLatencyMs = -1.0;
        mainHandler.removeCallbacks(latencyPingRunnable);
        if (pluginClient != null) {
            pluginClient.setDesktopConnected(false);
        }
        stopScreenMirror();
        statusSubtitle = uiText(R.string.ui_open_agabridge_on_your_computer_for_automatic_disc);
        closeAllIncomingFiles();
        if (syncClient != null) {
            syncClient.disconnect();
        }
        notifyStateChanged();
        stopForeground(STOP_FOREGROUND_REMOVE);
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }
        mainHandler.postDelayed(() -> {
            if (explicitlyDisconnected && !isConnectingOrConnected()) {
                stopSelf();
            }
        }, 250L);
    }

    public void sendClipboardText(String text) {
        if (!isConnected()) {
            notifyToast(uiText(R.string.ui_connect_to_a_computer_first));
            return;
        }
        syncClient.sendClipboard(text);
        addHistoryEntry(new ClipboardEntry(text, false, System.currentTimeMillis()));
    }

    public void clearHistory() {
        history.clear();
        saveHistoryToPrefs();
        notifyHistoryChanged();
    }

    public void clearReceivedFiles() {
        for (ReceivedFileEntry entry : receivedFiles) {
            if (entry.getLocalPath() != null && !entry.getLocalPath().isEmpty()) {
                new File(entry.getLocalPath()).delete();
            }
        }
        receivedFiles.clear();
        saveFilesToPrefs();
        notifyFilesChanged();
    }

    public static boolean isAllowedShareUri(@Nullable Uri uri) {
        return uri != null && "content".equalsIgnoreCase(uri.getScheme());
    }

    public void sendFileToDesktop(final Uri uri) {
        if (uri == null) {
            return;
        }
        if (!isAllowedShareUri(uri)) {
            notifyToast(uiText(R.string.ui_this_file_source_is_blocked_for_security));
            return;
        }
        if (!isConnected()) {
            notifyToast(uiText(R.string.ui_connect_to_your_computer_before_sending_a_file));
            return;
        }
        fileSendExecutor.submit(() -> {
            String resolvedName = "dosya_" + System.currentTimeMillis();
            long resolvedSize = 0L;
            ContentResolver resolver = getContentResolver();
            try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        String candidate = cursor.getString(nameIdx);
                        if (candidate != null && !candidate.trim().isEmpty()) {
                            resolvedName = candidate.trim();
                        }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        resolvedSize = cursor.getLong(sizeIdx);
                    }
                }
            } catch (Exception ignored) {
            }

            if (resolvedName.startsWith("dosya_") && uri.getLastPathSegment() != null && !uri.getLastPathSegment().trim().isEmpty()) {
                String seg = uri.getLastPathSegment().trim();
                int slash = seg.lastIndexOf('/');
                resolvedName = slash >= 0 ? seg.substring(slash + 1) : seg;
            }
            final String finalName = resolvedName;
            activeSendFileName = finalName;
            activeSendPercent = 0;
            mainHandler.post(() -> {
                if (uiListener != null) {
                    uiListener.onFileSendProgress(finalName, 0);
                }
            });

            Result result;
            try (InputStream rawIn = resolver.openInputStream(uri)) {
                if (rawIn == null) {
                    throw new IllegalStateException(uiText(R.string.ui_cannot_read_file));
                }
                BufferedInputStream bufferedIn = new BufferedInputStream(rawIn);
                result = syncClient.sendFileStreamBlocking(bufferedIn, finalName, resolvedSize, pct -> {
                    activeSendPercent = pct;
                    mainHandler.post(() -> {
                        if (uiListener != null) {
                            uiListener.onFileSendProgress(finalName, pct);
                        }
                    });
                });
            } catch (Exception ex) {
                activeSendFileName = "";
                activeSendPercent = -1;
                final String err = ex.getMessage();
                mainHandler.post(() -> {
                    if (uiListener != null) {
                        uiListener.onFileSendProgress("", -1);
                    }
                    notifyToast(uiText(R.string.ui_cannot_send_file) + err);
                });
                return;
            }

            activeSendFileName = "";
            activeSendPercent = -1;
            mainHandler.post(() -> {
                if (uiListener != null) {
                    uiListener.onFileSendProgress("", -1);
                }
                if (result == Result.SAVED) {
                    notifyToast(finalName + uiText(R.string.ui_saved_on_desktop));
                } else if (result == Result.REJECTED) {
                    notifyToast(finalName + uiText(R.string.ui_could_not_be_saved_on_desktop));
                } else if (result == Result.UNCONFIRMED) {
                    notifyToast(finalName + uiText(R.string.ui_was_not_confirmed_saved));
                } else {
                    notifyToast(finalName + uiText(R.string.ui_could_not_be_sent));
                }
            });
        });
    }

    public void saveToDownloads(final ReceivedFileEntry entry) {
        exportExecutor.submit(() -> {
            File source = new File(entry.getLocalPath());
            if (!source.isFile()) {
                mainHandler.post(() -> notifyToast(uiText(R.string.ui_file_not_found_in_cache)));
                return;
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Downloads.DISPLAY_NAME, entry.getFileName());
                    values.put(MediaStore.Downloads.MIME_TYPE, entry.getMimeType());
                    values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    values.put(MediaStore.Downloads.IS_PENDING, 1);

                    ContentResolver resolver = getContentResolver();
                    Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) {
                        throw new IllegalStateException(uiText(R.string.ui_cannot_create_file_in_downloads));
                    }
                    try (InputStream in = new BufferedInputStream(new FileInputStream(source));
                         OutputStream out = new BufferedOutputStream(resolver.openOutputStream(uri))) {
                        copyStream(in, out);
                    }
                    ContentValues done = new ContentValues();
                    done.put(MediaStore.Downloads.IS_PENDING, 0);
                    resolver.update(uri, done, null, null);
                } else {
                    File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (downloadsDir != null && !downloadsDir.exists()) {
                        downloadsDir.mkdirs();
                    }
                    File target = uniqueFile(downloadsDir, entry.getFileName());
                    try (InputStream in = new BufferedInputStream(new FileInputStream(source));
                         OutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
                        copyStream(in, out);
                    }
                }

                mainHandler.post(() -> {
                    markFileAsDownloaded(entry);
                    notifyToast(uiText(R.string.ui_saved_to_downloads) + entry.getFileName());
                });
            } catch (Exception ex) {
                mainHandler.post(() -> notifyToast(uiText(R.string.ui_download_failed) + ex.getMessage()));
            }
        });
    }

    private void markFileAsDownloaded(ReceivedFileEntry target) {
        for (int i = 0; i < receivedFiles.size(); i++) {
            ReceivedFileEntry item = receivedFiles.get(i);
            if (item.getTimestampEpochMs() == target.getTimestampEpochMs()
                    && item.getFileName().equals(target.getFileName())) {
                receivedFiles.set(i, item.withDownloaded(true));
                saveFilesToPrefs();
                notifyFilesChanged();
                return;
            }
        }
    }

    private static void copyStream(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[32_768];
        int read;
        while ((read = in.read(buf)) != -1) {
            out.write(buf, 0, read);
        }
        out.flush();
    }

    private static File uniqueFile(File dir, String name) {
        File candidate = new File(dir, name);
        if (!candidate.exists()) {
            return candidate;
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        int counter = 1;
        while (candidate.exists()) {
            candidate = new File(dir, base + " (" + counter++ + ")" + ext);
        }
        return candidate;
    }

    @Nullable
    public String consumePendingClipboardText() {
        String text = pendingClipboardText;
        pendingClipboardText = null;
        return text;
    }

    public void triggerDiscoveryProbe() {
        if (discoveryListener != null) {
            discoveryListener.ensureStarted();
            discoveryListener.sendProbe();
        }
    }

    @Override
    public void onDesktopDiscovered(String deviceName, String host, int tcpPort) {
        if (host == null || host.isEmpty() || tcpPort <= 0) {
            return;
        }
        lastDiscoveredHost = host;
        lastDiscoveredPort = tcpPort;
        lastDiscoveredName = deviceName == null ? uiText(R.string.ui_desktop) : deviceName;
        lastDiscoveredEpochMs = System.currentTimeMillis();

        if (syncClient.isConnected()) {
            return;
        }
        String savedToken = prefs.getString(KEY_TOKEN, "");
        boolean autoConnect = prefs.getBoolean(KEY_AUTO_CONNECT, false);
        boolean shouldConnect = (autoConnect || userRequestedReconnect) && !savedToken.isEmpty();

        // Eski/olu bir Wi-Fi IP'sine baglanilmaya calisilirken yeni guncel IP kesfedildiyse aninda ona gec.
        if (syncClient.isConnecting()) {
            boolean tryingOldWifi = "WIFI".equals(pendingTransport)
                    && (!host.equals(pendingHost) || tcpPort != pendingPort);
            if (shouldConnect && tryingOldWifi) {
                attemptedDiscoveredFallback = true;
                ensureServiceStartedForeground();
                pendingTransport = "WIFI";
                pendingHost = host;
                pendingPort = tcpPort;
                statusSubtitle = lastDiscoveredName + " (" + host + uiText(R.string.ui_connecting_149);
                notifyStateChanged();
                updateNotification();
                syncClient.connect(host, tcpPort, "", savedToken);
            }
            return;
        }

        if (shouldConnect) {
            ensureServiceStartedForeground();
            pendingTransport = "WIFI";
            pendingHost = host;
            pendingPort = tcpPort;
            statusSubtitle = lastDiscoveredName + uiText(R.string.ui_connecting_135);
            notifyStateChanged();
            updateNotification();
            syncClient.connect(host, tcpPort, "", savedToken);
        } else {
            statusSubtitle = uiText(R.string.ui_found) + lastDiscoveredName + " (" + host + ":" + tcpPort + ")";
            notifyStateChanged();
        }
    }

    @Override
    public void onConnected(String peerName, String sessionToken) {
        ensureServiceStartedForeground();
        userRequestedReconnect = false;
        attemptedDiscoveredFallback = false;
        attemptedCrossTransportFallback = false;
        boolean isBt = isBluetoothConnection();
        this.connectedPeerName = peerName;
        this.remoteMouseEnabled = false;
        this.remoteGamepadEnabled = false;
        this.lastLatencyMs = -1.0;
        this.statusSubtitle = uiText(R.string.ui_connected_device) + peerName + (isBt ? " (Bluetooth)" : uiText(R.string.ui_active_in_background));
        SharedPreferences.Editor editor = prefs.edit()
                .putString(KEY_TOKEN, sessionToken)
                .putString(KEY_PEER_NAME, peerName)
                .putString(KEY_LAST_TRANSPORT, isBt ? "BT" : "WIFI")
                .putBoolean(KEY_AUTO_CONNECT, true);
        if (isBt) {
            if (!pendingBtAddress.isEmpty()) {
                editor.putString(KEY_BT_ADDRESS, pendingBtAddress);
            }
            if (!pendingBtName.isEmpty()) {
                editor.putString(KEY_BT_NAME, pendingBtName);
            }
        } else {
            String hostToSave = pendingHost.isEmpty() ? getSavedHost() : pendingHost;
            editor.putString(KEY_HOST, hostToSave)
                    .putInt(KEY_PORT, pendingPort);
        }
        editor.apply();
        updateNotification();
        restartLatencyLoopIfNeeded();
        if (pluginClient != null) {
            pluginClient.setDesktopConnected(true);
        }
        syncClient.sendScreenControl("STATE|TOUCH|" + (isTouchAccessibilityEnabled() ? "1" : "0"));
        syncClient.sendBatteryPercent(phoneBatteryPercent);
        notifyStateChanged();
        notifyScreenMirrorChangedUi();
        notifyToast(peerName + (isBt ? uiText(R.string.ui_connected_via_bluetooth) : uiText(R.string.ui_connected_154)));
    }

    @Override
    public void onDisconnected(String reason, boolean explicitByPeer) {
        closeAllIncomingFiles();
        if (pluginClient != null) {
            pluginClient.setDesktopConnected(false);
        }
        stopScreenMirror();
        resetMediaState();
        this.connectedPeerName = "";
        this.remoteMouseEnabled = false;
        this.remoteGamepadEnabled = false;
        this.lastLatencyMs = -1.0;
        mainHandler.removeCallbacks(latencyPingRunnable);
        this.statusSubtitle = reason;
        if (explicitByPeer) {
            prefs.edit().putBoolean(KEY_AUTO_CONNECT, false).apply();
        }
        updateNotification();
        notifyStateChanged();
    }

    @Override
    public void onAuthRejected(String reason) {
        userRequestedReconnect = false;
        if (pluginClient != null) {
            pluginClient.setDesktopConnected(false);
        }
        resetMediaState();
        this.connectedPeerName = "";
        this.remoteMouseEnabled = false;
        this.remoteGamepadEnabled = false;
        this.lastLatencyMs = -1.0;
        mainHandler.removeCallbacks(latencyPingRunnable);
        String rejectedBtAddr = "BT".equals(pendingTransport) ? pendingBtAddress : "";
        String rejectedBtName = "BT".equals(pendingTransport) ? pendingBtName : "";
        boolean isRateLimitLockout = reason != null && reason.toLowerCase(Locale.ROOT).contains("çok fazla hatalı deneme");
        // Classify the original server response before translating it for the phone.
        if (isRateLimitLockout) {
            java.util.regex.Matcher seconds = java.util.regex.Pattern.compile("[0-9]+").matcher(reason);
            reason = seconds.find() ? String.format(Locale.ROOT, uiText(R.string.message_retry), seconds.group()) : uiText(R.string.message_too_many_attempts);
        } else if ("Eşleştirme kodu veya token hatalı.".equals(reason)) {
            reason = uiText(R.string.message_invalid_pairing);
        }
        this.statusSubtitle = reason;
        if (!isRateLimitLockout) {
            prefs.edit()
                    .remove(KEY_TOKEN)
                    .putBoolean(KEY_AUTO_CONNECT, false)
                    .apply();
        }
        updateNotification();
        notifyStateChanged();
        if (!isRateLimitLockout && !rejectedBtAddr.isEmpty() && uiListener != null) {
            uiListener.onBluetoothAuthRejected(rejectedBtAddr, rejectedBtName, reason);
        } else if (isRateLimitLockout) {
            notifyToast(reason);
        } else {
            notifyToast(reason + uiText(R.string.ui_connect_via_qr_or_a_new_code));
        }
    }

    @Override
    public void onClipboardReceived(String senderName, String text, long timestampEpochMs) {
        addHistoryEntry(new ClipboardEntry(text, true, timestampEpochMs));
        pendingClipboardText = text;
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("AgaBridge", text));
            }
        } catch (Exception ignored) {
        }
        if (uiListener != null) {
            uiListener.onClipboardCopiedFromDesktop(text);
        } else {
            updateNotificationWithMessage(uiText(R.string.ui_new_clipboard) + truncate(text, 45));
        }
    }

    @Override
    public void onFileIncomingStart(String fileId, String fileName, long totalBytes) {
        if (fileId == null || fileId.trim().isEmpty()) {
            return;
        }
        try {
            String normalized = fileName == null ? "" : fileName.replace('\\', '/').trim();
            String safeFileName = normalized.isEmpty()
                    ? "dosya_" + System.currentTimeMillis()
                    : new File(normalized).getName();
            if (safeFileName.isEmpty() || ".".equals(safeFileName) || "..".equals(safeFileName)) {
                safeFileName = "dosya_" + System.currentTimeMillis();
            }
            final String displayName = safeFileName;
            if (totalBytes > MAX_INCOMING_FILE_BYTES) {
                mainHandler.post(() -> notifyToast(uiText(R.string.ui_file_exceeds_the_2_gb_limit) + displayName));
                return;
            }
            String mimeType = resolveMimeType(displayName);
            File dir = new File(getFilesDir(), "received_files");
            synchronized (transferLock) {
                IncomingFileSession previous = activeTransfers.remove(fileId);
                if (previous != null) {
                    closeQuietly(previous.outputStream);
                    if (previous.localFile != null && previous.localFile.exists()) {
                        previous.localFile.delete();
                    }
                }
                if (activeTransfers.size() >= MAX_CONCURRENT_TRANSFERS) {
                    mainHandler.post(() -> notifyToast(uiText(R.string.ui_too_many_simultaneous_transfers)));
                    return;
                }
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                File localFile = uniqueFile(dir, displayName);
                OutputStream out = new BufferedOutputStream(new FileOutputStream(localFile));
                activeTransfers.put(fileId, new IncomingFileSession(displayName, mimeType, totalBytes, localFile, out));
            }
            mainHandler.post(() -> {
                if (uiListener != null) {
                    uiListener.onFileProgress(displayName, 0);
                }
            });
        } catch (Exception ex) {
            mainHandler.post(() -> notifyToast(uiText(R.string.ui_cannot_receive_file) + ex.getMessage()));
        }
    }

    @Override
    public void onFileIncomingChunk(String fileId, byte[] bytes) {
        if (fileId == null || bytes == null) {
            return;
        }
        synchronized (transferLock) {
            IncomingFileSession session = activeTransfers.get(fileId);
            if (session == null) {
                return;
            }
            try {
                if (session.receivedBytes + bytes.length > MAX_INCOMING_FILE_BYTES) {
                    throw new IllegalStateException(uiText(R.string.ui_file_exceeds_the_2_gb_limit_160));
                }
                session.outputStream.write(bytes);
                session.receivedBytes += bytes.length;
                long now = System.currentTimeMillis();
                if (now - session.lastProgressNotifyMs >= 150) {
                    session.lastProgressNotifyMs = now;
                    final int pct = session.totalBytes <= 0
                            ? 0
                            : (int) Math.min(100, (session.receivedBytes * 100L) / session.totalBytes);
                    final String fileName = session.fileName;
                    mainHandler.post(() -> {
                        if (uiListener != null) {
                            uiListener.onFileProgress(fileName, pct);
                        }
                    });
                }
            } catch (Exception ex) {
                activeTransfers.remove(fileId);
                closeQuietly(session.outputStream);
                if (session.localFile != null && session.localFile.exists()) {
                    session.localFile.delete();
                }
                mainHandler.post(() -> {
                    if (uiListener != null) {
                        uiListener.onFileProgress("", -1);
                    }
                    notifyToast(uiText(R.string.ui_file_write_error) + ex.getMessage());
                });
            }
        }
    }

    @Override
    public void onFileIncomingEnd(String fileId, java.util.function.Consumer<Boolean> receipt) {
        if (fileId == null) {
            return;
        }
        IncomingFileSession session;
        long size;
        synchronized (transferLock) {
            session = activeTransfers.remove(fileId);
            if (session == null) {
                receipt.accept(false);
                return;
            }
            try {
                if (session.totalBytes > 0 && session.receivedBytes != session.totalBytes) {
                    throw new IllegalStateException(uiText(R.string.ui_unexpected_file_size));
                }
                session.outputStream.flush();
                session.outputStream.close();
                size = session.receivedBytes;
            } catch (Exception ex) {
                closeQuietly(session.outputStream);
                if (session.localFile != null && session.localFile.exists()) {
                    session.localFile.delete();
                }
                mainHandler.post(() -> {
                    if (uiListener != null) {
                        uiListener.onFileProgress("", -1);
                    }
                    notifyToast(uiText(R.string.ui_could_not_finish_file) + ex.getMessage());
                });
                receipt.accept(false);
                return;
            }
        }

        ReceivedFileEntry entry = new ReceivedFileEntry(
                session.fileName,
                size,
                session.localFile.getAbsolutePath(),
                session.mimeType,
                System.currentTimeMillis(),
                false
        );

        mainHandler.post(() -> {
            receivedFiles.add(0, entry);
            while (receivedFiles.size() > MAX_FILES) {
                ReceivedFileEntry removed = receivedFiles.remove(receivedFiles.size() - 1);
                if (removed.getLocalPath() != null) {
                    new File(removed.getLocalPath()).delete();
                }
            }
            saveFilesToPrefs();
            receipt.accept(true);
            if (uiListener != null) {
                uiListener.onFileProgress("", -1);
                uiListener.onFilesChanged();
                uiListener.onToastMessage(uiText(R.string.ui_file_received_tap_download_to_save) + session.fileName);
            } else {
                updateNotificationWithMessage(uiText(R.string.ui_file_received) + session.fileName);
            }
        });
    }

    @Override
    public void onRemoteMouseStateChanged(boolean enabled) {
        this.remoteMouseEnabled = enabled;
        notifyStateChanged();
    }

    @Override
    public void onRemoteGamepadStateChanged(boolean enabled) {
        this.remoteGamepadEnabled = enabled;
        notifyStateChanged();
    }

    @Override
    public void onNotificationReceived(String senderName, String payload) {
        String app = "";
        String title = "";
        String body = "";
        try {
            JSONObject obj = new JSONObject(payload == null ? "" : payload);
            app = obj.optString("app", "").trim();
            title = obj.optString("title", "").trim();
            body = obj.optString("body", "").trim();
        } catch (Exception ignored) {
            body = payload == null ? "" : payload.trim();
        }
        if (title.isEmpty() && body.isEmpty()) {
            return;
        }
        addNotificationEntry(new NotificationEntry(
                app.isEmpty() ? (senderName == null ? uiText(R.string.ui_desktop) : senderName) : app,
                title.isEmpty() ? (app.isEmpty() ? uiText(R.string.ui_desktop_notification) : app) : title,
                body,
                "DESKTOP_NOTIFICATION",
                NotificationEntry.SOURCE_DESKTOP,
                System.currentTimeMillis()
        ));
        if (!showDesktopNotificationAlerts) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        String displayTitle;
        if (!app.isEmpty() && !title.isEmpty() && !title.toLowerCase(Locale.ROOT).startsWith(app.toLowerCase(Locale.ROOT))) {
            displayTitle = app + " — " + title;
        } else if (!title.isEmpty()) {
            displayTitle = title;
        } else if (!app.isEmpty()) {
            displayTitle = app;
        } else {
            displayTitle = senderName == null || senderName.isEmpty() ? uiText(R.string.ui_desktop_notification) : senderName;
        }

        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                this,
                remoteNotifyId.get(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, REMOTE_NOTIFY_CHANNEL_ID)
                .setSmallIcon(R.drawable.brand_silhouette)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), com.agamen.agabridge.ui.KaroTheme.logo(this)))
                .setColor(com.agamen.agabridge.ui.KaroTheme.accent(this))
                .setContentTitle(displayTitle)
                .setContentText(body.isEmpty() ? displayTitle : body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body.isEmpty() ? displayTitle : body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openPending);
        if (senderName != null && !senderName.isEmpty()) {
            builder.setSubText(senderName);
        }

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(remoteNotifyId.getAndIncrement(), builder.build());
        }
    }

    public static void notifyTouchControlStateChanged() {
        BridgeService service = activeInstance;
        if (service == null) {
            return;
        }
        service.mainHandler.post(() -> {
            service.refreshPluginConnection();
            if (service.isConnected() && service.syncClient != null) {
                service.syncClient.sendScreenControl("STATE|TOUCH|" + (service.isTouchAccessibilityEnabled() ? "1" : "0"));
            }
            service.notifyScreenMirrorChangedUi();
        });
    }

    public static void notifyScreenMirrorStateChanged(boolean active, int w, int h, String reason) {
        BridgeService service = activeInstance;
        if (service == null) {
            return;
        }
        service.mainHandler.post(() -> {
            service.screenMirrorPending = false;
            if (service.isConnected() && service.syncClient != null) {
                if (active) {
                    service.syncClient.sendScreenControl("STATE|ACTIVE|" + w + "|" + h + "|"
                            + (service.isTouchAccessibilityEnabled() ? "1" : "0"));
                } else {
                    String safeReason = (reason == null || reason.trim().isEmpty())
                            ? uiText(R.string.ui_mirroring_stopped)
                            : reason.replace("|", " ").trim();
                    service.syncClient.sendScreenControl("STATE|STOPPED|" + safeReason);
                }
            }
            service.notifyScreenMirrorChangedUi();
        });
    }

    @Override
    public void onScreenControlReceived(String payload) {
        if (payload == null || payload.trim().isEmpty()) {
            return;
        }
        String[] parts = payload.trim().split("\\|");
        String cmd = parts[0].toUpperCase(Locale.ROOT);
        if ("START".equals(cmd)) {
            int maxSize = 960;
            int bitrateKbps = 3000;
            int fps = 30;
            try {
                if (parts.length >= 2) {
                    maxSize = Math.max(480, Math.min(1920, Integer.parseInt(parts[1])));
                }
                if (parts.length >= 3) {
                    bitrateKbps = Math.max(800, Math.min(12000, Integer.parseInt(parts[2])));
                }
                if (parts.length >= 4) {
                    fps = Math.max(15, Math.min(60, Integer.parseInt(parts[3])));
                }
            } catch (NumberFormatException ignored) {
            }

            if (isBluetoothConnection()) {
                if (syncClient != null) {
                    syncClient.sendScreenControl("STATE|ERROR|Ekran yansıtma yalnızca Wi-Fi bağlantısında çalışır.");
                }
                return;
            }
            screenMirrorPending = true;
            if (syncClient != null) {
                syncClient.sendScreenControl("STATE|PENDING");
            }
            notifyScreenMirrorChangedUi();
            if (uiListener != null) {
                uiListener.onScreenMirrorStartRequested(maxSize, bitrateKbps, fps);
            } else {
                showScreenMirrorConsentNotification(maxSize, bitrateKbps, fps);
            }
        } else if ("STOP".equals(cmd)) {
            stopScreenMirror();
        } else if ("KEYFRAME".equals(cmd)) {
            ScreenMirrorService.requestKeyframeIfActive();
        }
    }

    @Override
    public void onScreenTouchReceived(String payload) {
        if (!isScreenMirrorActive() || pluginClient == null) {
            return;
        }
        pluginClient.sendScreenTouch(payload);
    }

    private void showScreenMirrorConsentNotification(int maxSize, int bitrateKbps, int fps) {
        Intent consentIntent = new Intent(this, MainActivity.class);
        consentIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        consentIntent.putExtra(EXTRA_START_SCREEN_MIRROR, true);
        consentIntent.putExtra(EXTRA_MIRROR_MAX_SIZE, maxSize);
        consentIntent.putExtra(EXTRA_MIRROR_BITRATE, bitrateKbps);
        consentIntent.putExtra(EXTRA_MIRROR_FPS, fps);
        PendingIntent pending = PendingIntent.getActivity(
                this,
                MIRROR_REQUEST_NOTIF_ID,
                consentIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String peer = connectedPeerName.isEmpty() ? uiText(R.string.ui_desktop) : connectedPeerName;
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, REMOTE_NOTIFY_CHANNEL_ID)
                .setSmallIcon(R.drawable.brand_silhouette)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), com.agamen.agabridge.ui.KaroTheme.logo(this)))
                .setColor(com.agamen.agabridge.ui.KaroTheme.accent(this))
                .setContentTitle(uiText(R.string.ui_screen_mirroring_request))
                .setContentText(peer + uiText(R.string.ui_wants_to_view_your_screen_tap_to_approve))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pending);

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(MIRROR_REQUEST_NOTIF_ID, builder.build());
        }
    }

    private void notifyScreenMirrorChangedUi() {
        if (uiListener != null) {
            uiListener.onScreenMirrorStateChanged();
        }
    }

    @Override
    public void onMediaStateReceived(String payload) {
        try {
            JSONObject obj = new JSONObject(payload == null ? "" : payload);
            this.mediaActive = obj.optBoolean("active", false);
            this.mediaPlaying = obj.optBoolean("playing", false);
            this.mediaTitle = obj.optString("title", "").trim();
            this.mediaArtist = obj.optString("artist", "").trim();
            this.mediaAlbum = obj.optString("album", "").trim();
            this.mediaPlayer = obj.optString("player", "").trim();
            this.mediaDurationMs = Math.max(0L, obj.optLong("durationMs", 0L));
            this.mediaPositionMs = Math.max(0L, obj.optLong("positionMs", 0L));
            this.mediaLastSyncWallMs = System.currentTimeMillis();
            boolean artKeep = obj.optBoolean("artKeep", false);
            if (!mediaActive) {
                this.mediaArtwork = null;
            } else if (!artKeep) {
                String artB64 = obj.optString("artB64", "");
                if (artB64.isEmpty()) {
                    this.mediaArtwork = null;
                } else {
                    try {
                        byte[] bytes = Base64.decode(artB64, Base64.DEFAULT);
                        this.mediaArtwork = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                    } catch (Exception ignored) {
                        this.mediaArtwork = null;
                    }
                }
            }
        } catch (Exception ignored) {
            resetMediaState();
        }
        notifyMediaStateChanged();
    }

    public boolean isMediaActive() {
        return isConnected() && mediaActive;
    }

    public boolean isMediaPlaying() {
        return mediaPlaying;
    }

    public String getMediaTitle() {
        return mediaTitle;
    }

    public String getMediaArtist() {
        return mediaArtist;
    }

    public String getMediaAlbum() {
        return mediaAlbum;
    }

    public String getMediaPlayer() {
        return mediaPlayer;
    }

    public long getMediaDurationMs() {
        return mediaDurationMs;
    }

    public long getEstimatedMediaPositionMs() {
        if (!mediaActive || mediaDurationMs <= 0L) {
            return 0L;
        }
        if (!mediaPlaying) {
            return Math.min(mediaDurationMs, Math.max(0L, mediaPositionMs));
        }
        long elapsed = Math.max(0L, System.currentTimeMillis() - mediaLastSyncWallMs);
        return Math.min(mediaDurationMs, Math.max(0L, mediaPositionMs + elapsed));
    }

    @Nullable
    public Bitmap getMediaArtwork() {
        return mediaArtwork;
    }

    public void seekMediaTo(long targetMs) {
        if (!isConnected() || syncClient == null) {
            return;
        }
        long clamped = mediaDurationMs > 0 ? Math.max(0L, Math.min(mediaDurationMs, targetMs)) : Math.max(0L, targetMs);
        this.mediaPositionMs = clamped;
        this.mediaLastSyncWallMs = System.currentTimeMillis();
        syncClient.sendMediaCommand("SEEK:" + clamped);
        notifyMediaStateChanged();
    }

    public void sendMediaCommand(String command) {
        if (!isConnected() || syncClient == null) {
            return;
        }
        syncClient.sendMediaCommand(command);
    }

    @Override
    public void onMediaCommandReceived(String command) {
        if (pluginClient != null) {
            pluginClient.sendMediaCommand(command);
        }
    }

    public void refreshPhoneMediaMonitoring() {
        if (pluginClient != null) {
            pluginClient.ensureBound();
            if (isConnected()) {
                pluginClient.refreshPhoneMedia();
            }
        }
    }

    private void resetMediaState() {
        mediaActive = false;
        mediaPlaying = false;
        mediaTitle = "";
        mediaArtist = "";
        mediaAlbum = "";
        mediaPlayer = "";
        mediaDurationMs = 0L;
        mediaPositionMs = 0L;
        mediaLastSyncWallMs = 0L;
        mediaArtwork = null;
        notifyMediaStateChanged();
    }

    private void notifyMediaStateChanged() {
        if (uiListener != null) {
            uiListener.onMediaStateChanged();
        }
    }

    @Override
    public void onPongReceived(String payload) {
        if (!showLatency || payload == null || payload.isEmpty()) {
            return;
        }
        try {
            long sentNano = Long.parseLong(payload.trim());
            this.lastLatencyMs = Math.max(0.1, (System.nanoTime() - sentNano) / 1_000_000.0);
            notifyStateChanged();
        } catch (NumberFormatException ignored) {
        }
    }

    @Override
    public void onError(String message) {
        String savedToken = prefs.getString(KEY_TOKEN, "");
        boolean allowFallback = (userRequestedReconnect || prefs.getBoolean(KEY_AUTO_CONNECT, false))
                && !savedToken.isEmpty()
                && !explicitlyDisconnected;

        // 1. Eski Wi-Fi IP'si zaman asimina ugradiysa ve kesif ile yeni IP bulunduysa aninda yeni IP'yi dene.
        if (allowFallback
                && "WIFI".equals(pendingTransport)
                && !attemptedDiscoveredFallback
                && !lastDiscoveredHost.isEmpty()
                && (System.currentTimeMillis() - lastDiscoveredEpochMs) <= 35_000L
                && (!lastDiscoveredHost.equals(pendingHost) || lastDiscoveredPort != pendingPort)) {
            attemptedDiscoveredFallback = true;
            pendingHost = lastDiscoveredHost;
            pendingPort = lastDiscoveredPort;
            statusSubtitle = lastDiscoveredName + " (" + lastDiscoveredHost + uiText(R.string.ui_retrying);
            notifyStateChanged();
            updateNotification();
            syncClient.connect(lastDiscoveredHost, lastDiscoveredPort, "", savedToken);
            return;
        }

        // 2. Kullanici 'Tekrar Baglan' dediyse ve bir kanal (BT <-> Wi-Fi) basarisiz olduysa diger kayitli kanali dene.
        if (userRequestedReconnect && !attemptedCrossTransportFallback && !savedToken.isEmpty() && !explicitlyDisconnected) {
            attemptedCrossTransportFallback = true;
            String peer = prefs.getString(KEY_PEER_NAME, uiText(R.string.ui_desktop));
            if ("BT".equals(pendingTransport)) {
                String fallbackHost = (!lastDiscoveredHost.isEmpty() && (System.currentTimeMillis() - lastDiscoveredEpochMs) <= 35_000L)
                        ? lastDiscoveredHost
                        : prefs.getString(KEY_HOST, "");
                int fallbackPort = (!lastDiscoveredHost.isEmpty() && (System.currentTimeMillis() - lastDiscoveredEpochMs) <= 35_000L)
                        ? lastDiscoveredPort
                        : prefs.getInt(KEY_PORT, 8765);
                if (!fallbackHost.isEmpty()) {
                    pendingTransport = "WIFI";
                    pendingHost = fallbackHost;
                    pendingPort = fallbackPort;
                    statusSubtitle = peer + uiText(R.string.ui_trying_wi_fi);
                    notifyStateChanged();
                    updateNotification();
                    syncClient.connect(fallbackHost, fallbackPort, "", savedToken);
                    return;
                }
            } else if ("WIFI".equals(pendingTransport)) {
                if (tryReconnectSavedBluetooth(savedToken, peer, false)) {
                    return;
                }
            }
        }

        userRequestedReconnect = false;
        if (pluginClient != null) {
            pluginClient.setDesktopConnected(false);
        }
        resetMediaState();
        this.connectedPeerName = "";
        this.remoteMouseEnabled = false;
        this.remoteGamepadEnabled = false;
        this.lastLatencyMs = -1.0;
        mainHandler.removeCallbacks(latencyPingRunnable);
        this.statusSubtitle = message;
        updateNotification();
        notifyStateChanged();
        notifyToast(message);
    }

    private void addHistoryEntry(ClipboardEntry entry) {
        if (entry.getContent() == null || entry.getContent().trim().isEmpty()) {
            return;
        }
        if (!history.isEmpty()) {
            ClipboardEntry top = history.get(0);
            if (top.getContent().equals(entry.getContent()) && top.isFromDesktop() == entry.isFromDesktop()) {
                return;
            }
        }
        history.add(entry);
        Collections.sort(history, Comparator.comparingLong(ClipboardEntry::getTimestampEpochMs).reversed());
        while (history.size() > MAX_HISTORY) {
            history.remove(history.size() - 1);
        }
        saveHistoryToPrefs();
        notifyHistoryChanged();
    }

    private void loadHistoryFromPrefs() {
        history.clear();
        String raw = prefs.getString(KEY_HISTORY_JSON, "");
        if (raw.isEmpty()) {
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String content = obj.optString("content", "");
                boolean fromDesktop = obj.optBoolean("fromDesktop", true);
                long ts = obj.optLong("ts", System.currentTimeMillis());
                if (!content.isEmpty()) {
                    history.add(new ClipboardEntry(content, fromDesktop, ts));
                }
            }
            Collections.sort(history, Comparator.comparingLong(ClipboardEntry::getTimestampEpochMs).reversed());
        } catch (Exception ignored) {
        }
    }

    private void saveHistoryToPrefs() {
        try {
            JSONArray arr = new JSONArray();
            for (ClipboardEntry entry : history) {
                JSONObject obj = new JSONObject();
                obj.put("content", entry.getContent());
                obj.put("fromDesktop", entry.isFromDesktop());
                obj.put("ts", entry.getTimestampEpochMs());
                arr.put(obj);
            }
            prefs.edit().putString(KEY_HISTORY_JSON, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void loadFilesFromPrefs() {
        receivedFiles.clear();
        String raw = prefs.getString(KEY_FILES_JSON, "");
        if (raw.isEmpty()) {
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                String name = obj.optString("fileName", "");
                long size = obj.optLong("sizeBytes", 0L);
                String localPath = obj.optString("localPath", "");
                String mime = obj.optString("mimeType", "application/octet-stream");
                long ts = obj.optLong("ts", System.currentTimeMillis());
                boolean downloaded = obj.optBoolean("downloaded", false);
                if (!name.isEmpty() && !localPath.isEmpty() && new File(localPath).isFile()) {
                    receivedFiles.add(new ReceivedFileEntry(name, size, localPath, mime, ts, downloaded));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void saveFilesToPrefs() {
        try {
            JSONArray arr = new JSONArray();
            for (ReceivedFileEntry entry : receivedFiles) {
                JSONObject obj = new JSONObject();
                obj.put("fileName", entry.getFileName());
                obj.put("sizeBytes", entry.getSizeBytes());
                obj.put("localPath", entry.getLocalPath());
                obj.put("mimeType", entry.getMimeType());
                obj.put("ts", entry.getTimestampEpochMs());
                obj.put("downloaded", entry.isDownloaded());
                arr.put(obj);
            }
            prefs.edit().putString(KEY_FILES_JSON, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void closeAllIncomingFiles() {
        boolean hadTransfers;
        synchronized (transferLock) {
            hadTransfers = !activeTransfers.isEmpty();
            for (IncomingFileSession session : activeTransfers.values()) {
                closeQuietly(session.outputStream);
                if (session.localFile != null && session.localFile.exists()) {
                    session.localFile.delete();
                }
            }
            activeTransfers.clear();
        }
        if (hadTransfers) {
            mainHandler.post(() -> {
                if (uiListener != null) {
                    uiListener.onFileProgress("", -1);
                }
            });
        }
    }

    private static String resolveMimeType(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < fileName.length()) {
            String ext = fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime != null && !mime.isEmpty()) {
                return mime;
            }
        }
        return "application/octet-stream";
    }

    private static void closeQuietly(OutputStream out) {
        if (out != null) {
            try {
                out.close();
            } catch (Exception ignored) {
            }
        }
    }

    private final Runnable wifiReadyProbeRunnable = () -> {
        if (discoveryListener != null) {
            discoveryListener.ensureStarted();
            discoveryListener.sendProbe();
        }
        attemptAutoConnectIfNeeded();
    };

    private void registerWifiCallback() {
        try {
            connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (connectivityManager == null) {
                return;
            }
            NetworkRequest request = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();
            wifiCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    mainHandler.removeCallbacks(wifiReadyProbeRunnable);
                    mainHandler.postDelayed(wifiReadyProbeRunnable, 400L);
                }

                @Override
                public void onLinkPropertiesChanged(@NonNull Network network, @NonNull LinkProperties linkProperties) {
                    if (!isConnected()) {
                        mainHandler.removeCallbacks(wifiReadyProbeRunnable);
                        mainHandler.postDelayed(wifiReadyProbeRunnable, 400L);
                    }
                }

                @Override
                public void onLost(@NonNull Network network) {
                    mainHandler.post(() -> {
                        if (isConnected() && !isBluetoothConnection() && syncClient != null) {
                            syncClient.sendPing("ka:" + System.currentTimeMillis());
                        }
                    });
                }
            };
            connectivityManager.registerNetworkCallback(request, wifiCallback);
        } catch (Exception ignored) {
        }
    }

    private void unregisterWifiCallback() {
        mainHandler.removeCallbacks(wifiReadyProbeRunnable);
        try {
            if (connectivityManager != null && wifiCallback != null) {
                connectivityManager.unregisterNetworkCallback(wifiCallback);
            }
        } catch (Exception ignored) {
        }
        wifiCallback = null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    uiText(R.string.ui_agabridge_background_connection),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(uiText(R.string.ui_keeps_the_clipboard_and_file_connection_active_in));
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
                NotificationChannel remoteChannel = new NotificationChannel(
                        REMOTE_NOTIFY_CHANNEL_ID,
                        uiText(R.string.ui_desktop_notifications),
                        NotificationManager.IMPORTANCE_HIGH
                );
                remoteChannel.setDescription(uiText(R.string.ui_shows_synced_notifications_from_your_computer));
                manager.createNotificationChannel(remoteChannel);
            }
        }
    }

    private String buildNotificationText() {
        if (isConnected()) {
            return uiText(R.string.ui_connected) + connectedPeerName;
        }
        return uiText(R.string.ui_waiting_for_desktop);
    }

    public static void refreshNotificationIcon() {
        BridgeService service = activeInstance;
        if (service != null) service.updateNotification();
    }

    private void updateNotification() {
        if (explicitlyDisconnected) {
            return;
        }
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(buildNotificationText()));
        }
    }

    private void updateNotificationWithMessage(String message) {
        if (explicitlyDisconnected) {
            return;
        }
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIFICATION_ID, buildNotification(message));
        }
    }

    private Notification buildNotification(String contentText) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.brand_silhouette)
                .setLargeIcon(BitmapFactory.decodeResource(getResources(), com.agamen.agabridge.ui.KaroTheme.logo(this)))
                .setColor(com.agamen.agabridge.ui.KaroTheme.accent(this))
                .setContentTitle("AgaBridge")
                .setContentText(contentText)
                .setContentIntent(openPending)
                .setOngoing(true)
                .setOnlyAlertOnce(true);

        if (isConnected()) {
            Intent sendClipIntent = new Intent(this, ClipboardTrampolineActivity.class);
            sendClipIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent sendClipPending = PendingIntent.getActivity(
                    this,
                    2,
                    sendClipIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            Intent disconnectIntent = new Intent(this, BridgeService.class);
            disconnectIntent.setAction(ACTION_DISCONNECT);
            PendingIntent disconnectPending = PendingIntent.getService(
                    this,
                    1,
                    disconnectIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
            );

            builder.addAction(0, uiText(R.string.ui_send_clipboard), sendClipPending);
            builder.addAction(0, uiText(R.string.ui_disconnect), disconnectPending);
        } else if (hasSavedPairing()) {
            Intent reconnectIntent = new Intent(this, BridgeService.class);
            reconnectIntent.setAction(ACTION_RECONNECT);
            PendingIntent reconnectPending = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? PendingIntent.getForegroundService(
                            this,
                            3,
                            reconnectIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)
                    : PendingIntent.getService(
                            this,
                            3,
                            reconnectIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            builder.addAction(0, uiText(R.string.ui_reconnect), reconnectPending);
        }

        return builder.build();
    }

    private void sendDesktopNotification(String kind, String title, String body, String app) {
        if (!forwardPhoneNotifications || !isConnected() || syncClient == null) {
            return;
        }
        syncClient.sendNotification(kind, title, body, app);
        mainHandler.post(() -> addNotificationEntry(new NotificationEntry(
                app,
                title,
                body,
                kind,
                NotificationEntry.SOURCE_PHONE,
                System.currentTimeMillis()
        )));
    }

    public List<NotificationEntry> getNotificationHistory() {
        return new ArrayList<>(notificationHistory);
    }

    public void deleteNotificationAt(int index) {
        if (index >= 0 && index < notificationHistory.size()) {
            notificationHistory.remove(index);
            saveNotificationsToPrefs();
            notifyNotificationsChanged();
        }
    }

    public void clearNotifications() {
        notificationHistory.clear();
        saveNotificationsToPrefs();
        notifyNotificationsChanged();
    }

    private void addNotificationEntry(NotificationEntry entry) {
        if (entry == null) {
            return;
        }
        notificationHistory.add(0, entry);
        while (notificationHistory.size() > MAX_NOTIFICATIONS) {
            notificationHistory.remove(notificationHistory.size() - 1);
        }
        saveNotificationsToPrefs();
        notifyNotificationsChanged();
    }

    private void loadNotificationsFromPrefs() {
        notificationHistory.clear();
        String raw = prefs.getString(KEY_NOTIFICATIONS_JSON, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length() && i < MAX_NOTIFICATIONS; i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    notificationHistory.add(NotificationEntry.fromJson(obj));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void saveNotificationsToPrefs() {
        JSONArray arr = new JSONArray();
        for (NotificationEntry entry : notificationHistory) {
            try {
                arr.put(entry.toJson());
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString(KEY_NOTIFICATIONS_JSON, arr.toString()).apply();
    }

    private void notifyNotificationsChanged() {
        if (uiListener != null) {
            uiListener.onNotificationsChanged();
        }
    }

    private static String truncate(String text, int max) {
        String clean = text.replace('\n', ' ').trim();
        return clean.length() > max ? clean.substring(0, max) + "..." : clean;
    }

    private void notifyStateChanged() {
        if (uiListener != null) {
            uiListener.onStateChanged();
        }
    }

    private void notifyHistoryChanged() {
        if (uiListener != null) {
            uiListener.onHistoryChanged();
        }
    }

    private void notifyFilesChanged() {
        if (uiListener != null) {
            uiListener.onFilesChanged();
        }
    }

    private void notifyToast(String msg) {
        if (uiListener != null) {
            uiListener.onToastMessage(msg);
        }
    }
}
