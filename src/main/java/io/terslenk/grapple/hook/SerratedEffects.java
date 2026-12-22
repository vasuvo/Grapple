package io.terslenk.grapple.hook;

import io.terslenk.grapple.item.SerratedHook;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

/**
 * ATDisc (C11): what a serrated hook ({@link SerratedHook}) does to the creature it grabs: it bleeds, and it takes more
 * damage from every attacker for a while. At most once per player per cooldown; the rope works as usual either way.
 *
 * <p>It is only called once the hook's own damage landed ({@link EntityHookHandler}), so PvP settings, protected regions
 * and parties without friendly fire (ValhallaMMO cancels hits between party members) are respected as for the hook.
 *
 * <p>The bleed is ValhallaMMO's own when that plugin runs (its {@code Bleeder}: bleed resistance, its particles and damage
 * type), found by reflection so Grapple doesn't need it; otherwise a plain stand-in: a hit of
 * {@code bleed-damage} every {@link #BLEED_INTERVAL} ticks while it lasts. All methods run on the main thread.
 */
public final class SerratedEffects implements Listener {

    /** Ticks between two bleed hits of the stand-in (ValhallaMMO's own default too). */
    static final int BLEED_INTERVAL = 40;

    private final Plugin plugin;
    /** Server tick of each player's last serrated grab. */
    private final Map<UUID, Long> lastUse = new HashMap<>();
    /** Creatures taking more damage: until which tick, and by how much. */
    private final Map<UUID, Mark> marks = new HashMap<>();
    private Method valhallaBleed;
    private Object ranged;
    private boolean valhallaLooked;

    private record Mark(long untilTick, double multiplier) {}

    public SerratedEffects(Plugin plugin) {
        this.plugin = plugin;
    }

    private static long now() {
        return Bukkit.getCurrentTick();
    }

    /** The grab of {@code p}'s serrated hook landed on {@code target}. Does nothing while the player's cooldown runs. */
    public void grabbed(Player p, LivingEntity target, SerratedHook serrated) {
        if (serrated == null || target.isDead()) {
            return;
        }
        long now = now();
        if (!SerratedHook.ready(lastUse.get(p.getUniqueId()), now, serrated.cooldownTicks())) {
            return;
        }
        lastUse.put(p.getUniqueId(), now);
        marks.values().removeIf(m -> m.untilTick() < now); // keep the map small
        if (serrated.vulnerability() > 0) {
            marks.put(target.getUniqueId(), new Mark(now + serrated.ticks(), serrated.damageMultiplier()));
        }
        if (serrated.bleedDamage() > 0) {
            bleed(p, target, serrated);
        }
        target.getWorld().spawnParticle(Particle.BLOCK, target.getLocation().add(0, target.getHeight() / 2, 0),
                20, 0.3, 0.3, 0.3, Material.REDSTONE_BLOCK.createBlockData());
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.8F, 0.8F);
    }

    /** Every hit on a marked creature (HIGH, before ValhallaMMO's own damage sums at HIGHEST): more damage while it lasts. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (marks.isEmpty()) {
            return;
        }
        Mark m = marks.get(e.getEntity().getUniqueId());
        if (m == null) {
            return;
        }
        if (m.untilTick() < now()) {
            marks.remove(e.getEntity().getUniqueId());
            return;
        }
        e.setDamage(e.getDamage() * m.multiplier());
    }

    /** Forgets a player's cooldown when they leave. */
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastUse.remove(e.getPlayer().getUniqueId());
    }

    private void bleed(Player p, LivingEntity target, SerratedHook serrated) {
        if (valhallaBleed(p, target, serrated)) {
            return;
        }
        int hits = SerratedHook.bleedHits(serrated.ticks(), BLEED_INTERVAL);
        DamageSource source = DamageSource.builder(DamageType.GENERIC).withCausingEntity(p).withDirectEntity(p).build();
        for (int i = 0; i < hits; i++) {
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (!target.isValid() || target.isDead()) {
                    return;
                }
                int frames = target.getNoDamageTicks();
                target.setNoDamageTicks(0);
                target.damage(serrated.bleedDamage(), source);
                target.setNoDamageTicks(frames);
                target.getWorld().spawnParticle(Particle.BLOCK, target.getLocation().add(0, target.getHeight() / 2, 0),
                        8, 0.3, 0.3, 0.3, Material.REDSTONE_BLOCK.createBlockData());
            }, 1L + (long) i * BLEED_INTERVAL);
        }
    }

    /** ValhallaMMO's bleed ({@code Bleeder.inflictBleed(target, cause, ticks, damage, RANGED)}); false when it isn't there. */
    private boolean valhallaBleed(Player p, LivingEntity target, SerratedHook serrated) {
        Plugin valhalla = Bukkit.getPluginManager().getPlugin("ValhallaMMO");
        if (valhalla == null || !valhalla.isEnabled()) {
            return false;
        }
        if (!valhallaLooked) {
            valhallaLooked = true;
            try {
                ClassLoader loader = valhalla.getClass().getClassLoader();
                Class<?> bleeder = Class.forName("me.athlaeos.valhallammo.utility.Bleeder", true, loader);
                Class<?> combat = Class.forName("me.athlaeos.valhallammo.dom.CombatType", true, loader);
                valhallaBleed = bleeder.getMethod("inflictBleed", LivingEntity.class, Entity.class, int.class, double.class, combat);
                for (Object c : combat.getEnumConstants()) {
                    if (c.toString().equals("RANGED")) {
                        ranged = c;
                    }
                }
            } catch (ReflectiveOperationException | LinkageError ex) {
                valhallaBleed = null;
                plugin.getLogger().log(Level.WARNING, "ValhallaMMO's bleed not found, the serrated hook uses its own: " + ex);
            }
        }
        if (valhallaBleed == null || ranged == null) {
            return false;
        }
        try {
            valhallaBleed.invoke(null, target, p, serrated.ticks(), serrated.bleedDamage(), ranged);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().log(Level.WARNING, "ValhallaMMO's bleed failed, the serrated hook uses its own from now on", ex);
            valhallaBleed = null;
            return false;
        }
    }

    /** Clears everything (plugin disabled). */
    public void clear() {
        lastUse.clear();
        marks.clear();
    }
}
