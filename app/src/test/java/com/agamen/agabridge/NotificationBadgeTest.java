package com.agamen.agabridge;

import com.agamen.agabridge.model.NotificationEntry;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class NotificationBadgeTest {
    private NotificationEntry entry(String source, long time) {
        return new NotificationEntry("", "", "", "", source, time);
    }

    @Test public void countsOnlyNewDesktopEntries() {
        var items = Arrays.asList(entry(NotificationEntry.SOURCE_PHONE, 45),
                entry(NotificationEntry.SOURCE_DESKTOP, 40), entry(NotificationEntry.SOURCE_DESKTOP, 20),
                entry(NotificationEntry.SOURCE_DESKTOP, 30));
        NotificationBadge badge = new NotificationBadge(items, 20);
        assertEquals(2, badge.count);
        assertEquals(40, badge.latest);
        assertEquals(0, new NotificationBadge(items, badge.latest).count);
    }

    @Test public void clearingHistoryKeepsReadPosition() {
        NotificationBadge badge = new NotificationBadge(Collections.emptyList(), 20);
        assertEquals(0, badge.count);
        assertEquals(20, badge.latest);
    }
}
