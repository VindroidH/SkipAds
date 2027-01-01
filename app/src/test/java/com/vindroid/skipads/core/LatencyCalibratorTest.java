package com.vindroid.skipads.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LatencyCalibratorTest {
    @Test
    public void p90ReturnsFallbackUnderThreeSamples() {
        LatencyCalibrator c = new LatencyCalibrator(10);
        assertEquals(500, c.p90("a", 500));
        c.record("a", 1);
        c.record("a", 2);
        assertEquals(500, c.p90("a", 500));
    }

    @Test
    public void p90PicksNinetiethPercentile() {
        LatencyCalibrator c = new LatencyCalibrator(20);
        for (int i = 10; i >= 1; i--) c.record("a", i);
        assertEquals(9, c.p90("a", 0));
    }

    @Test
    public void windowDropsOldest() {
        LatencyCalibrator c = new LatencyCalibrator(5);
        for (int i = 1; i <= 10; i++) c.record("a", i);
        assertEquals(10, c.p90("a", 0));
    }

    @Test
    public void serializeRoundTrip() {
        LatencyCalibrator c = new LatencyCalibrator(5);
        c.record("menu", 10);
        c.record("menu", 20);
        c.record("menu", 30);
        c.record("bad\tkey\nx", 7);
        String s = c.serialize();
        assertTrue(s.contains("menu\t10,20,30"));
        LatencyCalibrator d = LatencyCalibrator.deserialize(s + "\nbasura\n\nk\tx,y\n", 5);
        assertEquals(s, d.serialize());
        assertEquals(30, d.p90("menu", 0));
        assertEquals("", LatencyCalibrator.deserialize(null, 5).serialize());
    }
}
