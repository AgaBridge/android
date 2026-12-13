package com.example.agabridge.model;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Mobil uygulamadaki kalici pano gecmisi ogesi.
 */
public final class ClipboardEntry {
    private static final SimpleDateFormat TIME_FORMAT = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    private final String content;
    private final boolean fromDesktop;
    private final long timestampEpochMs;

    public ClipboardEntry(String content, boolean fromDesktop, long timestampEpochMs) {
        this.content = content;
        this.fromDesktop = fromDesktop;
        this.timestampEpochMs = timestampEpochMs;
    }

    public String getContent() {
        return content;
    }

    public boolean isFromDesktop() {
        return fromDesktop;
    }

    public long getTimestampEpochMs() {
        return timestampEpochMs;
    }

    public String getTimeText() {
        synchronized (TIME_FORMAT) {
            return TIME_FORMAT.format(new Date(timestampEpochMs));
        }
    }
}
