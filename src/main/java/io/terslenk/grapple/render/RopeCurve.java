package io.terslenk.grapple.render;

import org.bukkit.util.Vector;

/**
 * Shape of the rope: a quadratic Bezier curve from the player's hand to the anchor. Pure math, so
 * it is unit-tested (see {@code RopeCurveTest}).
 *
 * <p>The curve's control point starts at the midpoint and is pushed around by two effects:
 * <ul>
 *   <li><b>Drag:</b> offset opposite to the player's velocity, so the rope trails behind like it
 *       has air resistance.</li>
 *   <li><b>Whip:</b> a sideways wobble right after attaching that decays over about a second.</li>
 * </ul>
 */
public final class RopeCurve {

    /** Where the rope leaves the player, relative to their bounding-box centre. */
    public static final double HAND_OFFSET_RIGHT = 0.38;
    public static final double HAND_OFFSET_UP = 0.15;

    /** How far the middle of the rope trails behind, per unit of velocity. */
    public static final double DRAG_BEND = 1.1;
    /** Bending is reduced to this fraction while reeling, so the rope looks pulled tight. */
    public static final double REELING_BEND_FACTOR = 0.25;

    /** Whip oscillation frequency (radians per tick). */
    public static final double WHIP_FREQUENCY = 1.1;
    /** Whip exponential decay rate per tick. */
    public static final double WHIP_DECAY = 0.22;
    /** Whip amplitude per block of rope length, capped at {@link #WHIP_MAX_AMPLITUDE}. */
    public static final double WHIP_AMPLITUDE_PER_BLOCK = 0.14;
    public static final double WHIP_MAX_AMPLITUDE = 3.0;

    private RopeCurve() {}

    /**
     * Unit vector pointing to the player's right, used for the hand offset and the whip direction.
     * Falls back to +X when looking straight up or down.
     */
    public static Vector rightOf(Vector look) {
        Vector right = look.clone().crossProduct(new Vector(0, 1, 0));
        return right.lengthSquared() < 1.0E-4 ? new Vector(1, 0, 0) : right.normalize();
    }

    /** Point where the rope leaves the player. */
    public static Vector handPosition(Vector center, Vector right) {
        return center.clone()
                .add(right.clone().multiply(HAND_OFFSET_RIGHT))
                .add(new Vector(0.0, HAND_OFFSET_UP, 0.0));
    }

    /**
     * Bezier control point for this tick.
     *
     * @param start    hand position
     * @param anchor   hook position
     * @param velocity player velocity (blocks/tick)
     * @param right    unit right vector from {@link #rightOf}
     * @param ticks    ticks since attaching (drives the whip)
     * @param reeling  whether the player is reeling in
     */
    public static Vector controlPoint(Vector start, Vector anchor, Vector velocity, Vector right,
                                      int ticks, boolean reeling) {
        Vector diff = anchor.clone().subtract(start);
        double length = diff.length();
        Vector mid = start.clone().add(diff.multiply(0.5));

        double whip = Math.sin(ticks * WHIP_FREQUENCY)
                * Math.exp(-ticks * WHIP_DECAY)
                * Math.min(WHIP_MAX_AMPLITUDE, length * WHIP_AMPLITUDE_PER_BLOCK);
        Vector offset = velocity.clone().multiply(-DRAG_BEND).add(right.clone().multiply(whip));
        if (reeling) {
            offset.multiply(REELING_BEND_FACTOR);
        }
        return mid.add(offset);
    }

    /** Evaluates the quadratic Bezier at {@code t} in [0, 1]. */
    public static Vector point(Vector start, Vector control, Vector end, double t) {
        double inv = 1.0 - t;
        return start.clone().multiply(inv * inv)
                .add(control.clone().multiply(2.0 * inv * t))
                .add(end.clone().multiply(t * t));
    }
}
