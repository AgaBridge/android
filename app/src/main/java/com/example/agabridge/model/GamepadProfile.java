package com.example.agabridge.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Oyun kolu duzeni (hazir paket veya kullanicinin olusturdugu ozel profil).
 */
public final class GamepadProfile {
    public static final String KIND_STICK_L = "STICK_L";
    public static final String KIND_STICK_R = "STICK_R";
    public static final String KIND_TOUCH_LOOK = "TOUCH_LOOK";
    public static final String KIND_DPAD = "DPAD";
    public static final String KIND_BTN = "BTN";
    public static final String KIND_TRIGGER_LT = "TRIGGER_LT";
    public static final String KIND_TRIGGER_RT = "TRIGGER_RT";
    public static final String KIND_SHORTCUT = "SHORTCUT";

    public static final String PRESET_CONSOLE_ID = "preset_console";
    public static final String PRESET_GTA_ID = "preset_gta";
    public static final String PRESET_PUBG_ID = "preset_pubg";

    public static final class ControlElement {
        public final String uid;
        public final String kind;
        public final String code;
        public String label;
        public float normX;
        public float normY;
        public float scale;
        public int colorHex;
        public boolean circle;

        public ControlElement(
                String uid,
                String kind,
                String code,
                String label,
                float normX,
                float normY,
                float scale,
                int colorHex,
                boolean circle
        ) {
            this.uid = (uid == null || uid.isEmpty()) ? UUID.randomUUID().toString() : uid;
            this.kind = kind;
            this.code = code;
            this.label = label;
            this.normX = clamp(normX, 0.03f, 0.97f);
            this.normY = clamp(normY, 0.04f, 0.96f);
            this.scale = clamp(scale, 0.35f, 3.5f);
            this.colorHex = colorHex;
            this.circle = circle;
        }

        public ControlElement copy() {
            return new ControlElement(uid, kind, code, label, normX, normY, scale, colorHex, circle);
        }

        public JSONObject toJson() throws JSONException {
            JSONObject obj = new JSONObject();
            obj.put("uid", uid);
            obj.put("kind", kind);
            obj.put("code", code);
            obj.put("label", label);
            obj.put("normX", normX);
            obj.put("normY", normY);
            obj.put("scale", scale);
            obj.put("colorHex", colorHex);
            obj.put("circle", circle);
            return obj;
        }

        public static ControlElement fromJson(JSONObject obj) {
            return new ControlElement(
                    obj.optString("uid", ""),
                    obj.optString("kind", KIND_BTN),
                    obj.optString("code", "A"),
                    obj.optString("label", "A"),
                    (float) obj.optDouble("normX", 0.5),
                    (float) obj.optDouble("normY", 0.5),
                    (float) obj.optDouble("scale", 1.0),
                    obj.optInt("colorHex", 0xFF3B82F6),
                    obj.optBoolean("circle", true)
            );
        }
    }

    private final String id;
    private String name;
    private final boolean builtIn;
    private final List<ControlElement> elements;

    public GamepadProfile(String id, String name, boolean builtIn, List<ControlElement> elements) {
        this.id = (id == null || id.trim().isEmpty()) ? UUID.randomUUID().toString() : id.trim();
        this.name = (name == null || name.trim().isEmpty()) ? "Özel Düzen" : name.trim();
        this.builtIn = builtIn;
        this.elements = elements == null ? new ArrayList<>() : new ArrayList<>(elements);
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.trim().isEmpty()) {
            this.name = name.trim();
        }
    }

    public boolean isBuiltIn() {
        return builtIn;
    }

    public List<ControlElement> getElements() {
        return elements;
    }

    public GamepadProfile duplicateAs(String newId, String newName) {
        List<ControlElement> cloned = new ArrayList<>(elements.size());
        for (ControlElement el : elements) {
            cloned.add(el.copy());
        }
        return new GamepadProfile(newId, newName, false, cloned);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("name", name);
        obj.put("builtIn", builtIn);
        JSONArray arr = new JSONArray();
        for (ControlElement el : elements) {
            arr.put(el.toJson());
        }
        obj.put("elements", arr);
        return obj;
    }

    public static GamepadProfile fromJson(JSONObject obj) {
        List<ControlElement> list = new ArrayList<>();
        JSONArray arr = obj.optJSONArray("elements");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item != null) {
                    list.add(ControlElement.fromJson(item));
                }
            }
        }
        return new GamepadProfile(
                obj.optString("id", ""),
                obj.optString("name", "Özel Düzen"),
                obj.optBoolean("builtIn", false),
                list
        );
    }

    public static GamepadProfile createConsolePreset() {
        List<ControlElement> els = new ArrayList<>();
        els.add(new ControlElement("lt", KIND_TRIGGER_LT, "LT", "LT", 0.10f, 0.12f, 1.0f, 0xFF3B82F6, false));
        els.add(new ControlElement("lb", KIND_BTN, "LB", "LB", 0.22f, 0.12f, 0.9f, 0xFF3B82F6, false));
        els.add(new ControlElement("rb", KIND_BTN, "RB", "RB", 0.78f, 0.12f, 0.9f, 0xFF3B82F6, false));
        els.add(new ControlElement("rt", KIND_TRIGGER_RT, "RT", "RT", 0.90f, 0.12f, 1.0f, 0xFF3B82F6, false));
        els.add(new ControlElement("back", KIND_BTN, "BACK", "BACK", 0.43f, 0.12f, 0.85f, 0xFFA1A1AA, false));
        els.add(new ControlElement("start", KIND_BTN, "START", "START", 0.57f, 0.12f, 0.85f, 0xFFA1A1AA, false));

        els.add(new ControlElement("stick_l", KIND_STICK_L, "L", "L", 0.15f, 0.48f, 1.0f, 0xFF3B82F6, true));
        els.add(new ControlElement("dpad", KIND_DPAD, "DPAD", "D-Pad", 0.34f, 0.73f, 1.0f, 0xFF3B82F6, true));
        els.add(new ControlElement("stick_r", KIND_STICK_R, "R", "R", 0.66f, 0.73f, 1.0f, 0xFF3B82F6, true));

        els.add(new ControlElement("btn_y", KIND_BTN, "Y", "Y", 0.85f, 0.30f, 1.0f, 0xFFF59E0B, true));
        els.add(new ControlElement("btn_x", KIND_BTN, "X", "X", 0.77f, 0.47f, 1.0f, 0xFF3B82F6, true));
        els.add(new ControlElement("btn_b", KIND_BTN, "B", "B", 0.93f, 0.47f, 1.0f, 0xFFEF4444, true));
        els.add(new ControlElement("btn_a", KIND_BTN, "A", "A", 0.85f, 0.64f, 1.0f, 0xFF22C55E, true));

        els.add(new ControlElement("l3", KIND_BTN, "L3", "L3", 0.15f, 0.88f, 0.8f, 0xFFA1A1AA, false));
        els.add(new ControlElement("r3", KIND_BTN, "R3", "R3", 0.85f, 0.88f, 0.8f, 0xFFA1A1AA, false));
        return new GamepadProfile(PRESET_CONSOLE_ID, "Konsol", true, els);
    }

    public static GamepadProfile createGtaPreset() {
        List<ControlElement> els = new ArrayList<>();
        els.add(new ControlElement("lt", KIND_TRIGGER_LT, "LT", "Nişan", 0.10f, 0.12f, 1.0f, 0xFF3B82F6, false));
        els.add(new ControlElement("lb", KIND_BTN, "LB", "LB", 0.22f, 0.12f, 0.85f, 0xFFA1A1AA, false));
        els.add(new ControlElement("back", KIND_BTN, "BACK", "BACK", 0.43f, 0.11f, 0.8f, 0xFFA1A1AA, false));
        els.add(new ControlElement("start", KIND_BTN, "START", "START", 0.57f, 0.11f, 0.8f, 0xFFA1A1AA, false));
        els.add(new ControlElement("rb", KIND_BTN, "RB", "RB", 0.76f, 0.12f, 0.85f, 0xFFA1A1AA, false));
        els.add(new ControlElement("rt", KIND_TRIGGER_RT, "RT", "Ateş/Gaz", 0.89f, 0.12f, 1.05f, 0xFFEF4444, false));

        els.add(new ControlElement("dpad", KIND_DPAD, "DPAD", "D-Pad", 0.13f, 0.36f, 0.82f, 0xFF3B82F6, true));
        els.add(new ControlElement("stick_l", KIND_STICK_L, "L", "L", 0.17f, 0.72f, 1.12f, 0xFF3B82F6, true));

        els.add(new ControlElement("look", KIND_TOUCH_LOOK, "LOOK", "Kamera", 0.57f, 0.54f, 1.15f, 0xFFA1A1AA, false));

        els.add(new ControlElement("btn_a", KIND_BTN, "A", "Koş", 0.89f, 0.76f, 1.25f, 0xFF22C55E, true));
        els.add(new ControlElement("btn_x", KIND_BTN, "X", "X", 0.75f, 0.78f, 0.95f, 0xFF3B82F6, true));
        els.add(new ControlElement("btn_b", KIND_BTN, "B", "B", 0.79f, 0.53f, 0.95f, 0xFFEF4444, true));
        els.add(new ControlElement("btn_y", KIND_BTN, "Y", "Bin", 0.91f, 0.47f, 0.95f, 0xFFF59E0B, true));
        return new GamepadProfile(PRESET_GTA_ID, "GTA", true, els);
    }

    public static GamepadProfile createPubgPreset() {
        List<ControlElement> els = new ArrayList<>();
        els.add(new ControlElement("rt_left", KIND_TRIGGER_RT, "RT", "ATEŞ", 0.10f, 0.21f, 1.2f, 0xFFEF4444, true));
        els.add(new ControlElement("lb", KIND_BTN, "LB", "Eğil L", 0.23f, 0.13f, 0.85f, 0xFFA1A1AA, false));
        els.add(new ControlElement("back", KIND_BTN, "BACK", "Çanta", 0.43f, 0.11f, 0.8f, 0xFFA1A1AA, false));
        els.add(new ControlElement("start", KIND_BTN, "START", "Menü", 0.57f, 0.11f, 0.8f, 0xFFA1A1AA, false));
        els.add(new ControlElement("rb", KIND_BTN, "RB", "Eğil R", 0.88f, 0.13f, 0.85f, 0xFFA1A1AA, false));

        els.add(new ControlElement("stick_l", KIND_STICK_L, "L", "L", 0.16f, 0.72f, 1.12f, 0xFF3B82F6, true));
        els.add(new ControlElement("look", KIND_TOUCH_LOOK, "LOOK", "Kamera", 0.55f, 0.55f, 1.2f, 0xFFA1A1AA, false));

        els.add(new ControlElement("rt_right", KIND_TRIGGER_RT, "RT", "ATEŞ", 0.89f, 0.76f, 1.25f, 0xFFEF4444, true));
        els.add(new ControlElement("lt", KIND_TRIGGER_LT, "LT", "Dürbün", 0.91f, 0.47f, 0.95f, 0xFF3B82F6, true));
        els.add(new ControlElement("btn_a", KIND_BTN, "A", "Zıpla", 0.79f, 0.52f, 0.95f, 0xFF22C55E, true));
        els.add(new ControlElement("btn_b", KIND_BTN, "B", "Çömel", 0.75f, 0.78f, 0.95f, 0xFFA1A1AA, true));
        els.add(new ControlElement("btn_x", KIND_BTN, "X", "Şarjör", 0.65f, 0.82f, 0.88f, 0xFF3B82F6, true));
        els.add(new ControlElement("btn_y", KIND_BTN, "Y", "Silah", 0.69f, 0.60f, 0.88f, 0xFFF59E0B, true));
        return new GamepadProfile(PRESET_PUBG_ID, "PUBG", true, els);
    }

    public static GamepadProfile createStarterCustom(String name) {
        List<ControlElement> els = new ArrayList<>();
        els.add(new ControlElement("stick_l", KIND_STICK_L, "L", "L", 0.16f, 0.62f, 1.05f, 0xFF3B82F6, true));
        els.add(new ControlElement("btn_a", KIND_BTN, "A", "A", 0.86f, 0.68f, 1.05f, 0xFF22C55E, true));
        els.add(new ControlElement("btn_b", KIND_BTN, "B", "B", 0.93f, 0.48f, 1.0f, 0xFFEF4444, true));
        els.add(new ControlElement("btn_x", KIND_BTN, "X", "X", 0.78f, 0.48f, 1.0f, 0xFF3B82F6, true));
        els.add(new ControlElement("btn_y", KIND_BTN, "Y", "Y", 0.86f, 0.30f, 1.0f, 0xFFF59E0B, true));
        return new GamepadProfile(UUID.randomUUID().toString(), name, false, els);
    }

    private static float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }
}
