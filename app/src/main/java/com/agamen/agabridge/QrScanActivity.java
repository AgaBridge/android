package com.agamen.agabridge;

import static com.agamen.brand.Language.uiText;

import android.content.Intent;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.HapticFeedbackConstants;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.DecodeHintType;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;
import com.journeyapps.barcodescanner.DefaultDecoderFactory;
import com.journeyapps.barcodescanner.Size;
import com.journeyapps.barcodescanner.camera.CameraSettings;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Dikey modda sabitlenen, merkezde genis tarama alanli ve yuksek duyarlilikli ozel QR tarama ekrani.
 */
public class QrScanActivity extends AppCompatActivity {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(com.agamen.brand.Language.wrap(base));
    }

    public static final String EXTRA_QR_RESULT = "qr_result";

    private DecoratedBarcodeView barcodeView;
    private MaterialButton btnToggleTorch;
    private boolean torchOn = false;
    private boolean handled = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        com.agamen.agabridge.ui.KaroTheme.apply(this);
        setContentView(R.layout.activity_qr_scan);

        barcodeView = findViewById(R.id.barcodeScannerView);
        btnToggleTorch = findViewById(R.id.btnToggleTorch);
        MaterialButton btnClose = findViewById(R.id.btnCloseScanner);

        // Varsayilan kirmizi cizgili gorunumu gizle; yerine merkezli QrOverlayView cizer.
        barcodeView.getViewFinder().setVisibility(View.GONE);
        barcodeView.setStatusText("");

        // Tarama alanini merkezdeki kareyle esmerkezli ve genis (%86) tutarak hizli okuma sagla.
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int scanSquarePx = (int) (Math.min(dm.widthPixels, dm.heightPixels) * 0.86f);
        barcodeView.getBarcodeView().setFramingRectSize(new Size(scanSquarePx, scanSquarePx));

        // Yalnizca QR_CODE + TRY_HARDER + MIXED (normal ve ters kontrast) ile monitorden hizli okuma.
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        hints.put(DecodeHintType.CHARACTER_SET, "UTF-8");
        barcodeView.getBarcodeView().setDecoderFactory(
                new DefaultDecoderFactory(
                        Collections.singletonList(BarcodeFormat.QR_CODE),
                        hints,
                        "UTF-8",
                        2
                )
        );

        CameraSettings cameraSettings = new CameraSettings();
        cameraSettings.setAutoFocusEnabled(true);
        cameraSettings.setFocusMode(CameraSettings.FocusMode.CONTINUOUS);
        cameraSettings.setExposureEnabled(true);
        cameraSettings.setMeteringEnabled(true);
        cameraSettings.setBarcodeSceneModeEnabled(true);
        barcodeView.getBarcodeView().setCameraSettings(cameraSettings);

        barcodeView.decodeContinuous(new BarcodeCallback() {
            @Override
            public void barcodeResult(BarcodeResult result) {
                if (handled || result == null || result.getText() == null) {
                    return;
                }
                String text = result.getText().trim();
                if (text.isEmpty()) {
                    return;
                }
                handled = true;
                barcodeView.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
                Intent data = new Intent();
                data.putExtra(EXTRA_QR_RESULT, text);
                setResult(RESULT_OK, data);
                finish();
            }
        });

        btnClose.setOnClickListener(v -> finish());
        btnToggleTorch.setOnClickListener(v -> {
            torchOn = !torchOn;
            if (torchOn) {
                barcodeView.setTorchOn();
                btnToggleTorch.setText(uiText(R.string.ui_flash_off));
            } else {
                barcodeView.setTorchOff();
                btnToggleTorch.setText(uiText(R.string.ui_flash_on));
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        barcodeView.resume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        barcodeView.pause();
    }
}
