package io.terslenk.grapple.energy;

import io.terslenk.grapple.config.GrappleSettings;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Tracks every player's {@link EnergyPool}: spending, regeneration and persistence.
 *
 * <p>Energy is kept in memory while a player is online and saved to the player's persistent data
 * ({@code grapple:energy}) when they leave or the plugin shuts down. So relogging doesn't refill
 * it, and it survives restarts. Players with no saved value start full.
 *
 * <p>When energy is disabled in the config, every check passes and nothing is spent, so callers
 * don't need to special-case it.
 *
 * <p>All methods must be called on the main server thread.
 */
public final class EnergyManager {

    private final Supplier<GrappleSettings> settings;
    private final NamespacedKey key;
    private final Map<UUID, EnergyPool> pools = new HashMap<>();
    /** Ticks since the plugin started; the clock for regeneration delays. */
    private long now;

    public EnergyManager(Plugin plugin, Supplier<GrappleSettings> settings) {
        this.settings = settings;
        this.key = new NamespacedKey(plugin, "energy");
    }

    public boolean enabled() {
        return settings.get().energy().enabled();
    }

    /** True if the player has any energy left to reel in with. */
    public boolean canReelIn(Player p) {
        return !enabled() || !pool(p).isEmpty();
    }

    /**
     * Pays for one tick of reeling in.
     *
     * @return false if the player is out of energy and the reel should stop
     */
    public boolean payForReelTick(Player p) {
        return !enabled() || pool(p).drain(settings.get().energy().reelInCost(), now);
    }

    /**
     * Pays for firing a hook.
     *
     * @return false (spending nothing) if the player can't afford it
     */
    public boolean payForFire(Player p) {
        return !enabled() || pool(p).trySpend(settings.get().energy().fireCost(), now);
    }

    /** Energy as a fraction of the maximum, in [0, 1]. */
    public double fraction(Player p) {
        return pool(p).fraction(settings.get().energy().max());
    }

    /**
     * Regenerates everyone's energy by one tick. Scheduled every tick by the plugin.
     *
     * @param attached whether a player is currently hanging on a rope
     */
    public void tick(Predicate<Player> attached) {
        now++;
        GrappleSettings.Energy cfg = settings.get().energy();
        if (!cfg.enabled()) {
            return;
        }
        for (Map.Entry<UUID, EnergyPool> e : pools.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null || (!cfg.regenWhileAttached() && attached.test(p))) {
                continue;
            }
            e.getValue().regen(now, cfg.regenPerTick(), cfg.regenDelayTicks(), cfg.max());
        }
    }

    /** Saves and forgets a player's energy. Call when they leave. */
    public void unload(Player p) {
        EnergyPool pool = pools.remove(p.getUniqueId());
        if (pool != null) {
            save(p, pool);
        }
    }

    /** Saves every online player's energy. Call on plugin shutdown. */
    public void saveAll() {
        for (Map.Entry<UUID, EnergyPool> e : pools.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) {
                save(p, e.getValue());
            }
        }
    }

    private EnergyPool pool(Player p) {
        double max = settings.get().energy().max();
        EnergyPool pool = pools.computeIfAbsent(p.getUniqueId(), id -> new EnergyPool(
                p.getPersistentDataContainer().getOrDefault(key, PersistentDataType.DOUBLE, max)));
        pool.clamp(max);
        return pool;
    }

    private void save(Player p, EnergyPool pool) {
        p.getPersistentDataContainer().set(key, PersistentDataType.DOUBLE, pool.value());
    }
}
