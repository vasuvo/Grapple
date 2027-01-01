package io.terslenk.grapple.hook;

import io.terslenk.grapple.config.GrappleSettings;
import io.terslenk.grapple.energy.EnergyManager;
import io.terslenk.grapple.item.RangeBonus;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Handles the <em>in-flight</em> phase: firing the hook projectile, discarding it when it flies
 * out of range, and handing a block hit to {@link HookManager#attach} and a creature hit to
 * {@link EntityHookHandler#hook}.
 *
 * <p>The projectile is a vanilla arrow with gravity disabled and pickup disallowed, tagged with
 * {@code grapple:grapple_arrow} so hits can be recognised. At most one hook per player is in
 * flight at a time.
 */
public final class HookLauncher {

    private final Plugin plugin;
    private final Supplier<GrappleSettings> settings;
    private final HookManager hooks;
    private final EntityHookHandler entityHooks;
    private final EnergyManager energy;
    private final NamespacedKey arrowKey;
    private final Map<UUID, Arrow> inFlight = new HashMap<>();
    /** The item each in-flight hook was fired from, so a creature hit can put that item on cooldown. */
    private final Map<UUID, ItemStack> firedWith = new HashMap<>();
    /** ATDisc (C10): the range of each in-flight hook (longer with a range bonus on its item). */
    private final Map<UUID, Double> firedRange = new HashMap<>();
    private final NamespacedKey rangeKey;

    public HookLauncher(Plugin plugin, Supplier<GrappleSettings> settings, HookManager hooks,
                        EntityHookHandler entityHooks, EnergyManager energy) {
        this.plugin = plugin;
        this.settings = settings;
        this.hooks = hooks;
        this.entityHooks = entityHooks;
        this.energy = energy;
        this.arrowKey = new NamespacedKey(plugin, "grapple_arrow");
        this.rangeKey = new NamespacedKey(plugin, RangeBonus.KEY_NAME);
    }

    /**
     * Fires a new hook, cutting any existing rope. Ignored while the item is on cooldown or the
     * previous hook is still flying; refused if the player can't pay {@code energy.fire-cost}.
     *
     * @param held the grappling hook item; the cooldown is applied to its cooldown group
     */
    public void fire(Player p, ItemStack held) {
        if (p.hasCooldown(held) || isFlying(inFlight.get(p.getUniqueId()))) {
            return;
        }
        if (HookManager.isForbidden(p)) { // ATDisc (C12)
            GrappleEffects.outOfEnergy(p); // the same "fail" click
            p.sendActionBar(Component.text("You can't grapple here.", NamedTextColor.GRAY));
            return;
        }
        if (!energy.payForFire(p)) {
            GrappleEffects.outOfEnergy(p);
            return;
        }
        cancel(p);
        hooks.release(p);

        GrappleSettings.Hook cfg = settings.get().hook();
        if (cfg.cooldownTicks() > 0) {
            p.setCooldown(held, cfg.cooldownTicks());
        }

        Location origin = p.getEyeLocation();
        Arrow arrow = p.launchProjectile(Arrow.class, origin.getDirection().multiply(cfg.arrowSpeed()));
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setCritical(false);
        arrow.setGravity(false);
        arrow.getPersistentDataContainer().set(arrowKey, PersistentDataType.BYTE, (byte) 1);
        inFlight.put(p.getUniqueId(), arrow);
        firedWith.put(p.getUniqueId(), held.clone());
        double range = RangeBonus.range(cfg.maxRange(), RangeBonus.of(held, rangeKey));
        firedRange.put(p.getUniqueId(), range);
        GrappleEffects.launch(p);

        // Discard the hook once it flies past max range. The task ends itself when the arrow
        // lands or disappears for any other reason.
        double maxDistSq = range * range;
        UUID id = p.getUniqueId();
        plugin.getServer().getScheduler().runTaskTimer(plugin, task -> {
            if (!isFlying(arrow)) {
                inFlight.remove(id, arrow);
                task.cancel();
            } else if (!arrow.getWorld().equals(origin.getWorld())
                    || arrow.getLocation().distanceSquared(origin) > maxDistSq) {
                arrow.remove();
                inFlight.remove(id, arrow);
                task.cancel();
            }
        }, 1L, 1L);
    }

    /** True if {@code e} is a hook projectile fired by this plugin. */
    public boolean isHookProjectile(Entity e) {
        return e instanceof AbstractArrow
                && e.getPersistentDataContainer().has(arrowKey, PersistentDataType.BYTE);
    }

    /**
     * Called when a hook projectile hits something. Block hits attach the rope; creature hits go
     * to {@link EntityHookHandler#hook}. The projectile is always removed.
     *
     * @param hitBlock  the block that was hit, or null if an entity was hit
     * @param hitEntity the entity that was hit, or null if a block was hit
     */
    public void onHookHit(AbstractArrow arrow, Block hitBlock, Entity hitEntity) {
        if (arrow.getShooter() instanceof Player p && !HookManager.isForbidden(p)) { // ATDisc (C12)
            boolean ours = inFlight.remove(p.getUniqueId(), arrow);
            ItemStack item = ours ? firedWith.remove(p.getUniqueId()) : null;
            Double fired = ours ? firedRange.remove(p.getUniqueId()) : null;
            double range = fired != null ? fired : settings.get().hook().maxRange();
            if (hitBlock != null) {
                hooks.attach(p, arrow.getLocation().toVector(), range);
            } else if (hitEntity != null && item != null) {
                entityHooks.hook(p, hitEntity, arrow, item, range);
            }
        }
        arrow.remove();
    }

    /** Removes the player's in-flight hook, if any. */
    public void cancel(Player p) {
        firedWith.remove(p.getUniqueId());
        firedRange.remove(p.getUniqueId());
        Arrow old = inFlight.remove(p.getUniqueId());
        if (old != null && old.isValid()) {
            old.remove();
        }
    }

    /** Removes every in-flight hook. Used on plugin shutdown. */
    public void cancelAll() {
        inFlight.values().forEach(Entity::remove);
        inFlight.clear();
        firedWith.clear();
        firedRange.clear();
    }

    private static boolean isFlying(Arrow a) {
        return a != null && a.isValid() && !a.isDead() && !a.isInBlock();
    }
}
