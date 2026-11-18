package io.terslenk.grapple.hook;

import io.terslenk.grapple.physics.SwingState;
import io.terslenk.grapple.render.RopeRenderer;

/**
 * One player's active, attached grappling hook: its physics state plus the rope entities drawing
 * it. Owned by {@link HookManager}; created on attach and discarded on release.
 *
 * <p>Per-session data for new features (e.g. a durability counter, a second anchor) belongs here.
 */
final class GrappleSession {

    final SwingState swing;
    final RopeRenderer rope;
    /** {@link SwingState#ticks} when the "out of energy" sound last played, to throttle it. */
    int lastDeniedTick = Integer.MIN_VALUE / 2;

    GrappleSession(SwingState swing, RopeRenderer rope) {
        this.swing = swing;
        this.rope = rope;
    }
}
