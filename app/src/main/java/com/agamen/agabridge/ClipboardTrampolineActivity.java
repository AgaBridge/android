package com.agamen.agabridge;

import static com.agamen.brand.Language.uiText;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;
import androidx.core.content.ContextCompat;
import com.agamen.agabridge.service.BridgeService;

/**
 * Bildirimdeki "Panoyu Gonder" butonuna basildiginda anlik pencere odagi alip
 * Android 10+ pano erisim kisitlamasini asarak panoyu BridgeService'e ileten seffaf aktivite.
 */
public class ClipboardTrampolineActivity extends Activity {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(com.agamen.brand.Language.wrap(base));
    }

    private boolean handled = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
        } else {
            overridePendingTransition(0, 0);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus || handled) {
            return;
        }
        handled = true;
        readAndSendClipboard();
        finish();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overridePendingTransition(0, 0);
        }
    }

    private void readAndSendClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()) {
            Toast.makeText(this, uiText(R.string.ui_phone_clipboard_is_empty), Toast.LENGTH_SHORT).show();
            return;
        }
        ClipData clip = clipboard.getPrimaryClip();
        if (clip == null || clip.getItemCount() == 0) {
            Toast.makeText(this, uiText(R.string.ui_no_clipboard_text_to_send), Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence seq = clip.getItemAt(0).coerceToText(this);
        String text = seq == null ? "" : seq.toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, uiText(R.string.ui_phone_clipboard_is_empty_2), Toast.LENGTH_SHORT).show();
            return;
        }

        Intent sendIntent = new Intent(this, BridgeService.class);
        sendIntent.setAction(BridgeService.ACTION_SEND_CLIPBOARD);
        sendIntent.putExtra(BridgeService.EXTRA_CLIPBOARD_TEXT, text);
        ContextCompat.startForegroundService(this, sendIntent);
    }
}
