package com.example.agabridge.model;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Masaustunden alinan ve Downloads klasorune indirilmeye hazir dosyayi temsil eder.
 */
public final class ReceivedFileEntry {
    private static final SimpleDateFormat TIME_FORMAT = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    private final String fileName;
    private final long sizeBytes;
    private final String localPath;
    private final String mimeType;
    private final long timestampEpochMs;
    private final boolean downloaded;

    public ReceivedFileEntry(
            String fileName,
            long sizeBytes,
            String localPath,
            String mimeType,
            long timestampEpochMs,
            boolean downloaded
    ) {
        this.fileName = fileName;
        this.sizeBytes = sizeBytes;
        this.localPath = localPath;
        this.mimeType = mimeType;
        this.timestampEpochMs = timestampEpochMs;
        this.downloaded = downloaded;
    }

    public ReceivedFileEntry withDownloaded(boolean newDownloaded) {
        return new ReceivedFileEntry(fileName, sizeBytes, localPath, mimeType, timestampEpochMs, newDownloaded);
    }

    public String getFileName() {
        return fileName;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getLocalPath() {
        return localPath;
    }

    public String getMimeType() {
        return mimeType;
    }

    public long getTimestampEpochMs() {
        return timestampEpochMs;
    }

    public boolean isDownloaded() {
        return downloaded;
    }

    public String getTimeText() {
        synchronized (TIME_FORMAT) {
            return TIME_FORMAT.format(new Date(timestampEpochMs));
        }
    }

    public String getFormattedSize() {
        if (sizeBytes < 1024) {
            return sizeBytes + " B";
        }
        double kb = sizeBytes / 1024.0;
        if (kb < 1024) {
            return String.format(Locale.getDefault(), "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        return String.format(Locale.getDefault(), "%.2f MB", mb);
    }
}
