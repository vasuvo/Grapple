package io.terslenk.grapple.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** ATDisc (C11): the numbers a serrated hook carries. */
class SerratedHookTest {

    @Test
    void noSecondsNoSerratedHook() {
        assertNull(SerratedHook.from(null, 1.0, 0.15, 10.0));
        assertNull(SerratedHook.from(0.0, 1.0, 0.15, 10.0));
        assertNull(SerratedHook.from(Double.NaN, 1.0, 0.15, 10.0));
    }

    @Test
    void theValhallaUpgradesNumbers() {
        SerratedHook s = SerratedHook.from(5.0, 1.0, 0.15, 10.0);
        assertEquals(100, s.ticks());
        assertEquals(200, s.cooldownTicks());
        assertEquals(1.15, s.damageMultiplier(), 1e-9);
        assertEquals(1.0, s.bleedDamage());
    }

    @Test
    void keptWithinLimits() {
        SerratedHook s = SerratedHook.from(999.0, 99.0, 5.0, 0.0);
        assertEquals(SerratedHook.MAX_SECONDS, s.seconds());
        assertEquals(SerratedHook.MAX_BLEED_DAMAGE, s.bleedDamage());
        assertEquals(SerratedHook.MAX_VULNERABILITY, s.vulnerability());
        assertEquals(SerratedHook.MIN_COOLDOWN, s.cooldown());
        SerratedHook missing = SerratedHook.from(5.0, null, -1.0, null);
        assertEquals(0.0, missing.bleedDamage());
        assertEquals(0.0, missing.vulnerability());
    }

    @Test
    void cooldown() {
        assertTrue(SerratedHook.ready(null, 100, 200));
        assertFalse(SerratedHook.ready(100L, 299, 200));
        assertTrue(SerratedHook.ready(100L, 300, 200));
    }

    @Test
    void bleedHitsAtOnceThenEveryInterval() {
        assertEquals(3, SerratedHook.bleedHits(100, 40)); // 0, 40, 80
        assertEquals(1, SerratedHook.bleedHits(40, 40));
        assertEquals(2, SerratedHook.bleedHits(41, 40));
        assertEquals(0, SerratedHook.bleedHits(0, 40));
    }
}
