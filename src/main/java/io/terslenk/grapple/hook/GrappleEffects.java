package io.terslenk.grapple.hook;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * All sounds and particles, in one place, so they are easy to tweak or make configurable.
 * Gameplay code calls these methods by meaning ("the hook attached") rather than spawning
 * effects directly.
 */
final class GrappleEffects {

    /** Squared speed (blocks/tick) above which a cloud trail follows the swinging player. */
    static final double TRAIL_MIN_SPEED_SQ = 0.55;

    private GrappleEffects() {}

    /** Hook projectile fired. Heard only by the shooter. */
    static void launch(Player p) {
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, 0.7f, 1.2f);
    }

    /** Hook stuck into a block. The chain sound and cloud are visible to everyone nearby. */
    static void attach(Player p, Location anchor) {
        anchor.getWorld().spawnParticle(Particle.CLOUD, anchor, 12, 0.15, 0.15, 0.15, 0.05);
        anchor.getWorld().playSound(anchor, Sound.BLOCK_CHAIN_PLACE, 1.2f, 0.8f);
        p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.6f, 1.4f);
    }

    /** Rope cut by the player. */
    static void release(Player p) {
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, 0.5f, 1.6f);
    }

    /** Winch click while reeling in; called every other tick. */
    static void reelInTick(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_DISPENSE, 0.2f, 1.8f);
    }

    /** Lower, softer winch click while paying out rope; called every other tick. */
    static void reelOutTick(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_DISPENSE, 0.15f, 1.2f);
    }

    /** Tried to reel in (or fire) without enough energy. Heard only by the player. */
    static void outOfEnergy(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.6f, 1.2f);
    }

    /** Speed trail behind a fast-moving player; called every other tick. */
    static void trail(Location at) {
        at.getWorld().spawnParticle(Particle.CLOUD, at, 1, 0.2, 0.2, 0.2, 0.01);
    }
}
