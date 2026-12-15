package io.terslenk.grapple.physics;

import io.terslenk.grapple.config.GrappleSettings;

/**
 * Decides who hangs on the rope when the hook hits a creature. Pure, so it is unit-tested directly
 * (see {@code EntityHookRulesTest}). The rope itself is a normal grapple ({@link SwingPhysics}) whose
 * anchor moves with whoever is at the fixed end.
 */
public final class EntityHookRules {

    /** Who hangs on the rope (the grappler); the other one is the anchor. */
    public enum Grappler {
        /** The player swings from the creature, as from a block: for players and big creatures. */
        PLAYER,
        /** The creature hangs on the rope and the player is its anchor: for small creatures. */
        TARGET
    }

    private EntityHookRules() {}

    /**
     * The player hangs on the rope when the target is another player (so the hook never drags
     * players around), a boss (wither, ender dragon), has a hitbox volume of at least
     * {@code heavy-volume}, or has at least {@code heavy-max-health} max health (if above 0; this
     * catches MythicMobs bosses built on small creatures). Any other creature hangs on the rope.
     *
     * @param width     hitbox width (blocks)
     * @param height    hitbox height (blocks)
     * @param maxHealth the creature's max health, or NaN if it has none
     * @param player    whether the target is a player
     */
    public static Grappler grappler(double width, double height, double maxHealth, boolean boss,
                                    boolean player, GrappleSettings.EntityHook cfg) {
        boolean anchor = player
                || boss
                || width * width * height >= cfg.heavyVolume()
                || (cfg.heavyMaxHealth() > 0 && maxHealth >= cfg.heavyMaxHealth());
        return anchor ? Grappler.PLAYER : Grappler.TARGET;
    }
}
