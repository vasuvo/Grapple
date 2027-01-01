package io.terslenk.grapple.hook;

import io.terslenk.grapple.config.GrappleSettings;
import io.terslenk.grapple.energy.EnergyManager;
import io.terslenk.grapple.item.RangeBonus;
import io.terslenk.grapple.physics.SwingPhysics;
import io.terslenk.grapple.physics.SwingState;
import io.terslenk.grapple.render.RopeCurve;
import io.terslenk.grapple.render.RopeRenderer;
import io.terslenk.grapple.settings.PlayerSettings;
import io.terslenk.grapple.settings.Toggle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Owns every <em>attached</em> grappling hook (the in-flight projectile phase is handled by
 * {@link HookLauncher}).
 *
 * <p>A rope is anchored in a block ({@link #attach}) or to a creature ({@link #attachToEntity}).
 * With a creature the anchor moves with it every tick, and for small creatures the roles swap: the
 * creature hangs on the rope and the player is its anchor. Either way the player controls the
 * winch (right-click reels in for energy, sneak pays out, left-click lets go) and the same
 * {@link SwingPhysics} moves whoever hangs on the rope.
 *
 * <h2>Lifecycle</h2>
 * <pre>
 *   attach()  -> session created, rope spawned
 *   tickAll() -> every server tick: physics step, velocity applied, rope redrawn, HUD updated
 *   release() -> session removed, rope despawned  (player input, death, quit, world change, ...)
 * </pre>
 * A session also ends by itself when the player reaches the anchor (unless they turned
 * auto-release off), goes offline, dies, switches to spectator, changes world, ends up farther
 * than {@code snap-distance} from the anchor (e.g. teleported), enters a region that forbids assisted
 * movement, or the rope entities are removed externally.
 *
 * <p>All methods must be called on the main server thread.
 */
public final class HookManager {

    /** Minimum ticks between "out of energy" sounds, so holding right-click doesn't spam them. */
    private static final int DENY_SOUND_INTERVAL = 10;

    /** ATDisc (C12): another plugin puts this on a player who may not grapple right now (MovementGuard's region flag). */
    private static final String DENIED_METADATA = "assisted-movement-denied";

    private final Supplier<GrappleSettings> settings;
    private final EnergyManager energy;
    private final PlayerSettings prefs;
    private final Map<UUID, GrappleSession> active = new HashMap<>();

    public HookManager(Supplier<GrappleSettings> settings, EnergyManager energy, PlayerSettings prefs) {
        this.settings = settings;
        this.energy = energy;
        this.prefs = prefs;
    }

    /** ATDisc (C12): whether the player is somewhere that forbids assisted movement. */
    public static boolean isForbidden(Player p) {
        return p.hasMetadata(DENIED_METADATA);
    }

    public boolean isHooked(Player p) {
        return active.containsKey(p.getUniqueId());
    }

    /**
     * Starts (or extends) reeling in. Called on right-click while attached. Refused with a
     * "fail" click when the player is out of energy; the energy itself is paid per tick in
     * {@link #tickPlayer}. Reeling out needs no call: it happens on every tick the player is sneaking.
     */
    public void reel(Player p) {
        GrappleSession s = active.get(p.getUniqueId());
        if (s == null) {
            return;
        }
        if (energy.canReelIn(p)) {
            s.swing.reelTicks = SwingPhysics.REEL_DURATION_TICKS;
        } else {
            denyReel(p, s);
        }
    }

    private void denyReel(Player p, GrappleSession s) {
        if (s.swing.ticks - s.lastDeniedTick >= DENY_SOUND_INTERVAL) {
            s.lastDeniedTick = s.swing.ticks;
            GrappleEffects.outOfEnergy(p);
        }
    }

    /**
     * Attaches the player's hook at {@code anchor}, replacing any existing one. Does nothing if
     * the anchor is out of range or too close.
     */
    public void attach(Player p, Vector anchor) {
        attach(p, anchor, settings.get().hook().maxRange());
    }

    /** As {@link #attach(Player, Vector)}, for a hook with this range (ATDisc C10: longer with a range bonus). */
    public void attach(Player p, Vector anchor, double maxRange) {
        release(p);
        GrappleSettings cfg = settings.get();

        Vector pos = p.getBoundingBox().getCenter();
        double dist = pos.distance(anchor);
        // Written as !(in range) so that a NaN distance is also rejected.
        if (!(dist <= maxRange && dist >= SwingPhysics.MIN_ATTACH_DISTANCE)) {
            return;
        }

        RopeRenderer rope = RopeRenderer.spawn(p.getLocation(), cfg, maxRange);

        Vector startVel = SwingPhysics.attachVelocity(pos, anchor, p.getVelocity(), cfg);
        p.setVelocity(startVel);
        GrappleEffects.attach(p, anchor.toLocation(p.getWorld()));

        SwingState swing = new SwingState(anchor, SwingPhysics.initialRopeLength(dist, cfg), pos, startVel);
        GrappleSession session = new GrappleSession(swing, rope, null, false, maxRange);
        active.put(p.getUniqueId(), session);
        renderRope(p, session);
    }

    /**
     * Ties the player's rope to {@code target}, replacing any existing one. If {@code targetSwings},
     * the creature hangs on the rope and the player is its anchor; otherwise the player swings from
     * the creature. Does nothing if they are out of range or too close.
     */
    public void attachToEntity(Player p, LivingEntity target, boolean targetSwings) {
        attachToEntity(p, target, targetSwings, settings.get().hook().maxRange());
    }

    /** As {@link #attachToEntity(Player, LivingEntity, boolean)}, for a hook with this range (ATDisc C10). */
    public void attachToEntity(Player p, LivingEntity target, boolean targetSwings, double maxRange) {
        release(p);
        GrappleSettings cfg = settings.get();

        LivingEntity swinger = targetSwings ? target : p;
        Vector pos = swinger.getBoundingBox().getCenter();
        Vector anchor = (targetSwings ? p : target).getBoundingBox().getCenter();
        double dist = pos.distance(anchor);
        if (!(dist <= maxRange && dist >= SwingPhysics.MIN_ATTACH_DISTANCE)) {
            return;
        }

        RopeRenderer rope = RopeRenderer.spawn(p.getLocation(), cfg, maxRange);

        Vector startVel = SwingPhysics.attachVelocity(pos, anchor, swinger.getVelocity(), cfg);
        swinger.setVelocity(startVel);
        GrappleEffects.attach(p, target.getBoundingBox().getCenter().toLocation(p.getWorld()));

        SwingState swing = new SwingState(anchor, SwingPhysics.initialRopeLength(dist, cfg), pos, startVel);
        GrappleSession session = new GrappleSession(swing, rope, target, targetSwings, maxRange);
        active.put(p.getUniqueId(), session);
        renderRope(p, session);
    }

    /**
     * Cuts the player's rope, if attached. Fast-moving players get a small upward hop so letting
     * go mid-swing feels like a launch.
     */
    public void release(Player p) {
        GrappleSession s = active.remove(p.getUniqueId());
        if (s == null) {
            return;
        }
        s.rope.remove();
        if (settings.get().visuals().showHud()) {
            GrappleHud.clear(p);
        }

        LivingEntity swinger = s.swinger(p);
        if (swinger.isValid()) {
            Vector v = swinger.getVelocity();
            if (v.lengthSquared() > SwingPhysics.RELEASE_HOP_MIN_SPEED_SQ) {
                swinger.setVelocity(v.add(new Vector(0.0, SwingPhysics.RELEASE_HOP, 0.0)));
            }
        }
        GrappleEffects.release(p);
    }

    /** Removes every rope without effects. Used on plugin shutdown. */
    public void releaseAll() {
        active.values().forEach(s -> s.rope.remove());
        active.clear();
    }

    /** Advances every attached hook by one tick. Scheduled every tick by the plugin. */
    public void tickAll() {
        GrappleSettings cfg = settings.get();
        // Iterate over a snapshot: tickPlayer applies velocity, which fires events that other
        // plugins could use to call back into release()/attach().
        for (Map.Entry<UUID, GrappleSession> entry : List.copyOf(active.entrySet())) {
            Player p = Bukkit.getPlayer(entry.getKey());
            GrappleSession s = entry.getValue();
            boolean keep = p != null
                    && p.isOnline()
                    && !p.isDead()
                    && p.getGameMode() != GameMode.SPECTATOR
                    && !isForbidden(p) // ATDisc (C12)
                    && p.getWorld().equals(s.rope.world())
                    && s.rope.isIntact()
                    && targetStillThere(p, s)
                    && tickPlayer(p, s, cfg);
            if (!keep) {
                s.rope.remove();
                if (p != null && cfg.visuals().showHud()) {
                    GrappleHud.clear(p);
                }
                active.remove(entry.getKey(), s);
            }
        }
    }

    /** True for a block anchor; for a creature, whether it is still alive and in the player's world. */
    private static boolean targetStillThere(Player p, GrappleSession s) {
        return s.target == null
                || (s.target.isValid() && !s.target.isDead() && s.target.getWorld().equals(p.getWorld()));
    }

    /** @return false if the session should end. */
    private boolean tickPlayer(Player p, GrappleSession s, GrappleSettings cfg) {
        LivingEntity swinger = s.swinger(p);
        if (s.target != null) {
            // A creature's rope: the fixed end follows whoever is at it.
            s.swing.anchor.copy((s.targetSwings ? p : s.target).getBoundingBox().getCenter());
        }
        Vector pos = swinger.getBoundingBox().getCenter();

        // Teleported (or otherwise moved) far beyond any real rope length: break the rope.
        double snap = RangeBonus.snapDistance(cfg.hook().snapDistance(), cfg.hook().maxRange(), s.maxRange); // ATDisc (C10)
        if (SwingPhysics.ropeSnaps(pos, s.swing.anchor, snap)) {
            GrappleEffects.release(p);
            return false;
        }

        // Reeling in costs energy every tick; running dry stops the reel mid-pull.
        if (s.swing.isReelingIn() && !energy.payForReelTick(p)) {
            s.swing.reelTicks = 0;
            denyReel(p, s);
        }

        // Sneaking is polled every tick (rather than using PlayerToggleSneakEvent) so holding it
        // pays out rope continuously. Geyser forwards Bedrock sneaking as the same Java state.
        // Creature ropes reel in faster than block ropes (entity-hook.pull-speed).
        double pullSpeed = s.target == null ? cfg.physics().pullSpeed() : cfg.entityHook().pullSpeed();
        SwingPhysics.Input input = new SwingPhysics.Input(p.isSneaking(), prefs.get(p, Toggle.AUTO_RELEASE), pullSpeed, s.maxRange);
        // Only the player steers with the camera; a creature on the rope just swings (a zero look
        // vector turns steering off).
        Vector look = s.targetSwings ? new Vector() : p.getEyeLocation().getDirection();
        SwingPhysics.Step step = SwingPhysics.step(s.swing, pos, look, input, cfg);
        if (step == null) {
            return false; // reached the anchor with auto-release on
        }

        swinger.setVelocity(step.velocity());
        swinger.setFallDistance(0.0f); // no fall damage while attached

        boolean evenTick = s.swing.ticks % 2 == 0;
        if (evenTick) {
            switch (step.reel()) {
                case IN -> GrappleEffects.reelInTick(p);
                case OUT -> GrappleEffects.reelOutTick(p);
                case NONE -> { }
            }
        }
        if (step.velocity().lengthSquared() > GrappleEffects.TRAIL_MIN_SPEED_SQ && evenTick) {
            GrappleEffects.trail(pos.toLocation(p.getWorld()));
        }
        if (cfg.visuals().showHud()) {
            double fraction = energy.enabled() ? energy.fraction(p) : Double.NaN;
            GrappleHud.showAttached(p, step, fraction, cfg.hook().maxSpeed(), s.maxRange);
        }

        renderRope(p, s);
        return true;
    }

    /** Draws the rope from the player's hand to the anchor, or from a creature on the rope to the hand. */
    private static void renderRope(Player p, GrappleSession s) {
        SwingState swing = s.swing;
        Vector right = RopeCurve.rightOf(p.getEyeLocation().getDirection());
        Vector hand = RopeCurve.handPosition(p.getBoundingBox().getCenter(), right);
        if (s.targetSwings) {
            Vector body = s.target.getBoundingBox().getCenter();
            Vector control = RopeCurve.controlPoint(body, hand, swing.velocity, right, swing.ticks, swing.isReelingIn());
            s.rope.render(body, control, hand);
        } else {
            Vector control = RopeCurve.controlPoint(hand, swing.anchor, swing.velocity, right,
                    swing.ticks, swing.isReelingIn());
            s.rope.render(hand, control, swing.anchor);
        }
    }
}
