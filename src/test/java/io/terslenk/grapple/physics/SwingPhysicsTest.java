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
            new GrappleSettings.Item(Material.IRON_HOE, "Grappling Hook", "", 0, true, GrappleSettings.DEFAULT_LORE),
            new GrappleSettings.Hook(4.0, 56.0, 2.5, 1.35, 10, 80.0),
            new GrappleSettings.Physics(0.45, 0.065, 0.8, 0.055, 0.025, 0.18, 0.975),
            new GrappleSettings.Energy(true, 100.0, 2.5, 0.0, 0.4, 20, true),
            new GrappleSettings.Visuals(Material.STRIPPED_ACACIA_WOOD, 14, 0.07f, true),
            new GrappleSettings.PlayerDefaults(true),
            new GrappleSettings.EntityHook(true, 4.0, 60, 0.085, 2.0, 100.0));

    static final Vector ANCHOR = new Vector(0, 20, 0);
    static final double PULL = DEFAULTS.physics().pullSpeed();
    static final SwingPhysics.Input IDLE = new SwingPhysics.Input(false, true, PULL);
    static final SwingPhysics.Input SNEAK = new SwingPhysics.Input(true, true, PULL);
    static final SwingPhysics.Input STAY_HOOKED = new SwingPhysics.Input(false, false, PULL);
    /** Looking straight down: aligned enough with nothing to make steering a no-op in most tests. */
    static final Vector LOOK_DOWN = new Vector(0, -1, 0);

    /** A player hanging still at {@code pos}, with the given rope length. */
    static SwingState stationary(Vector pos, double ropeLength) {
        return new SwingState(ANCHOR, ropeLength, pos, new Vector());
    }

    @Test
    void ropeHoldsAtMaxRange() {
        double maxRange = DEFAULTS.hook().maxRange();
        Vector pos = ANCHOR.clone().add(new Vector(maxRange, 0, 0));
        assertFalse(SwingPhysics.ropeSnaps(pos, ANCHOR, DEFAULTS.hook().snapDistance()));
    }

    @Test
    void ropeSnapsAfterTeleport() {
        Vector spawn = ANCHOR.clone().add(new Vector(500, -10, 300));
        assertTrue(SwingPhysics.ropeSnaps(spawn, ANCHOR, DEFAULTS.hook().snapDistance()));
    }

    @Test
    void ropeSnapsJustPastSnapDistance() {
        double snap = DEFAULTS.hook().snapDistance();
        assertFalse(SwingPhysics.ropeSnaps(ANCHOR.clone().add(new Vector(0, -snap, 0)), ANCHOR, snap));
        assertTrue(SwingPhysics.ropeSnaps(ANCHOR.clone().add(new Vector(0, -snap - 0.01, 0)), ANCHOR, snap));
    }

    @Test
    void ropeSnapsOnNaNPosition() {
        assertTrue(SwingPhysics.ropeSnaps(new Vector(Double.NaN, 0, 0), ANCHOR, DEFAULTS.hook().snapDistance()));
    }

    @Test
    void releasesWhenReachingAnchor() {
        Vector pos = ANCHOR.clone().add(new Vector(0, -1.0, 0));
        assertNull(SwingPhysics.step(stationary(pos, 5), pos, LOOK_DOWN, IDLE, DEFAULTS));
    }

    @Test
    void slackRopeOnlyAppliesGravityAndDrag() {
        Vector pos = new Vector(0, 10, 0); // 10 blocks below anchor, rope 15 -> slack
        SwingState s = stationary(pos, 15);
        SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, IDLE, DEFAULTS);

        assertNotNull(step);
        assertFalse(step.taut());
        assertEquals(SwingPhysics.ReelMode.NONE, step.reel());
        assertEquals(-0.055 * 0.975, step.velocity().getY(), 1e-9);
        assertEquals(0, step.velocity().getX(), 1e-9);
        assertEquals(1, s.ticks);
    }

    @Test
    void tautRopePullsTowardAnchor() {
        Vector pos = new Vector(10, 20, 0); // 10 blocks to the side, rope 8 -> stretched by 2
        SwingState s = stationary(pos, 8);
        SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, IDLE, DEFAULTS);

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
        SwingPhysics.Step step = SwingPhysics.step(s, moved, LOOK_DOWN, IDLE, DEFAULTS);

        assertNotNull(step);
        assertTrue(step.velocity().getX() < 0.5 * (1 - SwingPhysics.TAUT_OUTWARD_CANCEL) + 1e-9);
    }

    @Test
    void speedIsClampedToMax() {
        Vector pos = new Vector(10, 20, 0);
        SwingState s = new SwingState(ANCHOR, 10, pos, new Vector(0, 0, 5));
        SwingPhysics.Step step = SwingPhysics.step(s, pos.clone().add(new Vector(0, 0, 5)), LOOK_DOWN, IDLE, DEFAULTS);

        assertNotNull(step);
        assertTrue(step.velocity().length() <= DEFAULTS.hook().maxSpeed() + 1e-9);
    }

    @Test
    void reelingShortensRopeAndCountsDown() {
        Vector pos = new Vector(0, 10, 0);
        SwingState s = stationary(pos, 10);
        s.reelTicks = SwingPhysics.REEL_DURATION_TICKS;

        SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, IDLE, DEFAULTS);

        assertNotNull(step);
        assertEquals(SwingPhysics.ReelMode.IN, step.reel());
        assertEquals(10 - SwingPhysics.REEL_SLACK, s.ropeLength, 1e-9);
        assertEquals(SwingPhysics.REEL_DURATION_TICKS - 1, s.reelTicks);
        assertTrue(step.velocity().getY() > -DEFAULTS.physics().gravity(), "pull should counter gravity");
    }

    @Test
    void reelingNeverGoesBelowMinRope() {
        Vector pos = new Vector(0, 17.8, 0); // 2.2 from anchor
        SwingState s = stationary(pos, 3);
        s.reelTicks = 1;
        SwingPhysics.step(s, pos, LOOK_DOWN, IDLE, DEFAULTS);
        assertEquals(DEFAULTS.hook().minRope(), s.ropeLength, 1e-9);
    }

    @Test
    void steeringPushesPerpendicularToRope() {
        Vector pos = new Vector(0, 0, 0); // 20 below anchor -> full steer strength
        SwingState s = stationary(pos, 30);
        SwingPhysics.Step step = SwingPhysics.step(s, pos, new Vector(1, 0, 0), IDLE, DEFAULTS);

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

    // --- Reeling out --------------------------------------------------------------------------

    /**
     * Simulates a player hanging under the anchor for {@code ticks} ticks, moving them by the
     * velocity the physics returns (as the client would).
     */
    static Vector simulateHang(SwingState s, Vector start, int ticks, boolean sneaking) {
        return simulateHang(s, start, ticks, sneaking, DEFAULTS);
    }

    static Vector simulateHang(SwingState s, Vector start, int ticks, boolean sneaking, GrappleSettings cfg) {
        Vector pos = start.clone();
        for (int i = 0; i < ticks; i++) {
            SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, sneaking ? SNEAK : IDLE, cfg);
            assertNotNull(step);
            pos.add(step.velocity());
        }
        return pos;
    }

    @Test
    void hangingStillStaysAtRopeLength() {
        Vector start = new Vector(0, 10, 0);
        SwingState s = stationary(start, 10);
        Vector end = simulateHang(s, start, 100, false);
        assertEquals(10, ANCHOR.getY() - end.getY(), 0.5, "should settle near the rope length");
    }

    static GrappleSettings withReelOutSpeed(double speed) {
        GrappleSettings.Physics p = DEFAULTS.physics();
        return new GrappleSettings(DEFAULTS.item(), DEFAULTS.hook(), new GrappleSettings.Physics(
                p.attachBoost(), p.pullSpeed(), speed, p.gravity(), p.steerForce(), p.spring(), p.drag()),
                DEFAULTS.energy(), DEFAULTS.visuals(), DEFAULTS.playerDefaults(), DEFAULTS.entityHook());
    }

    @Test
    void slowReelOutLowersPlayerAtReelOutSpeed() {
        // Below free-fall speed, the descent tracks the configured payout rate exactly.
        GrappleSettings slow = withReelOutSpeed(0.12);
        Vector start = new Vector(0, 10, 0);
        SwingState s = stationary(start, 10);
        simulateHang(s, start, 40, false, slow); // settle first
        double before = s.ropeLength;
        Vector settled = s.lastPosition.clone();

        int ticks = 60;
        Vector end = simulateHang(s, settled, ticks, true, slow);

        double expected = ticks * 0.12;
        assertEquals(expected, s.ropeLength - before, 0.5, "rope should pay out at reel-out speed");
        assertEquals(expected, settled.getY() - end.getY(), 1.0, "player should descend with the rope");
    }

    /** Ticks needed to move {@code blocks} vertically, starting from hanging still under the anchor. */
    static int ticksToTravel(double blocks, boolean reelIn) {
        Vector anchor = new Vector(0, 40, 0);
        Vector pos = new Vector(0, reelIn ? 10 : 30, 0);
        double target = reelIn ? pos.getY() + blocks : pos.getY() - blocks;
        SwingState s = new SwingState(anchor, 40 - pos.getY(), pos, new Vector());
        int t = 0;
        while (reelIn ? pos.getY() < target : pos.getY() > target) {
            if (reelIn) {
                s.reelTicks = SwingPhysics.REEL_DURATION_TICKS; // right-click held
            }
            SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, reelIn ? IDLE : SNEAK, DEFAULTS);
            assertNotNull(step);
            pos.add(step.velocity());
            assertTrue(++t < 1000, "never arrived");
        }
        return t;
    }

    /** Design requirement: lowering is a little slower than reeling in, over typical distances. */
    @Test
    void reelOutIsSlightlySlowerThanReelIn() {
        for (double blocks : new double[] {5, 10, 15}) {
            double ratio = (double) ticksToTravel(blocks, true) / ticksToTravel(blocks, false);
            assertTrue(ratio > 0.6 && ratio < 0.95,
                    "lowering " + blocks + " blocks should take a bit longer than reeling in (speed ratio " + ratio + ")");
        }
    }

    @Test
    void reelOutStepReportsMode() {
        Vector pos = new Vector(0, 10, 0);
        SwingPhysics.Step step = SwingPhysics.step(stationary(pos, 10), pos, LOOK_DOWN, SNEAK, DEFAULTS);
        assertNotNull(step);
        assertEquals(SwingPhysics.ReelMode.OUT, step.reel());
    }

    @Test
    void reelOutDoesNotPayOutSlackRope() {
        // Standing 10 below the anchor with a 10.4 rope: may only grow to distance + max slack.
        Vector pos = new Vector(0, 10, 0);
        SwingState s = stationary(pos, 10.4);
        for (int i = 0; i < 50; i++) {
            s.velocity = new Vector(); // pretend the ground holds the player still
            SwingPhysics.step(s, pos, LOOK_DOWN, SNEAK, DEFAULTS);
        }
        assertEquals(10 + SwingPhysics.REEL_OUT_MAX_SLACK, s.ropeLength, 1e-9);
    }

    @Test
    void reelOutNeverShortensRope() {
        Vector pos = new Vector(0, 10, 0);
        SwingState s = stationary(pos, 15); // already very slack
        SwingPhysics.step(s, pos, LOOK_DOWN, SNEAK, DEFAULTS);
        assertEquals(15, s.ropeLength, 1e-9);
    }

    @Test
    void reelOutStopsAtMaxRange() {
        double max = DEFAULTS.hook().maxRange();
        Vector pos = ANCHOR.clone().subtract(new Vector(0, max, 0));
        SwingState s = stationary(pos, max - 0.05);
        SwingPhysics.step(s, pos, LOOK_DOWN, SNEAK, DEFAULTS);
        assertEquals(max, s.ropeLength, 1e-9);
    }

    @Test
    void reelOutGoesFurtherWithALongerHook() {
        // ATDisc (C10): a hook with a range bonus pays out rope past max-range, up to its own range
        double max = DEFAULTS.hook().maxRange();
        double range = max * 1.5;
        Vector pos = ANCHOR.clone().subtract(new Vector(0, max + 10, 0));
        SwingState s = stationary(pos, max);
        SwingPhysics.Input longSneak = new SwingPhysics.Input(true, true, PULL, range);
        for (int i = 0; i < 400; i++) {
            s.velocity = new Vector();
            SwingPhysics.step(s, pos, LOOK_DOWN, longSneak, DEFAULTS);
        }
        assertEquals(max + 10 + SwingPhysics.REEL_OUT_MAX_SLACK, s.ropeLength, 1e-9);
        Vector far = ANCHOR.clone().subtract(new Vector(0, range, 0));
        SwingState t = stationary(far, range - 0.05);
        SwingPhysics.step(t, far, LOOK_DOWN, longSneak, DEFAULTS);
        assertEquals(range, t.ropeLength, 1e-9);
    }

    @Test
    void reelInTakesPriorityOverReelOut() {
        Vector pos = new Vector(0, 10, 0);
        SwingState s = stationary(pos, 10);
        s.reelTicks = 3;
        SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, SNEAK, DEFAULTS);
        assertNotNull(step);
        assertEquals(SwingPhysics.ReelMode.IN, step.reel());
        assertTrue(s.ropeLength < 10);
    }

    // --- Auto-release preference ------------------------------------------------------------

    @Test
    void autoReleaseOffKeepsHookNearAnchor() {
        Vector pos = ANCHOR.clone().add(new Vector(0, -1.0, 0));
        SwingPhysics.Step step = SwingPhysics.step(stationary(pos, 5), pos, LOOK_DOWN, STAY_HOOKED, DEFAULTS);
        assertNotNull(step, "should stay attached inside the detach distance");
    }

    @Test
    void autoReleaseOffHangsAtMinimumRope() {
        // Reel all the way up, then let go of right-click: the player should settle hanging at
        // about min-rope below the anchor instead of detaching.
        Vector pos = new Vector(0, 10, 0);
        SwingState s = stationary(pos, 10);
        for (int i = 0; i < 200; i++) {
            if (i < 60) {
                s.reelTicks = SwingPhysics.REEL_DURATION_TICKS;
            }
            SwingPhysics.Step step = SwingPhysics.step(s, pos, LOOK_DOWN, STAY_HOOKED, DEFAULTS);
            assertNotNull(step);
            pos.add(step.velocity());
        }
        assertEquals(DEFAULTS.hook().minRope(), ANCHOR.getY() - pos.getY(), 0.5);
    }

    @Test
    void autoReleaseOffSurvivesBeingOnTopOfAnchor() {
        SwingPhysics.Step step = SwingPhysics.step(stationary(ANCHOR, 5), ANCHOR, LOOK_DOWN, STAY_HOOKED, DEFAULTS);
        assertNotNull(step);
        assertTrue(Double.isFinite(step.velocity().length()));
    }
}
