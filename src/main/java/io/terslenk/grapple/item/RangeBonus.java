package io.terslenk.grapple.item;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * ATDisc (C10): a longer rope for an upgraded hook. Another plugin (our ValhallaMMO's Snatcher Line, a smithing upgrade
 * with a Snatcher Squid) writes {@code grapple:range_bonus} (a double, 0.5 = +50 %) on the grappling hook item; the hook
 * then flies, attaches and pays out rope that much further. Hooks without it work as before.
 */
public final class RangeBonus {

    /** The data key's name; with the plugin's namespace {@code grapple:range_bonus}. */
    public static final String KEY_NAME = "range_bonus";
    /** At most this much more range (+100 %), whatever the item says. */
    public static final double MAX = 1.0;

    private RangeBonus() {}

    /** The hook's range: the configured {@code max-range} times (1 + bonus), the bonus kept within 0 and {@link #MAX}. */
    public static double range(double maxRange, double bonus) {
        if (!(bonus > 0)) {
            return maxRange; // also NaN
        }
        return maxRange * (1.0 + Math.min(MAX, bonus));
    }

    /** The snap distance for that range: the configured one plus the extra range, so the margin above the range stays. */
    public static double snapDistance(double snapDistance, double maxRange, double range) {
        return snapDistance + Math.max(0.0, range - maxRange);
    }

    /** The bonus written on {@code item} under {@code key}; 0 without one. Null-safe. */
    public static double of(ItemStack item, NamespacedKey key) {
        if (item == null || item.isEmpty()) {
            return 0.0;
        }
        Double bonus = item.getPersistentDataContainer().get(key, PersistentDataType.DOUBLE);
        return bonus == null ? 0.0 : bonus;
    }
}
