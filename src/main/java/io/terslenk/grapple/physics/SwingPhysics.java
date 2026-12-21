package io.terslenk.grapple.physics;

import io.terslenk.grapple.config.GrappleSettings;
import org.bukkit.util.Vector;

/**
 * The grappling hook's movement model. Pure math with no server access, so it is unit-tested
 * directly (see {@code SwingPhysicsTest}).
 *
 * <p>The rope is modelled as a one-sided spring: while the player is closer to the anchor than
 * {@link SwingState#ropeLength} the rope is slack and only gravity/steering/drag act. Once they
 * move past it, outward velocity is mostly cancelled and a spring force pulls them back in. That
 * converts falling into tangential (pendulum) motion around the anchor.
 *
 * <p>Tunables that players are likely to want are in {@link GrappleSettings.Physics}; the
 * remaining constants are documented here. To make one configurable, move it into the settings
 * record and read it in {@link GrappleSettings#load}.
 */
public final class SwingPhysics {

    // --- Attach / release --------------------------------------------------------------------

    /** The hook won't attach if the anchor is closer than this (blocks). */
    public static final double MIN_ATTACH_DISTANCE = 1.0;
    /** Fraction of the player's existing momentum kept on attach. */
    public static final double ATTACH_MOMENTUM_KEPT = 0.6;
    /** Small upward kick on attach so the player leaves the ground. */
    public static final double ATTACH_LIFT = 0.12;
    /** Initial rope length as a fraction of the attach distance; slightly short so the rope starts taut. */
    public static final double INITIAL_ROPE_FACTOR = 0.95;
    /** Releasing faster than this (squared blocks/tick) gives a small upward "hop". */
    public static final double RELEASE_HOP_MIN_SPEED_SQ = 0.25;
    public static final double RELEASE_HOP = 0.12;

    // --- Per-tick step -----------------------------------------------------------------------

    /** The hook auto-releases once the player is this close to the anchor (if the player has auto-release on). */
    public static final double DETACH_DISTANCE = 1.8;
    /**
     * Below this distance the direction to the anchor is numerically meaningless, so rope forces
     * are skipped for the tick. Only reachable with auto-release off.
     */
    public static final double DEGENERATE_DISTANCE = 0.05;
    /**
     * Weight of the server's previous velocity vs. the client's observed movement. Blending the
     * two keeps the swing responsive to collisions without fighting client-side movement.
     */
    public static final double SERVER_VELOCITY_WEIGHT = 0.5;

    /** Camera steering is disabled closer than this to the anchor... */
    public static final double STEER_MIN_DISTANCE = 5.0;
    /** ...and ramps up linearly to full strength over this many further blocks. */
    public static final double STEER_RAMP_DISTANCE = 15.0;
    /** No steering when looking almost straight at the anchor (dot product of look and rope direction). */
    public static final double STEER_MAX_ALIGNMENT = 0.95;

    /** How long one reel click keeps reeling. */
    public static final int REEL_DURATION_TICKS = 6;
    /** While reeling, the rope is set this much shorter than the current distance. */
    public static final double REEL_SLACK = 0.45;
    /** Fraction of sideways velocity removed per reeling tick, so reeling pulls straight in. */
    public static final double REEL_SIDE_DAMPING = 0.18;

    /**
     * Reeling out only pays out rope while it is under tension: the rope never grows longer than
     * the current distance plus this slack. Without the cap, sneaking while standing on the ground
     * would silently pay out rope up to max-range, so the next step off a ledge would be a long fall.
     */
    public static final double REEL_OUT_MAX_SLACK = 0.5;

    /**
     * When the player swings upward with this much slack, the rope slowly shortens to follow them,
     * which keeps arcs tight instead of letting the player free-fall back to the full length.
     */
    public static final double AUTO_SHORTEN_SLACK = 1.5;
    public static final double AUTO_SHORTEN_MIN_RISE = 0.05;
    /** Fraction of the gap between rope length and distance closed per tick. */
    public static final double AUTO_SHORTEN_RATE = 0.02;

    /** Fraction of outward (away from anchor) velocity cancelled when the rope is taut. */
    public static final double TAUT_OUTWARD_CANCEL = 0.85;
    /** Maximum spring impulse per tick, so huge stretches don't fling the player. */
    public static final double MAX_SPRING_IMPULSE = 0.28;

    /** Within this distance of the anchor, sideways motion is damped to stop orbiting. */
    public static final double CLOSE_RANGE_DISTANCE = 6.0;
    public static final double CLOSE_RANGE_SIDE_DAMPING = 0.15;

    private SwingPhysics() {}

    /**
     * Per-tick player input and preferences that affect the physics.
     *
     * @param reelOut     whether the player wants to pay out rope (is sneaking)
     * @param autoRelease whether to release automatically on reaching the anchor
     * @param pullSpeed   pull toward the anchor per tick while reeling in: {@code physics.pull-speed}
     *                    for a block, {@code entity-hook.pull-speed} for a creature
     * @param maxRope     the longest the rope pays out: this hook's range ({@link io.terslenk.grapple.item.RangeBonus});
     *                    NaN for {@code max-range}
     */
    public record Input(boolean reelOut, boolean autoRelease, double pullSpeed, double maxRope) {
        /** With the configured {@code max-range} as the longest rope. */
        public Input(boolean reelOut, boolean autoRelease, double pullSpeed) {
            this(reelOut, autoRelease, pullSpeed, Double.NaN);
        }
    }

    /** What the winch did this tick. */
    public enum ReelMode {
        /** Rope length left to the physics (slack, swinging, auto-shortening). */
        NONE,
        /** Right-click: pulling the player in. */
        IN,
        /** Sneaking: paying out rope to lower the player. */
        OUT
    }

    /**
     * Result of one physics tick.
     *
     * @param velocity the velocity to apply to the player
     * @param distance distance from the player to the anchor
     * @param reel     what the winch did this tick
     * @param taut     whether the rope is stretched (the player is past the rope length)
     */
    public record Step(Vector velocity, double distance, ReelMode reel, boolean taut) {}

    /**
     * Computes the velocity right after the hook attaches.
     *
     * @param position        player bounding-box centre
     * @param anchor          hook position
     * @param currentVelocity the player's velocity before attaching
     */
    public static Vector attachVelocity(Vector position, Vector anchor, Vector currentVelocity,
                                        GrappleSettings settings) {
        Vector dir = anchor.clone().subtract(position).normalize();
        Vector v = currentVelocity.clone()
                .multiply(ATTACH_MOMENTUM_KEPT)
                .add(dir.multiply(settings.physics().attachBoost()))
                .add(new Vector(0.0, ATTACH_LIFT, 0.0));
        clampSpeed(v, settings.hook().maxSpeed());
        return v;
    }

    /**
     * Whether the rope should break because the player is impossibly far from the anchor. Normal
     * swinging never gets there (rope length is capped at {@code max-range}); this catches
     * teleports ({@code /spawn}, {@code /tp}, ender pearls, plugins), which would otherwise stretch
     * the rope across hundreds of blocks.
     *
     * @return true if the distance exceeds {@code snapDistance}, or is not a number
     */
    public static boolean ropeSnaps(Vector position, Vector anchor, double snapDistance) {
        double distSq = position.distanceSquared(anchor);
        // Written as !(within) so that a NaN distance also snaps.
        return !(distSq <= snapDistance * snapDistance);
    }

    /** Initial rope length for an attach at {@code distance}. */
    public static double initialRopeLength(double distance, GrappleSettings settings) {
        return Math.max(settings.hook().minRope(), distance * INITIAL_ROPE_FACTOR);
    }

    /**
     * Advances the swing by one tick and updates {@code s} in place.
     *
     * <p>Reeling in (an active right-click) takes priority over reeling out, so right-clicking
     * while sneaking pulls the player in.
     *
     * @param s        the state to advance
     * @param position the player's current bounding-box centre
     * @param look     the player's (unit) look direction
     * @param input    this tick's player input
     * @return the step result, or {@code null} if the player reached the anchor with auto-release
     *         on and the hook should release
     */
    public static Step step(SwingState s, Vector position, Vector look, Input input,
                            GrappleSettings settings) {
        GrappleSettings.Physics phys = settings.physics();
        GrappleSettings.Hook hook = settings.hook();

        // How the client actually moved since last tick (includes collisions, player input, etc).
        Vector clientVelocity = position.clone().subtract(s.lastPosition);
        s.lastPosition = position.clone();

        Vector toAnchor = s.anchor.clone().subtract(position);
        double dist = toAnchor.length();
        if (dist < DETACH_DISTANCE && input.autoRelease()) {
            return null;
        }
        // Unit vector toward the anchor. When (with auto-release off) the player is practically
        // on top of the anchor there is no meaningful direction; pick "up" so the maths stays finite.
        Vector dir = dist < DEGENERATE_DISTANCE ? new Vector(0, 1, 0) : toAnchor.multiply(1.0 / dist);
        s.ticks++;

        Vector vel = s.velocity.clone().multiply(SERVER_VELOCITY_WEIGHT)
                .add(clientVelocity.multiply(1.0 - SERVER_VELOCITY_WEIGHT));
        vel.setY(vel.getY() - phys.gravity());

        applySteering(vel, look, dir, dist, phys.steerForce());

        ReelMode reel = s.isReelingIn() ? ReelMode.IN : input.reelOut() ? ReelMode.OUT : ReelMode.NONE;
        switch (reel) {
            case IN -> {
                s.reelTicks--;
                s.ropeLength = Math.max(hook.minRope(), dist - REEL_SLACK);
                vel.add(dir.clone().multiply(input.pullSpeed()));
                dampSideways(vel, dir, REEL_SIDE_DAMPING);
            }
            case OUT -> {
                // Pay out rope; gravity and the rope tension then lower the player smoothly.
                double maxRope = Double.isNaN(input.maxRope()) ? hook.maxRange() : input.maxRope(); // ATDisc (C10)
                double limit = Math.min(maxRope, dist + REEL_OUT_MAX_SLACK);
                if (s.ropeLength < limit) {
                    s.ropeLength = Math.min(limit, s.ropeLength + phys.reelOutSpeed());
                }
            }
            case NONE -> {
                if (dist < s.ropeLength - AUTO_SHORTEN_SLACK && vel.getY() > AUTO_SHORTEN_MIN_RISE) {
                    s.ropeLength = Math.max(hook.minRope(),
                            s.ropeLength * (1.0 - AUTO_SHORTEN_RATE) + dist * AUTO_SHORTEN_RATE);
                }
            }
        }

        boolean taut = dist > s.ropeLength;
        if (taut) {
            double stretch = dist - s.ropeLength;
            double radialVelocity = vel.dot(dir); // negative = moving away from the anchor
            if (radialVelocity < 0.0) {
                vel.subtract(dir.clone().multiply(radialVelocity * TAUT_OUTWARD_CANCEL));
            }
            vel.add(dir.clone().multiply(Math.min(MAX_SPRING_IMPULSE, stretch * phys.spring())));
        }

        if (dist < CLOSE_RANGE_DISTANCE) {
            dampSideways(vel, dir, CLOSE_RANGE_SIDE_DAMPING);
        }

        vel.multiply(phys.drag());
        clampSpeed(vel, hook.maxSpeed());
        s.velocity = vel.clone();
        return new Step(vel, dist, reel, taut);
    }

    /** Pushes velocity toward where the player is looking, perpendicular to the rope. */
    private static void applySteering(Vector vel, Vector look, Vector dir, double dist, double steerForce) {
        double alignment = look.dot(dir);
        if (dist <= STEER_MIN_DISTANCE || alignment >= STEER_MAX_ALIGNMENT) {
            return;
        }
        // Component of the look direction perpendicular to the rope.
        Vector tangent = look.clone().subtract(dir.clone().multiply(alignment));
        if (tangent.lengthSquared() > 1.0E-4) {
            double scale = Math.min(1.0, (dist - STEER_MIN_DISTANCE) / STEER_RAMP_DISTANCE);
            vel.add(tangent.normalize().multiply(steerForce * scale));
        }
    }

    /** Removes {@code fraction} of the velocity component perpendicular to {@code dir}. */
    private static void dampSideways(Vector vel, Vector dir, double fraction) {
        Vector radial = dir.clone().multiply(vel.dot(dir));
        Vector side = vel.clone().subtract(radial);
        vel.subtract(side.multiply(fraction));
    }

    /** Scales {@code v} down in place so its length is at most {@code maxSpeed}. */
    public static void clampSpeed(Vector v, double maxSpeed) {
        double sq = v.lengthSquared();
        if (sq > maxSpeed * maxSpeed) {
            v.multiply(maxSpeed / Math.sqrt(sq));
        }
    }
}
