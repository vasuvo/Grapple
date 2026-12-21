package io.terslenk.grapple.hook;

import io.terslenk.grapple.physics.SwingState;
import io.terslenk.grapple.render.RopeRenderer;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * One player's active, attached grappling hook: its physics state plus the rope entities drawing
 * it. Owned by {@link HookManager}; created on attach and discarded on release.
 *
 * <p>Per-session data for new features (e.g. a durability counter, a second anchor) belongs here.
 */
final class GrappleSession {

    final SwingState swing;
    final RopeRenderer rope;
    /** The hooked creature, or null when the hook is stuck in a block. */
    final LivingEntity target;
    /**
     * True if {@link #target} hangs on the rope with the player as its anchor (a small creature
     * being reeled in); false if the player hangs on the rope.
     */
    final boolean targetSwings;
    /** This hook's range (ATDisc C10: {@code max-range}, longer with a range bonus on the item). */
    final double maxRange;
    /** {@link SwingState#ticks} when the "out of energy" sound last played, to throttle it. */
    int lastDeniedTick = Integer.MIN_VALUE / 2;

    GrappleSession(SwingState swing, RopeRenderer rope, LivingEntity target, boolean targetSwings, double maxRange) {
        this.swing = swing;
        this.maxRange = maxRange;
        this.rope = rope;
        this.target = target;
        this.targetSwings = targetSwings;
    }

    /** Whoever hangs on the rope and is moved by the physics. */
    LivingEntity swinger(Player owner) {
        return targetSwings ? target : owner;
    }
}
