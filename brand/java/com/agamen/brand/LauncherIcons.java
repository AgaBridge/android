package com.agamen.brand;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/** Keep a single launcher entry. The real activity stays enabled for sharing and notifications. */
public final class LauncherIcons {
    private static final String[] NAMES = {"Peach", "Violet", "Mint", "Blue"};
    private static final String MAIN = "com.agamen.agabridge";
    private static final String PLUGIN = MAIN + ".plugin";

    private LauncherIcons() {}

    private static ComponentName alias(String pkg, int index) {
        return new ComponentName(pkg, pkg + ".Launcher" + NAMES[index]);
    }

    /** The plugin can recover the main app's selection even when installed later. */
    public static int mainSelection(Context context) {
        Intent intent = context.getPackageManager().getLaunchIntentForPackage(MAIN);
        if (intent != null) {
            for (int i = 0; i < NAMES.length; i++) {
                if (alias(MAIN, i).equals(intent.getComponent())) return i;
            }
        }
        return 0;
    }

    private static void syncPlugin(Context context) {
        context.sendBroadcast(new Intent().setClassName(PLUGIN, PLUGIN + ".IconReceiver"),
                MAIN + ".permission.PLUGIN_BRIDGE");
    }

    public static void select(Context context, int selected) {
        if (selected < 0 || selected >= NAMES.length) return;
        PackageManager pm = context.getPackageManager();
        String pkg = context.getPackageName();
        List<ComponentName> changes = new ArrayList<>();
        // On older releases enable the new alias first, even when recovering a partial change.
        for (int offset = 0; offset < NAMES.length; offset++) {
            int i = (selected + offset) % NAMES.length;
            ComponentName name = alias(pkg, i);
            int state = pm.getComponentEnabledSetting(name);
            boolean enabled = state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                    ? i == 0 : state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
            if (enabled != (i == selected)) changes.add(name);
        }
        if (changes.isEmpty()) return;
        try {
            ComponentName target = alias(pkg, selected);
            if (Build.VERSION.SDK_INT >= 33) {
                List<PackageManager.ComponentEnabledSetting> batch = new ArrayList<>();
                for (ComponentName name : changes) {
                    batch.add(new PackageManager.ComponentEnabledSetting(
                            name, stateFor(name.equals(target)), PackageManager.DONT_KILL_APP));
                }
                pm.setComponentEnabledSettings(batch);
            } else {
                for (ComponentName name : changes) {
                    pm.setComponentEnabledSetting(name, stateFor(name.equals(target)), PackageManager.DONT_KILL_APP);
                }
            }
            if (MAIN.equals(pkg)) syncPlugin(context);
        } catch (IllegalArgumentException | SecurityException e) {
            Log.w("AgaBridge", "Başlatıcı simgesi güncellenemedi", e);
        }
    }

    private static int stateFor(boolean selected) {
        return selected ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
    }

    @SuppressWarnings("deprecation")
    public static void updateTask(Activity activity, int icon) {
        String label = activity.getTitle().toString();
        int background = 0xff10172b;
        if (Build.VERSION.SDK_INT >= 28) {
            activity.setTaskDescription(new ActivityManager.TaskDescription(label, icon, background));
        } else {
            activity.setTaskDescription(new ActivityManager.TaskDescription(label,
                    BitmapFactory.decodeResource(activity.getResources(), icon), background));
        }
    }
}
