package com.example.agabridge.plugin;

import android.Manifest;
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
                Toast.makeText(this, "Erişilebilirlik ayarları açılamadı.", Toast.LENGTH_SHORT).show();
            }
        });
        btnPluginNotifSettings.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (Exception ex) {
                Toast.makeText(this, "Bildirim erişimi ayarları açılamadı.", Toast.LENGTH_SHORT).show();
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
            Toast.makeText(this, "Önce AgaBridge ana uygulamasını kurun.", Toast.LENGTH_SHORT).show();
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

    private void refreshStatuses() {
        boolean mainInstalled = isMainAppInstalled();
        tvMainAppStatus.setText(mainInstalled
                ? "Kurulu — izinler açıldığında otomatik bağlanır."
                : "AgaBridge ana uygulaması bulunamadı. Önce ana APK'yı kurun.");
        tvMainAppStatus.setTextColor(ContextCompat.getColor(
                this, mainInstalled ? R.color.status_green : R.color.status_amber));
        btnOpenMainApp.setEnabled(mainInstalled);

        boolean touchOk = PluginAccessibilityService.isServiceEnabled();
        tvPluginTouchStatus.setText(touchOk
                ? "Açık — bilgisayardan ekrana dokunma ve gezinme aktif."
                : "Kapalı — 'AgaBridge Uzaktan Dokunma' servisini açın.");
        tvPluginTouchStatus.setTextColor(ContextCompat.getColor(
                this, touchOk ? R.color.status_green : R.color.text_secondary));
        btnPluginTouchSettings.setText(touchOk ? "Ayarlar" : "İzni Aç");

        boolean notifOk = NotificationManagerCompat.getEnabledListenerPackages(this).contains(getPackageName());
        tvPluginNotifStatus.setText(notifOk
                ? "Açık — uygulama bildirimleri ve telefon medyası aktarılıyor."
                : "Kapalı — 'AgaBridge Bildirim ve Medya Eklentisi'ne izin verin.");
        tvPluginNotifStatus.setTextColor(ContextCompat.getColor(
                this, notifOk ? R.color.status_green : R.color.text_secondary));
        btnPluginNotifSettings.setText(notifOk ? "Ayarlar" : "İzni Aç");

        boolean callsOk = PluginBridgeService.hasCallPermissions(this);
        boolean contactsOk = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                == PackageManager.PERMISSION_GRANTED;
        tvPluginCallStatus.setText(callsOk
                ? (contactsOk ? "Açık — aramalar rehber ismiyle aktarılıyor." : "Açık — aramalar numarayla aktarılıyor.")
                : "Kapalı — gelen ve cevapsız aramaları bilgisayarda görmek için izin verin.");
        tvPluginCallStatus.setTextColor(ContextCompat.getColor(
                this, callsOk ? R.color.status_green : R.color.text_secondary));
        btnPluginCallPerm.setText(callsOk && contactsOk ? "Verildi" : "İzin Ver");
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
