package com.agamen.agabridge.service;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class PhoneBatteryLevelTest {
    @Test public void convertsAndRoundsAndroidBatteryReadings() {
        assertEquals(0, PhoneBatteryLevel.percent(0, 100));
        assertEquals(73, PhoneBatteryLevel.percent(73, 100));
        assertEquals(67, PhoneBatteryLevel.percent(2, 3));
        assertEquals(100, PhoneBatteryLevel.percent(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @Test public void rejectsInvalidMeasurements() {
        assertEquals(-1, PhoneBatteryLevel.percent(-1, 100));
        assertEquals(-1, PhoneBatteryLevel.percent(0, 0));
        assertEquals(-1, PhoneBatteryLevel.percent(101, 100));
    }
}
