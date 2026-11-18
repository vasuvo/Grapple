package io.terslenk.grapple.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EnergyPoolTest {

    @Test
    void drainSpendsAndStopsWhenEmpty() {
        EnergyPool pool = new EnergyPool(5);
        assertTrue(pool.drain(2.5, 0));
        assertTrue(pool.drain(2.5, 1));
        assertTrue(pool.isEmpty());
        assertFalse(pool.drain(2.5, 2), "an empty pool can't pay for another tick");
    }

    @Test
    void drainSpendsTheLastBitOfEnergy() {
        EnergyPool pool = new EnergyPool(1);
        assertTrue(pool.drain(2.5, 0), "the last scrap still buys a tick");
        assertEquals(0, pool.value(), 1e-9);
    }

    @Test
    void trySpendIsAllOrNothing() {
        EnergyPool pool = new EnergyPool(10);
        assertFalse(pool.trySpend(15, 0));
        assertEquals(10, pool.value(), 1e-9);
        assertTrue(pool.trySpend(10, 0));
        assertEquals(0, pool.value(), 1e-9);
        assertTrue(pool.trySpend(0, 0), "free actions always succeed");
    }

    @Test
    void regenWaitsForDelayAfterSpending() {
        EnergyPool pool = new EnergyPool(50);
        pool.drain(10, 100);
        pool.regen(110, 1, 20, 100);
        assertEquals(40, pool.value(), 1e-9, "no regen during the delay");
        pool.regen(120, 1, 20, 100);
        assertEquals(41, pool.value(), 1e-9);
    }

    @Test
    void regenStartsImmediatelyIfNeverSpent() {
        EnergyPool pool = new EnergyPool(50);
        pool.regen(0, 1, 20, 100);
        assertEquals(51, pool.value(), 1e-9);
    }

    @Test
    void regenCapsAtMax() {
        EnergyPool pool = new EnergyPool(99.9);
        pool.regen(0, 1, 0, 100);
        assertEquals(100, pool.value(), 1e-9);
    }

    @Test
    void freeDrainDoesNotPauseRegen() {
        EnergyPool pool = new EnergyPool(50);
        pool.drain(0, 100); // reel cost configured as 0
        pool.regen(101, 1, 20, 100);
        assertEquals(51, pool.value(), 1e-9);
    }

    @Test
    void fractionAndClamp() {
        EnergyPool pool = new EnergyPool(150);
        pool.clamp(100);
        assertEquals(1.0, pool.fraction(100), 1e-9);
        pool.drain(75, 0);
        assertEquals(0.25, pool.fraction(100), 1e-9);
    }
}
