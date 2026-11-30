package com.example.viby.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class HoldToSeekTest {

    private static final long TRACK = 200_000L;

    @Test
    public void windsFasterTheLongerTheButtonIsHeld() {
        assertEquals(51_000, HoldToSeek.target(50_000, TRACK, 1, 0));
        assertEquals(52_000, HoldToSeek.target(50_000, TRACK, 1, 2_500));
        assertEquals(54_000, HoldToSeek.target(50_000, TRACK, 1, 6_000));
        assertEquals(46_000, HoldToSeek.target(50_000, TRACK, -1, 6_000));
    }

    @Test
    public void staysInsideTheTrack() {
        // holding "next" does not run into the next track, holding "previous" stops at 0:00
        assertEquals(TRACK - 1_000, HoldToSeek.target(TRACK - 500, TRACK, 1, 10_000));
        assertEquals(0, HoldToSeek.target(500, TRACK, -1, 10_000));
        // a stream without a known length is wound without the upper limit
        assertEquals(11_000, HoldToSeek.target(10_000, 0, 1, 0));
    }
}
