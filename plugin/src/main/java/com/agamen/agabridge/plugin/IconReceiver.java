package com.agamen.agabridge.plugin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.agamen.brand.LauncherIcons;

/** The signature-protected signal contains no external settings or user data. */
public final class IconReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        LauncherIcons.select(context, LauncherIcons.mainSelection(context));
    }
}
