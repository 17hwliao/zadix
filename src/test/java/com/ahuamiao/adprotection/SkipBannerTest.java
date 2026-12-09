package com.ahuamiao.adprotection;

import org.junit.Test;
import static org.junit.Assert.*;

public final class SkipBannerTest {
    @Test public void throttlesBackToBackDisplaysLikeGkd() {
        assertTrue(SkipBanner.allowShow(-1L, 1_000L));
        assertFalse(SkipBanner.allowShow(1_000L, 1_000L));
        assertFalse(SkipBanner.allowShow(1_000L, 3_000L));
        assertFalse(SkipBanner.allowShow(1_000L, 3_100L));
        assertTrue(SkipBanner.allowShow(1_000L, 3_101L));
    }

    @Test public void placesPillAtTwelvePercentAboveBottom() {
        assertEquals(288, SkipBanner.bottomOffsetPx(2400));
        assertEquals(0, SkipBanner.bottomOffsetPx(0));
        assertEquals(0, SkipBanner.bottomOffsetPx(-100));
    }
}
