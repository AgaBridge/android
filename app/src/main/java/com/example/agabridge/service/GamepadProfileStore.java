package com.example.agabridge.service;

import android.content.Context;
import android.content.SharedPreferences;
import com.example.agabridge.model.GamepadProfile;
import com.example.agabridge.model.ShortcutBinding;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * Oyun kolu profillerini, kamera hassasiyetini ve kullanici kisayollarini kalici saklar.
 */
public final class GamepadProfileStore {
    private static final String PREFS_NAME = "agabridge_prefs";
    private static final String KEY_CUSTOM_PROFILES = "gamepad_custom_profiles_json";
    private static final String KEY_ACTIVE_PROFILE_ID = "gamepad_active_profile_id";
    private static final String KEY_LOOK_SENSITIVITY = "gamepad_look_sensitivity";
    private static final String KEY_SHORTCUTS = "gamepad_shortcuts_json";

    private final SharedPreferences prefs;

    public GamepadProfileStore(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public List<GamepadProfile> getBuiltInProfiles() {
        List<GamepadProfile> list = new ArrayList<>(3);
        list.add(GamepadProfile.createConsolePreset());
        list.add(GamepadProfile.createGtaPreset());
        list.add(GamepadProfile.createPubgPreset());
        return list;
    }

    public List<GamepadProfile> getCustomProfiles() {
        List<GamepadProfile> list = new ArrayList<>();
        String raw = prefs.getString(KEY_CUSTOM_PROFILES, "");
        if (raw.isEmpty()) {
            return list;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    list.add(GamepadProfile.fromJson(obj));
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public List<GamepadProfile> getAllProfiles() {
        List<GamepadProfile> all = getBuiltInProfiles();
        all.addAll(getCustomProfiles());
        return all;
    }

    public GamepadProfile getProfileById(String id) {
        for (GamepadProfile p : getAllProfiles()) {
            if (p.getId().equals(id)) {
                return p;
            }
        }
        return GamepadProfile.createConsolePreset();
    }

    public String getActiveProfileId() {
        return prefs.getString(KEY_ACTIVE_PROFILE_ID, GamepadProfile.PRESET_CONSOLE_ID);
    }

    public void setActiveProfileId(String profileId) {
        prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, profileId).apply();
    }

    public void saveCustomProfile(GamepadProfile profile) {
        List<GamepadProfile> customs = getCustomProfiles();
        boolean replaced = false;
        for (int i = 0; i < customs.size(); i++) {
            if (customs.get(i).getId().equals(profile.getId())) {
                customs.set(i, profile);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            customs.add(profile);
        }
        writeCustomProfiles(customs);
    }

    public void deleteCustomProfile(String profileId) {
        List<GamepadProfile> customs = getCustomProfiles();
        for (int i = customs.size() - 1; i >= 0; i--) {
            if (customs.get(i).getId().equals(profileId)) {
                customs.remove(i);
            }
        }
        writeCustomProfiles(customs);
        if (getActiveProfileId().equals(profileId)) {
            setActiveProfileId(GamepadProfile.PRESET_CONSOLE_ID);
        }
    }

    private void writeCustomProfiles(List<GamepadProfile> list) {
        try {
            JSONArray arr = new JSONArray();
            for (GamepadProfile p : list) {
                arr.put(p.toJson());
            }
            prefs.edit().putString(KEY_CUSTOM_PROFILES, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public float getLookSensitivity() {
        float val = prefs.getFloat(KEY_LOOK_SENSITIVITY, 1.0f);
        return Math.max(0.2f, Math.min(10.0f, val));
    }

    public void setLookSensitivity(float sensitivity) {
        float clamped = Math.max(0.2f, Math.min(10.0f, sensitivity));
        prefs.edit().putFloat(KEY_LOOK_SENSITIVITY, clamped).apply();
    }

    public List<ShortcutBinding> getShortcuts() {
        List<ShortcutBinding> list = new ArrayList<>();
        String raw = prefs.getString(KEY_SHORTCUTS, "");
        if (raw.isEmpty()) {
            return list;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    list.add(ShortcutBinding.fromJson(obj));
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void saveShortcut(ShortcutBinding shortcut) {
        List<ShortcutBinding> list = getShortcuts();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getId().equals(shortcut.getId())) {
                list.set(i, shortcut);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            list.add(shortcut);
        }
        writeShortcuts(list);
    }

    public void deleteShortcut(String shortcutId) {
        List<ShortcutBinding> list = getShortcuts();
        for (int i = list.size() - 1; i >= 0; i--) {
            if (list.get(i).getId().equals(shortcutId)) {
                list.remove(i);
            }
        }
        writeShortcuts(list);
    }

    private void writeShortcuts(List<ShortcutBinding> list) {
        try {
            JSONArray arr = new JSONArray();
            for (ShortcutBinding s : list) {
                arr.put(s.toJson());
            }
            prefs.edit().putString(KEY_SHORTCUTS, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
