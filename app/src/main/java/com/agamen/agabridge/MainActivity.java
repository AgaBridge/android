package com.agamen.agabridge;

import static com.agamen.brand.Language.uiText;

import com.agamen.agabridge.ui.KaroTheme;
import com.agamen.agabridge.ui.MediaWaveView;
import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import com.agamen.agabridge.model.ClipboardEntry;
import com.agamen.agabridge.model.GamepadProfile;
import com.agamen.agabridge.model.GamepadProfile.ControlElement;
import com.agamen.agabridge.model.NotificationEntry;
import com.agamen.agabridge.model.ReceivedFileEntry;
import com.agamen.agabridge.model.ShortcutBinding;
import com.agamen.agabridge.protocol.PairingPayload;
import com.agamen.agabridge.service.BridgeService;
import com.agamen.agabridge.service.GamepadProfileStore;
import com.agamen.agabridge.service.PluginBridgeClient;
import com.agamen.agabridge.ui.DarkDialogs;
import com.agamen.agabridge.ui.GamepadView;
import com.agamen.agabridge.ui.RemoteKeyboardInput;
import com.agamen.agabridge.ui.TouchpadView;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * AgaBridge ana ekrani: sol cekmece menusu ile Baglanti, Pano ve Dosya Aktarimi sayfalarini yonetir.
 */
public class MainActivity extends AppCompatActivity implements BridgeService.UiListener {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(com.agamen.brand.Language.wrap(base));
    }

    private static final int PAGE_CONNECTION = 0;
    private static final int PAGE_CLIPBOARD = 1;
    private static final int PAGE_FILES = 2;
    private static final int PAGE_NOTIFICATIONS = 6;
    private static final int PAGE_SCREEN = 7;
    private static final int PAGE_MOUSE = 3;
    private static final int PAGE_GAMEPAD = 4;
    private static final int PAGE_SETTINGS = 5;

    private DrawerLayout drawerLayout;
    private View mainContentContainer;
    private View topHeaderBar;
    private TextView tvActivePage;
    private TextView tvDrawerStatus;
    private TextView tvHeaderLatency;
    private View pageConnection;
    private View pageClipboard;
    private View pageFiles;
    private View pageNotifications;
    private View pageScreen;
    private View pageMouse;
    private View pageGamepad;
    private View pageSettings;

    private LinearLayout navItemConnection;
    private LinearLayout navItemClipboard;
    private LinearLayout navItemFiles;
    private LinearLayout navItemNotifications;
    private LinearLayout navItemScreen;
    private LinearLayout navItemMouse;
    private LinearLayout navItemGamepad;
    private LinearLayout navItemSettings;
    private ImageView navIconConnection;
    private ImageView navIconClipboard;
    private ImageView navIconFiles;
    private ImageView navIconNotifications;
    private ImageView navIconScreen;
    private ImageView navIconMouse;
    private ImageView navIconGamepad;
    private ImageView navIconSettings;
    private TextView navTextConnection;
    private TextView navTextClipboard;
    private TextView navTextFiles;
    private TextView navTextNotifications;
    private TextView navTextScreen;
    private TextView navTextMouse;
    private TextView navTextGamepad;
    private TextView navTextSettings;

    private TextView tvStatusPill;
    private TextView tvConnectionSub;
    private MaterialButton btnReconnect;
    private MaterialButton btnCancelConnect;
    private MaterialButton btnDisconnect;
    private MaterialButton btnDrawerDisconnect;
    private EditText etHost;
    private EditText etPort;
    private EditText etPairingCode;
    private EditText etMessage;
    private TextView tvFileSendProgress;
    private TextView tvFileProgress;
    private TextView tvEmptyFiles;
    private LinearLayout filesContainer;
    private TextView tvEmptyHistory;
    private LinearLayout historyContainer;
    private TouchpadView touchpadView;
    private TextView tvMouseStateInfo;
    private TextView btnMouseSpeed;
    private TextView btnMouseLeft;
    private TextView btnMouseRight;
    private LinearLayout btnKeyboardContainer;
    private ImageView ivKeyboardIcon;
    private RemoteKeyboardInput remoteKeyboardInput;
    private GamepadView gamepadView;
    private TextView tvGamepadStateInfo;
    private TextView tvGamepadLatency;
    private View btnGamepadHandle;
    private View gamepadFloatingBar;
    private LinearLayout gamepadPresetContainer;
    private View gamepadEditBar;
    private TextView tvEditProfileName;
    private TextView tvEditSelectedName;
    private View btnEditProps;
    private View btnEditSmaller;
    private View btnEditLarger;
    private View btnEditRemove;
    private SeekBar seekLookSensitivity;
    private TextView tvLookSensitivityValue;
    private SwitchCompat switchShowLatency;
    private SwitchCompat switchShowDesktopNotifAlerts;
    private SwitchCompat switchForwardPhoneNotifs;
    private TextView tvNotificationAccessStatus;
    private MaterialButton btnNotificationAccess;
    private TextView tvPageNotifAccessStatus;
    private MaterialButton btnPageNotifAccess;
    private TextView tvNotificationsCount;
    private TextView tvEmptyNotifications;
    private LinearLayout notificationsListContainer;
    private TextView tvScreenMirrorStatus;
    private TextView tvScreenMirrorMeta;
    private MaterialButton btnToggleScreenMirror;
    private TextView tvTouchAccessStatus;
    private MaterialButton btnTouchAccessSettings;
    private View cardConnectionPanel;
    private View cardHomeConnectedBar;
    private View karoPair;
    private TextView btnPairOptions;
    private boolean pairingExpanded;
    private View btnHomeQuickScreen;
    private View cardHomeLastClip;
    private TextView tvHomeLastClipText;
    private View btnHomeCopyLastClip;
    private TextView tvHomeConnectedName;
    private TextView tvHomeConnectedSub;
    private View cardHomeMedia;
    private View mediaArtFrame;
    private ImageView ivMediaArt;
    private ImageView ivMediaArtPlaceholder;
    private TextView tvMediaPlayer;
    private TextView tvMediaStatus;
    private TextView tvMediaTitle;
    private TextView tvMediaArtist;
    private View mediaSeekSection;
    private SeekBar seekMediaProgress;
    private TextView tvMediaPos;
    private TextView tvMediaDur;
    private View mediaControlsRow;
    private ImageButton btnMediaPlayPause;
    private TextView tvHomeEmptyNotifs;
    private LinearLayout homeDesktopNotifsContainer;
    private Boolean lastConnectionPanelHidden = null;
    private boolean userSeekingMedia = false;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable mediaUiTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (bridgeService != null && bridgeService.isMediaActive() && bridgeService.isMediaPlaying()
                    && bridgeService.getMediaDurationMs() > 0L) {
                if (!userSeekingMedia) {
                    updateMediaSeekUi(bridgeService.getEstimatedMediaPositionMs(), bridgeService.getMediaDurationMs());
                }
                uiHandler.postDelayed(this, 1000L);
            }
        }
    };
    private LinearLayout profilesContainer;
    private LinearLayout shortcutsContainer;
    private TextView tvEmptyShortcuts;

    private static final float[] MOUSE_SPEED_PRESETS = {0.7f, 1.0f, 1.5f, 2.0f};
    private int mouseSpeedIndex = 1;
    private GamepadProfileStore profileStore;
    private GamepadProfile editingProfile;
    private boolean updatingSettingsUi = false;

    private BridgeService bridgeService;
    private boolean serviceBound = false;
    private boolean serviceBindRequested = false;
    private String pendingShareText = null;
    private Uri pendingShareFileUri = null;
    private PairingPayload pendingQrPayload = null;
    private PairingPayload pendingBtQrPayload = null;
    private BluetoothDevice pendingBtDevice = null;
    private String pendingBtCode = "";
    private String pendingBtToken = "";
    private boolean pendingBtAllowSavedToken = false;
    private String pendingManualHost = null;
    private int pendingManualPort = 8765;
    private String pendingManualCode = "";
    private BroadcastReceiver btDiscoveryReceiver = null;
    private BroadcastReceiver btBondReceiver = null;
    private String bondingTargetAddress = "";
    private String bondingPairingCode = "";
    private String bondingToken = "";
    private boolean bondingAllowSavedToken = false;
    private DarkDialogs.BluetoothDeviceCallback activeScanOnFound = null;
    private Runnable activeScanOnFinished = null;
    private boolean pendingStartDiscoveryAfterScanPerm = false;
    private int[] pendingMirrorStartParams = null;
    private int reqMirrorMaxSize = 960;
    private int reqMirrorBitrate = 3000;
    private int reqMirrorFps = 30;
    private boolean mirrorConsentInFlight = false;
    private boolean hasPendingMirrorConsent = false;
    private int pendingConsentResultCode = 0;
    private Intent pendingConsentData = null;
    private int activePage = PAGE_CONNECTION;
    private int incomingPercent = -1;
    private int outgoingPercent = -1;

    private void refreshQuickFile() {
        int percent = outgoingPercent >= 0 ? outgoingPercent : incomingPercent;
        ((TextView)findViewById(R.id.quickFileTitle)).setText(
                percent < 0 ? uiText(R.string.ui_files) : (outgoingPercent >= 0 ? uiText(R.string.ui_sending) : uiText(R.string.ui_receiving)) + percent);
    }

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            BridgeService.BridgeBinder binder = (BridgeService.BridgeBinder) service;
            bridgeService = binder.getService();
            serviceBound = true;
            bridgeService.setUiListener(MainActivity.this);

            if (etHost.getText().toString().trim().isEmpty() && !bridgeService.getSavedHost().isEmpty()) {
                etHost.setText(bridgeService.getSavedHost());
                etPort.setText(String.valueOf(bridgeService.getSavedPort()));
            }

            boolean hasPendingManualAction = pendingQrPayload != null
                    || pendingBtQrPayload != null
                    || pendingBtDevice != null
                    || pendingManualHost != null;

            if (!hasPendingManualAction) {
                bridgeService.attemptAutoConnectIfNeeded();
                bridgeService.triggerDiscoveryProbe();
            }

            if (pendingQrPayload != null) {
                PairingPayload payload = pendingQrPayload;
                pendingQrPayload = null;
                bridgeService.connectWithQr(payload);
            }
            if (pendingManualHost != null) {
                String mHost = pendingManualHost;
                int mPort = pendingManualPort;
                String mCode = pendingManualCode;
                pendingManualHost = null;
                pendingManualCode = "";
                bridgeService.connectManual(mHost, mPort, mCode);
            }
            if (pendingBtQrPayload != null) {
                PairingPayload btPayload = pendingBtQrPayload;
                pendingBtQrPayload = null;
                startBluetoothQrConnectFlow(btPayload);
            }
            if (pendingBtDevice != null) {
                BluetoothDevice btDev = pendingBtDevice;
                String code = pendingBtCode;
                String tok = pendingBtToken;
                boolean allowSaved = pendingBtAllowSavedToken;
                pendingBtDevice = null;
                pendingBtCode = "";
                pendingBtToken = "";
                pendingBtAllowSavedToken = false;
                bridgeService.connectBluetoothWithToken(btDev, code, tok, allowSaved);
            }
            if (pendingShareText != null) {
                String shared = pendingShareText;
                pendingShareText = null;
                sendOrStageSharedText(shared);
            }
            if (pendingShareFileUri != null) {
                Uri fileUri = pendingShareFileUri;
                pendingShareFileUri = null;
                sendOrStageSharedFile(fileUri);
            }
            applyPendingClipboardIfFocused();
            onStateChanged();
            onHistoryChanged();
            onFilesChanged();
            onNotificationsChanged();
            onMediaStateChanged();
            onScreenMirrorStateChanged();
            if (pendingMirrorStartParams != null) {
                int[] p = pendingMirrorStartParams;
                pendingMirrorStartParams = null;
                requestScreenMirrorConsent(p[0], p[1], p[2]);
            }
            if (hasPendingMirrorConsent) {
                hasPendingMirrorConsent = false;
                int code = pendingConsentResultCode;
                Intent data = pendingConsentData;
                pendingConsentResultCode = 0;
                pendingConsentData = null;
                bridgeService.startScreenMirrorWithConsent(code, data, reqMirrorMaxSize, reqMirrorBitrate, reqMirrorFps);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            serviceBound = false;
            serviceBindRequested = false;
            bridgeService = null;
        }
    };

    private final ActivityResultLauncher<Intent> qrLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String qrContent = result.getData().getStringExtra(QrScanActivity.EXTRA_QR_RESULT);
                    if (qrContent != null) {
                        handleScannedQr(qrContent);
                    }
                }
            });

    private final ActivityResultLauncher<String> cameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    qrLauncher.launch(new Intent(this, QrScanActivity.class));
                } else {
                    showToast(uiText(R.string.ui_camera_permission_is_required_to_scan_qr_codes));
                }
            });

    private final ActivityResultLauncher<String[]> runtimePermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
            });

    private final ActivityResultLauncher<String[]> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    sendOrStageSharedFile(uri);
                }
            });

    private final ActivityResultLauncher<String> bluetoothPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    if (pendingBtQrPayload != null) {
                        PairingPayload btPayload = pendingBtQrPayload;
                        pendingBtQrPayload = null;
                        startBluetoothQrConnectFlow(btPayload);
                    } else {
                        startBluetoothConnectFlow();
                    }
                } else {
                    pendingBtQrPayload = null;
                    showToast(uiText(R.string.ui_bluetooth_permission_required));
                }
            });

    private final ActivityResultLauncher<String> bluetoothScanPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                boolean resume = pendingStartDiscoveryAfterScanPerm;
                pendingStartDiscoveryAfterScanPerm = false;
                if (granted && resume) {
                    startBluetoothDiscoveryInternal();
                } else {
                    stopInAppBluetoothScan();
                    if (!granted) {
                        showToast(uiText(R.string.ui_bluetooth_scan_permission_required));
                    }
                }
            });

    private final ActivityResultLauncher<Intent> bluetoothEnableLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    if (pendingBtQrPayload != null) {
                        PairingPayload btPayload = pendingBtQrPayload;
                        pendingBtQrPayload = null;
                        startBluetoothQrConnectFlow(btPayload);
                    } else {
                        openBluetoothDevicePicker();
                    }
                } else {
                    pendingBtQrPayload = null;
                }
            });

    private final ActivityResultLauncher<Intent> mediaProjectionLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                mirrorConsentInFlight = false;
                if (bridgeService != null) {
                    bridgeService.startScreenMirrorWithConsent(
                            result.getResultCode(),
                            result.getData(),
                            reqMirrorMaxSize,
                            reqMirrorBitrate,
                            reqMirrorFps
                    );
                } else {
                    hasPendingMirrorConsent = true;
                    pendingConsentResultCode = result.getResultCode();
                    pendingConsentData = result.getData();
                }
                onScreenMirrorStateChanged();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        KaroTheme.apply(this);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        mainContentContainer = findViewById(R.id.mainContentContainer);
        final View drawerPanel = findViewById(R.id.drawerPanel);
        ViewCompat.setOnApplyWindowInsetsListener(mainContentContainer, (v, insets) -> {
            if (activePage == PAGE_GAMEPAD) {
                v.setPadding(0, 0, 0, 0);
            } else {
                Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            if (ivKeyboardIcon != null) {
                boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
                ivKeyboardIcon.setColorFilter(imeVisible ? KaroTheme.accent(this) : getColor(R.color.text_secondary));
            }
            return insets;
        });
        ViewCompat.setOnApplyWindowInsetsListener(drawerPanel, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int hPad = dp(14);
            v.setPadding(systemBars.left + hPad, systemBars.top + dp(18), hPad, systemBars.bottom + dp(18));
            return insets;
        });

        profileStore = new GamepadProfileStore(this);
        pairingExpanded = savedInstanceState != null && savedInstanceState.getBoolean("pairingExpanded");
        bindViews();
        KaroTheme.bind(this);
        findViewById(R.id.karoBrand).setOnClickListener(v -> switchPage(PAGE_CONNECTION));
        setupBackNavigation();
        switchPage(savedInstanceState != null && savedInstanceState.getBoolean("inSettings")
                ? PAGE_SETTINGS : PAGE_CONNECTION);
        requestNotificationPermissionIfNeeded();
        if (savedInstanceState == null) handleShareIntent(getIntent());
        handleScreenMirrorIntent(getIntent());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!serviceBindRequested) {
            startAndBindBridgeService();
        } else if (serviceBound && bridgeService != null) {
            bridgeService.setUiListener(this);
            bridgeService.attemptAutoConnectIfNeeded();
            bridgeService.triggerDiscoveryProbe();
            onStateChanged();
            onHistoryChanged();
            onFilesChanged();
            onNotificationsChanged();
            onMediaStateChanged();
            onScreenMirrorStateChanged();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        uiHandler.removeCallbacks(mediaUiTickRunnable);
        if (serviceBindRequested || serviceBound) {
            if (bridgeService != null) {
                bridgeService.setUiListener(null);
            }
            try {
                unbindService(serviceConnection);
            } catch (IllegalArgumentException ignored) {
            }
            serviceBound = false;
            serviceBindRequested = false;
            bridgeService = null;
        }
    }

    @Override
    protected void onDestroy() {
        stopInAppBluetoothScan();
        unregisterBondReceiver();
        super.onDestroy();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            applyPendingClipboardIfFocused();
            refreshNotificationAccessStatus();
            BridgeService.notifyTouchControlStateChanged();
            onScreenMirrorStateChanged();
            if (bridgeService != null) {
                bridgeService.refreshPhoneMediaMonitoring();
            }
            if (activePage == PAGE_GAMEPAD) {
                setGamepadImmersive(true);
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleShareIntent(intent);
        handleScreenMirrorIntent(intent);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("pairingExpanded", pairingExpanded);
        state.putBoolean("inSettings", activePage == PAGE_SETTINGS);
        super.onSaveInstanceState(state);
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START);
                } else if (activePage == PAGE_GAMEPAD && gamepadView != null && gamepadView.isEditMode()) {
                    exitGamepadEditMode(false);
                } else if (activePage != PAGE_CONNECTION) {
                    switchPage(PAGE_CONNECTION);
                } else if (pairingExpanded && !isPairingInProgress()) {
                    setPairingExpanded(false);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void startAndBindBridgeService() {
        Intent serviceIntent = new Intent(this, BridgeService.class);
        ContextCompat.startForegroundService(this, serviceIntent);
        serviceBindRequested = bindService(serviceIntent, serviceConnection, Context.BIND_AUTO_CREATE);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            runtimePermissionsLauncher.launch(new String[]{Manifest.permission.POST_NOTIFICATIONS});
        }
    }

    private void openPluginSettingsOrInform() {
        if (PluginBridgeClient.isPackageInstalled(this)) {
            try {
                startActivity(PluginBridgeClient.createOpenSettingsIntent());
            } catch (Exception ex) {
                showToast(uiText(R.string.ui_could_not_open_agabridge_plugin));
            }
        } else {
            showToast(uiText(R.string.ui_install_the_optional_agabridge_plugin_apk_for_this));
        }
    }

    private void refreshNotificationAccessStatus() {
        boolean installed = PluginBridgeClient.isPackageInstalled(this);
        boolean enabled = bridgeService != null && bridgeService.isNotificationAccessEnabled();
        String statusText;
        String btnText;
        if (!installed) {
            statusText = uiText(R.string.ui_install_agabridge_plugin_apk_for_notifications_cal);
            btnText = uiText(R.string.ui_plugin_missing);
        } else if (enabled) {
            statusText = uiText(R.string.ui_plugin_active_forwarding_notifications_and_media);
            btnText = uiText(R.string.ui_settings);
        } else {
            statusText = uiText(R.string.ui_plugin_installed_allow_notification_and_media_acce);
            btnText = uiText(R.string.ui_open_plugin);
        }
        if (tvNotificationAccessStatus != null) {
            tvNotificationAccessStatus.setText(statusText);
        }
        if (btnNotificationAccess != null) {
            btnNotificationAccess.setText(btnText);
        }
        if (tvPageNotifAccessStatus != null) {
            tvPageNotifAccessStatus.setText(statusText);
        }
        if (btnPageNotifAccess != null) {
            btnPageNotifAccess.setText(btnText);
        }
    }

    private void bindViews() {
        drawerLayout = findViewById(R.id.drawerLayout);
        topHeaderBar = findViewById(R.id.topHeaderBar);
        tvActivePage = findViewById(R.id.tvActivePage);
        tvDrawerStatus = findViewById(R.id.tvDrawerStatus);
        tvHeaderLatency = findViewById(R.id.tvHeaderLatency);
        pageConnection = findViewById(R.id.pageConnection);
        pageClipboard = findViewById(R.id.pageClipboard);
        pageFiles = findViewById(R.id.pageFiles);
        pageNotifications = findViewById(R.id.pageNotifications);
        pageScreen = findViewById(R.id.pageScreen);
        pageMouse = findViewById(R.id.pageMouse);
        pageGamepad = findViewById(R.id.pageGamepad);
        pageSettings = findViewById(R.id.pageSettings);

        navItemConnection = findViewById(R.id.navItemConnection);
        navItemClipboard = findViewById(R.id.navItemClipboard);
        navItemFiles = findViewById(R.id.navItemFiles);
        navItemNotifications = findViewById(R.id.navItemNotifications);
        navItemScreen = findViewById(R.id.navItemScreen);
        navItemMouse = findViewById(R.id.navItemMouse);
        navItemGamepad = findViewById(R.id.navItemGamepad);
        navItemSettings = findViewById(R.id.navItemSettings);
        navIconConnection = findViewById(R.id.navIconConnection);
        navIconClipboard = findViewById(R.id.navIconClipboard);
        navIconFiles = findViewById(R.id.navIconFiles);
        navIconNotifications = findViewById(R.id.navIconNotifications);
        navIconScreen = findViewById(R.id.navIconScreen);
        navIconMouse = findViewById(R.id.navIconMouse);
        navIconGamepad = findViewById(R.id.navIconGamepad);
        navIconSettings = findViewById(R.id.navIconSettings);
        navTextConnection = findViewById(R.id.navTextConnection);
        navTextClipboard = findViewById(R.id.navTextClipboard);
        navTextFiles = findViewById(R.id.navTextFiles);
        navTextNotifications = findViewById(R.id.navTextNotifications);
        navTextScreen = findViewById(R.id.navTextScreen);
        navTextMouse = findViewById(R.id.navTextMouse);
        navTextGamepad = findViewById(R.id.navTextGamepad);
        navTextSettings = findViewById(R.id.navTextSettings);

        ImageButton btnMenu = findViewById(R.id.btnMenu);
        btnMenu.setOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));

        navItemConnection.setOnClickListener(v -> {
            switchPage(PAGE_CONNECTION);
            drawerLayout.closeDrawer(GravityCompat.START);
        });
        navItemClipboard.setOnClickListener(v -> {
            switchPage(PAGE_CLIPBOARD);
            drawerLayout.closeDrawer(GravityCompat.START);
        });
        navItemFiles.setOnClickListener(v -> {
            switchPage(PAGE_FILES);
            drawerLayout.closeDrawer(GravityCompat.START);
        });
        navItemNotifications.setOnClickListener(v -> {
            switchPage(PAGE_NOTIFICATIONS);
            drawerLayout.closeDrawer(GravityCompat.START);
        });
        if (navItemScreen != null) {
            navItemScreen.setOnClickListener(v -> {
                switchPage(PAGE_SCREEN);
                drawerLayout.closeDrawer(GravityCompat.START);
            });
        }
        navItemMouse.setOnClickListener(v -> {
            switchPage(PAGE_MOUSE);
            drawerLayout.closeDrawer(GravityCompat.START);
        });
        navItemGamepad.setOnClickListener(v -> {
            switchPage(PAGE_GAMEPAD);
            drawerLayout.closeDrawer(GravityCompat.START);
        });
        navItemSettings.setOnClickListener(v -> {
            switchPage(PAGE_SETTINGS);
            drawerLayout.closeDrawer(GravityCompat.START);
        });

        tvStatusPill = findViewById(R.id.tvStatusPill);
        tvConnectionSub = findViewById(R.id.tvConnectionSub);
        btnReconnect = findViewById(R.id.btnReconnect);
        btnCancelConnect = findViewById(R.id.btnCancelConnect);
        btnDisconnect = findViewById(R.id.btnDisconnect);
        btnDrawerDisconnect = findViewById(R.id.btnDrawerDisconnect);
        etHost = findViewById(R.id.etHost);
        etPort = findViewById(R.id.etPort);
        etPairingCode = findViewById(R.id.etPairingCode);
        etMessage = findViewById(R.id.etMessage);
        tvFileSendProgress = findViewById(R.id.tvFileSendProgress);
        tvFileProgress = findViewById(R.id.tvFileProgress);
        tvEmptyFiles = findViewById(R.id.tvEmptyFiles);
        filesContainer = findViewById(R.id.filesContainer);
        tvEmptyHistory = findViewById(R.id.tvEmptyHistory);
        historyContainer = findViewById(R.id.historyContainer);
        touchpadView = findViewById(R.id.touchpadView);
        tvMouseStateInfo = findViewById(R.id.tvMouseStateInfo);
        btnMouseSpeed = findViewById(R.id.btnMouseSpeed);
        btnMouseLeft = findViewById(R.id.btnMouseLeft);
        btnMouseRight = findViewById(R.id.btnMouseRight);
        btnKeyboardContainer = findViewById(R.id.btnKeyboardContainer);
        ivKeyboardIcon = findViewById(R.id.ivKeyboardIcon);
        remoteKeyboardInput = findViewById(R.id.remoteKeyboardInput);
        gamepadView = findViewById(R.id.gamepadView);
        tvGamepadStateInfo = findViewById(R.id.tvGamepadStateInfo);
        tvGamepadLatency = findViewById(R.id.tvGamepadLatency);
        btnGamepadHandle = findViewById(R.id.btnGamepadHandle);
        gamepadFloatingBar = findViewById(R.id.gamepadFloatingBar);
        gamepadPresetContainer = findViewById(R.id.gamepadPresetContainer);
        gamepadEditBar = findViewById(R.id.gamepadEditBar);
        tvEditProfileName = findViewById(R.id.tvEditProfileName);
        tvEditSelectedName = findViewById(R.id.tvEditSelectedName);
        btnEditProps = findViewById(R.id.btnEditProps);
        btnEditSmaller = findViewById(R.id.btnEditSmaller);
        btnEditLarger = findViewById(R.id.btnEditLarger);
        btnEditRemove = findViewById(R.id.btnEditRemove);
        seekLookSensitivity = findViewById(R.id.seekLookSensitivity);
        tvLookSensitivityValue = findViewById(R.id.tvLookSensitivityValue);
        switchShowLatency = findViewById(R.id.switchShowLatency);
        switchShowDesktopNotifAlerts = findViewById(R.id.switchShowDesktopNotifAlerts);
        switchForwardPhoneNotifs = findViewById(R.id.switchForwardPhoneNotifs);
        tvNotificationAccessStatus = findViewById(R.id.tvNotificationAccessStatus);
        btnNotificationAccess = findViewById(R.id.btnNotificationAccess);
        tvPageNotifAccessStatus = findViewById(R.id.tvPageNotifAccessStatus);
        btnPageNotifAccess = findViewById(R.id.btnPageNotifAccess);
        tvNotificationsCount = findViewById(R.id.tvNotificationsCount);
        tvEmptyNotifications = findViewById(R.id.tvEmptyNotifications);
        notificationsListContainer = findViewById(R.id.notificationsListContainer);
        tvScreenMirrorStatus = findViewById(R.id.tvScreenMirrorStatus);
        tvScreenMirrorMeta = findViewById(R.id.tvScreenMirrorMeta);
        btnToggleScreenMirror = findViewById(R.id.btnToggleScreenMirror);
        tvTouchAccessStatus = findViewById(R.id.tvTouchAccessStatus);
        btnTouchAccessSettings = findViewById(R.id.btnTouchAccessSettings);
        if (btnToggleScreenMirror != null) {
            btnToggleScreenMirror.setOnClickListener(v -> toggleScreenMirrorFromPhone());
        }
        if (btnTouchAccessSettings != null) {
            btnTouchAccessSettings.setOnClickListener(v -> openPluginSettingsOrInform());
        }
        cardConnectionPanel = findViewById(R.id.cardConnectionPanel);
        cardHomeConnectedBar = findViewById(R.id.cardHomeConnectedBar);
        karoPair = findViewById(R.id.karoPair);
        btnPairOptions = findViewById(R.id.btnPairOptions);
        btnPairOptions.setOnClickListener(v -> setPairingExpanded(!pairingExpanded));
        findViewById(R.id.btnHomeQuickClip).setOnClickListener(v -> switchPage(PAGE_CLIPBOARD));
        findViewById(R.id.btnHomeQuickNotifs).setOnClickListener(v -> switchPage(PAGE_NOTIFICATIONS));
        findViewById(R.id.btnHomeQuickSettings).setOnClickListener(v -> switchPage(PAGE_SETTINGS));
        findViewById(R.id.btnHomeQuickMedia).setOnClickListener(v -> {
            if (bridgeService != null && bridgeService.isConnected()) {
                ((android.widget.ScrollView) pageConnection).smoothScrollTo(0, cardHomeMedia.getTop());
            } else {
                setPairingExpanded(true);
                showToast(uiText(R.string.ui_connect_to_your_computer_to_control_media));
            }
        });
        btnHomeQuickScreen = findViewById(R.id.btnHomeQuickScreen);
        cardHomeLastClip = findViewById(R.id.cardHomeLastClip);
        tvHomeLastClipText = findViewById(R.id.tvHomeLastClipText);
        btnHomeCopyLastClip = findViewById(R.id.btnHomeCopyLastClip);
        tvHomeConnectedName = findViewById(R.id.tvHomeConnectedName);
        tvHomeConnectedSub = findViewById(R.id.tvHomeConnectedSub);
        View btnHomeQuickSendClip = findViewById(R.id.btnHomeQuickSendClip);
        View btnHomeDisconnect = findViewById(R.id.btnHomeDisconnect);
        View btnHomeQuickMouse = findViewById(R.id.btnHomeQuickMouse);
        View btnHomeQuickGamepad = findViewById(R.id.btnHomeQuickGamepad);
        View btnHomeQuickFiles = findViewById(R.id.btnHomeQuickFiles);
        View tvHomeViewAllClip = findViewById(R.id.tvHomeViewAllClip);
        if (btnHomeQuickSendClip != null) {
            btnHomeQuickSendClip.setOnClickListener(v -> sendCurrentAndroidClipboard());
        }
        if (btnHomeDisconnect != null) {
            btnHomeDisconnect.setOnClickListener(v -> confirmAndDisconnect());
        }
        if (btnHomeQuickScreen != null) {
            btnHomeQuickScreen.setOnClickListener(v -> switchPage(PAGE_SCREEN));
        }
        if (btnHomeQuickMouse != null) {
            btnHomeQuickMouse.setOnClickListener(v -> switchPage(PAGE_MOUSE));
        }
        if (btnHomeQuickGamepad != null) {
            btnHomeQuickGamepad.setOnClickListener(v -> switchPage(PAGE_GAMEPAD));
        }
        if (btnHomeQuickFiles != null) {
            btnHomeQuickFiles.setOnClickListener(v -> switchPage(PAGE_FILES));
        }
        if (tvHomeViewAllClip != null) {
            tvHomeViewAllClip.setOnClickListener(v -> switchPage(PAGE_CLIPBOARD));
        }

        cardHomeMedia = findViewById(R.id.cardHomeMedia);
        mediaArtFrame = findViewById(R.id.mediaArtFrame);
        ivMediaArt = findViewById(R.id.ivMediaArt);
        ivMediaArtPlaceholder = findViewById(R.id.ivMediaArtPlaceholder);
        if (mediaArtFrame != null) {
            mediaArtFrame.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
                }
            });
            mediaArtFrame.setClipToOutline(true);
        }
        tvMediaPlayer = findViewById(R.id.tvMediaPlayer);
        tvMediaStatus = findViewById(R.id.tvMediaStatus);
        tvMediaTitle = findViewById(R.id.tvMediaTitle);
        tvMediaArtist = findViewById(R.id.tvMediaArtist);
        mediaSeekSection = findViewById(R.id.mediaSeekSection);
        seekMediaProgress = findViewById(R.id.seekMediaProgress);
        tvMediaPos = findViewById(R.id.tvMediaPos);
        tvMediaDur = findViewById(R.id.tvMediaDur);
        if (seekMediaProgress != null) {
            seekMediaProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (fromUser && bridgeService != null && bridgeService.getMediaDurationMs() > 0L) {
                        long previewMs = (bridgeService.getMediaDurationMs() * progress) / 1000L;
                        if (tvMediaPos != null) {
                            tvMediaPos.setText(formatMediaDuration(previewMs));
                        }
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    userSeekingMedia = true;
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    userSeekingMedia = false;
                    if (bridgeService != null && bridgeService.getMediaDurationMs() > 0L) {
                        long targetMs = (bridgeService.getMediaDurationMs() * seekBar.getProgress()) / 1000L;
                        bridgeService.seekMediaTo(targetMs);
                    }
                }
            });
        }
        mediaControlsRow = findViewById(R.id.mediaControlsRow);
        btnMediaPlayPause = findViewById(R.id.btnMediaPlayPause);
        ImageButton btnMediaPrev = findViewById(R.id.btnMediaPrev);
        ImageButton btnMediaNext = findViewById(R.id.btnMediaNext);
        tvHomeEmptyNotifs = findViewById(R.id.tvHomeEmptyNotifs);
        homeDesktopNotifsContainer = findViewById(R.id.homeDesktopNotifsContainer);
        View tvHomeViewAllNotifs = findViewById(R.id.tvHomeViewAllNotifs);
        if (tvHomeViewAllNotifs != null) {
            tvHomeViewAllNotifs.setOnClickListener(v -> switchPage(PAGE_NOTIFICATIONS));
        }
        if (btnMediaPrev != null) {
            btnMediaPrev.setOnClickListener(v -> {
                if (bridgeService != null) {
                    bridgeService.sendMediaCommand("PREVIOUS");
                }
            });
        }
        if (btnMediaPlayPause != null) {
            btnMediaPlayPause.setOnClickListener(v -> {
                if (bridgeService != null) {
                    bridgeService.sendMediaCommand("PLAY_PAUSE");
                }
            });
        }
        if (btnMediaNext != null) {
            btnMediaNext.setOnClickListener(v -> {
                if (bridgeService != null) {
                    bridgeService.sendMediaCommand("NEXT");
                }
            });
        }
        View btnClearNotifications = findViewById(R.id.btnClearNotifications);
        if (btnClearNotifications != null) {
            btnClearNotifications.setOnClickListener(v -> {
                if (bridgeService != null) {
                    bridgeService.clearNotifications();
                }
            });
        }
        View.OnClickListener openNotifSettings = v -> openPluginSettingsOrInform();
        if (btnNotificationAccess != null) {
            btnNotificationAccess.setOnClickListener(openNotifSettings);
        }
        if (btnPageNotifAccess != null) {
            btnPageNotifAccess.setOnClickListener(openNotifSettings);
        }
        refreshNotificationAccessStatus();
        profilesContainer = findViewById(R.id.profilesContainer);
        shortcutsContainer = findViewById(R.id.shortcutsContainer);
        tvEmptyShortcuts = findViewById(R.id.tvEmptyShortcuts);

        MaterialButton btnScanQr = findViewById(R.id.btnScanQr);
        MaterialButton btnConnectBluetooth = findViewById(R.id.btnConnectBluetooth);
        MaterialButton btnManualConnect = findViewById(R.id.btnManualConnect);
        MaterialButton btnSendPhoneClipboard = findViewById(R.id.btnSendPhoneClipboard);
        MaterialButton btnSendText = findViewById(R.id.btnSendText);
        MaterialButton btnSendFileFromPhone = findViewById(R.id.btnSendFileFromPhone);
        TextView tvClearFiles = findViewById(R.id.tvClearFiles);
        TextView tvClearHistory = findViewById(R.id.tvClearHistory);

        btnScanQr.setOnClickListener(v -> startQrScanner());
        if (btnConnectBluetooth != null) {
            btnConnectBluetooth.setOnClickListener(v -> startBluetoothConnectFlow());
        }
        btnReconnect.setOnClickListener(v -> {
            if (bridgeService != null) {
                bridgeService.reconnectSaved();
            }
        });
        if (btnCancelConnect != null) {
            btnCancelConnect.setOnClickListener(v -> {
                if (bridgeService != null) {
                    bridgeService.cancelConnecting();
                }
            });
        }
        btnDisconnect.setOnClickListener(v -> confirmAndDisconnect());
        btnDrawerDisconnect.setOnClickListener(v -> {
            drawerLayout.closeDrawer(GravityCompat.START);
            confirmAndDisconnect();
        });
        btnManualConnect.setOnClickListener(v -> connectManually());
        btnSendPhoneClipboard.setOnClickListener(v -> sendCurrentAndroidClipboard());
        btnSendText.setOnClickListener(v -> {
            String text = etMessage.getText().toString().trim();
            if (text.isEmpty()) {
                showToast(uiText(R.string.ui_enter_text_to_send));
                return;
            }
            sendTextToDesktop(text);
            etMessage.setText("");
        });
        btnSendFileFromPhone.setOnClickListener(v -> {
            if (bridgeService == null || !bridgeService.isConnected()) {
                showToast(uiText(R.string.ui_connect_to_your_computer_before_sending_a_file));
                return;
            }
            filePickerLauncher.launch(new String[]{"*/*"});
        });
        tvClearFiles.setOnClickListener(v -> {
            if (bridgeService != null) {
                bridgeService.clearReceivedFiles();
            }
        });
        tvClearHistory.setOnClickListener(v -> {
            if (bridgeService != null) {
                bridgeService.clearHistory();
            }
        });

        setupMouseControls();
        setupGamepadControls();
        setupSettingsControls();
        setupPairingCodeAutoDash();
    }

    private void confirmAndDisconnect() {
        if (bridgeService == null) {
            return;
        }
        DarkDialogs.showDisconnectConfirm(this, () -> {
            if (bridgeService != null) {
                bridgeService.disconnectExplicitly();
            }
        });
    }

    private void setupGamepadControls() {
        ImageButton btnGamepadMenu = findViewById(R.id.btnGamepadMenu);
        btnGamepadMenu.setOnClickListener(v -> {
            setGamepadFloatingBarVisible(false);
            drawerLayout.openDrawer(GravityCompat.START);
        });
        btnGamepadHandle.setOnClickListener(v -> setGamepadFloatingBarVisible(true));
        findViewById(R.id.btnGamepadHideBar).setOnClickListener(v -> setGamepadFloatingBarVisible(false));

        View.OnClickListener toggleLatencyClick = v -> {
            if (bridgeService != null) {
                boolean next = !bridgeService.isShowLatency();
                bridgeService.setShowLatency(next);
                showToast(next ? uiText(R.string.ui_latency_display_enabled) : uiText(R.string.ui_latency_display_disabled));
            }
        };
        tvHeaderLatency.setOnClickListener(toggleLatencyClick);
        tvGamepadLatency.setOnClickListener(toggleLatencyClick);

        gamepadView.setLookSensitivity(profileStore.getLookSensitivity());
        applyActiveGamepadProfile();
        rebuildGamepadPresetTabs();

        gamepadView.setListener(new GamepadView.Listener() {
            @Override
            public void onButtonChanged(String buttonName, boolean pressed) {
                if (bridgeService != null) {
                    bridgeService.sendGamepadEvent("BTN|" + buttonName + "|" + (pressed ? "1" : "0"));
                }
            }

            @Override
            public void onAxesChanged(int lx, int ly, int rx, int ry, int lt, int rt) {
                if (bridgeService != null) {
                    bridgeService.sendGamepadEvent("AXIS|" + lx + "|" + ly + "|" + rx + "|" + ry + "|" + lt + "|" + rt);
                }
            }

            @Override
            public void onHatChanged(int hx, int hy) {
                if (bridgeService != null) {
                    bridgeService.sendGamepadEvent("HAT|" + hx + "|" + hy);
                }
            }

            @Override
            public void onShortcutTriggered(String comboPayload) {
                if (bridgeService != null) {
                    bridgeService.sendShortcutCombo(comboPayload);
                }
            }

            @Override
            public void onBlockedTouch() {
                if (bridgeService == null || !bridgeService.isConnected()) {
                    showToast(uiText(R.string.ui_connect_to_a_computer_first));
                } else {
                    showToast(uiText(R.string.ui_enable_control_in_the_desktop_gamepad_tab));
                }
            }
        });

        gamepadView.setEditListener(this::updateEditToolbarSelection);

        tvEditProfileName.setOnClickListener(v -> {
            if (editingProfile == null) {
                return;
            }
            DarkDialogs.showNamePrompt(
                    this,
                    uiText(R.string.ui_rename_layout),
                    uiText(R.string.ui_rename_your_layout),
                    uiText(R.string.ui_e_g_skyrim_ets_2),
                    editingProfile.getName(),
                    uiText(R.string.ui_apply),
                    newName -> {
                        if (!newName.isEmpty() && editingProfile != null) {
                            editingProfile.setName(newName);
                            tvEditProfileName.setText(uiText(R.string.ui_layout) + newName);
                        }
                    }
            );
        });

        btnEditProps.setOnClickListener(v -> {
            ControlElement sel = gamepadView.getSelectedEditElement();
            if (sel == null) {
                showToast(uiText(R.string.ui_select_an_item_to_edit_first));
                return;
            }
            DarkDialogs.showEditElement(this, sel, () -> gamepadView.refreshProfileLayout());
        });

        btnEditSmaller.setOnClickListener(v -> {
            gamepadView.scaleSelectedElement(-0.15f);
            updateEditToolbarSelection(gamepadView.getSelectedEditElement());
        });
        btnEditLarger.setOnClickListener(v -> {
            gamepadView.scaleSelectedElement(0.15f);
            updateEditToolbarSelection(gamepadView.getSelectedEditElement());
        });
        btnEditRemove.setOnClickListener(v -> gamepadView.removeSelectedElement());
        findViewById(R.id.btnEditAdd).setOnClickListener(v -> showAddElementDialog());
        findViewById(R.id.btnEditCancel).setOnClickListener(v -> exitGamepadEditMode(false));
        findViewById(R.id.btnEditSave).setOnClickListener(v -> exitGamepadEditMode(true));
    }

    private void updateEditToolbarSelection(ControlElement element) {
        boolean hasSel = element != null;
        if (hasSel) {
            tvEditSelectedName.setText(element.label + " • " + String.format(Locale.US, "%.2fx", element.scale));
            tvEditSelectedName.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        } else {
            tvEditSelectedName.setText(uiText(R.string.ui_select_item));
            tvEditSelectedName.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
        float alpha = hasSel ? 1.0f : 0.42f;
        btnEditProps.setAlpha(alpha);
        btnEditSmaller.setAlpha(alpha);
        btnEditLarger.setAlpha(alpha);
        btnEditRemove.setAlpha(alpha);
    }

    private void applyActiveGamepadProfile() {
        GamepadProfile active = profileStore.getProfileById(profileStore.getActiveProfileId());
        gamepadView.setProfile(active);
    }

    private void rebuildGamepadPresetTabs() {
        if (gamepadPresetContainer == null) {
            return;
        }
        gamepadPresetContainer.removeAllViews();
        String activeId = profileStore.getActiveProfileId();
        List<GamepadProfile> all = profileStore.getAllProfiles();
        for (final GamepadProfile profile : all) {
            TextView tab = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.MATCH_PARENT
            );
            tab.setLayoutParams(lp);
            tab.setGravity(android.view.Gravity.CENTER);
            tab.setPadding(dp(10), 0, dp(10), 0);
            tab.setText(profileName(profile));
            tab.setTextSize(11f);
            tab.setTypeface(null, android.graphics.Typeface.BOLD);
            stylePresetTab(tab, profile.getId().equals(activeId));
            tab.setOnClickListener(v -> {
                profileStore.setActiveProfileId(profile.getId());
                gamepadView.setProfile(profile);
                rebuildGamepadPresetTabs();
            });
            gamepadPresetContainer.addView(tab);
        }
    }

    private void stylePresetTab(TextView tab, boolean active) {
        if (active) {
            tab.setBackgroundResource(R.drawable.bg_drawer_active);
            tab.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        } else {
            tab.setBackground(null);
            tab.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
        }
    }

    private void setupSettingsControls() {
        float initialSens = profileStore.getLookSensitivity();
        int initialProgress = Math.max(0, Math.min(98, Math.round(initialSens * 10f) - 2));
        seekLookSensitivity.setProgress(initialProgress);
        tvLookSensitivityValue.setText(String.format(Locale.US, "%.1fx", initialSens));

        seekLookSensitivity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                float sens = (2 + progress) / 10f;
                tvLookSensitivityValue.setText(String.format(Locale.US, "%.1fx", sens));
                if (fromUser) {
                    profileStore.setLookSensitivity(sens);
                    gamepadView.setLookSensitivity(sens);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        switchShowLatency.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!updatingSettingsUi && bridgeService != null) {
                bridgeService.setShowLatency(isChecked);
            }
        });
        switchShowDesktopNotifAlerts.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!updatingSettingsUi && bridgeService != null) {
                bridgeService.setShowDesktopNotificationAlerts(isChecked);
            }
        });
        switchForwardPhoneNotifs.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!updatingSettingsUi && bridgeService != null) {
                bridgeService.setForwardPhoneNotifications(isChecked);
            }
        });

        findViewById(R.id.btnNewProfile).setOnClickListener(v -> showNewProfileDialog());
        findViewById(R.id.btnNewShortcut).setOnClickListener(v -> showNewShortcutDialog());

        renderProfilesList();
        renderShortcutsList();
    }

    private void renderProfilesList() {
        profilesContainer.removeAllViews();
        String activeId = profileStore.getActiveProfileId();
        List<GamepadProfile> all = profileStore.getAllProfiles();
        for (final GamepadProfile profile : all) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_input);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowLp.bottomMargin = dp(8);
            row.setLayoutParams(rowLp);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvName = new TextView(this);
            String suffix = profile.isBuiltIn() ? (GamepadProfile.PRESET_CONSOLE_ID.equals(profile.getId()) ? uiText(R.string.ui_default) : uiText(R.string.ui_preset)) : uiText(R.string.ui_custom);
            tvName.setText(profileName(profile) + suffix);
            tvName.setTextColor(profile.getId().equals(activeId) ? KaroTheme.accent(this) : getColor(R.color.text_primary));
            tvName.setTextSize(13f);
            tvName.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvCount = new TextView(this);
            tvCount.setText(profile.getElements().size() + uiText(R.string.ui_controls));
            tvCount.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvCount.setTextSize(11f);

            infoCol.addView(tvName);
            infoCol.addView(tvCount);
            row.addView(infoCol);

            TextView btnUse = createActionPill(profile.getId().equals(activeId) ? uiText(R.string.ui_active) : uiText(R.string.ui_select), R.color.karo_accent);
            btnUse.setOnClickListener(v -> {
                profileStore.setActiveProfileId(profile.getId());
                applyActiveGamepadProfile();
                rebuildGamepadPresetTabs();
                renderProfilesList();
                showToast(profileName(profile) + uiText(R.string.ui_selected));
            });
            row.addView(btnUse);

            if (profile.isBuiltIn()) {
                TextView btnCopy = createActionPill(uiText(R.string.ui_copy), R.color.text_secondary);
                btnCopy.setOnClickListener(v -> showCopyProfileDialog(profile));
                row.addView(btnCopy);
            } else {
                TextView btnEdit = createActionPill(uiText(R.string.ui_edit), R.color.text_primary);
                btnEdit.setOnClickListener(v -> enterGamepadEditMode(profile));
                row.addView(btnEdit);

                TextView btnDel = createActionPill(uiText(R.string.ui_delete), R.color.status_red);
                btnDel.setOnClickListener(v -> {
                    profileStore.deleteCustomProfile(profile.getId());
                    applyActiveGamepadProfile();
                    rebuildGamepadPresetTabs();
                    renderProfilesList();
                });
                row.addView(btnDel);
            }
            profilesContainer.addView(row);
        }
    }

    private void renderShortcutsList() {
        shortcutsContainer.removeAllViews();
        List<ShortcutBinding> list = profileStore.getShortcuts();
        tvEmptyShortcuts.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        for (final ShortcutBinding sc : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_input);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            rowLp.bottomMargin = dp(8);
            row.setLayoutParams(rowLp);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));

            LinearLayout infoCol = new LinearLayout(this);
            infoCol.setOrientation(LinearLayout.VERTICAL);
            infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView tvTitle = new TextView(this);
            tvTitle.setText(sc.getLabel());
            tvTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvTitle.setTextSize(13f);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);

            TextView tvCombo = new TextView(this);
            tvCombo.setText(sc.getDisplayCombo());
            tvCombo.setTextColor(KaroTheme.accent(this));
            tvCombo.setTextSize(11f);

            infoCol.addView(tvTitle);
            infoCol.addView(tvCombo);
            row.addView(infoCol);

            TextView btnDel = createActionPill(uiText(R.string.ui_delete), R.color.status_red);
            btnDel.setOnClickListener(v -> {
                profileStore.deleteShortcut(sc.getId());
                renderShortcutsList();
            });
            row.addView(btnDel);
            shortcutsContainer.addView(row);
        }
    }

    private TextView createActionPill(String text, int colorRes) {
        TextView tv = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.leftMargin = dp(6);
        tv.setLayoutParams(lp);
        tv.setBackgroundResource(R.drawable.bg_card);
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        tv.setText(text);
        tv.setTextColor(colorRes == R.color.karo_accent ? KaroTheme.accent(this) : getColor(colorRes));
        tv.setTextSize(11f);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);
        return tv;
    }

    private void showNewProfileDialog() {
        DarkDialogs.showNewProfile(this, profileStore.getCustomProfiles().size(), this::enterGamepadEditMode);
    }

    private void showCopyProfileDialog(final GamepadProfile source) {
        DarkDialogs.showNamePrompt(
                this,
                profileName(source) + uiText(R.string.ui_copy_layout),
                uiText(R.string.ui_copy_this_preset_and_open_the_editor),
                uiText(R.string.ui_new_layout_name),
                profileName(source) + uiText(R.string.ui_custom_44),
                uiText(R.string.ui_edit),
                name -> {
                    String finalName = name.isEmpty() ? profileName(source) + uiText(R.string.ui_custom_44) : name;
                    GamepadProfile copy = source.duplicateAs(UUID.randomUUID().toString(), finalName);
                    enterGamepadEditMode(copy);
                }
        );
    }

    private void showNewShortcutDialog() {
        DarkDialogs.showNewShortcut(this, binding -> {
            profileStore.saveShortcut(binding);
            renderShortcutsList();
            showToast(uiText(R.string.ui_shortcut_saved) + binding.getLabel());
        });
    }

    private void enterGamepadEditMode(GamepadProfile profile) {
        editingProfile = profile.duplicateAs(profile.getId(), profile.getName());
        switchPage(PAGE_GAMEPAD);
        gamepadView.setProfile(editingProfile);
        gamepadView.setEditMode(true);
        btnGamepadHandle.setVisibility(View.GONE);
        gamepadFloatingBar.setVisibility(View.GONE);
        gamepadEditBar.setVisibility(View.VISIBLE);
        tvEditProfileName.setText(uiText(R.string.ui_layout) + editingProfile.getName());
        updateEditToolbarSelection(null);
    }

    private void exitGamepadEditMode(boolean save) {
        if (save && editingProfile != null) {
            profileStore.saveCustomProfile(editingProfile);
            profileStore.setActiveProfileId(editingProfile.getId());
            showToast(getString(R.string.ui_layout_saved, editingProfile.getName()));
        }
        editingProfile = null;
        gamepadView.setEditMode(false);
        gamepadEditBar.setVisibility(View.GONE);
        applyActiveGamepadProfile();
        rebuildGamepadPresetTabs();
        renderProfilesList();
        switchPage(PAGE_SETTINGS);
    }

    private void showAddElementDialog() {
        DarkDialogs.showAddElement(this, profileStore.getShortcuts(), element -> gamepadView.addElementToProfile(element));
    }

    private void setupMouseControls() {
        touchpadView.setSensitivity(MOUSE_SPEED_PRESETS[mouseSpeedIndex]);
        touchpadView.setListener(new TouchpadView.Listener() {
            @Override
            public void onMove(int dx, int dy) {
                if (bridgeService != null) {
                    bridgeService.sendMouseEvent("MOVE|" + dx + "|" + dy);
                }
            }

            @Override
            public void onClick(String button) {
                if (bridgeService != null) {
                    bridgeService.sendMouseEvent("CLICK|" + button);
                }
            }

            @Override
            public void onButtonDown(String button) {
                if (bridgeService != null) {
                    bridgeService.sendMouseEvent("DOWN|" + button);
                }
            }

            @Override
            public void onButtonUp(String button) {
                if (bridgeService != null) {
                    bridgeService.sendMouseEvent("UP|" + button);
                }
            }

            @Override
            public void onScroll(int dy, int dx) {
                if (bridgeService != null) {
                    bridgeService.sendMouseEvent("SCROLL|" + dy + "|" + dx);
                }
            }

            @Override
            public void onBlockedTouch() {
                if (bridgeService == null || !bridgeService.isConnected()) {
                    showToast(uiText(R.string.ui_connect_to_a_computer_first));
                } else {
                    showToast(uiText(R.string.ui_enable_control_in_the_desktop_remote_mouse_tab));
                }
            }
        });

        btnMouseSpeed.setOnClickListener(v -> {
            mouseSpeedIndex = (mouseSpeedIndex + 1) % MOUSE_SPEED_PRESETS.length;
            float preset = MOUSE_SPEED_PRESETS[mouseSpeedIndex];
            touchpadView.setSensitivity(preset);
            btnMouseSpeed.setText(String.format(Locale.US, uiText(R.string.ui_speed_1fx), preset));
        });

        bindMouseHoldButton(btnMouseLeft, "LEFT");
        bindMouseHoldButton(btnMouseRight, "RIGHT");

        ivKeyboardIcon.setColorFilter(ContextCompat.getColor(this, R.color.text_secondary));
        remoteKeyboardInput.setListener(new RemoteKeyboardInput.Listener() {
            @Override
            public void onTextInput(String text) {
                if (bridgeService != null) {
                    bridgeService.sendKeyEvent("TEXT|" + text);
                }
            }

            @Override
            public void onSpecialKey(String keyName) {
                if (bridgeService != null) {
                    bridgeService.sendKeyEvent("KEY|" + keyName);
                }
            }
        });
        btnKeyboardContainer.setOnClickListener(v -> toggleRemoteKeyboard());
    }

    private void toggleRemoteKeyboard() {
        if (bridgeService == null || !bridgeService.isRemoteMouseEnabled()) {
            if (bridgeService == null || !bridgeService.isConnected()) {
                showToast(uiText(R.string.ui_connect_to_a_computer_first));
            } else {
                showToast(uiText(R.string.ui_enable_control_in_the_desktop_remote_mouse_tab));
            }
            return;
        }
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(pageMouse);
        boolean imeVisible = insets != null && insets.isVisible(WindowInsetsCompat.Type.ime());
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imeVisible) {
            hideRemoteKeyboard();
        } else {
            remoteKeyboardInput.clearBufferQuietly();
            remoteKeyboardInput.requestFocus();
            if (imm != null) {
                imm.showSoftInput(remoteKeyboardInput, InputMethodManager.SHOW_IMPLICIT);
            }
        }
    }

    private void hideRemoteKeyboard() {
        if (remoteKeyboardInput == null) {
            return;
        }
        remoteKeyboardInput.clearBufferQuietly();
        remoteKeyboardInput.clearFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(remoteKeyboardInput.getWindowToken(), 0);
        }
    }

    private void bindMouseHoldButton(TextView buttonView, final String mouseButton) {
        buttonView.setOnTouchListener((v, event) -> {
            if (bridgeService == null || !bridgeService.isRemoteMouseEnabled()) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    if (bridgeService == null || !bridgeService.isConnected()) {
                        showToast(uiText(R.string.ui_connect_to_a_computer_first));
                    } else {
                        showToast(uiText(R.string.ui_enable_control_in_the_desktop_remote_mouse_tab));
                    }
                }
                return true;
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setAlpha(0.65f);
                    v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    bridgeService.sendMouseEvent("DOWN|" + mouseButton);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setAlpha(1.0f);
                    bridgeService.sendMouseEvent("UP|" + mouseButton);
                    return true;
                default:
                    return true;
            }
        });
    }

    private void switchPage(int page) {
        if (page != PAGE_MOUSE) {
            hideRemoteKeyboard();
        }
        boolean changed = activePage != page;
        activePage = page;
        mainContentContainer.setBackgroundResource(page == PAGE_CONNECTION ? R.color.karo_shell : R.color.bg_shell);
        tvActivePage.setVisibility(page == PAGE_CONNECTION ? View.GONE : View.VISIBLE);
        pageConnection.setVisibility(page == PAGE_CONNECTION ? View.VISIBLE : View.GONE);
        pageClipboard.setVisibility(page == PAGE_CLIPBOARD ? View.VISIBLE : View.GONE);
        pageFiles.setVisibility(page == PAGE_FILES ? View.VISIBLE : View.GONE);
        pageNotifications.setVisibility(page == PAGE_NOTIFICATIONS ? View.VISIBLE : View.GONE);
        if (pageScreen != null) {
            pageScreen.setVisibility(page == PAGE_SCREEN ? View.VISIBLE : View.GONE);
        }
        pageMouse.setVisibility(page == PAGE_MOUSE ? View.VISIBLE : View.GONE);
        pageGamepad.setVisibility(page == PAGE_GAMEPAD ? View.VISIBLE : View.GONE);
        pageSettings.setVisibility(page == PAGE_SETTINGS ? View.VISIBLE : View.GONE);

        boolean isGamepad = (page == PAGE_GAMEPAD);
        if (changed && !isGamepad) {
            for (View child : new View[]{pageConnection, pageClipboard, pageFiles, pageNotifications,
                    pageMouse, pageScreen, pageSettings}) {
                if (child == null || child.getVisibility() != View.VISIBLE) continue;
                child.animate().cancel();
                child.setAlpha(0.35f);
                child.setTranslationY(dp(9));
                child.animate().alpha(1f).translationY(0f).setDuration(170).start();
            }
        }
        topHeaderBar.setVisibility(isGamepad ? View.GONE : View.VISIBLE);
        setGamepadFloatingBarVisible(false);
        if (!isGamepad && gamepadView.isEditMode()) {
            gamepadView.setEditMode(false);
            gamepadEditBar.setVisibility(View.GONE);
        }
        setGamepadImmersive(isGamepad);
        setRequestedOrientation(isGamepad
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);

        drawerLayout.setDrawerLockMode((page == PAGE_MOUSE || page == PAGE_GAMEPAD)
                ? DrawerLayout.LOCK_MODE_LOCKED_CLOSED
                : DrawerLayout.LOCK_MODE_UNLOCKED);

        switch (page) {
            case PAGE_CLIPBOARD:
                tvActivePage.setText(uiText(R.string.ui_clipboard));
                break;
            case PAGE_FILES:
                tvActivePage.setText(uiText(R.string.ui_file_transfer));
                break;
            case PAGE_NOTIFICATIONS:
                tvActivePage.setText(uiText(R.string.ui_notifications));
                refreshNotificationAccessStatus();
                onNotificationsChanged();
                break;
            case PAGE_SCREEN:
                tvActivePage.setText(uiText(R.string.ui_screen_mirroring));
                onScreenMirrorStateChanged();
                break;
            case PAGE_MOUSE:
                tvActivePage.setText(uiText(R.string.ui_remote_mouse));
                break;
            case PAGE_GAMEPAD:
                tvActivePage.setText(uiText(R.string.ui_gamepad));
                break;
            case PAGE_SETTINGS:
                tvActivePage.setText(uiText(R.string.ui_settings));
                renderProfilesList();
                renderShortcutsList();
                break;
            default:
                tvActivePage.setText(uiText(R.string.ui_home));
                break;
        }

        styleDrawerItem(navItemConnection, navIconConnection, navTextConnection, page == PAGE_CONNECTION);
        styleDrawerItem(navItemClipboard, navIconClipboard, navTextClipboard, page == PAGE_CLIPBOARD);
        styleDrawerItem(navItemFiles, navIconFiles, navTextFiles, page == PAGE_FILES);
        styleDrawerItem(navItemNotifications, navIconNotifications, navTextNotifications, page == PAGE_NOTIFICATIONS);
        if (navItemScreen != null && navIconScreen != null && navTextScreen != null) {
            styleDrawerItem(navItemScreen, navIconScreen, navTextScreen, page == PAGE_SCREEN);
        }
        styleDrawerItem(navItemMouse, navIconMouse, navTextMouse, page == PAGE_MOUSE);
        styleDrawerItem(navItemGamepad, navIconGamepad, navTextGamepad, page == PAGE_GAMEPAD);
        styleDrawerItem(navItemSettings, navIconSettings, navTextSettings, page == PAGE_SETTINGS);
    }

    private void setGamepadFloatingBarVisible(boolean visible) {
        if (gamepadFloatingBar != null) {
            gamepadFloatingBar.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
        if (btnGamepadHandle != null) {
            btnGamepadHandle.setVisibility(visible ? View.GONE : View.VISIBLE);
        }
    }

    private void setGamepadImmersive(boolean immersive) {
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (immersive) {
                controller.hide(WindowInsetsCompat.Type.systemBars());
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars());
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = immersive
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
            getWindow().setAttributes(lp);
        }
        if (mainContentContainer != null) {
            if (immersive) {
                mainContentContainer.setPadding(0, 0, 0, 0);
            }
            ViewCompat.requestApplyInsets(mainContentContainer);
        }
    }

    private void styleDrawerItem(LinearLayout container, ImageView icon, TextView label, boolean active) {
        if (active) {
            container.setBackgroundResource(R.drawable.bg_drawer_active);
            label.setTextColor(getColor(R.color.karo_ink));
            icon.clearColorFilter();
        } else {
            container.setBackground(null);
            label.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            icon.clearColorFilter();
        }
    }

    private void setupPairingCodeAutoDash() {
        etPairingCode.addTextChangedListener(new TextWatcher() {
            private boolean formatting = false;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (formatting) {
                    return;
                }
                formatting = true;
                String digits = s.toString().replaceAll("[^0-9]", "");
                if (digits.length() > 6) {
                    digits = digits.substring(0, 6);
                }
                String formatted = digits.length() > 3
                        ? digits.substring(0, 3) + "-" + digits.substring(3)
                        : digits;
                if (!formatted.equals(s.toString())) {
                    s.replace(0, s.length(), formatted);
                }
                formatting = false;
            }
        });
    }

    private void startQrScanner() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            qrLauncher.launch(new Intent(this, QrScanActivity.class));
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void handleScannedQr(String rawContent) {
        try {
            PairingPayload payload = PairingPayload.parseQrUri(rawContent);
            if (payload.isBluetoothMode()) {
                if (!payload.getPairingCode().isEmpty()) {
                    etPairingCode.setText(payload.getPairingCode());
                }
                startBluetoothQrConnectFlow(payload);
                return;
            }
            etHost.setText(payload.getHost());
            etPort.setText(String.valueOf(payload.getPort()));
            etPairingCode.setText(payload.getPairingCode());
            if (bridgeService != null) {
                bridgeService.connectWithQr(payload);
            } else {
                pendingQrPayload = payload;
                startAndBindBridgeService();
            }
        } catch (Exception ex) {
            showToast(uiText(R.string.ui_could_not_scan_qr) + ex.getMessage());
        }
    }

    private void connectManually() {
        String host = etHost.getText().toString().trim();
        String portRaw = etPort.getText().toString().trim();
        String code = etPairingCode.getText().toString().trim();

        if (host.isEmpty()) {
            showToast(uiText(R.string.ui_enter_your_computer_ip_address));
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portRaw);
        } catch (NumberFormatException ex) {
            showToast(uiText(R.string.ui_enter_a_valid_port));
            return;
        }
        boolean hasSaved = bridgeService != null && bridgeService.hasSavedPairing();
        if (code.isEmpty() && !hasSaved) {
            showToast(uiText(R.string.ui_enter_the_6_digit_code_shown_on_your_computer));
            return;
        }

        if (bridgeService != null) {
            bridgeService.connectManual(host, port, code);
        } else {
            pendingManualHost = host;
            pendingManualPort = port;
            pendingManualCode = code;
            startAndBindBridgeService();
        }
    }

    private BluetoothAdapter resolveBluetoothAdapter() {
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        if (bm != null && bm.getAdapter() != null) {
            return bm.getAdapter();
        }
        return BluetoothAdapter.getDefaultAdapter();
    }

    private void startBluetoothConnectFlow() {
        BluetoothAdapter adapter = resolveBluetoothAdapter();
        if (adapter == null) {
            showToast(uiText(R.string.ui_bluetooth_is_unavailable_on_this_device));
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            pendingBtQrPayload = null;
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT);
            return;
        }
        if (!adapter.isEnabled()) {
            try {
                pendingBtQrPayload = null;
                bluetoothEnableLauncher.launch(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            } catch (Exception ex) {
                showToast(uiText(R.string.ui_turn_on_bluetooth));
            }
            return;
        }
        openBluetoothDevicePicker();
    }

    @SuppressLint("MissingPermission")
    private void startBluetoothQrConnectFlow(PairingPayload payload) {
        if (payload == null) {
            return;
        }
        BluetoothAdapter adapter = resolveBluetoothAdapter();
        if (adapter == null) {
            showToast(uiText(R.string.ui_bluetooth_is_unavailable_on_this_device));
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            pendingBtQrPayload = payload;
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT);
            return;
        }
        if (!adapter.isEnabled()) {
            try {
                pendingBtQrPayload = payload;
                bluetoothEnableLauncher.launch(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            } catch (Exception ex) {
                showToast(uiText(R.string.ui_turn_on_bluetooth));
            }
            return;
        }

        BluetoothDevice target = null;
        String btMac = payload.getBtAddress();
        if (btMac != null && !btMac.isEmpty() && BluetoothAdapter.checkBluetoothAddress(btMac)) {
            try {
                target = adapter.getRemoteDevice(btMac);
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (target == null) {
            try {
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded != null) {
                    for (BluetoothDevice dev : bonded) {
                        if (safeBtName(dev).equalsIgnoreCase(payload.getDeviceName())) {
                            target = dev;
                            break;
                        }
                    }
                }
            } catch (SecurityException ignored) {
            }
        }
        if (target == null) {
            showToast(uiText(R.string.ui_computer_not_paired_scan_and_select_it_from_the_li));
            openBluetoothDevicePicker();
            return;
        }

        boolean bonded = false;
        try {
            bonded = target.getBondState() == BluetoothDevice.BOND_BONDED;
        } catch (SecurityException ignored) {
        }
        if (bonded) {
            connectBluetoothWithTokenQueued(target, payload.getPairingCode(), payload.getToken());
        } else {
            initiateBluetoothBondAndConnect(target, payload.getPairingCode(), payload.getToken());
        }
    }

    @SuppressLint("MissingPermission")
    private void openBluetoothDevicePicker() {
        openBluetoothConnectSheet("", "", false);
    }

    @SuppressLint("MissingPermission")
    private void openBluetoothConnectSheet(String preselectAddress, String noticeBanner, boolean forceFreshCode) {
        BluetoothAdapter adapter = resolveBluetoothAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            showToast(uiText(R.string.ui_bluetooth_is_off));
            return;
        }
        Set<BluetoothDevice> bonded;
        try {
            bonded = adapter.getBondedDevices();
        } catch (SecurityException ex) {
            showToast(uiText(R.string.ui_bluetooth_permission_required_63));
            return;
        }
        final String savedBtAddr = bridgeService != null ? bridgeService.getLastBluetoothAddress() : "";
        final boolean hasSavedToken = bridgeService != null && bridgeService.hasSavedToken();
        final String effectivePreselect = (preselectAddress != null && !preselectAddress.trim().isEmpty())
                ? preselectAddress.trim()
                : savedBtAddr;

        List<BluetoothDevice> list = bonded != null ? new ArrayList<>(bonded) : new ArrayList<>();
        Collections.sort(list, (a, b) -> {
            boolean aPre = !effectivePreselect.isEmpty() && effectivePreselect.equalsIgnoreCase(a.getAddress());
            boolean bPre = !effectivePreselect.isEmpty() && effectivePreselect.equalsIgnoreCase(b.getAddress());
            if (aPre != bPre) {
                return aPre ? -1 : 1;
            }
            boolean aLast = !savedBtAddr.isEmpty() && savedBtAddr.equalsIgnoreCase(a.getAddress());
            boolean bLast = !savedBtAddr.isEmpty() && savedBtAddr.equalsIgnoreCase(b.getAddress());
            if (aLast != bLast) {
                return aLast ? -1 : 1;
            }
            boolean aComp = isBluetoothComputer(a);
            boolean bComp = isBluetoothComputer(b);
            if (aComp != bComp) {
                return aComp ? -1 : 1;
            }
            String an = safeBtName(a);
            String bn = safeBtName(b);
            return an.compareToIgnoreCase(bn);
        });

        DarkDialogs.showBluetoothConnectSheet(
                this,
                list,
                effectivePreselect,
                savedBtAddr,
                hasSavedToken,
                "",
                noticeBanner,
                forceFreshCode,
                (device, pairingCode, useSavedToken) -> {
                    if (device == null) {
                        return;
                    }
                    if (pairingCode != null && !pairingCode.isEmpty() && etPairingCode != null) {
                        etPairingCode.setText(pairingCode);
                    }
                    boolean isBonded = false;
                    try {
                        isBonded = device.getBondState() == BluetoothDevice.BOND_BONDED;
                    } catch (SecurityException ignored) {
                    }
                    if (isBonded) {
                        connectBluetoothWithTokenQueued(device, pairingCode, "", useSavedToken);
                    } else {
                        initiateBluetoothBondAndConnect(device, pairingCode, "", useSavedToken);
                    }
                },
                this::openBluetoothSettings,
                new DarkDialogs.BluetoothScanController() {
                    @Override
                    public void startScan(DarkDialogs.BluetoothDeviceCallback onFound, Runnable onFinished) {
                        startInAppBluetoothScan(onFound, onFinished);
                    }

                    @Override
                    public void stopScan() {
                        stopInAppBluetoothScan();
                    }
                }
        );
    }

    private void startInAppBluetoothScan(
            DarkDialogs.BluetoothDeviceCallback onFound,
            Runnable onFinished
    ) {
        this.activeScanOnFound = onFound;
        this.activeScanOnFinished = onFinished;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_SCAN)
                    != PackageManager.PERMISSION_GRANTED) {
                pendingStartDiscoveryAfterScanPerm = true;
                bluetoothScanPermissionLauncher.launch(Manifest.permission.BLUETOOTH_SCAN);
                return;
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED) {
                pendingStartDiscoveryAfterScanPerm = true;
                bluetoothScanPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
                return;
            }
        }
        startBluetoothDiscoveryInternal();
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private void startBluetoothDiscoveryInternal() {
        BluetoothAdapter adapter = resolveBluetoothAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            stopInAppBluetoothScan();
            return;
        }
        unregisterDiscoveryReceiver();
        btDiscoveryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                    BluetoothDevice dev = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                            ? intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class)
                            : intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (dev == null) {
                        return;
                    }
                    try {
                        if (dev.getType() == BluetoothDevice.DEVICE_TYPE_LE) {
                            return;
                        }
                    } catch (SecurityException ignored) {
                    }
                    if (activeScanOnFound != null) {
                        uiHandler.post(() -> {
                            if (activeScanOnFound != null) {
                                activeScanOnFound.onSelected(dev);
                            }
                        });
                    }
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                    Runnable fin = activeScanOnFinished;
                    unregisterDiscoveryReceiver();
                    activeScanOnFound = null;
                    activeScanOnFinished = null;
                    if (fin != null) {
                        uiHandler.post(fin);
                    }
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        ContextCompat.registerReceiver(this, btDiscoveryReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
        try {
            if (adapter.isDiscovering()) {
                adapter.cancelDiscovery();
            }
            if (!adapter.startDiscovery()) {
                stopInAppBluetoothScan();
                showToast(uiText(R.string.ui_cannot_start_bluetooth_scan));
            }
        } catch (SecurityException ex) {
            stopInAppBluetoothScan();
            showToast(uiText(R.string.ui_bluetooth_scan_permission_required_65));
        }
    }

    @SuppressLint("MissingPermission")
    private void stopInAppBluetoothScan() {
        Runnable fin = activeScanOnFinished;
        activeScanOnFound = null;
        activeScanOnFinished = null;
        unregisterDiscoveryReceiver();
        BluetoothAdapter adapter = resolveBluetoothAdapter();
        if (adapter != null) {
            try {
                if (adapter.isDiscovering()) {
                    adapter.cancelDiscovery();
                }
            } catch (SecurityException ignored) {
            }
        }
        if (fin != null) {
            uiHandler.post(fin);
        }
    }

    private void unregisterDiscoveryReceiver() {
        if (btDiscoveryReceiver != null) {
            try {
                unregisterReceiver(btDiscoveryReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            btDiscoveryReceiver = null;
        }
    }

    private void unregisterBondReceiver() {
        if (btBondReceiver != null) {
            try {
                unregisterReceiver(btBondReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            btBondReceiver = null;
        }
        bondingTargetAddress = "";
    }

    @SuppressLint("MissingPermission")
    private void initiateBluetoothBondAndConnect(final BluetoothDevice device, final String pairingCode, final String token) {
        String digits = pairingCode == null ? "" : pairingCode.replaceAll("[^0-9]", "");
        initiateBluetoothBondAndConnect(device, pairingCode, token, digits.length() < 6);
    }

    @SuppressLint("MissingPermission")
    private void initiateBluetoothBondAndConnect(
            final BluetoothDevice device,
            final String pairingCode,
            final String token,
            final boolean allowSavedToken
    ) {
        if (device == null || device.getAddress() == null) {
            return;
        }
        int currentBondState = BluetoothDevice.BOND_NONE;
        try {
            currentBondState = device.getBondState();
            if (currentBondState == BluetoothDevice.BOND_BONDED) {
                connectBluetoothWithTokenQueued(device, pairingCode, token, allowSavedToken);
                return;
            }
        } catch (SecurityException ignored) {
        }
        BluetoothAdapter adapter = resolveBluetoothAdapter();
        if (adapter != null) {
            try {
                if (adapter.isDiscovering()) {
                    adapter.cancelDiscovery();
                }
            } catch (SecurityException ignored) {
            }
        }
        unregisterBondReceiver();
        bondingTargetAddress = device.getAddress();
        bondingPairingCode = pairingCode == null ? "" : pairingCode;
        bondingToken = token == null ? "" : token;
        bondingAllowSavedToken = allowSavedToken;

        btBondReceiver = new BroadcastReceiver() {
            @Override
            @SuppressWarnings("deprecation")
            public void onReceive(Context context, Intent intent) {
                if (!BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(intent.getAction())) {
                    return;
                }
                BluetoothDevice dev = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ? intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class)
                        : intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (dev == null || dev.getAddress() == null || !dev.getAddress().equalsIgnoreCase(bondingTargetAddress)) {
                    return;
                }
                int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
                int prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR);
                if (state == BluetoothDevice.BOND_BONDED) {
                    final String code = bondingPairingCode;
                    final String tok = bondingToken;
                    final boolean allowSaved = bondingAllowSavedToken;
                    unregisterBondReceiver();
                    showToast(uiText(R.string.ui_paired_connecting));
                    // Yeni bond sonrasi karsi tarafin SDP ve link-key senkronizasyonu icin kisa bekleme.
                    uiHandler.postDelayed(() -> connectBluetoothWithTokenQueued(dev, code, tok, allowSaved), 1000L);
                } else if (state == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING) {
                    unregisterBondReceiver();
                    showToast(uiText(R.string.ui_pairing_canceled));
                }
            }
        };
        IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        ContextCompat.registerReceiver(this, btBondReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
        if (currentBondState == BluetoothDevice.BOND_BONDING) {
            showToast(uiText(R.string.ui_waiting_for_pairing_approval));
            return;
        }
        try {
            if (device.createBond()) {
                showToast(uiText(R.string.ui_waiting_for_pairing_approval));
            } else {
                unregisterBondReceiver();
                showToast(uiText(R.string.ui_could_not_start_pairing_try_bluetooth_settings));
            }
        } catch (SecurityException ex) {
            unregisterBondReceiver();
            showToast(uiText(R.string.ui_bluetooth_pairing_permission_required));
        }
    }

    private void connectBluetoothWithTokenQueued(final BluetoothDevice device, final String pairingCode, final String explicitToken) {
        String digits = pairingCode == null ? "" : pairingCode.replaceAll("[^0-9]", "");
        connectBluetoothWithTokenQueued(device, pairingCode, explicitToken, digits.length() < 6);
    }

    private void connectBluetoothWithTokenQueued(
            final BluetoothDevice device,
            final String pairingCode,
            final String explicitToken,
            final boolean allowSavedToken
    ) {
        if (device == null) {
            return;
        }
        if (bridgeService != null) {
            bridgeService.connectBluetoothWithToken(device, pairingCode, explicitToken, allowSavedToken);
        } else {
            pendingBtDevice = device;
            pendingBtCode = pairingCode == null ? "" : pairingCode;
            pendingBtToken = explicitToken == null ? "" : explicitToken;
            pendingBtAllowSavedToken = allowSavedToken;
            startAndBindBridgeService();
        }
    }

    @SuppressLint("MissingPermission")
    private static boolean isBluetoothComputer(BluetoothDevice dev) {
        try {
            BluetoothClass bc = dev.getBluetoothClass();
            return bc != null && bc.getMajorDeviceClass() == BluetoothClass.Device.Major.COMPUTER;
        } catch (SecurityException ex) {
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    private static String safeBtName(BluetoothDevice dev) {
        try {
            String n = dev.getName();
            if (n != null && !n.trim().isEmpty()) {
                return n.trim();
            }
        } catch (SecurityException ignored) {
        }
        return dev.getAddress() != null ? dev.getAddress() : "";
    }

    private void openBluetoothSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } catch (Exception ex) {
            showToast(uiText(R.string.ui_cannot_open_bluetooth_settings));
        }
    }

    private void sendCurrentAndroidClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            showToast(uiText(R.string.ui_phone_clipboard_is_empty));
            return;
        }
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            showToast(uiText(R.string.ui_no_text_on_phone_clipboard));
            return;
        }
        CharSequence seq = clip.getItemAt(0).coerceToText(this);
        String text = seq == null ? "" : seq.toString().trim();
        if (text.isEmpty()) {
            showToast(uiText(R.string.ui_phone_clipboard_is_empty_2));
            return;
        }
        sendTextToDesktop(text);
    }

    private void sendTextToDesktop(String text) {
        if (bridgeService == null || !bridgeService.isConnected()) {
            showToast(uiText(R.string.ui_connect_to_a_computer_first));
            return;
        }
        bridgeService.sendClipboardText(text);
        showToast(uiText(R.string.ui_sent_to_desktop));
    }

    private void handleShareIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) {
            return;
        }
        Uri streamUri = getSharedStreamUri(intent);
        if (streamUri != null) {
            if (!BridgeService.isAllowedShareUri(streamUri)) {
                showToast(uiText(R.string.ui_this_file_source_is_blocked_for_security));
                return;
            }
            if (bridgeService != null) {
                sendOrStageSharedFile(streamUri);
            } else {
                pendingShareFileUri = streamUri;
            }
            return;
        }
        if ("text/plain".equals(intent.getType())) {
            String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
            if (sharedText != null && !sharedText.trim().isEmpty()) {
                String clean = sharedText.trim();
                if (bridgeService != null) {
                    sendOrStageSharedText(clean);
                } else {
                    pendingShareText = clean;
                }
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static Uri getSharedStreamUri(Intent intent) {
        Uri uri;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            uri = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
        } else {
            uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
        }
        if (uri == null && intent.getClipData() != null && intent.getClipData().getItemCount() > 0) {
            uri = intent.getClipData().getItemAt(0).getUri();
        }
        return uri;
    }

    private void sendOrStageSharedFile(Uri uri) {
        if (uri == null) {
            return;
        }
        if (!BridgeService.isAllowedShareUri(uri)) {
            showToast(uiText(R.string.ui_this_file_source_is_blocked_for_security));
            return;
        }
        if (bridgeService != null && bridgeService.isConnected()) {
            switchPage(PAGE_FILES);
            bridgeService.sendFileToDesktop(uri);
        } else {
            pendingShareFileUri = uri;
            switchPage(PAGE_FILES);
            if (bridgeService != null && !bridgeService.isConnectingOrConnected()) {
                showToast(uiText(R.string.ui_file_ready_it_will_be_sent_when_connected));
            }
        }
    }

    private void sendOrStageSharedText(String text) {
        if (bridgeService != null && bridgeService.isConnected()) {
            sendTextToDesktop(text);
        } else {
            switchPage(PAGE_CLIPBOARD);
            etMessage.setText(text);
            showToast(uiText(R.string.ui_text_ready_send_it_once_connected));
        }
    }

    private void applyPendingClipboardIfFocused() {
        if (bridgeService == null) {
            return;
        }
        String pending = bridgeService.consumePendingClipboardText();
        if (pending != null) {
            copyToAndroidClipboard(pending, false);
        }
    }

    private void copyToAndroidClipboard(String text, boolean showFeedback) {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("AgaBridge", text));
            if (showFeedback) {
                showToast(uiText(R.string.ui_copied_to_phone_clipboard));
            }
        }
    }

    @Override
    public void onStateChanged() {
        if (bridgeService == null) {
            return;
        }
        if (bridgeService.isConnected()) {
            String connectedText = uiText(R.string.ui_connected) + bridgeService.getConnectedPeerName();
            tvStatusPill.setText(bridgeService.isBluetoothConnection() ? "● Bluetooth" : "● Wi-Fi");
            tvStatusPill.setBackgroundResource(R.drawable.bg_pill_connected);
            tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.status_green));
            tvDrawerStatus.setText(connectedText);
            tvDrawerStatus.setTextColor(ContextCompat.getColor(this, R.color.status_green));
            tvConnectionSub.setText(bridgeService.getStatusSubtitle());
            btnDisconnect.setVisibility(View.VISIBLE);
            btnDrawerDisconnect.setVisibility(View.VISIBLE);
            btnReconnect.setVisibility(View.GONE);
            if (btnCancelConnect != null) {
                btnCancelConnect.setVisibility(View.GONE);
            }
            if (pendingShareFileUri != null) {
                Uri fileUri = pendingShareFileUri;
                pendingShareFileUri = null;
                bridgeService.sendFileToDesktop(fileUri);
            }
        } else if (bridgeService.isConnectingOrConnected()) {
            tvStatusPill.setText(uiText(R.string.ui_connecting));
            tvStatusPill.setBackgroundResource(R.drawable.bg_pill_waiting);
            tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            tvDrawerStatus.setText(uiText(R.string.ui_connecting));
            tvDrawerStatus.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            tvConnectionSub.setText(bridgeService.getStatusSubtitle());
            btnDisconnect.setVisibility(View.GONE);
            btnDrawerDisconnect.setVisibility(View.GONE);
            btnReconnect.setVisibility(View.GONE);
            if (btnCancelConnect != null) {
                btnCancelConnect.setVisibility(View.VISIBLE);
            }
        } else {
            tvStatusPill.setText(uiText(R.string.ui_disconnected));
            tvStatusPill.setBackgroundResource(R.drawable.bg_pill_waiting);
            tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            tvDrawerStatus.setText(uiText(R.string.ui_disconnected));
            tvDrawerStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            tvConnectionSub.setText(bridgeService.getStatusSubtitle());
            btnDisconnect.setVisibility(View.GONE);
            btnDrawerDisconnect.setVisibility(View.GONE);
            btnReconnect.setVisibility(bridgeService.hasSavedPairing() ? View.VISIBLE : View.GONE);
            if (btnCancelConnect != null) {
                btnCancelConnect.setVisibility(View.GONE);
            }
        }

        updateRemoteMouseUiState();
        updateGamepadAndLatencyUiState();
        refreshNotificationAccessStatus();
        onScreenMirrorStateChanged();
        boolean connected = bridgeService.isConnected();
        karoPair.setVisibility(connected ? View.GONE : View.VISIBLE);
        findViewById(R.id.cardHomeDesktopNotifs).setVisibility(connected ? View.VISIBLE : View.GONE);
        setPairingExpanded(!connected && (pairingExpanded || isPairingInProgress()));
        onMediaStateChanged();
        onHistoryChanged();
    }

    private void handleScreenMirrorIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(BridgeService.EXTRA_START_SCREEN_MIRROR, false)) {
            return;
        }
        intent.removeExtra(BridgeService.EXTRA_START_SCREEN_MIRROR);
        int maxSize = intent.getIntExtra(BridgeService.EXTRA_MIRROR_MAX_SIZE, 960);
        int bitrate = intent.getIntExtra(BridgeService.EXTRA_MIRROR_BITRATE, 3000);
        int fps = intent.getIntExtra(BridgeService.EXTRA_MIRROR_FPS, 30);
        if (bridgeService != null) {
            requestScreenMirrorConsent(maxSize, bitrate, fps);
        } else {
            pendingMirrorStartParams = new int[]{maxSize, bitrate, fps};
        }
    }

    private void toggleScreenMirrorFromPhone() {
        if (bridgeService == null || !bridgeService.isConnected()) {
            showToast(uiText(R.string.ui_connect_to_a_computer_first));
            return;
        }
        if (bridgeService.isBluetoothConnection()) {
            showToast(uiText(R.string.ui_mirroring_requires_wi_fi));
            return;
        }
        if (bridgeService.isScreenMirrorActive()) {
            bridgeService.stopScreenMirror();
            return;
        }
        if (bridgeService.isScreenMirrorPending()) {
            bridgeService.cancelScreenMirrorPending();
            return;
        }
        requestScreenMirrorConsent(960, 3000, 30);
    }

    private void requestScreenMirrorConsent(int maxSize, int bitrateKbps, int fps) {
        if (mirrorConsentInFlight) {
            return;
        }
        MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (mpm == null) {
            showToast(uiText(R.string.ui_screen_mirroring_unavailable_on_this_device));
            if (bridgeService != null) {
                bridgeService.cancelScreenMirrorPending();
            }
            return;
        }
        reqMirrorMaxSize = maxSize;
        reqMirrorBitrate = bitrateKbps;
        reqMirrorFps = fps;
        mirrorConsentInFlight = true;
        try {
            mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent());
        } catch (Exception ex) {
            mirrorConsentInFlight = false;
            showToast(uiText(R.string.ui_cannot_open_screen_sharing_prompt));
            if (bridgeService != null) {
                bridgeService.cancelScreenMirrorPending();
            }
        }
    }

    @Override
    public void onScreenMirrorStartRequested(int maxSize, int bitrateKbps, int fps) {
        requestScreenMirrorConsent(maxSize, bitrateKbps, fps);
    }

    @Override
    public void onScreenMirrorStateChanged() {
        if (tvScreenMirrorStatus == null || btnToggleScreenMirror == null) {
            return;
        }
        boolean connected = bridgeService != null && bridgeService.isConnected();
        boolean isBt = bridgeService != null && bridgeService.isBluetoothConnection();
        boolean streaming = bridgeService != null && bridgeService.isScreenMirrorActive();
        boolean pending = bridgeService != null && bridgeService.isScreenMirrorPending();

        if (streaming) {
            tvScreenMirrorStatus.setText(uiText(R.string.ui_active_encrypted_h_264_stream));
            tvScreenMirrorStatus.setTextColor(ContextCompat.getColor(this, R.color.status_green));
            btnToggleScreenMirror.setText(uiText(R.string.ui_stop_mirroring));
            btnToggleScreenMirror.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.status_red));
        } else if (pending) {
            tvScreenMirrorStatus.setText(uiText(R.string.ui_waiting_for_screen_sharing_permission));
            tvScreenMirrorStatus.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            btnToggleScreenMirror.setText(uiText(R.string.ui_cancel));
            btnToggleScreenMirror.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.bg_input));
        } else if (!connected) {
            tvScreenMirrorStatus.setText(uiText(R.string.ui_waiting_for_desktop));
            tvScreenMirrorStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            btnToggleScreenMirror.setText(uiText(R.string.ui_start_mirroring));
            btnToggleScreenMirror.setBackgroundTintList(android.content.res.ColorStateList.valueOf(KaroTheme.accent(this)));
        } else if (isBt) {
            tvScreenMirrorStatus.setText(uiText(R.string.ui_bluetooth_connected_wi_fi_required));
            tvScreenMirrorStatus.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            btnToggleScreenMirror.setText(uiText(R.string.ui_start_mirroring));
            btnToggleScreenMirror.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.bg_input));
        } else {
            tvScreenMirrorStatus.setText(uiText(R.string.ui_ready_h_264_aes_256_encrypted));
            tvScreenMirrorStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
            btnToggleScreenMirror.setText(uiText(R.string.ui_start_mirroring));
            btnToggleScreenMirror.setBackgroundTintList(android.content.res.ColorStateList.valueOf(KaroTheme.accent(this)));
        }

        btnToggleScreenMirror.setTextColor(getColor(!streaming && (pending || (connected && isBt))
                ? R.color.text_primary : R.color.karo_ink));
        if (tvScreenMirrorMeta != null) {
            int aw = com.agamen.agabridge.service.ScreenMirrorService.getActiveWidth();
            int ah = com.agamen.agabridge.service.ScreenMirrorService.getActiveHeight();
            if (streaming && aw > 0 && ah > 0) {
                tvScreenMirrorMeta.setText(String.format(Locale.US,
                        uiText(R.string.ui_resolution_dx_d_end_to_end_aes_256_gcm_encryption), aw, ah));
            } else {
                tvScreenMirrorMeta.setText(
                        uiText(R.string.ui_wi_fi_only_video_uses_hardware_h_264_encoding_and));
            }
        }

        boolean pluginInstalled = PluginBridgeClient.isPackageInstalled(this);
        boolean touchEnabled = bridgeService != null && bridgeService.isTouchAccessibilityEnabled();
        if (tvTouchAccessStatus != null) {
            if (!pluginInstalled) {
                tvTouchAccessStatus.setText(uiText(R.string.ui_install_agabridge_plugin_apk_for_remote_touch_you));
            } else if (touchEnabled) {
                tvTouchAccessStatus.setText(uiText(R.string.ui_plugin_active_touch_scrolling_and_back_navigation));
            } else {
                tvTouchAccessStatus.setText(uiText(R.string.ui_plugin_installed_enable_touch_control_in_the_plugi));
            }
            tvTouchAccessStatus.setTextColor(ContextCompat.getColor(
                    this,
                    touchEnabled ? R.color.status_green : R.color.text_secondary
            ));
        }
        if (btnTouchAccessSettings != null) {
            btnTouchAccessSettings.setText(!pluginInstalled ? uiText(R.string.ui_plugin_missing) : (touchEnabled ? uiText(R.string.ui_settings) : uiText(R.string.ui_open_plugin)));
        }
    }

    private boolean isPairingInProgress() {
        return bridgeService != null && !bridgeService.isConnected() && bridgeService.isConnectingOrConnected();
    }

    private void setPairingExpanded(boolean expanded) {
        boolean connecting = isPairingInProgress();
        pairingExpanded = expanded || connecting;
        btnPairOptions.setText(connecting ? uiText(R.string.ui_connecting_97) :
                pairingExpanded ? uiText(R.string.ui_hide_options) : uiText(R.string.ui_bluetooth_and_code));
        btnPairOptions.setEnabled(!connecting);
        findViewById(R.id.btnScanQr).setEnabled(!connecting);
        animateConnectionPanel(!pairingExpanded);
        if (pairingExpanded && activePage == PAGE_CONNECTION) {
            pageConnection.post(() -> ((android.widget.ScrollView) pageConnection).smoothScrollTo(0, 0));
        }
    }

    private void animateConnectionPanel(boolean hide) {
        if (cardConnectionPanel == null) {
            return;
        }
        if (lastConnectionPanelHidden != null && lastConnectionPanelHidden == hide) {
            return;
        }
        boolean isFirst = (lastConnectionPanelHidden == null);
        lastConnectionPanelHidden = hide;

        cardConnectionPanel.animate().cancel();
        if (isFirst) {
            cardConnectionPanel.setVisibility(hide ? View.GONE : View.VISIBLE);
            cardConnectionPanel.setAlpha(hide ? 0f : 1f);
            cardConnectionPanel.setScaleY(1f);
            return;
        }
        if (hide) {
            cardConnectionPanel.animate()
                    .alpha(0f)
                    .scaleY(0.95f)
                    .setDuration(300L)
                    .withEndAction(() -> {
                        if (Boolean.TRUE.equals(lastConnectionPanelHidden)) {
                            cardConnectionPanel.setVisibility(View.GONE);
                        }
                    })
                    .start();
        } else {
            cardConnectionPanel.setVisibility(View.VISIBLE);
            cardConnectionPanel.setAlpha(0f);
            cardConnectionPanel.setScaleY(0.95f);
            cardConnectionPanel.animate()
                    .alpha(1f)
                    .scaleY(1f)
                    .setDuration(300L)
                    .start();
        }
    }

    @Override
    public void onMediaStateChanged() {
        if (cardHomeMedia == null || bridgeService == null) {
            return;
        }
        uiHandler.removeCallbacks(mediaUiTickRunnable);
        boolean hasTrack = bridgeService.isConnected() && bridgeService.isMediaActive();
        ImageView quickArt = findViewById(R.id.quickMediaArt);
        TextView quickTitle = findViewById(R.id.quickMediaTitle);
        Bitmap artwork = hasTrack ? bridgeService.getMediaArtwork() : null;
        quickArt.setImageBitmap(artwork);
        quickArt.setVisibility(artwork == null ? View.GONE : View.VISIBLE);
        MediaWaveView wave = findViewById(R.id.quickWave);
        wave.setVisibility(artwork == null ? View.VISIBLE : View.GONE);
        wave.setPlaying(hasTrack && bridgeService.isMediaPlaying());
        quickTitle.setText(hasTrack && !bridgeService.getMediaTitle().isEmpty()
                ? bridgeService.getMediaTitle() : uiText(R.string.ui_media));
        if (!bridgeService.isConnected()) {
            if (cardHomeConnectedBar != null) {
                cardHomeConnectedBar.setVisibility(View.GONE);
            }
            btnHomeQuickScreen.setAlpha(1f);
            if (cardHomeLastClip != null) {
                cardHomeLastClip.setVisibility(View.GONE);
            }
            cardHomeMedia.setVisibility(View.GONE);
            return;
        }
        if (cardHomeConnectedBar != null) {
            cardHomeConnectedBar.setVisibility(View.VISIBLE);
            if (tvHomeConnectedName != null) {
                String peer = bridgeService.getConnectedPeerName();
                tvHomeConnectedName.setText(peer == null || peer.isEmpty() ? uiText(R.string.ui_desktop) : peer);
            }
            if (tvHomeConnectedSub != null) {
                tvHomeConnectedSub.setText(bridgeService.isBluetoothConnection()
                        ? uiText(R.string.ui_aes_256_encrypted_bluetooth)
                        : uiText(R.string.ui_aes_256_encrypted_wi_fi));
            }
        }
        if (btnHomeQuickScreen != null) {
            btnHomeQuickScreen.setAlpha(bridgeService.isBluetoothConnection() ? 0.55f : 1.0f);
        }
        if (cardHomeLastClip != null) {
            cardHomeLastClip.setVisibility(View.VISIBLE);
        }
        cardHomeMedia.setVisibility(View.VISIBLE);
        boolean active = bridgeService.isMediaActive();
        if (!active) {
            tvMediaPlayer.setText(uiText(R.string.ui_desktop_media));
            tvMediaStatus.setText(uiText(R.string.ui_idle));
            tvMediaStatus.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvMediaTitle.setText(uiText(R.string.ui_nothing_playing));
            tvMediaArtist.setVisibility(View.GONE);
            if (mediaSeekSection != null) {
                mediaSeekSection.setVisibility(View.GONE);
            }
            mediaControlsRow.setVisibility(View.GONE);
            if (ivMediaArt != null && ivMediaArtPlaceholder != null) {
                ivMediaArt.setVisibility(View.GONE);
                ivMediaArtPlaceholder.setVisibility(View.VISIBLE);
            }
            return;
        }

        Bitmap art = bridgeService.getMediaArtwork();
        if (ivMediaArt != null && ivMediaArtPlaceholder != null) {
            if (art != null) {
                ivMediaArt.setImageBitmap(art);
                ivMediaArt.setVisibility(View.VISIBLE);
                ivMediaArtPlaceholder.setVisibility(View.GONE);
            } else {
                ivMediaArt.setVisibility(View.GONE);
                ivMediaArtPlaceholder.setVisibility(View.VISIBLE);
            }
        }

        String player = bridgeService.getMediaPlayer();
        boolean playing = bridgeService.isMediaPlaying();
        tvMediaPlayer.setText(player.isEmpty() ? uiText(R.string.ui_desktop_media) : player);
        tvMediaStatus.setText(playing ? uiText(R.string.ui_playing) : uiText(R.string.ui_paused));
        tvMediaStatus.setTextColor(ContextCompat.getColor(this, playing ? R.color.status_green : R.color.status_amber));

        String title = bridgeService.getMediaTitle();
        tvMediaTitle.setText(title.isEmpty() ? uiText(R.string.ui_playing_media) : title);

        String artist = bridgeService.getMediaArtist();
        String album = bridgeService.getMediaAlbum();
        StringBuilder sub = new StringBuilder();
        if (!artist.isEmpty()) {
            sub.append(artist);
        }
        if (!album.isEmpty() && !album.equalsIgnoreCase(title)) {
            if (sub.length() > 0) {
                sub.append(" · ");
            }
            sub.append(album);
        }
        if (sub.length() == 0) {
            tvMediaArtist.setVisibility(View.GONE);
        } else {
            tvMediaArtist.setVisibility(View.VISIBLE);
            tvMediaArtist.setText(sub.toString());
        }

        mediaControlsRow.setVisibility(View.VISIBLE);
        if (btnMediaPlayPause != null) {
            btnMediaPlayPause.setImageResource(playing ? R.drawable.ic_media_pause : R.drawable.ic_media_play);
        }

        long durMs = bridgeService.getMediaDurationMs();
        if (mediaSeekSection != null) {
            if (durMs > 0L) {
                mediaSeekSection.setVisibility(View.VISIBLE);
                updateMediaSeekUi(bridgeService.getEstimatedMediaPositionMs(), durMs);
                if (playing) {
                    uiHandler.postDelayed(mediaUiTickRunnable, 1000L);
                }
            } else {
                mediaSeekSection.setVisibility(View.GONE);
            }
        }
    }

    private void updateMediaSeekUi(long posMs, long durMs) {
        if (durMs <= 0L) {
            return;
        }
        long clamped = Math.max(0L, Math.min(durMs, posMs));
        if (seekMediaProgress != null) {
            int p = (int) ((clamped * 1000L) / durMs);
            seekMediaProgress.setProgress(p);
        }
        if (tvMediaPos != null) {
            tvMediaPos.setText(formatMediaDuration(clamped));
        }
        if (tvMediaDur != null) {
            tvMediaDur.setText(formatMediaDuration(durMs));
        }
    }

    private static String formatMediaDuration(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format(Locale.US, "%d:%02d", min, sec);
    }

    private void updateGamepadAndLatencyUiState() {
        if (bridgeService != null) {
            updatingSettingsUi = true;
            if (switchShowLatency != null) {
                switchShowLatency.setChecked(bridgeService.isShowLatency());
            }
            if (switchShowDesktopNotifAlerts != null) {
                switchShowDesktopNotifAlerts.setChecked(bridgeService.isShowDesktopNotificationAlerts());
            }
            if (switchForwardPhoneNotifs != null) {
                switchForwardPhoneNotifs.setChecked(bridgeService.isForwardPhoneNotifications());
            }
            updatingSettingsUi = false;
        }
        if (bridgeService == null || !bridgeService.isConnected()) {
            gamepadView.setInteractive(false);
            tvGamepadStateInfo.setText(uiText(R.string.ui_disconnected));
            tvGamepadStateInfo.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            tvHeaderLatency.setVisibility(View.GONE);
            tvGamepadLatency.setText("Ping: --");
            tvGamepadLatency.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            return;
        }

        if (bridgeService.isRemoteGamepadEnabled()) {
            gamepadView.setInteractive(true);
            tvGamepadStateInfo.setText(uiText(R.string.ui_gamepad_active));
            tvGamepadStateInfo.setTextColor(ContextCompat.getColor(this, R.color.status_green));
        } else {
            gamepadView.setInteractive(false);
            tvGamepadStateInfo.setText(uiText(R.string.ui_waiting_for_permission));
            tvGamepadStateInfo.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
        }

        if (!bridgeService.isShowLatency()) {
            tvHeaderLatency.setVisibility(View.GONE);
            tvGamepadLatency.setText(uiText(R.string.ui_latency_off));
            tvGamepadLatency.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
        } else {
            double ms = bridgeService.getLastLatencyMs();
            String label = ms < 0 ? "-- ms" : String.format(Locale.US, "%.1f ms", ms);
            int colorRes = ms < 0
                    ? R.color.text_secondary
                    : (ms <= 15.0 ? R.color.status_green : (ms <= 45.0 ? R.color.status_amber : R.color.status_red));
            int color = ContextCompat.getColor(this, colorRes);
            tvHeaderLatency.setVisibility(View.VISIBLE);
            tvHeaderLatency.setText(label);
            tvHeaderLatency.setTextColor(color);
            tvGamepadLatency.setText(label);
            tvGamepadLatency.setTextColor(color);
        }
    }

    private void updateRemoteMouseUiState() {
        if (bridgeService == null || !bridgeService.isConnected()) {
            touchpadView.setInteractive(false);
            tvMouseStateInfo.setText(uiText(R.string.ui_connect_to_a_computer_first_113));
            tvMouseStateInfo.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            btnMouseLeft.setAlpha(0.55f);
            btnMouseRight.setAlpha(0.55f);
            btnKeyboardContainer.setAlpha(0.55f);
            hideRemoteKeyboard();
        } else if (bridgeService.isRemoteMouseEnabled()) {
            touchpadView.setInteractive(true);
            tvMouseStateInfo.setText(uiText(R.string.ui_remote_mouse_active));
            tvMouseStateInfo.setTextColor(ContextCompat.getColor(this, R.color.status_green));
            btnMouseLeft.setAlpha(1.0f);
            btnMouseRight.setAlpha(1.0f);
            btnKeyboardContainer.setAlpha(1.0f);
        } else {
            touchpadView.setInteractive(false);
            tvMouseStateInfo.setText(uiText(R.string.ui_waiting_for_desktop_permission));
            tvMouseStateInfo.setTextColor(ContextCompat.getColor(this, R.color.status_amber));
            btnMouseLeft.setAlpha(0.55f);
            btnMouseRight.setAlpha(0.55f);
            btnKeyboardContainer.setAlpha(0.55f);
            hideRemoteKeyboard();
        }
    }

    @Override
    public void onHistoryChanged() {
        if (bridgeService == null) {
            return;
        }
        List<ClipboardEntry> items = bridgeService.getHistorySnapshot();
        updateHomeLastClipCard(items);
        historyContainer.removeAllViews();
        if (items.isEmpty()) {
            tvEmptyHistory.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyHistory.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (final ClipboardEntry entry : items) {
            View itemView = inflater.inflate(R.layout.item_clipboard, historyContainer, false);
            TextView tvSource = itemView.findViewById(R.id.tvItemSource);
            TextView tvTime = itemView.findViewById(R.id.tvItemTime);
            TextView tvCopy = itemView.findViewById(R.id.tvItemCopy);
            TextView tvContent = itemView.findViewById(R.id.tvItemContent);

            if (entry.isFromDesktop()) {
                tvSource.setText(uiText(R.string.ui_desktop));
                tvSource.setBackgroundResource(R.drawable.bg_badge_desktop);
                tvSource.setTextColor(ContextCompat.getColor(this, R.color.badge_desktop_fg));
            } else {
                tvSource.setText(uiText(R.string.ui_phone));
                tvSource.setBackgroundResource(R.drawable.bg_badge_phone);
                tvSource.setTextColor(ContextCompat.getColor(this, R.color.badge_phone_fg));
            }

            tvTime.setText(entry.getTimeText());
            tvContent.setText(entry.getContent());
            tvCopy.setOnClickListener(v -> copyToAndroidClipboard(entry.getContent(), true));

            historyContainer.addView(itemView);
        }
    }

    @Override
    public void onNotificationsChanged() {
        if (bridgeService == null || notificationsListContainer == null) {
            return;
        }
        List<NotificationEntry> items = bridgeService.getNotificationHistory();
        renderHomeDesktopNotifications(items);
        android.content.SharedPreferences prefs = getSharedPreferences("karo", MODE_PRIVATE);
        NotificationBadge badge = new NotificationBadge(items, prefs.getLong("notificationsRead", 0L));
        int unseen = badge.count;
        if (activePage == PAGE_NOTIFICATIONS && unseen > 0) {
            prefs.edit().putLong("notificationsRead", badge.latest).apply();
            unseen = 0;
        }
        ((TextView)findViewById(R.id.quickNotifTitle)).setText(
                unseen == 0 ? uiText(R.string.ui_notifications) : uiText(R.string.ui_notifications_117) + unseen);
        if (tvNotificationsCount != null) {
            tvNotificationsCount.setText(uiText(R.string.ui_notification_history) + items.size() + ")");
        }
        notificationsListContainer.removeAllViews();
        if (items.isEmpty()) {
            if (tvEmptyNotifications != null) {
                tvEmptyNotifications.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (tvEmptyNotifications != null) {
            tvEmptyNotifications.setVisibility(View.GONE);
        }

        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            final NotificationEntry entry = items.get(i);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            cardLp.bottomMargin = dp(8);
            card.setLayoutParams(cardLp);

            LinearLayout topRow = new LinearLayout(this);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

            TextView tvMeta = new TextView(this);
            String sourceLabel = NotificationEntry.SOURCE_DESKTOP.equals(entry.getSource())
                    ? uiText(R.string.ui_desktop) : NotificationEntry.SOURCE_PHONE.equals(entry.getSource())
                    ? uiText(R.string.ui_phone) : entry.getSource();
            String appTag = entry.getApp().isEmpty() ? sourceLabel : entry.getApp();
            tvMeta.setText(sourceLabel + " · " + appTag + " · " + entry.getFormattedTime());
            tvMeta.setTextSize(11f);
            boolean isCall = "CALL_RINGING".equals(entry.getKind()) || "CALL_MISSED".equals(entry.getKind());
            int metaColor = isCall
                    ? ContextCompat.getColor(this, R.color.status_green)
                    : (NotificationEntry.SOURCE_DESKTOP.equals(entry.getSource())
                    ? KaroTheme.accent(this)
                    : ContextCompat.getColor(this, R.color.text_secondary));
            tvMeta.setTextColor(metaColor);
            LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
            );
            tvMeta.setLayoutParams(metaLp);

            TextView tvDelete = new TextView(this);
            tvDelete.setText(uiText(R.string.ui_delete));
            tvDelete.setTextSize(12f);
            tvDelete.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            tvDelete.setPadding(dp(8), dp(2), dp(2), dp(2));
            tvDelete.setOnClickListener(v -> {
                if (bridgeService != null) {
                    bridgeService.deleteNotificationAt(index);
                }
            });

            topRow.addView(tvMeta);
            topRow.addView(tvDelete);
            card.addView(topRow);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(entry.getTitle());
            tvTitle.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            tvTitle.setTextSize(14f);
            tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            titleLp.topMargin = dp(3);
            tvTitle.setLayoutParams(titleLp);
            card.addView(tvTitle);

            if (!entry.getBody().isEmpty() && !entry.getBody().equals(entry.getTitle())) {
                TextView tvBody = new TextView(this);
                tvBody.setText(entry.getBody());
                tvBody.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
                tvBody.setTextSize(13f);
                LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                bodyLp.topMargin = dp(2);
                tvBody.setLayoutParams(bodyLp);
                card.addView(tvBody);
            }

            card.setFocusable(true);
            card.setOnClickListener(v -> showNotificationDetails(entry));

            notificationsListContainer.addView(card);
        }
    }

    private void showNotificationDetails(NotificationEntry entry) {
        DarkDialogs.showNotificationDetails(this, entry, () -> {
            String text = entry.getCopyableText();
            if (!text.isEmpty()) copyToAndroidClipboard(text, true);
        });
    }

    private void renderHomeDesktopNotifications(List<NotificationEntry> allItems) {
        if (homeDesktopNotifsContainer == null || tvHomeEmptyNotifs == null) {
            return;
        }
        homeDesktopNotifsContainer.removeAllViews();
        int shown = 0;
        for (NotificationEntry entry : allItems) {
            if (!NotificationEntry.SOURCE_DESKTOP.equals(entry.getSource())) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setBackgroundResource(R.drawable.bg_input);
            row.setPadding(dp(10), dp(10), dp(12), dp(10));
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);

            View stripe = new View(this);
            stripe.setBackgroundColor(KaroTheme.accent(this));
            LinearLayout.LayoutParams stripeLp = new LinearLayout.LayoutParams(dp(3), dp(36));
            stripeLp.setMarginEnd(dp(10));
            stripe.setLayoutParams(stripeLp);
            row.addView(stripe);

            LinearLayout contentCol = new LinearLayout(this);
            contentCol.setOrientation(LinearLayout.VERTICAL);
            contentCol.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView meta = new TextView(this);
            String appTag = entry.getApp().isEmpty() ? uiText(R.string.ui_desktop) : entry.getApp();
            meta.setText(appTag + " · " + entry.getFormattedTime());
            meta.setTextColor(KaroTheme.accent(this));
            meta.setTextSize(11f);
            contentCol.addView(meta);

            TextView title = new TextView(this);
            title.setText(entry.getTitle());
            title.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
            title.setTextSize(13f);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            contentCol.addView(title);

            if (!entry.getBody().isEmpty() && !entry.getBody().equals(entry.getTitle())) {
                TextView body = new TextView(this);
                body.setText(entry.getBody());
                body.setTextColor(ContextCompat.getColor(this, R.color.text_secondary));
                body.setTextSize(12f);
                body.setMaxLines(2);
                body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                contentCol.addView(body);
            }
            row.addView(contentCol);

            row.setFocusable(true);
            row.setOnClickListener(v -> showNotificationDetails(entry));

            homeDesktopNotifsContainer.addView(row);
            shown++;
            if (shown >= 4) {
                break;
            }
        }
        tvHomeEmptyNotifs.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onFilesChanged() {
        if (bridgeService == null) {
            return;
        }
        List<ReceivedFileEntry> files = bridgeService.getReceivedFilesSnapshot();
        filesContainer.removeAllViews();
        if (files.isEmpty()) {
            tvEmptyFiles.setVisibility(View.VISIBLE);
            return;
        }
        tvEmptyFiles.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (final ReceivedFileEntry entry : files) {
            View row = inflater.inflate(R.layout.item_file, filesContainer, false);
            TextView tvName = row.findViewById(R.id.tvFileName);
            TextView tvMeta = row.findViewById(R.id.tvFileMeta);
            TextView tvDownload = row.findViewById(R.id.tvFileDownload);

            tvName.setText(entry.getFileName());
            tvMeta.setText(entry.getFormattedSize() + " • " + entry.getTimeText());
            if (entry.isDownloaded()) {
                tvDownload.setText(uiText(R.string.ui_downloaded));
                tvDownload.setTextColor(ContextCompat.getColor(this, R.color.status_green));
            } else {
                tvDownload.setText(uiText(R.string.ui_download));
                tvDownload.setTextColor(KaroTheme.accent(this));
            }
            tvDownload.setOnClickListener(v -> {
                if (bridgeService != null) {
                    bridgeService.saveToDownloads(entry);
                }
            });

            filesContainer.addView(row);
        }
    }

    @Override
    public void onFileProgress(String fileName, int percent) {
        incomingPercent = fileName == null || fileName.isEmpty() ? -1 : percent;
        refreshQuickFile();
        if (percent < 0 || fileName == null || fileName.isEmpty()) {
            tvFileProgress.setVisibility(View.GONE);
        } else {
            tvFileProgress.setVisibility(View.VISIBLE);
            tvFileProgress.setText(uiText(R.string.ui_receiving_121) + fileName + " (%" + percent + ")");
        }
    }

    @Override
    public void onFileSendProgress(String fileName, int percent) {
        outgoingPercent = fileName == null || fileName.isEmpty() ? -1 : percent;
        refreshQuickFile();
        if (percent < 0 || fileName == null || fileName.isEmpty()) {
            tvFileSendProgress.setVisibility(View.GONE);
        } else {
            tvFileSendProgress.setVisibility(View.VISIBLE);
            tvFileSendProgress.setText(uiText(R.string.ui_sending_122) + fileName + " (%" + percent + ")");
        }
    }

    @Override
    public void onClipboardCopiedFromDesktop(String text) {
        copyToAndroidClipboard(text, false);
    }

    @Override
    public void onToastMessage(String message) {
        showToast(message);
    }

    @Override
    public void onBluetoothAuthRejected(String btAddress, String btName, String reason) {
        String cleanReason = (reason == null || reason.trim().isEmpty())
                ? uiText(R.string.ui_pairing_code_or_session_rejected)
                : reason.trim();
        showToast(cleanReason);
        String targetLabel = (btName == null || btName.trim().isEmpty()) ? uiText(R.string.ui_desktop) : btName.trim();
        String banner = cleanReason + " " + targetLabel + uiText(R.string.ui_enter_the_current_6_digit_code_shown_here);
        openBluetoothConnectSheet(btAddress == null ? "" : btAddress, banner, true);
    }

    private void updateHomeLastClipCard(List<ClipboardEntry> items) {
        if (cardHomeLastClip == null || tvHomeLastClipText == null || btnHomeCopyLastClip == null) {
            return;
        }
        boolean connected = bridgeService != null && bridgeService.isConnected();
        cardHomeLastClip.setVisibility(connected ? View.VISIBLE : View.GONE);
        if (items == null || items.isEmpty()) {
            tvHomeLastClipText.setText(uiText(R.string.ui_no_synced_clipboard_items_yet));
            tvHomeLastClipText.setTextColor(ContextCompat.getColor(this, R.color.text_muted));
            btnHomeCopyLastClip.setVisibility(View.GONE);
            btnHomeCopyLastClip.setOnClickListener(null);
            return;
        }
        ClipboardEntry latest = items.get(0);
        String preview = latest.getContent() == null ? "" : latest.getContent().replace('\r', ' ').replace('\n', ' ').trim();
        tvHomeLastClipText.setText(preview);
        tvHomeLastClipText.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
        btnHomeCopyLastClip.setVisibility(View.VISIBLE);
        btnHomeCopyLastClip.setOnClickListener(v -> copyToAndroidClipboard(latest.getContent(), true));
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String profileName(GamepadProfile profile) {
        return GamepadProfile.PRESET_CONSOLE_ID.equals(profile.getId())
                ? uiText(R.string.ui_console) : profile.getName();
    }
}
