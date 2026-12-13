package com.example.agabridge.service;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import androidx.annotation.NonNull;

/**
 * Ana AgaBridge uygulamasinin istege bagli AgaBridge Eklenti (com.example.agabridge.plugin)
 * ile imza korumali (signature permission) Messenger koprusu uzerinden haberlesmesini yonetir.
 */
public final class PluginBridgeClient {
    public static final String PLUGIN_PACKAGE = "com.example.agabridge.plugin";
    public static final String ACTION_BIND_BRIDGE = "com.example.agabridge.plugin.ACTION_BIND_BRIDGE";
    public static final String ACTION_SETTINGS = "com.example.agabridge.plugin.ACTION_SETTINGS";

    private static final int MSG_REGISTER_CLIENT = 1;
    private static final int MSG_UNREGISTER_CLIENT = 2;
    private static final int MSG_SET_CONNECTED = 3;
    private static final int MSG_SCREEN_TOUCH = 4;
    private static final int MSG_MEDIA_COMMAND = 5;
    private static final int MSG_REFRESH_MEDIA = 6;
    private static final int MSG_QUERY_STATUS = 7;

    private static final int MSG_PLUGIN_STATUS = 101;
    private static final int MSG_FORWARD_NOTIFICATION = 102;
    private static final int MSG_PHONE_MEDIA_STATE = 103;

    private static final String KEY_PAYLOAD = "payload";
    private static final String KEY_COMMAND = "command";
    private static final String KEY_KIND = "kind";
    private static final String KEY_TITLE = "title";
    private static final String KEY_BODY = "body";
    private static final String KEY_APP = "app";
    private static final String KEY_JSON = "json";
    private static final String KEY_TOUCH_ENABLED = "touch_enabled";
    private static final String KEY_NOTIF_ENABLED = "notif_enabled";
    private static final String KEY_CALLS_ENABLED = "calls_enabled";

    public interface Listener {
        void onPluginStatusChanged(boolean installed, boolean touchEnabled, boolean notifEnabled, boolean callsEnabled);

        void onNotificationForwarded(String kind, String title, String body, String app);

        void onPhoneMediaStateForwarded(String jsonPayload);
    }

    private final Context context;
    private final Listener listener;
    private final Messenger replyMessenger;

    private Messenger remoteMessenger;
    private boolean bindRequested = false;
    private boolean desktopConnected = false;

    private volatile boolean pluginInstalled = false;
    private volatile boolean touchEnabled = false;
    private volatile boolean notifEnabled = false;
    private volatile boolean callsEnabled = false;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            remoteMessenger = new Messenger(service);
            pluginInstalled = true;
            sendRegister();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remoteMessenger = null;
            bindRequested = false;
            touchEnabled = false;
            notifEnabled = false;
            callsEnabled = false;
            refreshInstalledFlag();
            notifyStatus();
        }
    };

    public PluginBridgeClient(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.replyMessenger = new Messenger(new IncomingHandler(Looper.getMainLooper()));
        refreshInstalledFlag();
    }

    public static boolean isPackageInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(PLUGIN_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ex) {
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    public static Intent createOpenSettingsIntent() {
        Intent intent = new Intent(ACTION_SETTINGS);
        intent.setPackage(PLUGIN_PACKAGE);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }

    public boolean isPluginInstalled() {
        refreshInstalledFlag();
        return pluginInstalled;
    }

    public boolean isBound() {
        return remoteMessenger != null;
    }

    public boolean isTouchEnabled() {
        return pluginInstalled && remoteMessenger != null && touchEnabled;
    }

    public boolean isNotificationAccessEnabled() {
        return pluginInstalled && remoteMessenger != null && notifEnabled;
    }

    public boolean isCallPermissionEnabled() {
        return pluginInstalled && remoteMessenger != null && callsEnabled;
    }

    public void ensureBound() {
        refreshInstalledFlag();
        if (!pluginInstalled) {
            if (remoteMessenger != null || bindRequested) {
                unbind();
            }
            touchEnabled = false;
            notifEnabled = false;
            callsEnabled = false;
            notifyStatus();
            return;
        }
        if (remoteMessenger != null) {
            queryStatus();
            return;
        }
        if (bindRequested) {
            return;
        }
        try {
            Intent intent = new Intent(ACTION_BIND_BRIDGE);
            intent.setPackage(PLUGIN_PACKAGE);
            bindRequested = context.bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!bindRequested) {
                notifyStatus();
            }
        } catch (SecurityException ex) {
            // Farkli imzayla derlenmis eklenti varsa Android reddeder
            bindRequested = false;
            remoteMessenger = null;
            notifyStatus();
        } catch (Exception ex) {
            bindRequested = false;
            remoteMessenger = null;
            notifyStatus();
        }
    }

    public void unbind() {
        if (remoteMessenger != null) {
            sendSimple(MSG_UNREGISTER_CLIENT, 0);
        }
        if (bindRequested) {
            try {
                context.unbindService(connection);
            } catch (Exception ignored) {
            }
        }
        bindRequested = false;
        remoteMessenger = null;
        touchEnabled = false;
        notifEnabled = false;
        callsEnabled = false;
    }

    public void setDesktopConnected(boolean connected) {
        this.desktopConnected = connected;
        if (connected) {
            ensureBound();
        }
        if (remoteMessenger != null) {
            sendSimple(MSG_SET_CONNECTED, connected ? 1 : 0);
        }
    }

    public void sendScreenTouch(String payload) {
        if (remoteMessenger == null || payload == null || payload.isEmpty()) {
            return;
        }
        Message msg = Message.obtain(null, MSG_SCREEN_TOUCH);
        Bundle b = new Bundle();
        b.putString(KEY_PAYLOAD, payload);
        msg.setData(b);
        sendMessage(msg);
    }

    public void sendMediaCommand(String command) {
        if (remoteMessenger == null || command == null || command.isEmpty()) {
            return;
        }
        Message msg = Message.obtain(null, MSG_MEDIA_COMMAND);
        Bundle b = new Bundle();
        b.putString(KEY_COMMAND, command);
        msg.setData(b);
        sendMessage(msg);
    }

    public void refreshPhoneMedia() {
        if (remoteMessenger != null) {
            sendSimple(MSG_REFRESH_MEDIA, 0);
        }
    }

    public void queryStatus() {
        if (remoteMessenger != null) {
            sendSimple(MSG_QUERY_STATUS, 0);
        }
    }

    private void sendRegister() {
        Message msg = Message.obtain(null, MSG_REGISTER_CLIENT, desktopConnected ? 1 : 0, 0);
        msg.replyTo = replyMessenger;
        sendMessage(msg);
    }

    private void sendSimple(int what, int arg1) {
        sendMessage(Message.obtain(null, what, arg1, 0));
    }

    private void sendMessage(Message msg) {
        Messenger target = remoteMessenger;
        if (target == null) {
            return;
        }
        try {
            target.send(msg);
        } catch (RemoteException ex) {
            remoteMessenger = null;
            bindRequested = false;
            touchEnabled = false;
            notifEnabled = false;
            callsEnabled = false;
            notifyStatus();
        }
    }

    private void refreshInstalledFlag() {
        pluginInstalled = isPackageInstalled(context);
    }

    private void notifyStatus() {
        if (listener != null) {
            listener.onPluginStatusChanged(pluginInstalled, isTouchEnabled(), isNotificationAccessEnabled(), isCallPermissionEnabled());
        }
    }

    private final class IncomingHandler extends Handler {
        IncomingHandler(Looper looper) {
            super(looper);
        }

        @Override
        public void handleMessage(@NonNull Message msg) {
            Bundle data = msg.getData();
            switch (msg.what) {
                case MSG_PLUGIN_STATUS:
                    if (data != null) {
                        touchEnabled = data.getBoolean(KEY_TOUCH_ENABLED, false);
                        notifEnabled = data.getBoolean(KEY_NOTIF_ENABLED, false);
                        callsEnabled = data.getBoolean(KEY_CALLS_ENABLED, false);
                    }
                    notifyStatus();
                    break;
                case MSG_FORWARD_NOTIFICATION:
                    if (data != null && listener != null) {
                        listener.onNotificationForwarded(
                                data.getString(KEY_KIND, "APP_NOTIFICATION"),
                                data.getString(KEY_TITLE, ""),
                                data.getString(KEY_BODY, ""),
                                data.getString(KEY_APP, "")
                        );
                    }
                    break;
                case MSG_PHONE_MEDIA_STATE:
                    if (data != null && listener != null) {
                        listener.onPhoneMediaStateForwarded(data.getString(KEY_JSON, ""));
                    }
                    break;
                default:
                    super.handleMessage(msg);
                    break;
            }
        }
    }
}
