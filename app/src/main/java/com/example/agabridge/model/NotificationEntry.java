package com.example.agabridge.model;

import org.json.JSONException;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Telefon ve masaustu arasinda senkronize edilen tek bir bildirim kaydi.
 */
public final class NotificationEntry {
    public static final String SOURCE_PHONE = "Telefon";
    public static final String SOURCE_DESKTOP = "Masaüstü";

    private final String app;
    private final String title;
    private final String body;
    private final String kind;
    private final String source;
    private final long timestampEpochMs;

    public NotificationEntry(String app, String title, String body, String kind, String source, long timestampEpochMs) {
        this.app = app == null ? "" : app;
        this.title = title == null ? "" : title;
        this.body = body == null ? "" : body;
        this.kind = kind == null ? "" : kind;
        this.source = source == null ? SOURCE_DESKTOP : source;
        this.timestampEpochMs = timestampEpochMs;
    }

    public String getApp() {
        return app;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public String getKind() {
        return kind;
    }

    public String getSource() {
        return source;
    }

    public long getTimestampEpochMs() {
        return timestampEpochMs;
    }

    public String getFormattedTime() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());
        return sdf.format(new Date(timestampEpochMs));
    }

    public String getCopyableText() {
        if (title.isEmpty()) {
            return body;
        }
        if (body.isEmpty() || body.equals(title)) {
            return title;
        }
        return title + " — " + body;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("app", app);
        obj.put("title", title);
        obj.put("body", body);
        obj.put("kind", kind);
        obj.put("source", source);
        obj.put("ts", timestampEpochMs);
        return obj;
    }

    public static NotificationEntry fromJson(JSONObject obj) {
        return new NotificationEntry(
                obj.optString("app", ""),
                obj.optString("title", ""),
                obj.optString("body", ""),
                obj.optString("kind", ""),
                obj.optString("source", SOURCE_DESKTOP),
                obj.optLong("ts", System.currentTimeMillis())
        );
    }
}
