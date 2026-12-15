package io.terslenk.grapple.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.terslenk.grapple.config.GrappleSettings;
import io.terslenk.grapple.physics.EntityHookRules.Grappler;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class EntityHookRulesTest {

    static final GrappleSettings.EntityHook CFG = SwingPhysicsTest.DEFAULTS.entityHook();

    /** Vanilla hitbox sizes (width, height) and max health. */
    static Grappler of(double width, double height, double maxHealth) {
        return EntityHookRules.grappler(width, height, maxHealth, false, false, CFG);
    }

    @Test
    void smallCreaturesHangOnTheRope() {
        assertEquals(Grappler.TARGET, of(0.6, 1.95, 20), "zombie");
        assertEquals(Grappler.TARGET, of(0.6, 2.9, 40), "enderman: tall but thin");
        assertEquals(Grappler.TARGET, of(1.4, 0.9, 16), "spider");
        assertEquals(Grappler.TARGET, of(0.9, 1.4, 10), "cow");
        assertEquals(Grappler.TARGET, of(0.4, 0.7, 8), "chicken");
    }

    @Test
    void bigCreaturesAreTheAnchor() {
        assertEquals(Grappler.PLAYER, of(1.4, 2.7, 100), "iron golem");
        assertEquals(Grappler.PLAYER, of(1.95, 2.2, 100), "ravager");
        assertEquals(Grappler.PLAYER, of(0.9, 2.9, 500), "warden");
        assertEquals(Grappler.PLAYER, of(1.9975, 1.9975, 80), "elder guardian");
        assertEquals(Grappler.PLAYER, of(4.0, 4.0, 10), "ghast");
    }

    @Test
    void bossesAreTheAnchor() {
        assertEquals(Grappler.PLAYER, EntityHookRules.grappler(0.6, 1.8, 20, true, false, CFG));
    }

    @Test
    void playersAreAlwaysTheAnchor() {
        assertEquals(Grappler.PLAYER, EntityHookRules.grappler(0.6, 1.8, 20, false, true, CFG));
        assertEquals(Grappler.PLAYER, EntityHookRules.grappler(0.6, 0.6, 20, false, true, CFG), "crawling");
    }

    @Test
    void toughSmallCreaturesAreTheAnchor() {
        // e.g. a MythicMobs boss built on a zombie
        assertEquals(Grappler.PLAYER, of(0.6, 1.95, 300));
    }

    @Test
    void healthRuleCanBeTurnedOff() {
        GrappleSettings.EntityHook noHealth = new GrappleSettings.EntityHook(
                CFG.enabled(), CFG.damage(), CFG.cooldownTicks(), CFG.pullSpeed(), CFG.heavyVolume(), 0);
        assertEquals(Grappler.TARGET, EntityHookRules.grappler(0.6, 1.95, 300, false, false, noHealth));
    }

    @Test
    void noMaxHealthCountsAsSmall() {
        assertEquals(Grappler.TARGET, of(0.6, 1.8, Double.NaN));
    }

    @Test
    void creatureRopesReelInFasterThanBlockRopes() {
        assertTrue(CFG.pullSpeed() > SwingPhysicsTest.DEFAULTS.physics().pullSpeed());
        // One reeling tick from rest, hanging 10 blocks below the anchor.
        double block = reelTick(SwingPhysicsTest.DEFAULTS.physics().pullSpeed());
        double creature = reelTick(CFG.pullSpeed());
        assertTrue(creature > block, "creature " + creature + " vs block " + block);
    }

    /** Upward speed after one reeling tick at {@code pullSpeed}. */
    static double reelTick(double pullSpeed) {
        Vector pos = SwingPhysicsTest.ANCHOR.clone().subtract(new Vector(0, 10, 0));
        SwingState s = SwingPhysicsTest.stationary(pos, 10);
        s.reelTicks = SwingPhysics.REEL_DURATION_TICKS;
        SwingPhysics.Step step = SwingPhysics.step(s, pos, SwingPhysicsTest.LOOK_DOWN,
                new SwingPhysics.Input(false, true, pullSpeed), SwingPhysicsTest.DEFAULTS);
        return step.velocity().getY();
    }

    @Test
    void ropeFollowsAMovingAnchor() {
        // The anchor creature walks 5 blocks away: the rope goes taut and pulls toward its new spot.
        Vector pos = new Vector(0, 0, 0);
        SwingState s = new SwingState(new Vector(0, 0, 4), 4, pos, new Vector());
        s.anchor.copy(new Vector(0, 0, 9));
        SwingPhysics.Step step = SwingPhysics.step(s, pos, new Vector(), SwingPhysicsTest.IDLE, SwingPhysicsTest.DEFAULTS);
        assertTrue(step.taut());
        assertTrue(step.velocity().getZ() > 0, "pulled toward the anchor's new position");
    }
}
