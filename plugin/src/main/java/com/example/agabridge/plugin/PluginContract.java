package com.example.agabridge.plugin;

/**
 * Ana AgaBridge uygulamasi ile AgaBridge Eklenti arasindaki Messenger IPC sabitleri.
 */
public final class PluginContract {
    public static final String MAIN_PACKAGE = "com.example.agabridge";
    public static final String PLUGIN_PACKAGE = "com.example.agabridge.plugin";
    public static final String ACTION_BIND_BRIDGE = "com.example.agabridge.plugin.ACTION_BIND_BRIDGE";
    public static final String ACTION_SETTINGS = "com.example.agabridge.plugin.ACTION_SETTINGS";

    // Ana Uygulama -> Eklenti
    public static final int MSG_REGISTER_CLIENT = 1;
    public static final int MSG_UNREGISTER_CLIENT = 2;
    public static final int MSG_SET_CONNECTED = 3;
    public static final int MSG_SCREEN_TOUCH = 4;
    public static final int MSG_MEDIA_COMMAND = 5;
    public static final int MSG_REFRESH_MEDIA = 6;
    public static final int MSG_QUERY_STATUS = 7;

    // Eklenti -> Ana Uygulama
    public static final int MSG_PLUGIN_STATUS = 101;
    public static final int MSG_FORWARD_NOTIFICATION = 102;
    public static final int MSG_PHONE_MEDIA_STATE = 103;

    public static final String KEY_PAYLOAD = "payload";
    public static final String KEY_COMMAND = "command";
    public static final String KEY_KIND = "kind";
    public static final String KEY_TITLE = "title";
    public static final String KEY_BODY = "body";
    public static final String KEY_APP = "app";
    public static final String KEY_JSON = "json";
    public static final String KEY_TOUCH_ENABLED = "touch_enabled";
    public static final String KEY_NOTIF_ENABLED = "notif_enabled";
    public static final String KEY_CALLS_ENABLED = "calls_enabled";

    private PluginContract() {
    }
}
