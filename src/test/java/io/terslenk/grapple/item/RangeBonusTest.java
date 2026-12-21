package io.terslenk.grapple.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** ATDisc (C10): the range bonus an upgraded hook carries. */
class RangeBonusTest {

    @Test
    void noBonusKeepsTheConfiguredRange() {
        assertEquals(56.0, RangeBonus.range(56.0, 0.0));
        assertEquals(56.0, RangeBonus.range(56.0, -0.5));
        assertEquals(56.0, RangeBonus.range(56.0, Double.NaN));
    }

    @Test
    void theSnatcherLineGivesHalfMore() {
        assertEquals(84.0, RangeBonus.range(56.0, 0.5), 1e-9);
    }

    @Test
    void atMostDouble() {
        assertEquals(112.0, RangeBonus.range(56.0, 5.0), 1e-9);
    }

    @Test
    void snapDistanceKeepsItsMargin() {
        assertEquals(80.0, RangeBonus.snapDistance(80.0, 56.0, 56.0), 1e-9);
        assertEquals(108.0, RangeBonus.snapDistance(80.0, 56.0, 84.0), 1e-9);
    }
}
