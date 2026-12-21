package com.agamen.agabridge.ui;

import static com.agamen.brand.Language.uiText;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.agamen.agabridge.R;
import com.agamen.agabridge.service.BridgeService;
import com.agamen.agabridge.service.ScreenMirrorService;
import com.agamen.brand.LauncherIcons;

public final class KaroTheme {
    private static final int[] ICONS = {R.drawable.brand_peach, R.drawable.brand_violet, R.drawable.brand_mint, R.drawable.brand_blue};
    private static final String PREFS = "karo";
    private static final int[] COLORS = {0xffffab77, 0xffb59aff, 0xff77debd, 0xff80baff};

    private static final int[] STYLES = {0, R.style.KaroViolet, R.style.KaroMint, R.style.KaroBlue};

    private KaroTheme() {}

    private static int selection(Context context) {
        int value = context.getSharedPreferences(PREFS, 0).getInt("accent", 0);
        return value >= 0 && value < COLORS.length ? value : 0;
    }

    public static int logo(Context context) {
        return ICONS[selection(context)];
    }

    public static int accent(Context context) {
        return COLORS[selection(context)];
    }

    public static void apply(Activity activity) {
        int style = STYLES[selection(activity)];
        if (style != 0) activity.getTheme().applyStyle(style, true);
    }

    public static void bind(Activity activity) {
        header(activity, R.id.pageClipboard, uiText(R.string.ui_clipboard), uiText(R.string.ui_from_phone_to_computer), R.drawable.karo_clip);
        header(activity, R.id.pageFiles, uiText(R.string.ui_files), uiText(R.string.ui_send_and_receive_files), R.drawable.karo_files);
        header(activity, R.id.pageScreen, uiText(R.string.ui_screen), uiText(R.string.ui_mirror_your_phone), R.drawable.karo_screen);
        header(activity, R.id.pageNotifications, uiText(R.string.ui_notifications), uiText(R.string.ui_phone_and_computer), R.drawable.karo_alerts);
        header(activity, R.id.pageSettings, uiText(R.string.ui_settings), uiText(R.string.ui_this_phone), R.drawable.karo_tune);
        com.agamen.brand.Language.bind(activity, activity.findViewById(R.id.languagePicker),
                R.id.languageTurkish, R.id.languageEnglish, () -> {
                    BridgeService.refreshNotificationIcon();
                    ScreenMirrorService.refreshNotificationIcon();
                });
        String[] names = {uiText(R.string.ui_orange), uiText(R.string.ui_purple), "Mint", uiText(R.string.ui_blue)};
        LinearLayout row = activity.findViewById(R.id.karoColors);
        int selected = selection(activity);
        LauncherIcons.select(activity, selected);
        LauncherIcons.updateTask(activity, ICONS[selected]);
        ((ImageView) activity.findViewById(R.id.karoBrand)).setImageResource(ICONS[selected]);
        ((ImageView) activity.findViewById(R.id.navIconConnection)).setImageResource(ICONS[selected]);
        float density = activity.getResources().getDisplayMetrics().density;
        for (int i = 0; i < COLORS.length; i++) {
            final int index = i;
            TextView chip = new TextView(activity);
            chip.setText(names[i]);
            chip.setTextSize(12);
            chip.setTextColor(activity.getColor(R.color.karo_ink));
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setSelected(i == selected);
            chip.setFocusable(true);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(COLORS[i]);
            shape.setCornerRadius(18 * density);
            if (i == selected) {
                shape.setStroke(Math.round(3 * density), activity.getColor(R.color.text_primary));
                chip.setTypeface(null, android.graphics.Typeface.BOLD);
            }
            chip.setBackground(shape);
            chip.setOnClickListener(v -> {
                if (index == selected) return;
                activity.getSharedPreferences(PREFS, 0).edit().putInt("accent", index).apply();
                BridgeService.refreshNotificationIcon();
                ScreenMirrorService.refreshNotificationIcon();
                activity.recreate();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(48 * density), 1);
            if (i > 0) lp.setMarginStart(Math.round(6 * density));
            row.addView(chip, lp);
        }
    }

    private static void header(Activity activity, int page, String title, String subtitle, int art) {
        ScrollView scroll = activity.findViewById(page);
        LinearLayout column = (LinearLayout) scroll.getChildAt(0);
        View header = activity.getLayoutInflater().inflate(R.layout.karo_header, column, false);
        ((TextView)header.findViewById(R.id.karoHeading)).setText(title);
        ((TextView)header.findViewById(R.id.karoSubtitle)).setText(subtitle);
        ((ImageView)header.findViewById(R.id.karoHeadingArt)).setImageResource(art);
        column.addView(header, 0);
    }
}
