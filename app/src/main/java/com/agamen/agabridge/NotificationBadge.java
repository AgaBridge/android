package com.agamen.agabridge;

import com.agamen.agabridge.model.NotificationEntry;
import java.util.List;

/** Desktop notifications received after the last visit to the inbox. */
final class NotificationBadge {
    final int count;
    final long latest;

    NotificationBadge(List<NotificationEntry> items, long readThrough) {
        int unread = 0;
        long newest = readThrough;
        for (NotificationEntry item : items) {
            if (!NotificationEntry.SOURCE_DESKTOP.equals(item.getSource())) continue;
            newest = Math.max(newest, item.getTimestampEpochMs());
            if (item.getTimestampEpochMs() > readThrough) unread++;
        }
        count = unread;
        latest = newest;
    }
}
