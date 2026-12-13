package com.example.agabridge.protocol;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.UUID;

/**
 * Masaustu sunucusuyla uyumlu JSON mesaj zarfi.
 */
public final class SyncMessage {
    public enum Type {
        KEY_EXCHANGE,
        PAIR_REQUEST,
        PAIR_OK,
        PAIR_REJECT,
        CLIP_TEXT,
        FILE_START,
        FILE_CHUNK,
        FILE_END,
        MOUSE_EVENT,
        MOUSE_STATE,
        KEY_EVENT,
        GAMEPAD_EVENT,
        GAMEPAD_STATE,
        NOTIFICATION,
        MEDIA_STATE,
        MEDIA_COMMAND,
        SCREEN_CONTROL,
        SCREEN_TOUCH,
        SCREEN_STREAM,
        PING,
        PONG,
        DISCONNECT
    }

    private final Type type;
    private final String id;
    private final String senderDevice;
    private final String token;
    private final String payload;
    private final long timestampEpochMs;

    public SyncMessage(Type type, String id, String senderDevice, String token, String payload, long timestampEpochMs) {
        this.type = type;
        this.id = id;
        this.senderDevice = senderDevice;
        this.token = token;
        this.payload = payload;
        this.timestampEpochMs = timestampEpochMs;
    }

    public static SyncMessage create(Type type, String senderDevice, String token, String payload) {
        return new SyncMessage(
                type,
                UUID.randomUUID().toString(),
                senderDevice == null ? "" : senderDevice,
                token == null ? "" : token,
                payload == null ? "" : payload,
                System.currentTimeMillis()
        );
    }

    public Type getType() {
        return type;
    }

    public String getId() {
        return id;
    }

    public String getSenderDevice() {
        return senderDevice;
    }

    public String getToken() {
        return token;
    }

    public String getPayload() {
        return payload;
    }

    public long getTimestampEpochMs() {
        return timestampEpochMs;
    }

    public String toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("type", type.name());
            obj.put("id", id);
            obj.put("senderDevice", senderDevice);
            obj.put("token", token);
            obj.put("payload", payload);
            obj.put("timestampEpochMs", timestampEpochMs);
        } catch (JSONException e) {
            throw new IllegalStateException("JSON olusturulamadi", e);
        }
        return obj.toString();
    }

    public static SyncMessage fromJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Bos JSON mesaji.");
        }
        try {
            JSONObject obj = new JSONObject(raw);
            Type type = Type.valueOf(obj.getString("type"));
            String id = obj.optString("id", "");
            String sender = obj.optString("senderDevice", "");
            String token = obj.optString("token", "");
            String payload = obj.optString("payload", "");
            long ts = obj.optLong("timestampEpochMs", 0L);
            return new SyncMessage(type, id, sender, token, payload, ts);
        } catch (JSONException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Gecersiz SyncMessage JSON: " + e.getMessage(), e);
        }
    }
}
