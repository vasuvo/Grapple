package io.terslenk.grapple.physics;

import org.bukkit.util.Vector;

/**
 * Mutable physics state of one attached grappling hook. Contains no Bukkit entities, so it can be
 * constructed and stepped in unit tests.
 *
 * <p>Positions are the bounding-box centre of whoever hangs on the rope (the player, or a hooked
 * creature being reeled in); velocities are in blocks/tick.
 */
public final class SwingState {

    /**
     * World position the rope pulls toward: where the hook is stuck in a block, or the current
     * centre of a hooked creature (or of the player, when a creature hangs on the rope), which
     * {@code HookManager} moves every tick with {@code anchor.copy(...)}.
     */
    public final Vector anchor;
    /** Current rope length. The rope only pulls when the player is farther than this from the anchor. */
    public double ropeLength;
    /** Velocity the physics applied on the previous tick. */
    public Vector velocity;
    /** Player position on the previous tick, used to measure how the client actually moved. */
    public Vector lastPosition;
    /** Ticks since attaching. Drives the rope whip animation and every-other-tick effects. */
    public int ticks;
    /** Remaining ticks of active reeling in. Each right-click refreshes it to {@link SwingPhysics#REEL_DURATION_TICKS}. */
    public int reelTicks;

    public SwingState(Vector anchor, double ropeLength, Vector position, Vector velocity) {
        this.anchor = anchor.clone();
        this.ropeLength = ropeLength;
        this.lastPosition = position.clone();
        this.velocity = velocity.clone();
    }

    public boolean isReelingIn() {
        return reelTicks > 0;
    }
}
