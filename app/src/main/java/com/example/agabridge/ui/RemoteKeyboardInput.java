package com.example.agabridge.ui;

import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatEditText;

/**
 * Telefon sistem klavyesinden gelen karakterleri, silme ve ozel tuslari anlik yakalayan gizli girdi alani.
 */
public class RemoteKeyboardInput extends AppCompatEditText {
    public interface Listener {
        void onTextInput(String text);

        void onSpecialKey(String keyName);
    }

    private Listener listener;
    private boolean suppressWatcher = false;
    private String beforeSnapshot = "";

    public RemoteKeyboardInput(Context context) {
        this(context, null);
    }

    public RemoteKeyboardInput(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.appcompat.R.attr.editTextStyle);
    }

    public RemoteKeyboardInput(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        setSingleLine(true);
        setCursorVisible(false);
        setBackground(null);

        addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (!suppressWatcher) {
                    beforeSnapshot = s == null ? "" : s.toString();
                }
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (suppressWatcher || s == null) {
                    return;
                }
                String current = s.toString();
                int common = 0;
                int maxPrefix = Math.min(beforeSnapshot.length(), current.length());
                while (common < maxPrefix && beforeSnapshot.charAt(common) == current.charAt(common)) {
                    common++;
                }

                int deleted = beforeSnapshot.length() - common;
                String added = current.substring(common);

                if (listener != null) {
                    for (int i = 0; i < deleted; i++) {
                        listener.onSpecialKey("BACKSPACE");
                    }
                    if (!added.isEmpty()) {
                        listener.onTextInput(added);
                    }
                }

                if (current.length() > 80) {
                    suppressWatcher = true;
                    s.clear();
                    beforeSnapshot = "";
                    suppressWatcher = false;
                } else {
                    beforeSnapshot = current;
                }
            }
        });

        setOnEditorActionListener((v, actionId, event) -> {
            if (event == null && listener != null) {
                listener.onSpecialKey("ENTER");
                return true;
            }
            return true;
        });
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    public void clearBufferQuietly() {
        Editable text = getText();
        if (text != null && text.length() > 0) {
            suppressWatcher = true;
            text.clear();
            beforeSnapshot = "";
            suppressWatcher = false;
        }
    }

    @Nullable
    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        InputConnection base = super.onCreateInputConnection(outAttrs);
        if (base == null) {
            return null;
        }
        outAttrs.imeOptions |= EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        return new BridgeInputConnection(base, true);
    }

    private final class BridgeInputConnection extends InputConnectionWrapper {
        BridgeInputConnection(InputConnection target, boolean mutable) {
            super(target, mutable);
        }

        @Override
        public boolean deleteSurroundingText(int beforeLength, int afterLength) {
            Editable current = getText();
            int len = current == null ? 0 : current.length();
            if (len == 0 && beforeLength > 0 && listener != null) {
                for (int i = 0; i < beforeLength; i++) {
                    listener.onSpecialKey("BACKSPACE");
                }
                return true;
            }
            boolean handled = super.deleteSurroundingText(beforeLength, afterLength);
            if (!handled && beforeLength > 0 && listener != null) {
                for (int i = 0; i < beforeLength; i++) {
                    listener.onSpecialKey("BACKSPACE");
                }
                return true;
            }
            return handled;
        }

        @Override
        public boolean sendKeyEvent(KeyEvent event) {
            if (event != null && event.getAction() == KeyEvent.ACTION_DOWN) {
                int code = event.getKeyCode();
                if (code == KeyEvent.KEYCODE_DEL) {
                    Editable current = getText();
                    if (current == null || current.length() == 0) {
                        if (listener != null) {
                            listener.onSpecialKey("BACKSPACE");
                        }
                        return true;
                    }
                } else if (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                    if (listener != null) {
                        listener.onSpecialKey("ENTER");
                    }
                    return true;
                } else if (code == KeyEvent.KEYCODE_TAB) {
                    if (listener != null) {
                        listener.onSpecialKey("TAB");
                    }
                    return true;
                }
            }
            return super.sendKeyEvent(event);
        }
    }
}
