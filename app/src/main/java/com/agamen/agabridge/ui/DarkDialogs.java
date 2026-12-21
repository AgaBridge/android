package com.agamen.agabridge.ui;

import static com.agamen.brand.Language.uiText;
import com.agamen.agabridge.R;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.agamen.agabridge.model.GamepadProfile;
import com.agamen.agabridge.model.NotificationEntry;
import com.agamen.agabridge.model.GamepadProfile.ControlElement;
import com.agamen.agabridge.model.ShortcutBinding;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Uygulamanin koyu minimal temasiyla (#0D0D0F / #161619 / #1E1E22) birebir uyumlu ozel modal paneller.
 */
public final class DarkDialogs {
    public interface ProfileCreatedCallback {
        void onCreated(GamepadProfile profile);
    }

    public interface TextCallback {
        void onSubmit(String text);
    }

    public interface ShortcutCreatedCallback {
        void onCreated(ShortcutBinding binding);
    }

    public interface ElementSelectedCallback {
        void onSelected(ControlElement element);
    }

    public interface ElementUpdatedCallback {
        void onUpdated();
    }

    public interface BluetoothDeviceCallback {
        void onSelected(BluetoothDevice device);
    }

    public interface BluetoothConnectCallback {
        void onConnect(BluetoothDevice device, String pairingCode, boolean useSavedToken);
    }

    public interface BluetoothScanController {
        void startScan(BluetoothDeviceCallback onFound, Runnable onFinished);

        void stopScan();
    }

    private static final int BG_SHELL = 0xFF0D0D0F;
    private static final int BG_SURFACE = 0xFF161619;
    private static final int BG_CARD = 0xFF1E1E22;
    private static final int BG_INPUT = 0xFF111114;
    private static final int BORDER_SUBTLE = 0xFF2C2C32;
    private static final int TEXT_PRIMARY = 0xFFF4F4F5;
    private static final int TEXT_SECONDARY = 0xFFA1A1AA;
    private static final int TEXT_MUTED = 0xFF71717A;
    private static final int ACCENT_BLUE = 0xFF3B82F6;
    private static final int STATUS_GREEN = 0xFF22C55E;
    private static final int STATUS_RED = 0xFFEF4444;

    private static final int[] ACCENT_SWATCHES = {
            0xFF3B82F6,
            0xFF22C55E,
            0xFFF59E0B,
            0xFFEF4444,
            0xFFA855F7,
            0xFF06B6D4,
            0xFFA1A1AA
    };

    private DarkDialogs() {
    }

    public static void showNotificationDetails(Context ctx, NotificationEntry entry, Runnable onCopy) {
        String app = entry.getApp().isEmpty() ? "" : " · " + entry.getApp();
        String meta = entry.getSource() + app + " · " + entry.getFormattedTime();
        Panel panel = createPanel(ctx, uiText(R.string.ui_notification_details), meta, 460);
        String title = entry.getTitle();
        String body = entry.getBody();

        if (!title.trim().isEmpty()) {
            TextView heading = new TextView(ctx);
            heading.setText(title);
            heading.setTextColor(TEXT_PRIMARY);
            heading.setTextSize(17f);
            heading.setTypeface(null, Typeface.BOLD);
            heading.setTextIsSelectable(true);
            panel.body.addView(heading);
        }

        if ((!body.trim().isEmpty() && !body.equals(title)) || title.trim().isEmpty()) {
            TextView message = new TextView(ctx);
            message.setText(body.trim().isEmpty() ? uiText(R.string.ui_no_notification_text) : body);
            message.setTextColor(TEXT_PRIMARY);
            message.setTextSize(15f);
            message.setTextIsSelectable(true);
            message.setLineSpacing(dp(ctx, 3), 1f);
            message.setPadding(0, title.trim().isEmpty() ? 0 : dp(ctx, 10), 0, 0);
            panel.body.addView(message);
        }

        if (!entry.getCopyableText().isEmpty()) {
            addDialogActions(ctx, panel, uiText(R.string.ui_close), uiText(R.string.ui_copy), KaroTheme.accent(ctx), onCopy);
        } else {
            addDialogActions(ctx, panel, uiText(R.string.ui_close), uiText(R.string.ui_ok), KaroTheme.accent(ctx), panel.dialog::dismiss);
        }
        panel.dialog.show();
    }

    public static void showDisconnectConfirm(Context ctx, Runnable onConfirm) {
        Panel panel = createPanel(ctx, uiText(R.string.ui_disconnect),
                uiText(R.string.ui_disconnect_from_your_computer), 380);

        addDialogActions(ctx, panel, uiText(R.string.ui_cancel_196), uiText(R.string.ui_disconnect_197), STATUS_RED, () -> {
            panel.dialog.dismiss();
            if (onConfirm != null) {
                onConfirm.run();
            }
        });
        panel.dialog.show();
    }

    @SuppressLint("MissingPermission")
    public static void showBluetoothConnectSheet(
            Context ctx,
            List<BluetoothDevice> pairedDevices,
            String preselectAddress,
            String savedSessionAddress,
            boolean hasSavedSession,
            String initialCode,
            String noticeBanner,
            boolean forceFreshCode,
            BluetoothConnectCallback callback,
            Runnable onOpenBluetoothSettings,
            BluetoothScanController scanController
    ) {
        Panel panel = createPanel(
                ctx,
                uiText(R.string.ui_connect_via_bluetooth),
                uiText(R.string.ui_choose_your_computer_and_enter_the_6_digit_pairing),
                440
        );

        if (noticeBanner != null && !noticeBanner.trim().isEmpty()) {
            TextView tvNotice = new TextView(ctx);
            tvNotice.setText(noticeBanner.trim());
            tvNotice.setTextColor(0xFFFCA5A5);
            tvNotice.setTextSize(12f);
            tvNotice.setBackground(makeBox(ctx, 0x26EF4444, 0x88EF4444, 11));
            tvNotice.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.bottomMargin = dp(ctx, 12);
            tvNotice.setLayoutParams(nlp);
            panel.body.addView(tvNotice);
        }

        // 1. Bolum Basligi + Hizli Aksiyonlar (Tara / BT Ayarlari)
        LinearLayout sec1Header = new LinearLayout(ctx);
        sec1Header.setOrientation(LinearLayout.HORIZONTAL);
        sec1Header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams s1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        s1Lp.bottomMargin = dp(ctx, 8);
        sec1Header.setLayoutParams(s1Lp);

        TextView tvSec1 = new TextView(ctx);
        tvSec1.setText(uiText(R.string.ui_1_choose_computer));
        tvSec1.setTextColor(TEXT_PRIMARY);
        tvSec1.setTextSize(12.5f);
        tvSec1.setTypeface(null, Typeface.BOLD);
        tvSec1.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sec1Header.addView(tvSec1);

        final TextView btnScanChip;
        if (scanController != null) {
            btnScanChip = createCompactChipButton(ctx, uiText(R.string.ui_scan), 0x223B82F6, 0x883B82F6, TEXT_PRIMARY);
            sec1Header.addView(btnScanChip);
        } else {
            btnScanChip = null;
        }

        TextView btnBtSettingsChip = createCompactChipButton(ctx, uiText(R.string.ui_bt_settings), BG_INPUT, BORDER_SUBTLE, TEXT_SECONDARY);
        LinearLayout.LayoutParams btsLp = (LinearLayout.LayoutParams) btnBtSettingsChip.getLayoutParams();
        btsLp.leftMargin = dp(ctx, 6);
        btnBtSettingsChip.setOnClickListener(v -> {
            if (scanController != null) {
                scanController.stopScan();
            }
            panel.dialog.dismiss();
            if (onOpenBluetoothSettings != null) {
                onOpenBluetoothSettings.run();
            }
        });
        sec1Header.addView(btnBtSettingsChip);
        panel.body.addView(sec1Header);

        final String cleanPreselect = preselectAddress == null ? "" : preselectAddress.trim().toUpperCase(Locale.ROOT);
        final String cleanSavedAddr = savedSessionAddress == null ? "" : savedSessionAddress.trim().toUpperCase(Locale.ROOT);
        final Set<String> shownAddresses = new HashSet<>();
        final BluetoothDevice[] selectedDevice = {null};
        final List<LinearLayout> rowViews = new ArrayList<>();
        final List<View> rowDots = new ArrayList<>();
        final List<BluetoothDevice> rowDevices = new ArrayList<>();
        final boolean[] isScanning = {false};

        final LinearLayout pairedContainer = new LinearLayout(ctx);
        pairedContainer.setOrientation(LinearLayout.VERTICAL);
        panel.body.addView(pairedContainer);

        final LinearLayout extraPairedContainer = new LinearLayout(ctx);
        extraPairedContainer.setOrientation(LinearLayout.VERTICAL);
        extraPairedContainer.setVisibility(View.GONE);
        panel.body.addView(extraPairedContainer);

        final TextView btnToggleMore = new TextView(ctx);
        btnToggleMore.setTextColor(ACCENT_BLUE);
        btnToggleMore.setTextSize(11.5f);
        btnToggleMore.setTypeface(null, Typeface.BOLD);
        btnToggleMore.setGravity(Gravity.CENTER);
        btnToggleMore.setPadding(dp(ctx, 10), dp(ctx, 7), dp(ctx, 10), dp(ctx, 7));
        btnToggleMore.setBackground(makeInteractiveBox(ctx, BG_INPUT, BORDER_SUBTLE, 10));
        LinearLayout.LayoutParams tmLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tmLp.bottomMargin = dp(ctx, 8);
        btnToggleMore.setLayoutParams(tmLp);
        btnToggleMore.setVisibility(View.GONE);
        panel.body.addView(btnToggleMore);

        final TextView tvEmptyPaired = new TextView(ctx);
        tvEmptyPaired.setText(uiText(R.string.ui_no_paired_devices_scan_or_pair_in_bluetooth_settin));
        tvEmptyPaired.setTextColor(TEXT_MUTED);
        tvEmptyPaired.setTextSize(12f);
        tvEmptyPaired.setBackground(makeBox(ctx, BG_INPUT, BORDER_SUBTLE, 11));
        tvEmptyPaired.setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 12));
        LinearLayout.LayoutParams epLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        epLp.bottomMargin = dp(ctx, 10);
        tvEmptyPaired.setLayoutParams(epLp);
        tvEmptyPaired.setVisibility((pairedDevices == null || pairedDevices.isEmpty()) ? View.VISIBLE : View.GONE);
        panel.body.addView(tvEmptyPaired);

        final TextView tvScanStatus = new TextView(ctx);
        tvScanStatus.setTextColor(ACCENT_BLUE);
        tvScanStatus.setTextSize(11.5f);
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ssLp.bottomMargin = dp(ctx, 6);
        tvScanStatus.setLayoutParams(ssLp);
        tvScanStatus.setVisibility(View.GONE);
        panel.body.addView(tvScanStatus);

        final LinearLayout nearbyContainer = new LinearLayout(ctx);
        nearbyContainer.setOrientation(LinearLayout.VERTICAL);
        panel.body.addView(nearbyContainer);

        // Ayirici
        View divider = new View(ctx);
        divider.setBackgroundColor(BORDER_SUBTLE);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1));
        divLp.topMargin = dp(ctx, 4);
        divLp.bottomMargin = dp(ctx, 12);
        divider.setLayoutParams(divLp);
        panel.body.addView(divider);

        // 2. Bolum: 6 Haneli Eslestirme Kodu (her zaman gorunur)
        TextView tvSec2 = new TextView(ctx);
        tvSec2.setText(uiText(R.string.ui_2_pairing_code));
        tvSec2.setTextColor(TEXT_PRIMARY);
        tvSec2.setTextSize(12.5f);
        tvSec2.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams s2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        s2Lp.bottomMargin = dp(ctx, 6);
        tvSec2.setLayoutParams(s2Lp);
        panel.body.addView(tvSec2);

        final EditText etCode = createInput(ctx, "000-000");
        etCode.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCode.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        etCode.setTextSize(18f);
        etCode.setLetterSpacing(0.18f);
        etCode.setGravity(Gravity.CENTER);
        etCode.setImeOptions(EditorInfo.IME_ACTION_DONE);
        etCode.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        LinearLayout.LayoutParams codeLp = (LinearLayout.LayoutParams) etCode.getLayoutParams();
        codeLp.bottomMargin = dp(ctx, 6);
        etCode.setLayoutParams(codeLp);
        if (!forceFreshCode && initialCode != null) {
            String digits = initialCode.replaceAll("[^0-9]", "");
            if (digits.length() > 6) {
                digits = digits.substring(0, 6);
            }
            if (!digits.isEmpty()) {
                String formatted = digits.length() > 3
                        ? digits.substring(0, 3) + "-" + digits.substring(3)
                        : digits;
                etCode.setText(formatted);
                etCode.setSelection(formatted.length());
            }
        }
        panel.body.addView(etCode);

        final TextView tvCodeHint = new TextView(ctx);
        tvCodeHint.setTextSize(11.5f);
        tvCodeHint.setTextColor(TEXT_SECONDARY);
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chLp.bottomMargin = dp(ctx, 4);
        tvCodeHint.setLayoutParams(chLp);
        panel.body.addView(tvCodeHint);

        final TextView tvError = new TextView(ctx);
        tvError.setTextSize(11.5f);
        tvError.setTextColor(0xFFF87171);
        tvError.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams erLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        erLp.topMargin = dp(ctx, 2);
        tvError.setLayoutParams(erLp);
        tvError.setVisibility(View.GONE);
        panel.body.addView(tvError);

        // Footer butonlari (dinamik metinli ana buton)
        LinearLayout footerRow = new LinearLayout(ctx);
        footerRow.setOrientation(LinearLayout.HORIZONTAL);
        footerRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        frLp.topMargin = dp(ctx, 14);
        footerRow.setLayoutParams(frLp);

        TextView btnCancel = createPillButton(ctx, uiText(R.string.ui_cancel_196), BG_INPUT, BORDER_SUBTLE, TEXT_SECONDARY);
        btnCancel.setOnClickListener(v -> panel.dialog.dismiss());
        footerRow.addView(btnCancel);

        final TextView btnConnect = createPillButton(ctx, uiText(R.string.ui_connect_with_code), ACCENT_BLUE, ACCENT_BLUE, TEXT_PRIMARY);
        LinearLayout.LayoutParams conLp = (LinearLayout.LayoutParams) btnConnect.getLayoutParams();
        conLp.leftMargin = dp(ctx, 8);
        footerRow.addView(btnConnect);
        panel.root.addView(footerRow);

        final Runnable refreshSelectionUi = () -> {
            BluetoothDevice sel = selectedDevice[0];
            String selAddr = (sel != null && sel.getAddress() != null)
                    ? sel.getAddress().trim().toUpperCase(Locale.ROOT)
                    : "";
            for (int i = 0; i < rowViews.size(); i++) {
                BluetoothDevice d = rowDevices.get(i);
                String dAddr = d.getAddress() != null ? d.getAddress().trim().toUpperCase(Locale.ROOT) : "";
                boolean isSel = !selAddr.isEmpty() && selAddr.equals(dAddr);
                styleSelectableBluetoothRow(ctx, rowViews.get(i), rowDots.get(i), isSel);
            }

            boolean selBonded = false;
            if (sel != null) {
                try {
                    selBonded = sel.getBondState() == BluetoothDevice.BOND_BONDED;
                } catch (SecurityException ignored) {
                }
            }
            boolean canReuseSaved = !forceFreshCode
                    && hasSavedSession
                    && sel != null
                    && selBonded
                    && !cleanSavedAddr.isEmpty()
                    && cleanSavedAddr.equals(selAddr);

            String typedDigits = etCode.getText().toString().replaceAll("[^0-9]", "");
            if (sel == null) {
                tvCodeHint.setText(uiText(R.string.ui_choose_your_computer_and_enter_the_6_digit_code));
                tvCodeHint.setTextColor(TEXT_MUTED);
                btnConnect.setText(uiText(R.string.ui_connect));
            } else if (typedDigits.length() >= 6) {
                tvCodeHint.setText(selBonded
                        ? uiText(R.string.ui_use_the_new_6_digit_pairing_code)
                        : uiText(R.string.ui_pair_bluetooth_first_then_connect_with_the_6_digit));
                tvCodeHint.setTextColor(TEXT_SECONDARY);
                btnConnect.setText(selBonded ? uiText(R.string.ui_connect_with_code) : uiText(R.string.ui_pair_and_connect));
            } else if (canReuseSaved) {
                tvCodeHint.setText(uiText(R.string.ui_session_saved_leave_blank_to_reuse_it_or_enter_a_n));
                tvCodeHint.setTextColor(0xFF86EFAC);
                btnConnect.setText(uiText(R.string.ui_use_saved_session));
            } else {
                tvCodeHint.setText(selBonded
                        ? uiText(R.string.ui_enter_the_code_from_the_bluetooth_tab_on_your_comp)
                        : uiText(R.string.ui_device_not_paired_enter_the_code_and_confirm_syste));
                tvCodeHint.setTextColor(TEXT_SECONDARY);
                btnConnect.setText(selBonded ? uiText(R.string.ui_connect_with_code) : uiText(R.string.ui_pair_and_connect));
            }
        };

        final java.util.function.BiConsumer<LinearLayout, BluetoothDevice> addDeviceRow = (targetContainer, dev) -> {
            String addr = dev.getAddress() != null ? dev.getAddress().trim().toUpperCase(Locale.ROOT) : "";
            boolean isLast = !cleanSavedAddr.isEmpty() && cleanSavedAddr.equals(addr);
            boolean isComputer = false;
            boolean isBonded = false;
            try {
                BluetoothClass bc = dev.getBluetoothClass();
                isComputer = bc != null && bc.getMajorDeviceClass() == BluetoothClass.Device.Major.COMPUTER;
                isBonded = dev.getBondState() == BluetoothDevice.BOND_BONDED;
            } catch (SecurityException ignored) {
            }

            String tagText;
            int tagColor;
            int tagBg;
            if (isLast && hasSavedSession && !forceFreshCode && isBonded) {
                tagText = uiText(R.string.ui_saved);
                tagColor = STATUS_GREEN;
                tagBg = 0x2222C55E;
            } else if (!isBonded) {
                tagText = uiText(R.string.ui_new);
                tagColor = 0xFFF59E0B;
                tagBg = 0x22F59E0B;
            } else if (isComputer) {
                tagText = uiText(R.string.ui_computer);
                tagColor = ACCENT_BLUE;
                tagBg = 0x223B82F6;
            } else {
                tagText = uiText(R.string.ui_paired);
                tagColor = TEXT_SECONDARY;
                tagBg = 0x22A1A1AA;
            }

            View[] dotHolder = new View[1];
            LinearLayout row = buildSelectableBluetoothRow(
                    ctx,
                    dev,
                    tagText,
                    tagColor,
                    tagBg,
                    dotHolder,
                    () -> {
                        selectedDevice[0] = dev;
                        tvError.setVisibility(View.GONE);
                        refreshSelectionUi.run();
                    }
            );
            rowViews.add(row);
            rowDots.add(dotHolder[0]);
            rowDevices.add(dev);
            targetContainer.addView(row);
        };

        if (pairedDevices != null && !pairedDevices.isEmpty()) {
            int visibleLimit = 3;
            int extraCount = 0;
            BluetoothDevice preselectCandidate = null;
            BluetoothDevice firstComputer = null;
            for (int i = 0; i < pairedDevices.size(); i++) {
                BluetoothDevice dev = pairedDevices.get(i);
                String addr = dev.getAddress() != null ? dev.getAddress().trim().toUpperCase(Locale.ROOT) : "";
                if (!addr.isEmpty() && !shownAddresses.add(addr)) {
                    continue;
                }
                if (!cleanPreselect.isEmpty() && cleanPreselect.equals(addr)) {
                    preselectCandidate = dev;
                }
                if (firstComputer == null) {
                    try {
                        BluetoothClass bc = dev.getBluetoothClass();
                        if (bc != null && bc.getMajorDeviceClass() == BluetoothClass.Device.Major.COMPUTER) {
                            firstComputer = dev;
                        }
                    } catch (SecurityException ignored) {
                    }
                }
                if (i < visibleLimit || (!cleanPreselect.isEmpty() && cleanPreselect.equals(addr))) {
                    addDeviceRow.accept(pairedContainer, dev);
                } else {
                    addDeviceRow.accept(extraPairedContainer, dev);
                    extraCount++;
                }
            }
            if (extraCount > 0) {
                final int hiddenCount = extraCount;
                btnToggleMore.setText(uiText(R.string.ui_show_other_paired_devices) + hiddenCount + ")");
                btnToggleMore.setVisibility(View.VISIBLE);
                btnToggleMore.setOnClickListener(v -> {
                    boolean show = extraPairedContainer.getVisibility() != View.VISIBLE;
                    extraPairedContainer.setVisibility(show ? View.VISIBLE : View.GONE);
                    btnToggleMore.setText(show
                            ? uiText(R.string.ui_hide_other_paired_devices)
                            : uiText(R.string.ui_show_other_paired_devices) + hiddenCount + ")");
                });
            }
            if (preselectCandidate != null) {
                selectedDevice[0] = preselectCandidate;
            } else if (firstComputer != null) {
                selectedDevice[0] = firstComputer;
            } else if (!rowDevices.isEmpty()) {
                selectedDevice[0] = rowDevices.get(0);
            }
        }

        if (btnScanChip != null && scanController != null) {
            btnScanChip.setOnClickListener(v -> {
                if (isScanning[0]) {
                    scanController.stopScan();
                    return;
                }
                isScanning[0] = true;
                btnScanChip.setText(uiText(R.string.ui_stop));
                tvScanStatus.setText(uiText(R.string.ui_scanning_nearby_bluetooth_devices));
                tvScanStatus.setTextColor(ACCENT_BLUE);
                tvScanStatus.setVisibility(View.VISIBLE);
                nearbyContainer.removeAllViews();
                scanController.startScan(
                        found -> {
                            if (!panel.dialog.isShowing() || found == null) {
                                return;
                            }
                            String addr = found.getAddress() != null
                                    ? found.getAddress().trim().toUpperCase(Locale.ROOT)
                                    : "";
                            if (addr.isEmpty() || !shownAddresses.add(addr)) {
                                return;
                            }
                            tvEmptyPaired.setVisibility(View.GONE);
                            addDeviceRow.accept(nearbyContainer, found);
                            if (selectedDevice[0] == null) {
                                selectedDevice[0] = found;
                            }
                            refreshSelectionUi.run();
                        },
                        () -> {
                            if (!panel.dialog.isShowing()) {
                                return;
                            }
                            isScanning[0] = false;
                            btnScanChip.setText(uiText(R.string.ui_scan));
                            if (nearbyContainer.getChildCount() == 0) {
                                tvScanStatus.setText(uiText(R.string.ui_no_new_devices_make_sure_your_computer_is_discover));
                                tvScanStatus.setTextColor(TEXT_MUTED);
                            } else {
                                tvScanStatus.setText(uiText(R.string.ui_scan_complete) + nearbyContainer.getChildCount() + uiText(R.string.ui_devices_found));
                                tvScanStatus.setTextColor(TEXT_SECONDARY);
                            }
                        }
                );
            });
        }

        etCode.addTextChangedListener(new TextWatcher() {
            private boolean selfChange = false;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (selfChange) {
                    return;
                }
                String digits = s.toString().replaceAll("[^0-9]", "");
                if (digits.length() > 6) {
                    digits = digits.substring(0, 6);
                }
                String formatted = digits.length() > 3
                        ? digits.substring(0, 3) + "-" + digits.substring(3)
                        : digits;
                if (!formatted.equals(s.toString())) {
                    selfChange = true;
                    etCode.setText(formatted);
                    etCode.setSelection(formatted.length());
                    selfChange = false;
                }
                tvError.setVisibility(View.GONE);
                refreshSelectionUi.run();
            }
        });

        final Runnable attemptConnect = () -> {
            BluetoothDevice sel = selectedDevice[0];
            if (sel == null) {
                tvError.setText(uiText(R.string.ui_choose_a_computer_to_connect_to));
                tvError.setVisibility(View.VISIBLE);
                return;
            }
            String rawCode = etCode.getText().toString().trim();
            String digits = rawCode.replaceAll("[^0-9]", "");
            String selAddr = sel.getAddress() != null ? sel.getAddress().trim().toUpperCase(Locale.ROOT) : "";
            boolean selBonded = false;
            try {
                selBonded = sel.getBondState() == BluetoothDevice.BOND_BONDED;
            } catch (SecurityException ignored) {
            }
            boolean canReuseSaved = !forceFreshCode
                    && hasSavedSession
                    && selBonded
                    && !cleanSavedAddr.isEmpty()
                    && cleanSavedAddr.equals(selAddr);

            if (digits.length() == 6) {
                String formattedCode = digits.substring(0, 3) + "-" + digits.substring(3);
                if (scanController != null) {
                    scanController.stopScan();
                }
                panel.dialog.dismiss();
                if (callback != null) {
                    callback.onConnect(sel, formattedCode, false);
                }
                return;
            }

            if (digits.isEmpty() && canReuseSaved) {
                if (scanController != null) {
                    scanController.stopScan();
                }
                panel.dialog.dismiss();
                if (callback != null) {
                    callback.onConnect(sel, "", true);
                }
                return;
            }

            tvError.setText(digits.isEmpty()
                    ? uiText(R.string.ui_enter_the_6_digit_pairing_code)
                    : uiText(R.string.ui_pairing_code_must_be_6_digits) + digits.length() + "/6).");
            tvError.setVisibility(View.VISIBLE);
            etCode.requestFocus();
        };

        btnConnect.setOnClickListener(v -> attemptConnect.run());
        etCode.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                attemptConnect.run();
                return true;
            }
            return false;
        });

        panel.dialog.setOnDismissListener(d -> {
            if (scanController != null) {
                scanController.stopScan();
            }
        });

        refreshSelectionUi.run();
        panel.dialog.show();
    }

    private static TextView createCompactChipButton(Context ctx, String text, int fillColor, int strokeColor, int textColor) {
        TextView btn = new TextView(ctx);
        btn.setText(text);
        btn.setTextColor(textColor);
        btn.setTextSize(11f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(ctx, 10), dp(ctx, 5), dp(ctx, 10), dp(ctx, 5));
        btn.setBackground(makeInteractiveBox(ctx, fillColor, strokeColor, 9));
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return btn;
    }

    @SuppressLint("MissingPermission")
    private static LinearLayout buildSelectableBluetoothRow(
            Context ctx,
            BluetoothDevice dev,
            String tagText,
            int tagFg,
            int tagBg,
            View[] outRadioDot,
            Runnable onClick
    ) {
        String name = "";
        try {
            if (dev.getName() != null) {
                name = dev.getName().trim();
            }
        } catch (SecurityException ignored) {
        }
        if (name.isEmpty()) {
            name = uiText(R.string.ui_unknown_device);
        }
        String addr = dev.getAddress() != null ? dev.getAddress() : "";

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 7);
        row.setLayoutParams(lp);

        View dot = new View(ctx);
        int dotSize = dp(ctx, 16);
        dot.setLayoutParams(new LinearLayout.LayoutParams(dotSize, dotSize));
        outRadioDot[0] = dot;
        row.addView(dot);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(ctx, 11);
        tlp.rightMargin = dp(ctx, 8);
        textCol.setLayoutParams(tlp);

        TextView tvName = new TextView(ctx);
        tvName.setText(name);
        tvName.setTextColor(TEXT_PRIMARY);
        tvName.setTextSize(13.5f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setMaxLines(1);
        tvName.setEllipsize(TextUtils.TruncateAt.END);

        TextView tvAddr = new TextView(ctx);
        tvAddr.setText(addr);
        tvAddr.setTextColor(TEXT_MUTED);
        tvAddr.setTextSize(10.5f);
        tvAddr.setMaxLines(1);

        textCol.addView(tvName);
        textCol.addView(tvAddr);
        row.addView(textCol);

        if (tagText != null && !tagText.isEmpty()) {
            TextView tvTag = new TextView(ctx);
            tvTag.setText(tagText);
            tvTag.setTextColor(tagFg);
            tvTag.setTextSize(10f);
            tvTag.setTypeface(null, Typeface.BOLD);
            tvTag.setMaxLines(1);
            tvTag.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
            tvTag.setBackground(makeBox(ctx, tagBg, tagBg, 8));
            row.addView(tvTag);
        }

        styleSelectableBluetoothRow(ctx, row, dot, false);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private static void styleSelectableBluetoothRow(Context ctx, LinearLayout row, View dot, boolean selected) {
        row.setBackground(makeInteractiveBox(
                ctx,
                selected ? 0x243B82F6 : BG_INPUT,
                selected ? ACCENT_BLUE : BORDER_SUBTLE,
                12
        ));
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        if (selected) {
            gd.setColor(ACCENT_BLUE);
            gd.setStroke(dp(ctx, 3), 0x553B82F6);
        } else {
            gd.setColor(Color.TRANSPARENT);
            gd.setStroke(dp(ctx, 2), BORDER_SUBTLE);
        }
        dot.setBackground(gd);
    }

    @SuppressLint("MissingPermission")
    public static void showBluetoothDevicePicker(
            Context ctx,
            List<BluetoothDevice> devices,
            BluetoothDeviceCallback callback,
            Runnable onOpenBluetoothSettings
    ) {
        showBluetoothDevicePicker(ctx, devices, "", callback, onOpenBluetoothSettings, null);
    }

    @SuppressLint("MissingPermission")
    public static void showBluetoothDevicePicker(
            Context ctx,
            List<BluetoothDevice> devices,
            String lastConnectedAddress,
            BluetoothDeviceCallback callback,
            Runnable onOpenBluetoothSettings,
            BluetoothScanController scanController
    ) {
        String sub = (devices == null || devices.isEmpty())
                ? uiText(R.string.ui_no_paired_devices_scan_nearby_or_open_bluetooth_se)
                : uiText(R.string.ui_open_agabridge_on_your_computer_and_select_it_here);
        Panel panel = createPanel(ctx, uiText(R.string.ui_connect_via_bluetooth), sub, 420);

        final Set<String> shownAddresses = new HashSet<>();
        final String cleanLastAddr = lastConnectedAddress == null
                ? ""
                : lastConnectedAddress.trim().toUpperCase(Locale.ROOT);

        if (devices != null && !devices.isEmpty()) {
            for (final BluetoothDevice dev : devices) {
                String addr = dev.getAddress() != null ? dev.getAddress().trim().toUpperCase(Locale.ROOT) : "";
                if (!addr.isEmpty()) {
                    shownAddresses.add(addr);
                }
                boolean isLast = !cleanLastAddr.isEmpty() && cleanLastAddr.equals(addr);
                boolean isComputer = false;
                try {
                    BluetoothClass bc = dev.getBluetoothClass();
                    isComputer = bc != null && bc.getMajorDeviceClass() == BluetoothClass.Device.Major.COMPUTER;
                } catch (SecurityException ignored) {
                }
                String tagText = isLast ? uiText(R.string.ui_last_connected) : (isComputer ? uiText(R.string.ui_computer) : "");
                int tagColor = isLast ? STATUS_GREEN : ACCENT_BLUE;
                int tagBg = isLast ? 0x2222C55E : 0x223B82F6;

                panel.body.addView(buildBluetoothRow(
                        ctx,
                        dev,
                        tagText,
                        tagColor,
                        tagBg,
                        () -> {
                            if (scanController != null) {
                                scanController.stopScan();
                            }
                            panel.dialog.dismiss();
                            if (callback != null) {
                                callback.onSelected(dev);
                            }
                        }
                ));
            }
        }

        final TextView tvNearbyHeader = new TextView(ctx);
        tvNearbyHeader.setText(uiText(R.string.ui_nearby_devices));
        tvNearbyHeader.setTextColor(TEXT_SECONDARY);
        tvNearbyHeader.setTextSize(11.5f);
        tvNearbyHeader.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams nhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nhLp.topMargin = dp(ctx, 8);
        nhLp.bottomMargin = dp(ctx, 6);
        tvNearbyHeader.setLayoutParams(nhLp);
        tvNearbyHeader.setVisibility(View.GONE);
        panel.body.addView(tvNearbyHeader);

        final TextView tvScanStatus = new TextView(ctx);
        tvScanStatus.setText(uiText(R.string.ui_scanning_nearby_devices));
        tvScanStatus.setTextColor(ACCENT_BLUE);
        tvScanStatus.setTextSize(11.5f);
        LinearLayout.LayoutParams ssLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ssLp.bottomMargin = dp(ctx, 8);
        tvScanStatus.setLayoutParams(ssLp);
        tvScanStatus.setVisibility(View.GONE);
        panel.body.addView(tvScanStatus);

        final LinearLayout nearbyContainer = new LinearLayout(ctx);
        nearbyContainer.setOrientation(LinearLayout.VERTICAL);
        panel.body.addView(nearbyContainer);

        LinearLayout footerWrap = new LinearLayout(ctx);
        footerWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams fwLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fwLp.topMargin = dp(ctx, 10);
        footerWrap.setLayoutParams(fwLp);

        if (scanController != null) {
            final TextView btnScan = createPillButton(ctx, uiText(R.string.ui_scan_nearby), 0x223B82F6, ACCENT_BLUE, TEXT_PRIMARY);
            LinearLayout.LayoutParams scanLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            scanLp.bottomMargin = dp(ctx, 8);
            btnScan.setLayoutParams(scanLp);
            btnScan.setOnClickListener(v -> {
                tvNearbyHeader.setVisibility(View.VISIBLE);
                tvScanStatus.setText(uiText(R.string.ui_scanning_nearby_devices));
                tvScanStatus.setTextColor(ACCENT_BLUE);
                tvScanStatus.setVisibility(View.VISIBLE);
                nearbyContainer.removeAllViews();
                btnScan.setText(uiText(R.string.ui_scanning));
                btnScan.setEnabled(false);
                scanController.startScan(
                        found -> {
                            if (!panel.dialog.isShowing() || found == null) {
                                return;
                            }
                            String addr = found.getAddress() != null
                                    ? found.getAddress().trim().toUpperCase(Locale.ROOT)
                                    : "";
                            if (addr.isEmpty() || !shownAddresses.add(addr)) {
                                return;
                            }
                            boolean bonded = false;
                            try {
                                bonded = found.getBondState() == BluetoothDevice.BOND_BONDED;
                            } catch (SecurityException ignored) {
                            }
                            nearbyContainer.addView(buildBluetoothRow(
                                    ctx,
                                    found,
                                    bonded ? uiText(R.string.ui_paired) : uiText(R.string.ui_pair),
                                    bonded ? STATUS_GREEN : 0xFFF59E0B,
                                    bonded ? 0x2222C55E : 0x22F59E0B,
                                    () -> {
                                        scanController.stopScan();
                                        panel.dialog.dismiss();
                                        if (callback != null) {
                                            callback.onSelected(found);
                                        }
                                    }
                            ));
                        },
                        () -> {
                            if (!panel.dialog.isShowing()) {
                                return;
                            }
                            btnScan.setText(uiText(R.string.ui_scan_nearby));
                            btnScan.setEnabled(true);
                            if (nearbyContainer.getChildCount() == 0) {
                                tvScanStatus.setText(uiText(R.string.ui_no_new_devices_make_sure_your_computer_is_discover));
                                tvScanStatus.setTextColor(TEXT_MUTED);
                            } else {
                                tvScanStatus.setText(uiText(R.string.ui_scan_complete_237));
                                tvScanStatus.setTextColor(TEXT_SECONDARY);
                            }
                        }
                );
            });
            footerWrap.addView(btnScan);
        }

        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        TextView btnSettings = createPillButton(ctx, uiText(R.string.ui_bt_settings), BG_INPUT, BORDER_SUBTLE, TEXT_SECONDARY);
        btnSettings.setOnClickListener(v -> {
            if (scanController != null) {
                scanController.stopScan();
            }
            panel.dialog.dismiss();
            if (onOpenBluetoothSettings != null) {
                onOpenBluetoothSettings.run();
            }
        });
        footer.addView(btnSettings);

        TextView btnClose = createPillButton(ctx, uiText(R.string.ui_close), BG_INPUT, BORDER_SUBTLE, TEXT_PRIMARY);
        LinearLayout.LayoutParams clp = (LinearLayout.LayoutParams) btnClose.getLayoutParams();
        clp.leftMargin = dp(ctx, 8);
        btnClose.setOnClickListener(v -> panel.dialog.dismiss());
        footer.addView(btnClose);

        footerWrap.addView(footer);
        panel.root.addView(footerWrap);
        panel.dialog.setOnDismissListener(d -> {
            if (scanController != null) {
                scanController.stopScan();
            }
        });
        panel.dialog.show();
    }

    @SuppressLint("MissingPermission")
    private static LinearLayout buildBluetoothRow(
            Context ctx,
            BluetoothDevice dev,
            String tagText,
            int tagFg,
            int tagBg,
            Runnable onClick
    ) {
        String name = "";
        try {
            if (dev.getName() != null) {
                name = dev.getName().trim();
            }
        } catch (SecurityException ignored) {
        }
        if (name.isEmpty()) {
            name = uiText(R.string.ui_unknown_device);
        }
        String addr = dev.getAddress() != null ? dev.getAddress() : "";

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(makeInteractiveBox(ctx, BG_INPUT, BORDER_SUBTLE, 12));
        row.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 8);
        row.setLayoutParams(lp);

        TextView badge = new TextView(ctx);
        int badgeSize = dp(ctx, 32);
        badge.setLayoutParams(new LinearLayout.LayoutParams(badgeSize, badgeSize));
        badge.setGravity(Gravity.CENTER);
        badge.setText("BT");
        badge.setTextSize(10.5f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(ACCENT_BLUE);
        badge.setBackground(makeBox(ctx, 0x223B82F6, 0x663B82F6, 16));
        row.addView(badge);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(ctx, 12);
        tlp.rightMargin = dp(ctx, 8);
        textCol.setLayoutParams(tlp);

        TextView tvName = new TextView(ctx);
        tvName.setText(name);
        tvName.setTextColor(TEXT_PRIMARY);
        tvName.setTextSize(13.5f);
        tvName.setTypeface(null, Typeface.BOLD);
        tvName.setMaxLines(1);
        tvName.setEllipsize(TextUtils.TruncateAt.END);

        TextView tvAddr = new TextView(ctx);
        tvAddr.setText(addr);
        tvAddr.setTextColor(TEXT_MUTED);
        tvAddr.setTextSize(11f);
        tvAddr.setMaxLines(1);

        textCol.addView(tvName);
        textCol.addView(tvAddr);
        row.addView(textCol);

        if (tagText != null && !tagText.isEmpty()) {
            TextView tvTag = new TextView(ctx);
            tvTag.setText(tagText);
            tvTag.setTextColor(tagFg);
            tvTag.setTextSize(10f);
            tvTag.setTypeface(null, Typeface.BOLD);
            tvTag.setMaxLines(1);
            tvTag.setPadding(dp(ctx, 8), dp(ctx, 3), dp(ctx, 8), dp(ctx, 3));
            tvTag.setBackground(makeBox(ctx, tagBg, tagBg, 8));
            row.addView(tvTag);
        }

        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    public static void showPairingCodePrompt(Context ctx, String deviceName, TextCallback callback) {
        String label = (deviceName == null || deviceName.trim().isEmpty()) ? uiText(R.string.ui_desktop) : deviceName.trim();
        Panel panel = createPanel(ctx, uiText(R.string.ui_pairing_code),
                label + uiText(R.string.ui_enter_the_6_digit_code_from_the_bluetooth_tab), 400);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_6_digit_code)));
        EditText etCode = createInput(ctx, uiText(R.string.ui_e_g_482_910));
        etCode.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCode.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        etCode.addTextChangedListener(new TextWatcher() {
            private boolean selfChange = false;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (selfChange) {
                    return;
                }
                String digits = s.toString().replaceAll("[^0-9]", "");
                if (digits.length() > 6) {
                    digits = digits.substring(0, 6);
                }
                String formatted = digits.length() > 3
                        ? digits.substring(0, 3) + "-" + digits.substring(3)
                        : digits;
                if (!formatted.equals(s.toString())) {
                    selfChange = true;
                    etCode.setText(formatted);
                    etCode.setSelection(formatted.length());
                    selfChange = false;
                }
            }
        });
        panel.body.addView(etCode);

        addDialogActions(ctx, panel, uiText(R.string.ui_cancel_196), uiText(R.string.ui_connect), ACCENT_BLUE, () -> {
            String value = etCode.getText().toString().trim();
            if (value.replace("-", "").length() < 6) {
                return;
            }
            panel.dialog.dismiss();
            if (callback != null) {
                callback.onSubmit(value);
            }
        });
        panel.dialog.show();
    }

    public static void showNewProfile(Context ctx, int customCount, ProfileCreatedCallback callback) {
        Panel panel = createPanel(ctx, uiText(R.string.ui_new_gamepad_layout),
                uiText(R.string.ui_name_your_layout_and_choose_a_template), 440);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_layout_name)));
        EditText etName = createInput(ctx, uiText(R.string.ui_e_g_skyrim_ets_2_custom));
        panel.body.addView(etName);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_template)));
        String[] titles = {uiText(R.string.ui_basic), uiText(R.string.ui_console), "GTA", "PUBG"};
        String[] descs = {
                uiText(R.string.ui_blank),
                uiText(R.string.ui_standard_xbox),
                uiText(R.string.ui_driving_camera),
                uiText(R.string.ui_aim_fire)
        };
        final int[] selectedIdx = {0};
        final List<LinearLayout> cards = new ArrayList<>();

        LinearLayout grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.VERTICAL);
        for (int row = 0; row < 2; row++) {
            LinearLayout rowLayout = new LinearLayout(ctx);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(ctx, 8);
            rowLayout.setLayoutParams(rlp);

            for (int col = 0; col < 2; col++) {
                final int idx = row * 2 + col;
                LinearLayout card = new LinearLayout(ctx);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (col == 0) {
                    clp.rightMargin = dp(ctx, 8);
                }
                card.setLayoutParams(clp);

                TextView tvT = new TextView(ctx);
                tvT.setText(titles[idx]);
                tvT.setTextSize(13f);
                tvT.setTypeface(null, Typeface.BOLD);
                tvT.setTextColor(TEXT_PRIMARY);

                TextView tvD = new TextView(ctx);
                tvD.setText(descs[idx]);
                tvD.setTextSize(11f);
                tvD.setTextColor(TEXT_SECONDARY);

                card.addView(tvT);
                card.addView(tvD);
                cards.add(card);
                rowLayout.addView(card);

                card.setOnClickListener(v -> {
                    selectedIdx[0] = idx;
                    for (int i = 0; i < cards.size(); i++) {
                        styleSelectableContainer(ctx, cards.get(i), i == selectedIdx[0]);
                    }
                });
            }
            grid.addView(rowLayout);
        }
        for (int i = 0; i < cards.size(); i++) {
            styleSelectableContainer(ctx, cards.get(i), i == selectedIdx[0]);
        }
        panel.body.addView(grid);

        addDialogActions(ctx, panel, uiText(R.string.ui_cancel_196), uiText(R.string.ui_open_editor), ACCENT_BLUE, () -> {
            String name = etName.getText().toString().trim();
            if (name.isEmpty()) {
                name = uiText(R.string.ui_custom_254) + (customCount + 1);
            }
            int idx = selectedIdx[0];
            GamepadProfile created;
            if (idx == 1) {
                created = GamepadProfile.createConsolePreset().duplicateAs(UUID.randomUUID().toString(), name);
            } else if (idx == 2) {
                created = GamepadProfile.createGtaPreset().duplicateAs(UUID.randomUUID().toString(), name);
            } else if (idx == 3) {
                created = GamepadProfile.createPubgPreset().duplicateAs(UUID.randomUUID().toString(), name);
            } else {
                created = GamepadProfile.createStarterCustom(name);
            }
            panel.dialog.dismiss();
            if (callback != null) {
                callback.onCreated(created);
            }
        });
        panel.dialog.show();
    }

    public static void showNamePrompt(
            Context ctx,
            String title,
            String subtitle,
            String hint,
            String initialValue,
            String positiveLabel,
            TextCallback callback
    ) {
        Panel panel = createPanel(ctx, title, subtitle, 400);
        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_layout_name)));
        EditText etName = createInput(ctx, hint);
        if (initialValue != null) {
            etName.setText(initialValue);
            etName.setSelection(initialValue.length());
        }
        panel.body.addView(etName);

        addDialogActions(ctx, panel, uiText(R.string.ui_cancel_196), positiveLabel, ACCENT_BLUE, () -> {
            String value = etName.getText().toString().trim();
            panel.dialog.dismiss();
            if (callback != null) {
                callback.onSubmit(value);
            }
        });
        panel.dialog.show();
    }

    public static void showNewShortcut(Context ctx, ShortcutCreatedCallback callback) {
        Panel panel = createPanel(ctx, uiText(R.string.ui_new_desktop_shortcut),
                uiText(R.string.ui_choose_a_key_combination_and_add_it_as_a_gamepad_b), 460);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_shortcut_name)));
        EditText etLabel = createInput(ctx, uiText(R.string.ui_e_g_quick_save_map_inventory));
        panel.body.addView(etLabel);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_modifiers_optional)));
        final boolean[] modStates = {false, false, false};
        String[] modNames = {"Ctrl", "Alt", "Shift"};
        String[] modCodes = {"CTRL", "ALT", "SHIFT"};
        LinearLayout modRow = new LinearLayout(ctx);
        modRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams modLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        modLp.bottomMargin = dp(ctx, 10);
        modRow.setLayoutParams(modLp);

        for (int i = 0; i < modNames.length; i++) {
            final int idx = i;
            TextView chip = createChip(ctx, modNames[i], false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
            if (i < modNames.length - 1) {
                clp.rightMargin = dp(ctx, 8);
            }
            chip.setLayoutParams(clp);
            chip.setOnClickListener(v -> {
                modStates[idx] = !modStates[idx];
                styleChip(ctx, chip, modStates[idx]);
            });
            modRow.addView(chip);
        }
        panel.body.addView(modRow);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_main_key)));
        final List<String> keys = new ArrayList<>();
        String[] specials = {"F5", "F9", "F1", "F2", "F3", "F4", "F6", "F7", "F8", "F10", "F11", "F12",
                "ESC", "TAB", "ENTER", "SPACE", "BACKSPACE", "DELETE", "UP", "DOWN", "LEFT", "RIGHT"};
        for (String s : specials) {
            keys.add(s);
        }
        for (char c = 'A'; c <= 'Z'; c++) {
            keys.add(String.valueOf(c));
        }
        for (char c = '0'; c <= '9'; c++) {
            keys.add(String.valueOf(c));
        }

        final String[] selectedKey = {keys.get(0)};
        final TextView tvChosen = new TextView(ctx);
        tvChosen.setText(uiText(R.string.ui_selected_key) + selectedKey[0]);
        tvChosen.setTextSize(12f);
        tvChosen.setTypeface(null, Typeface.BOLD);
        tvChosen.setTextColor(ACCENT_BLUE);
        LinearLayout.LayoutParams chosenLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chosenLp.bottomMargin = dp(ctx, 8);
        tvChosen.setLayoutParams(chosenLp);
        panel.body.addView(tvChosen);

        final List<TextView> keyChips = new ArrayList<>();
        LinearLayout keyRowsWrap = new LinearLayout(ctx);
        keyRowsWrap.setOrientation(LinearLayout.VERTICAL);
        keyRowsWrap.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));
        keyRowsWrap.setBackground(makeBox(ctx, BG_INPUT, BORDER_SUBTLE, 14));

        int perRow = 5;
        LinearLayout currentRow = null;
        for (int i = 0; i < keys.size(); i++) {
            if (i % perRow == 0) {
                currentRow = new LinearLayout(ctx);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i + perRow < keys.size()) {
                    rlp.bottomMargin = dp(ctx, 6);
                }
                currentRow.setLayoutParams(rlp);
                keyRowsWrap.addView(currentRow);
            }
            final String key = keys.get(i);
            TextView chip = createChip(ctx, key, key.equals(selectedKey[0]));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(ctx, 32), 1f);
            if ((i % perRow) < perRow - 1) {
                clp.rightMargin = dp(ctx, 6);
            }
            chip.setLayoutParams(clp);
            chip.setTextSize(11f);
            chip.setOnClickListener(v -> {
                selectedKey[0] = key;
                tvChosen.setText(uiText(R.string.ui_selected_key) + key);
                for (int k = 0; k < keyChips.size(); k++) {
                    styleChip(ctx, keyChips.get(k), keys.get(k).equals(selectedKey[0]));
                }
            });
            keyChips.add(chip);
            currentRow.addView(chip);
        }

        ScrollView keyScroll = new ScrollView(ctx);
        keyScroll.setVerticalScrollBarEnabled(true);
        keyScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 165)));
        keyScroll.addView(keyRowsWrap);
        panel.body.addView(keyScroll);

        addDialogActions(ctx, panel, uiText(R.string.ui_cancel_196), uiText(R.string.ui_save_shortcut), ACCENT_BLUE, () -> {
            List<String> mods = new ArrayList<>();
            for (int i = 0; i < modCodes.length; i++) {
                if (modStates[i]) {
                    mods.add(modCodes[i]);
                }
            }
            String modStr = TextUtils.join(",", mods);
            String label = etLabel.getText().toString().trim();
            if (label.isEmpty()) {
                label = modStr.isEmpty() ? selectedKey[0] : modStr + "+" + selectedKey[0];
            }
            panel.dialog.dismiss();
            if (callback != null) {
                callback.onCreated(new ShortcutBinding("", label, modStr, selectedKey[0]));
            }
        });
        panel.dialog.show();
    }

    public static void showEditElement(Context ctx, ControlElement element, ElementUpdatedCallback callback) {
        if (element == null) {
            return;
        }
        String kindDesc = describeKind(element.kind);
        Panel panel = createPanel(ctx, uiText(R.string.ui_item_properties),
                kindDesc + " • Kod: " + element.code, 430);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_display_label)));
        EditText etLabel = createInput(ctx, uiText(R.string.ui_key_label));
        etLabel.setText(element.label);
        etLabel.setSelection(element.label != null ? element.label.length() : 0);
        panel.body.addView(etLabel);

        final boolean supportsShape = isShapeEditable(element.kind);
        final boolean[] chosenCircle = {element.circle};
        if (supportsShape) {
            panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_shape)));
            LinearLayout shapeRow = new LinearLayout(ctx);
            shapeRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.bottomMargin = dp(ctx, 10);
            shapeRow.setLayoutParams(slp);

            final TextView chipCircle = createChip(ctx, uiText(R.string.ui_circle), chosenCircle[0]);
            final TextView chipRect = createChip(ctx, uiText(R.string.ui_pill_rectangle), !chosenCircle[0]);

            LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f);
            c1.rightMargin = dp(ctx, 8);
            chipCircle.setLayoutParams(c1);
            chipRect.setLayoutParams(new LinearLayout.LayoutParams(0, dp(ctx, 36), 1f));

            chipCircle.setOnClickListener(v -> {
                chosenCircle[0] = true;
                styleChip(ctx, chipCircle, true);
                styleChip(ctx, chipRect, false);
            });
            chipRect.setOnClickListener(v -> {
                chosenCircle[0] = false;
                styleChip(ctx, chipCircle, false);
                styleChip(ctx, chipRect, true);
            });

            shapeRow.addView(chipCircle);
            shapeRow.addView(chipRect);
            panel.body.addView(shapeRow);
        }

        final int[] chosenColor = {element.colorHex != 0 ? element.colorHex : ACCENT_BLUE};
        if (!GamepadProfile.KIND_TOUCH_LOOK.equals(element.kind)) {
            panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_accent_color)));
            LinearLayout colorRow = new LinearLayout(ctx);
            colorRow.setOrientation(LinearLayout.HORIZONTAL);
            colorRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            crlp.bottomMargin = dp(ctx, 12);
            colorRow.setLayoutParams(crlp);

            final List<View> swatchViews = new ArrayList<>();
            for (int i = 0; i < ACCENT_SWATCHES.length; i++) {
                final int swatchColor = ACCENT_SWATCHES[i];
                View swatch = new View(ctx);
                LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32));
                if (i < ACCENT_SWATCHES.length - 1) {
                    swLp.rightMargin = dp(ctx, 10);
                }
                swatch.setLayoutParams(swLp);
                styleColorSwatch(ctx, swatch, swatchColor, swatchColor == chosenColor[0]);
                swatch.setOnClickListener(v -> {
                    chosenColor[0] = swatchColor;
                    for (int k = 0; k < swatchViews.size(); k++) {
                        styleColorSwatch(ctx, swatchViews.get(k), ACCENT_SWATCHES[k], ACCENT_SWATCHES[k] == chosenColor[0]);
                    }
                });
                swatchViews.add(swatch);
                colorRow.addView(swatch);
            }
            panel.body.addView(colorRow);
        }

        TextView btnResetScale = new TextView(ctx);
        btnResetScale.setText(String.format(Locale.US, uiText(R.string.ui_reset_size_now_2fx_1_0x), element.scale));
        btnResetScale.setTextColor(TEXT_SECONDARY);
        btnResetScale.setTextSize(12f);
        btnResetScale.setGravity(Gravity.CENTER);
        btnResetScale.setBackground(makeBox(ctx, BG_INPUT, BORDER_SUBTLE, 10));
        btnResetScale.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9));
        LinearLayout.LayoutParams rslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rslp.bottomMargin = dp(ctx, 6);
        btnResetScale.setLayoutParams(rslp);
        final boolean[] resetScaleRequested = {false};
        btnResetScale.setOnClickListener(v -> {
            resetScaleRequested[0] = true;
            btnResetScale.setText(uiText(R.string.ui_size_will_reset_to_1_00x_when_saved));
            btnResetScale.setTextColor(ACCENT_BLUE);
        });
        panel.body.addView(btnResetScale);

        addDialogActions(ctx, panel, uiText(R.string.ui_cancel_196), uiText(R.string.ui_apply), ACCENT_BLUE, () -> {
            String newLabel = etLabel.getText().toString().trim();
            if (!newLabel.isEmpty()) {
                element.label = newLabel;
            }
            if (supportsShape) {
                element.circle = chosenCircle[0];
            }
            element.colorHex = chosenColor[0];
            if (resetScaleRequested[0]) {
                element.scale = 1.0f;
            }
            panel.dialog.dismiss();
            if (callback != null) {
                callback.onUpdated();
            }
        });
        panel.dialog.show();
    }

    public static void showAddElement(Context ctx, List<ShortcutBinding> shortcuts, ElementSelectedCallback callback) {
        Panel panel = createPanel(ctx, uiText(R.string.ui_add_item_or_shortcut),
                uiText(R.string.ui_tap_a_control_to_add_it_then_position_it_on_the_ca), 520);

        if (shortcuts != null && !shortcuts.isEmpty()) {
            panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_saved_shortcuts)));
            for (ShortcutBinding sc : shortcuts) {
                ControlElement el = new ControlElement(
                        UUID.randomUUID().toString(),
                        GamepadProfile.KIND_SHORTCUT,
                        sc.getCommandPayload(),
                        sc.getLabel(),
                        0.5f, 0.35f, 1.0f, ACCENT_BLUE, false
                );
                panel.body.addView(createElementPickerRow(ctx, el, sc.getDisplayCombo(), panel.dialog, callback));
            }
        }

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_sticks_d_pad_and_camera)));
        ControlElement[] primaryItems = {
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_STICK_L, "L", "L", 0.2f, 0.55f, 1.0f, ACCENT_BLUE, true),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_STICK_R, "R", "R", 0.72f, 0.65f, 1.0f, ACCENT_BLUE, true),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_TOUCH_LOOK, "LOOK", uiText(R.string.ui_camera), 0.55f, 0.52f, 1.0f, TEXT_SECONDARY, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_DPAD, "DPAD", "D-Pad", 0.3f, 0.7f, 1.0f, ACCENT_BLUE, true)
        };
        String[] primaryNames = {uiText(R.string.ui_left_stick_l), uiText(R.string.ui_right_stick_r), uiText(R.string.ui_camera_area), uiText(R.string.ui_d_pad)};
        String[] primarySub = {uiText(R.string.ui_movement_axis), uiText(R.string.ui_look_axis), uiText(R.string.ui_touch_look), uiText(R.string.ui_4_way_control)};
        addTwoColumnPickerGrid(ctx, primaryItems, primaryNames, primarySub, panel.body, panel.dialog, callback);

        panel.body.addView(createFieldLabel(ctx, uiText(R.string.ui_console_buttons)));
        ControlElement[] buttons = {
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "A", "A", 0.5f, 0.5f, 1.0f, STATUS_GREEN, true),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "B", "B", 0.5f, 0.5f, 1.0f, STATUS_RED, true),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "X", "X", 0.5f, 0.5f, 1.0f, ACCENT_BLUE, true),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "Y", "Y", 0.5f, 0.5f, 1.0f, 0xFFF59E0B, true),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "LB", "LB", 0.5f, 0.5f, 1.0f, ACCENT_BLUE, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "RB", "RB", 0.5f, 0.5f, 1.0f, ACCENT_BLUE, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_TRIGGER_LT, "LT", "LT", 0.5f, 0.5f, 1.0f, ACCENT_BLUE, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_TRIGGER_RT, "RT", "RT", 0.5f, 0.5f, 1.0f, STATUS_RED, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "BACK", "BACK", 0.5f, 0.5f, 1.0f, TEXT_SECONDARY, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "START", "START", 0.5f, 0.5f, 1.0f, TEXT_SECONDARY, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "L3", "L3", 0.5f, 0.5f, 1.0f, TEXT_SECONDARY, false),
                new ControlElement(UUID.randomUUID().toString(), GamepadProfile.KIND_BTN, "R3", "R3", 0.5f, 0.5f, 1.0f, TEXT_SECONDARY, false)
        };
        String[] btnTitles = {uiText(R.string.ui_a_button), uiText(R.string.ui_b_button), uiText(R.string.ui_x_button), uiText(R.string.ui_y_button), "LB", "RB", uiText(R.string.ui_lt_trigger), uiText(R.string.ui_rt_trigger), "BACK", "START", uiText(R.string.ui_l3_press), uiText(R.string.ui_r3_press)};
        String[] btnSubs = {uiText(R.string.ui_green_circle), uiText(R.string.ui_red_circle), uiText(R.string.ui_blue_circle), uiText(R.string.ui_amber_circle), uiText(R.string.ui_top_left), uiText(R.string.ui_top_right), uiText(R.string.ui_left_trigger), uiText(R.string.ui_right_trigger), uiText(R.string.ui_back_menu), uiText(R.string.ui_start), uiText(R.string.ui_left_stick), uiText(R.string.ui_right_stick)};
        addTwoColumnPickerGrid(ctx, buttons, btnTitles, btnSubs, panel.body, panel.dialog, callback);

        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setPadding(0, dp(ctx, 8), 0, 0);
        TextView btnClose = createPillButton(ctx, uiText(R.string.ui_close), BG_INPUT, BORDER_SUBTLE, TEXT_SECONDARY);
        btnClose.setOnClickListener(v -> panel.dialog.dismiss());
        footer.addView(btnClose);
        panel.root.addView(footer);

        panel.dialog.show();
    }

    private static void addTwoColumnPickerGrid(
            Context ctx,
            ControlElement[] elements,
            String[] titles,
            String[] subs,
            LinearLayout parent,
            Dialog dialog,
            ElementSelectedCallback callback
    ) {
        for (int i = 0; i < elements.length; i += 2) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(ctx, 8);
            row.setLayoutParams(rlp);

            View first = createCompactPickerCard(ctx, elements[i], titles[i], subs[i], dialog, callback);
            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp1.rightMargin = dp(ctx, 8);
            first.setLayoutParams(lp1);
            row.addView(first);

            if (i + 1 < elements.length) {
                View second = createCompactPickerCard(ctx, elements[i + 1], titles[i + 1], subs[i + 1], dialog, callback);
                second.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(second);
            } else {
                View spacer = new View(ctx);
                spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
                row.addView(spacer);
            }
            parent.addView(row);
        }
    }

    private static View createCompactPickerCard(
            Context ctx,
            ControlElement el,
            String title,
            String subtitle,
            Dialog dialog,
            ElementSelectedCallback callback
    ) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(makeInteractiveBox(ctx, BG_INPUT, BORDER_SUBTLE, 12));
        card.setPadding(dp(ctx, 10), dp(ctx, 9), dp(ctx, 10), dp(ctx, 9));

        card.addView(createPreviewBadge(ctx, el));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(ctx, 10);
        textCol.setLayoutParams(tlp);

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextColor(TEXT_PRIMARY);
        tvTitle.setTextSize(12.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        tvTitle.setMaxLines(1);

        TextView tvSub = new TextView(ctx);
        tvSub.setText(subtitle);
        tvSub.setTextColor(TEXT_MUTED);
        tvSub.setTextSize(10.5f);
        tvSub.setMaxLines(1);

        textCol.addView(tvTitle);
        textCol.addView(tvSub);
        card.addView(textCol);

        card.setOnClickListener(v -> {
            dialog.dismiss();
            if (callback != null) {
                callback.onSelected(el);
            }
        });
        return card;
    }

    private static View createElementPickerRow(
            Context ctx,
            ControlElement el,
            String combo,
            Dialog dialog,
            ElementSelectedCallback callback
    ) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(makeInteractiveBox(ctx, BG_INPUT, BORDER_SUBTLE, 12));
        row.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 8);
        row.setLayoutParams(lp);

        row.addView(createPreviewBadge(ctx, el));

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(el.label);
        tvTitle.setTextColor(TEXT_PRIMARY);
        tvTitle.setTextSize(13f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(ctx, 10);
        tvTitle.setLayoutParams(tlp);
        row.addView(tvTitle);

        TextView tvCombo = new TextView(ctx);
        tvCombo.setText(combo);
        tvCombo.setTextColor(ACCENT_BLUE);
        tvCombo.setTextSize(11f);
        tvCombo.setTypeface(null, Typeface.BOLD);
        tvCombo.setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4));
        tvCombo.setBackground(makeBox(ctx, 0x223B82F6, 0x553B82F6, 8));
        row.addView(tvCombo);

        row.setOnClickListener(v -> {
            dialog.dismiss();
            if (callback != null) {
                callback.onSelected(el);
            }
        });
        return row;
    }

    private static View createPreviewBadge(Context ctx, ControlElement el) {
        TextView badge = new TextView(ctx);
        int size = dp(ctx, 30);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
        badge.setLayoutParams(lp);
        badge.setGravity(Gravity.CENTER);
        badge.setTextSize(10f);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(TEXT_PRIMARY);

        String shortTxt = el.label != null ? el.label : el.code;
        if (GamepadProfile.KIND_TOUCH_LOOK.equals(el.kind)) {
            shortTxt = "CAM";
        } else if (GamepadProfile.KIND_DPAD.equals(el.kind)) {
            shortTxt = "+";
        } else if (shortTxt.length() > 3) {
            shortTxt = shortTxt.substring(0, 3);
        }
        badge.setText(shortTxt);

        int accent = el.colorHex != 0 ? el.colorHex : ACCENT_BLUE;
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(0x22000000 | (accent & 0x00FFFFFF));
        gd.setStroke(dp(ctx, 1), accent);
        gd.setCornerRadius(el.circle ? dp(ctx, 15) : dp(ctx, 8));
        badge.setBackground(gd);
        return badge;
    }

    private static boolean isShapeEditable(String kind) {
        return GamepadProfile.KIND_BTN.equals(kind)
                || GamepadProfile.KIND_TRIGGER_LT.equals(kind)
                || GamepadProfile.KIND_TRIGGER_RT.equals(kind)
                || GamepadProfile.KIND_SHORTCUT.equals(kind);
    }

    private static String describeKind(String kind) {
        if (GamepadProfile.KIND_STICK_L.equals(kind)) return uiText(R.string.ui_left_stick);
        if (GamepadProfile.KIND_STICK_R.equals(kind)) return uiText(R.string.ui_right_stick);
        if (GamepadProfile.KIND_DPAD.equals(kind)) return uiText(R.string.ui_d_pad_306);
        if (GamepadProfile.KIND_TOUCH_LOOK.equals(kind)) return uiText(R.string.ui_camera_area);
        if (GamepadProfile.KIND_TRIGGER_LT.equals(kind)) return uiText(R.string.ui_left_trigger_lt);
        if (GamepadProfile.KIND_TRIGGER_RT.equals(kind)) return uiText(R.string.ui_right_trigger_rt);
        if (GamepadProfile.KIND_SHORTCUT.equals(kind)) return uiText(R.string.ui_desktop_shortcut);
        return uiText(R.string.ui_gamepad_button);
    }

    private static final class Panel {
        final Dialog dialog;
        final LinearLayout root;
        final LinearLayout body;

        Panel(Dialog dialog, LinearLayout root, LinearLayout body) {
            this.dialog = dialog;
            this.root = root;
            this.body = body;
        }
    }

    private static Panel createPanel(Context ctx, String title, String subtitle, int maxWidthDp) {
        Dialog dialog = new Dialog(ctx);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout outer = new FrameLayout(ctx);
        outer.setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16));

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(makeBox(ctx, BG_SURFACE, BORDER_SUBTLE, 20));
        card.setPadding(dp(ctx, 18), dp(ctx, 16), dp(ctx, 18), dp(ctx, 16));
        card.setElevation(dp(ctx, 12));

        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextColor(TEXT_PRIMARY);
        tvTitle.setTextSize(16f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        card.addView(tvTitle);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = new TextView(ctx);
            tvSub.setText(subtitle);
            tvSub.setTextColor(TEXT_SECONDARY);
            tvSub.setTextSize(12f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(ctx, 4);
            slp.bottomMargin = dp(ctx, 12);
            tvSub.setLayoutParams(slp);
            card.addView(tvSub);
        }

        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(true);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scroll.setLayoutParams(scrollLp);

        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body);
        card.addView(scroll);

        int screenW = ctx.getResources().getDisplayMetrics().widthPixels;
        int targetW = Math.min(screenW - dp(ctx, 32), dp(ctx, maxWidthDp));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                targetW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        outer.addView(card, cardLp);

        dialog.setContentView(outer);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams wlp = window.getAttributes();
            wlp.dimAmount = 0.68f;
            window.setAttributes(wlp);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        return new Panel(dialog, card, body);
    }

    private static void addDialogActions(
            Context ctx,
            Panel panel,
            String negativeText,
            String positiveText,
            int positiveColor,
            Runnable onPositive
    ) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(ctx, 14);
        row.setLayoutParams(rlp);

        TextView btnNeg = createPillButton(ctx, negativeText, BG_INPUT, BORDER_SUBTLE, TEXT_SECONDARY);
        btnNeg.setOnClickListener(v -> panel.dialog.dismiss());
        row.addView(btnNeg);

        TextView btnPos = createPillButton(ctx, positiveText, positiveColor, positiveColor, TEXT_PRIMARY);
        LinearLayout.LayoutParams plp = (LinearLayout.LayoutParams) btnPos.getLayoutParams();
        plp.leftMargin = dp(ctx, 8);
        btnPos.setOnClickListener(v -> onPositive.run());
        row.addView(btnPos);

        panel.root.addView(row);
    }

    private static TextView createFieldLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(TEXT_SECONDARY);
        tv.setTextSize(11.5f);
        tv.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(ctx, 4);
        lp.bottomMargin = dp(ctx, 6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static EditText createInput(Context ctx, String hint) {
        EditText et = new EditText(ctx);
        et.setHint(hint);
        et.setHintTextColor(TEXT_MUTED);
        et.setTextColor(TEXT_PRIMARY);
        et.setTextSize(13.5f);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        et.setBackground(makeBox(ctx, BG_INPUT, BORDER_SUBTLE, 12));
        et.setPadding(dp(ctx, 14), dp(ctx, 11), dp(ctx, 14), dp(ctx, 11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(ctx, 10);
        et.setLayoutParams(lp);
        return et;
    }

    private static TextView createChip(Context ctx, String text, boolean selected) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(12f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(dp(ctx, 8), 0, dp(ctx, 8), 0);
        styleChip(ctx, tv, selected);
        return tv;
    }

    private static void styleChip(Context ctx, TextView tv, boolean selected) {
        if (selected) {
            tv.setBackground(makeBox(ctx, 0x333B82F6, ACCENT_BLUE, 10));
            tv.setTextColor(TEXT_PRIMARY);
        } else {
            tv.setBackground(makeBox(ctx, BG_INPUT, BORDER_SUBTLE, 10));
            tv.setTextColor(TEXT_SECONDARY);
        }
    }

    private static void styleSelectableContainer(Context ctx, LinearLayout box, boolean selected) {
        box.setBackground(makeInteractiveBox(ctx, selected ? 0x263B82F6 : BG_INPUT, selected ? ACCENT_BLUE : BORDER_SUBTLE, 12));
    }

    private static void styleColorSwatch(Context ctx, View swatch, int color, boolean selected) {
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color);
        gd.setStroke(dp(ctx, selected ? 3 : 1), selected ? TEXT_PRIMARY : BORDER_SUBTLE);
        swatch.setBackground(gd);
    }

    private static TextView createPillButton(Context ctx, String text, int fillColor, int strokeColor, int textColor) {
        TextView btn = new TextView(ctx);
        btn.setText(text);
        btn.setTextColor(textColor);
        btn.setTextSize(12.5f);
        btn.setTypeface(null, Typeface.BOLD);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(ctx, 16), dp(ctx, 9), dp(ctx, 16), dp(ctx, 9));
        btn.setBackground(makeInteractiveBox(ctx, fillColor, strokeColor, 11));
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return btn;
    }

    private static GradientDrawable makeBox(Context ctx, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setStroke(dp(ctx, 1), strokeColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        return gd;
    }

    private static android.graphics.drawable.Drawable makeInteractiveBox(
            Context ctx, int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable content = makeBox(ctx, fillColor, strokeColor, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, content);
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }
}
