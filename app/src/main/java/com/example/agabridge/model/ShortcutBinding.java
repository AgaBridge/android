package com.example.agabridge.model;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.UUID;

/**
 * Kullanicinin oyun koluna veya ayarlara atayabilecegi ozel masaustu klavye kisayolu.
 */
public final class ShortcutBinding {
    private final String id;
    private final String label;
    private final String modifiers;
    private final String key;

    public ShortcutBinding(String id, String label, String modifiers, String key) {
        this.id = (id == null || id.trim().isEmpty()) ? UUID.randomUUID().toString() : id.trim();
        this.label = label == null ? "" : label.trim();
        this.modifiers = modifiers == null ? "" : modifiers.trim();
        this.key = key == null ? "" : key.trim();
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public String getModifiers() {
        return modifiers;
    }

    public String getKey() {
        return key;
    }

    public String getCommandPayload() {
        return "COMBO|" + modifiers + "|" + key;
    }

    public String getDisplayCombo() {
        if (modifiers.isEmpty()) {
            return key;
        }
        return modifiers.replace(",", "+") + "+" + key;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("label", label);
        obj.put("modifiers", modifiers);
        obj.put("key", key);
        return obj;
    }

    public static ShortcutBinding fromJson(JSONObject obj) {
        return new ShortcutBinding(
                obj.optString("id", ""),
                obj.optString("label", "Kısayol"),
                obj.optString("modifiers", ""),
                obj.optString("key", "F5")
        );
    }
}
