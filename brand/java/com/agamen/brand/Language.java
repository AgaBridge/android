package com.agamen.brand;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.widget.RadioGroup;
import java.util.Locale;

/** Each installed application keeps its own language, including background service text. */
public final class Language extends Application {
    private static volatile Context localized;

    public static Context wrap(Context base) {
        String code = base.getSharedPreferences("karo", MODE_PRIVATE).getString("language", "en");
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(Locale.forLanguageTag(code));
        return base.createConfigurationContext(config);
    }

    @Override public void onCreate() {
        super.onCreate();
        localized = wrap(this);
    }

    public static String uiText(int id) {
        return localized.getString(id);
    }

    public static void bind(Activity activity, RadioGroup group, int tr, int en, Runnable onChange) {
        var prefs = activity.getSharedPreferences("karo", MODE_PRIVATE);
        group.check("en".equals(prefs.getString("language", "en")) ? en : tr);
        group.setOnCheckedChangeListener((view, checked) -> {
            String code = checked == en ? "en" : "tr";
            if (code.equals(prefs.getString("language", "en"))) return;
            prefs.edit().putString("language", code).apply();
            localized = wrap(activity.getApplicationContext());
            onChange.run();
            activity.recreate();
        });
    }
}
