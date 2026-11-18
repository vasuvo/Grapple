package io.terslenk.grapple.hook;

import io.terslenk.grapple.config.GrappleSettings;
import io.terslenk.grapple.energy.EnergyManager;
import io.terslenk.grapple.item.GrappleItem;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Shows the energy bar on the action bar while a player holds a grappling hook without being
 * attached, so they can check their energy before they grapple. (While attached, {@link HookManager}
 * shows the full readout instead.)
 *
 * <p>The action bar is cleared once when the player stops holding the hook, and never touched
 * otherwise, so it doesn't interfere with other plugins' action-bar messages.
 */
public final class HeldItemHud {

    private final Supplier<GrappleSettings> settings;
    private final GrappleItem item;
    private final HookManager hooks;
    private final EnergyManager energy;
    /** Players currently being shown the holding readout. */
    private final Set<UUID> showing = new HashSet<>();

    public HeldItemHud(Supplier<GrappleSettings> settings, GrappleItem item, HookManager hooks, EnergyManager energy) {
        this.settings = settings;
        this.item = item;
        this.hooks = hooks;
        this.energy = energy;
    }

    /** Updates every online player's readout. Scheduled every tick by the plugin. */
    public void tick() {
        GrappleSettings cfg = settings.get();
        boolean enabled = cfg.visuals().showHud() && energy.enabled();
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean holding = enabled
                    && !hooks.isHooked(p)
                    && item.isGrappleItem(p.getInventory().getItemInMainHand());
            if (holding) {
                GrappleHud.showHolding(p, energy.fraction(p), cfg.hook().maxSpeed(), cfg.hook().maxRange());
                showing.add(p.getUniqueId());
            } else if (showing.remove(p.getUniqueId()) && !hooks.isHooked(p)) {
                GrappleHud.clear(p);
            }
        }
    }

    /** Forgets a player who left. */
    public void forget(Player p) {
        showing.remove(p.getUniqueId());
    }
}
