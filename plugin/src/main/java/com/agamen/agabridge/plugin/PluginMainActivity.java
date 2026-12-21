package com.agamen.agabridge.plugin;

import static com.agamen.brand.Language.uiText;

import android.Manifest;
import android.graphics.drawable.Drawable;
import com.agamen.brand.LauncherIcons;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.button.MaterialButton;

/**
 * AgaBridge Eklenti izin yonetim ekrani:
 * Erisilebilirlik, Bildirim/Medya erisimi ve Arama izinlerini tek ekranda yonetir.
 */
public class PluginMainActivity extends AppCompatActivity {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(com.agamen.brand.Language.wrap(base));
    }

    private static final int[] ICONS = {R.drawable.brand_peach, R.drawable.brand_violet, R.drawable.brand_mint, R.drawable.brand_blue};
    private TextView tvMainAppStatus;
    private MaterialButton btnOpenMainApp;
    private TextView tvPluginTouchStatus;
    private MaterialButton btnPluginTouchSettings;
    private TextView tvPluginNotifStatus;
    private MaterialButton btnPluginNotifSettings;
    private TextView tvPluginCallStatus;
    private MaterialButton btnPluginCallPerm;

    private final ActivityResultLauncher<String[]> callPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                refreshStatuses();
                PluginBridgeService.notifyStatusChanged();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_plugin_main);
        com.agamen.brand.Language.bind(this, findViewById(R.id.languagePicker),
                R.id.languageTurkish, R.id.languageEnglish, () -> {});

        View root = findViewById(R.id.pluginMainContainer);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int padH = dp(18);
            v.setPadding(bars.left + padH, bars.top + dp(18), bars.right + padH, bars.bottom + dp(24));
            return insets;
        });

        tvMainAppStatus = findViewById(R.id.tvMainAppStatus);
        btnOpenMainApp = findViewById(R.id.btnOpenMainApp);
        tvPluginTouchStatus = findViewById(R.id.tvPluginTouchStatus);
        btnPluginTouchSettings = findViewById(R.id.btnPluginTouchSettings);
        tvPluginNotifStatus = findViewById(R.id.tvPluginNotifStatus);
        btnPluginNotifSettings = findViewById(R.id.btnPluginNotifSettings);
        tvPluginCallStatus = findViewById(R.id.tvPluginCallStatus);
        btnPluginCallPerm = findViewById(R.id.btnPluginCallPerm);

        btnOpenMainApp.setOnClickListener(v -> openMainApp());
        btnPluginTouchSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } catch (Exception ex) {
                Toast.makeText(this, uiText(R.string.ui_cannot_open_accessibility_settings), Toast.LENGTH_SHORT).show();
            }
        });
        btnPluginNotifSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (Exception ex) {
                Toast.makeText(this, uiText(R.string.ui_cannot_open_notification_settings), Toast.LENGTH_SHORT).show();
            }
        });
        btnPluginCallPerm.setOnClickListener(v -> callPermissionsLauncher.launch(new String[]{
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.READ_CALL_LOG,
                Manifest.permission.READ_CONTACTS
        }));

        refreshStatuses();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            refreshStatuses();
            PluginBridgeService.notifyStatusChanged();
        }
    }

    private void openMainApp() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(PluginContract.MAIN_PACKAGE);
        if (launch != null) {
            startActivity(launch);
        } else {
            Toast.makeText(this, uiText(R.string.ui_install_agabridge_first), Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isMainAppInstalled() {
        try {
            getPackageManager().getPackageInfo(PluginContract.MAIN_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ex) {
            return false;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        int selected = LauncherIcons.mainSelection(this);
        LauncherIcons.select(this, selected);
        LauncherIcons.updateTask(this, ICONS[selected]);
        Drawable mark = getDrawable(ICONS[selected]);
        mark.setBounds(0, 0, dp(36), dp(36));
        TextView title = findViewById(R.id.pluginTitle);
        title.setCompoundDrawablesRelative(mark, null, null, null);
    }

    private void refreshStatuses() {
        boolean mainInstalled = isMainAppInstalled();
        tvMainAppStatus.setText(mainInstalled
                ? uiText(R.string.ui_installed_connects_automatically_when_permissions)
                : uiText(R.string.ui_agabridge_not_found_install_the_main_app_first));
        tvMainAppStatus.setTextColor(ContextCompat.getColor(
                this, mainInstalled ? R.color.status_green : R.color.status_amber));
        btnOpenMainApp.setEnabled(mainInstalled);

        boolean touchOk = PluginAccessibilityService.isServiceEnabled();
        tvPluginTouchStatus.setText(touchOk
                ? uiText(R.string.ui_on_touch_and_navigation_enabled)
                : uiText(R.string.ui_off_enable_agabridge_remote_touch));
        tvPluginTouchStatus.setTextColor(ContextCompat.getColor(
                this, touchOk ? R.color.status_green : R.color.text_secondary));
        btnPluginTouchSettings.setText(touchOk ? uiText(R.string.ui_settings) : uiText(R.string.ui_allow_access));

        boolean notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());
        tvPluginNotifStatus.setText(notifOk
                ? uiText(R.string.ui_on_forwarding_notifications_and_media)
                : uiText(R.string.ui_off_allow_agabridge_notifications_and_media));
        tvPluginNotifStatus.setTextColor(ContextCompat.getColor(
                this, notifOk ? R.color.status_green : R.color.text_secondary));
        btnPluginNotifSettings.setText(notifOk ? uiText(R.string.ui_settings) : uiText(R.string.ui_allow_access));

        boolean callsOk = PluginBridgeService.hasCallPermissions(this);
        boolean contactsOk = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
        tvPluginCallStatus.setText(callsOk
                ? (contactsOk ? uiText(R.string.ui_on_forwarding_calls_with_contact_names) : uiText(R.string.ui_on_forwarding_calls_with_numbers))
                : uiText(R.string.ui_off_allow_access_to_show_incoming_and_missed_calls));
        tvPluginCallStatus.setTextColor(ContextCompat.getColor(
                this, callsOk ? R.color.status_green : R.color.text_secondary));
        btnPluginCallPerm.setText(callsOk && contactsOk ? uiText(R.string.ui_granted) : uiText(R.string.ui_allow));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
