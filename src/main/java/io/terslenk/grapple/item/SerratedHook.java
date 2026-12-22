package io.terslenk.grapple.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * ATDisc (C11): a serrated hook. Another plugin (our ValhallaMMO's Serrated Hook, a smithing upgrade with a Shark Tooth)
 * writes these numbers on the grappling hook item; a creature the hook then grabs bleeds and takes more damage for a
 * while, at most once per cooldown. Hooks without them work as before. Pure apart from {@link #of}, for tests.
 *
 * @param seconds       how long the bleed and the extra damage last ({@code grapple:serrated_seconds})
 * @param bleedDamage   damage of each bleed hit ({@code grapple:serrated_bleed_damage})
 * @param vulnerability extra damage the creature takes meanwhile, 0.15 = +15 % ({@code grapple:serrated_vulnerability})
 * @param cooldown      seconds before the next grab can do it again ({@code grapple:serrated_cooldown})
 */
public record SerratedHook(double seconds, double bleedDamage, double vulnerability, double cooldown) {

    public static final String SECONDS = "serrated_seconds";
    public static final String BLEED_DAMAGE = "serrated_bleed_damage";
    public static final String VULNERABILITY = "serrated_vulnerability";
    public static final String COOLDOWN = "serrated_cooldown";
    /** Limits, whatever the item says. */
    public static final double MAX_SECONDS = 20, MAX_BLEED_DAMAGE = 4, MAX_VULNERABILITY = 0.5, MIN_COOLDOWN = 1;

    /** The serrated hook these numbers make, kept within the limits; null when there is none (no or no positive seconds). */
    public static SerratedHook from(Double seconds, Double bleedDamage, Double vulnerability, Double cooldown) {
        if (seconds == null || !(seconds > 0)) {
            return null; // also NaN
        }
        return new SerratedHook(Math.min(MAX_SECONDS, seconds), clamp(bleedDamage, MAX_BLEED_DAMAGE),
                clamp(vulnerability, MAX_VULNERABILITY), Math.max(MIN_COOLDOWN, cooldown == null || cooldown.isNaN() ? 0 : cooldown));
    }

    private static double clamp(Double v, double max) {
        return v == null || !(v > 0) ? 0 : Math.min(max, v);
    }

    /** The numbers on {@code item} (keys in {@code plugin}'s namespace, {@code grapple:...}); null without them. Null-safe. */
    public static SerratedHook of(ItemStack item, Plugin plugin) {
        if (item == null || item.isEmpty()) {
            return null;
        }
        PersistentDataContainerView pdc = item.getPersistentDataContainer();
        return from(get(pdc, plugin, SECONDS), get(pdc, plugin, BLEED_DAMAGE), get(pdc, plugin, VULNERABILITY), get(pdc, plugin, COOLDOWN));
    }

    private static Double get(PersistentDataContainerView pdc, Plugin plugin, String key) {
        return pdc.get(new NamespacedKey(plugin, key), PersistentDataType.DOUBLE);
    }

    /** How long it lasts, in ticks. */
    public int ticks() {
        return (int) Math.round(seconds * 20);
    }

    /** The cooldown in ticks. */
    public int cooldownTicks() {
        return (int) Math.round(cooldown * 20);
    }

    /** What the creature's damage is multiplied by meanwhile. */
    public double damageMultiplier() {
        return 1 + vulnerability;
    }

    /** Whether a player who last used it at {@code lastTick} may again at {@code now} (pure). */
    public static boolean ready(Long lastTick, long now, int cooldownTicks) {
        return lastTick == null || now - lastTick >= cooldownTicks;
    }

    /**
     * The ticks (counted from the grab) of the bleed hits: the first at once, then every {@code interval} ticks while it
     * lasts. Used when ValhallaMMO's bleed isn't there.
     */
    public static int bleedHits(int ticks, int interval) {
        if (ticks <= 0 || interval <= 0) {
            return 0;
        }
        return (ticks - 1) / interval + 1;
    }
}
