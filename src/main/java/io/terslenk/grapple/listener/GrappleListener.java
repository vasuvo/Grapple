package io.terslenk.grapple.listener;

import io.terslenk.grapple.energy.EnergyManager;
import io.terslenk.grapple.hook.EntityHookHandler;
import io.terslenk.grapple.hook.HeldItemHud;
import io.terslenk.grapple.hook.HookLauncher;
import io.terslenk.grapple.hook.HookManager;
import io.terslenk.grapple.item.GrappleItem;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Translates Bukkit events into grapple actions. Contains no game logic of its own.
 *
 * <table>
 *   <caption>Controls (main hand only)</caption>
 *   <tr><td>Right-click, not attached</td><td>fire hook</td></tr>
 *   <tr><td>Right-click, attached</td><td>reel in</td></tr>
 *   <tr><td>Hold sneak, attached</td><td>reel out (polled by {@link HookManager#tickAll})</td></tr>
 *   <tr><td>Left-click</td><td>cut rope</td></tr>
 *   <tr><td>Drop the hook</td><td>cut rope</td></tr>
 *   <tr><td>Hook hits a creature</td><td>damage, then a rope to it ({@link EntityHookHandler})</td></tr>
 * </table>
 *
 * <p>Every control maps to input that Geyser translates for Bedrock players: use-item (right
 * click), arm swing (left click, which Paper reports as LEFT_CLICK_AIR/BLOCK) and sneaking.
 */
public final class GrappleListener implements Listener {

    private final GrappleItem item;
    private final HookLauncher launcher;
    private final HookManager hooks;
    private final EntityHookHandler entityHooks;
    private final EnergyManager energy;
    private final HeldItemHud heldItemHud;

    public GrappleListener(GrappleItem item, HookLauncher launcher, HookManager hooks, EntityHookHandler entityHooks,
                           EnergyManager energy, HeldItemHud heldItemHud) {
        this.item = item;
        this.launcher = launcher;
        this.hooks = hooks;
        this.entityHooks = entityHooks;
        this.energy = energy;
        this.heldItemHud = heldItemHud;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        ItemStack held = e.getItem();
        if (!item.isGrappleItem(held)) {
            return;
        }
        Player p = e.getPlayer();
        switch (e.getAction()) {
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> {
                e.setCancelled(true); // don't place the tripwire hook / use the block
                if (hooks.isHooked(p)) {
                    hooks.reel(p);
                } else {
                    launcher.fire(p, held);
                }
            }
            case LEFT_CLICK_AIR, LEFT_CLICK_BLOCK -> {
                e.setCancelled(true);
                cutRope(p);
            }
            default -> { }
        }
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        if (launcher.isHookProjectile(e.getEntity())) {
            if (e.getHitEntity() != null) {
                // No vanilla arrow damage or knockback: the hook deals its own (EntityHookHandler).
                // Block hits stay uncancelled, so the arrow's position is the exact anchor point.
                e.setCancelled(true);
            }
            launcher.onHookHit((AbstractArrow) e.getEntity(), e.getHitBlock(), e.getHitEntity());
        }
    }

    /** Lets the entity hook see whether its own damage landed (not cancelled by PvP or region rules). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        entityHooks.onDamage(e);
    }

    /** Grappling hooks can't be used as crafting ingredients (e.g. tripwire hooks in recipes). */
    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack ingredient : e.getInventory().getMatrix()) {
            if (item.isGrappleItem(ingredient)) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    /**
     * Dropping the hook lets go of the rope. The server takes the item out of the inventory before
     * firing this event, so a hook still in the main hand means the player only threw away a spare.
     * Runs last and skips cancelled drops, because then the player keeps the hook.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        if (item.isGrappleItem(e.getItemDrop().getItemStack())
                && !item.isGrappleItem(p.getInventory().getItemInMainHand())) {
            cutRope(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        cutRope(e.getPlayer());
        energy.unload(e.getPlayer()); // saved to the player's data before it is written to disk
        heldItemHud.forget(e.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        cutRope(e.getPlayer());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        cutRope(e.getPlayer());
    }

    /** Ends both phases: discards a hook in flight and releases an attached rope. */
    private void cutRope(Player p) {
        launcher.cancel(p);
        hooks.release(p);
    }
}
