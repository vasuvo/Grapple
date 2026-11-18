package io.terslenk.grapple.physics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.terslenk.grapple.config.GrappleSettings;
import org.bukkit.Material;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class SwingPhysicsTest {

    /** Mirrors the defaults in config.yml. */
    static final GrappleSettings DEFAULTS = new GrappleSettings(
            new GrappleSettings.Item(Material.TRIPWIRE_HOOK, "Grappling Hook", "", 0),
            new GrappleSettings.Hook(4.0, 56.0, 2.5, 1.35, 10),
            new GrappleSettings.Physics(0.45, 0.065, 0.055, 0.025, 0.18, 0.975),
            new GrappleSettings.Visuals(Material.STRIPPED_ACACIA_WOOD, 14, 0.07f, true));

    static final Vector ANCHOR = new Vector(0, 20, 0);
    /** Looking straight down: aligned enough with nothing to make steering a no-op in most tests. */
    static final Vector LOOK_DOWN = new Vector(0, -1, 0);

    /** A player hanging still at {@code pos}, with the given rope length. */
    static SwingState stationary(Vector pos, double ropeLength) {
        return new SwingState(ANCHOR, ropeLength, pos, new Vector());
    }

    @Test
    void releasesWhenReachingAnchor() {
        Vector pos = ANCHOR.clone().add(new Vector(0, -1.0, 0));
        assertNull(SwingPhysics.step(stationary(pos, 5), pos, LOOK_DOWN, DEFAULTS));
    }

    @Test
    void slackRopeOnlyAppliesGravityAndDrag() {
        Vector pos = new Vector(0, 10, 0); // 10 blocks below anchor, rope 15 -> slack
        SwingState s = stationary(pos, 15);
        SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, DEFAULTS);

        assertNotNull(step);
        assertFalse(step.taut());
        assertFalse(step.reeling());
        assertEquals(-0.055 * 0.975, step.velocity().getY(), 1e-9);
        assertEquals(0, step.velocity().getX(), 1e-9);
        assertEquals(1, s.ticks);
    }

    @Test
    void tautRopePullsTowardAnchor() {
        Vector pos = new Vector(10, 20, 0); // 10 blocks to the side, rope 8 -> stretched by 2
        SwingState s = stationary(pos, 8);
        SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, DEFAULTS);

        assertNotNull(step);
        assertTrue(step.taut());
        assertTrue(step.velocity().getX() < 0, "should accelerate toward the anchor (-X)");
    }

    @Test
    void tautRopeCancelsMostOutwardVelocity() {
        Vector pos = new Vector(10, 20, 0);
        SwingState s = new SwingState(ANCHOR, 10, pos, new Vector(0.5, 0, 0)); // moving away
        // Client moved the same way, so the blended velocity is still +0.5 X.
        Vector moved = pos.clone().add(new Vector(0.5, 0, 0));
        SwingPhysics.Step step = SwingPhysics.step(s, moved, LOOK_DOWN, DEFAULTS);

        assertNotNull(step);
        assertTrue(step.velocity().getX() < 0.5 * (1 - SwingPhysics.TAUT_OUTWARD_CANCEL) + 1e-9);
    }

    @Test
    void speedIsClampedToMax() {
        Vector pos = new Vector(10, 20, 0);
        SwingState s = new SwingState(ANCHOR, 10, pos, new Vector(0, 0, 5));
        SwingPhysics.Step step = SwingPhysics.step(s, pos.clone().add(new Vector(0, 0, 5)), LOOK_DOWN, DEFAULTS);

        assertNotNull(step);
        assertTrue(step.velocity().length() <= DEFAULTS.hook().maxSpeed() + 1e-9);
    }

    @Test
    void reelingShortensRopeAndCountsDown() {
        Vector pos = new Vector(0, 10, 0);
        SwingState s = stationary(pos, 10);
        s.reelTicks = SwingPhysics.REEL_DURATION_TICKS;

        SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, DEFAULTS);

        assertNotNull(step);
        assertTrue(step.reeling());
        assertEquals(10 - SwingPhysics.REEL_SLACK, s.ropeLength, 1e-9);
        assertEquals(SwingPhysics.REEL_DURATION_TICKS - 1, s.reelTicks);
        assertTrue(step.velocity().getY() > -DEFAULTS.physics().gravity(), "pull should counter gravity");
    }

    @Test
    void reelingNeverGoesBelowMinRope() {
        Vector pos = new Vector(0, 17.8, 0); // 2.2 from anchor
        SwingState s = stationary(pos, 3);
        s.reelTicks = 1;
        SwingPhysics.step(s, pos, LOOK_DOWN, DEFAULTS);
        assertEquals(DEFAULTS.hook().minRope(), s.ropeLength, 1e-9);
    }

    @Test
    void steeringPushesPerpendicularToRope() {
        Vector pos = new Vector(0, 0, 0); // 20 below anchor -> full steer strength
        SwingState s = stationary(pos, 30);
        SwingPhysics.Step step = SwingPhysics.step(s, pos, new Vector(1, 0, 0), DEFAULTS);

        assertNotNull(step);
        assertEquals(DEFAULTS.physics().steerForce() * DEFAULTS.physics().drag(), step.velocity().getX(), 1e-9);
    }

    @Test
    void attachVelocityHeadsTowardAnchorAndIsClamped() {
        Vector v = SwingPhysics.attachVelocity(new Vector(10, 20, 0), ANCHOR, new Vector(0, 0, 10), DEFAULTS);
        assertTrue(v.length() <= DEFAULTS.hook().maxSpeed() + 1e-9);
        Vector v2 = SwingPhysics.attachVelocity(new Vector(10, 20, 0), ANCHOR, new Vector(), DEFAULTS);
        assertTrue(v2.getX() < 0);
        assertTrue(v2.getY() > 0);
    }

    @Test
    void initialRopeLengthRespectsMinimum() {
        assertEquals(20 * SwingPhysics.INITIAL_ROPE_FACTOR, SwingPhysics.initialRopeLength(20, DEFAULTS), 1e-9);
        assertEquals(DEFAULTS.hook().minRope(), SwingPhysics.initialRopeLength(1.5, DEFAULTS), 1e-9);
    }
}
