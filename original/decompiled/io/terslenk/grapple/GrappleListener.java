package io.terslenk.grapple;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.AbstractArrow.PickupStatus;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public final class GrappleListener implements Listener {
   private final GrapplePlugin plugin;
   private final HookManager hooks;
   private final Map<UUID, Arrow> trackedArrows = new HashMap<>();

   public GrappleListener(GrapplePlugin plugin, HookManager hooks) {
      this.plugin = plugin;
      this.hooks = hooks;
   }

   @EventHandler
   public void onInteract(PlayerInteractEvent e) {
      if (e.getHand() == EquipmentSlot.HAND) {
         ItemStack item = e.getItem();
         if (this.plugin.isGrappleItem(item)) {
            Player p = e.getPlayer();
            switch (e.getAction()) {
               case RIGHT_CLICK_AIR:
               case RIGHT_CLICK_BLOCK:
                  e.setCancelled(true);
                  if (this.hooks.isHooked(p)) {
                     this.hooks.reel(p);
                  } else {
                     this.fire(p, item.getType());
                  }
                  break;
               case LEFT_CLICK_AIR:
               case LEFT_CLICK_BLOCK:
                  e.setCancelled(true);
                  this.removeArrow(p);
                  this.hooks.release(p);
            }
         }
      }
   }

   private void fire(Player p, Material itemType) {
      if (!p.hasCooldown(itemType)) {
         Arrow current = this.trackedArrows.get(p.getUniqueId());
         if (current == null || !current.isValid() || current.isDead() || current.isInBlock()) {
            this.removeArrow(p);
            this.hooks.release(p);
            if (this.hooks.cooldownTicks > 0) {
               p.setCooldown(itemType, this.hooks.cooldownTicks);
            }

            Location eye = p.getEyeLocation();
            Arrow arrow = (Arrow)p.launchProjectile(Arrow.class, eye.getDirection().multiply(this.hooks.arrowSpeed));
            arrow.setPickupStatus(PickupStatus.DISALLOWED);
            arrow.setCritical(false);
            arrow.setGravity(false);
            arrow.getPersistentDataContainer().set(this.plugin.arrowKey, PersistentDataType.BYTE, (byte)1);
            this.trackedArrows.put(p.getUniqueId(), arrow);
            p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, 0.7F, 1.2F);
            double maxDistSq = this.hooks.maxRange * this.hooks.maxRange;
            Bukkit.getScheduler().runTaskTimer(this.plugin, task -> {
               if (arrow.isValid() && !arrow.isDead() && !arrow.isInBlock()) {
                  if (!arrow.getWorld().equals(eye.getWorld()) || arrow.getLocation().distanceSquared(eye) > maxDistSq) {
                     arrow.remove();
                     this.trackedArrows.remove(p.getUniqueId(), arrow);
                     task.cancel();
                  }
               } else {
                  this.trackedArrows.remove(p.getUniqueId(), arrow);
                  task.cancel();
               }
            }, 1L, 1L);
         }
      }
   }

   private void removeArrow(Player p) {
      Arrow old = this.trackedArrows.remove(p.getUniqueId());
      if (old != null && old.isValid()) {
         old.remove();
      }
   }

   @EventHandler
   public void onHit(ProjectileHitEvent e) {
      if (e.getEntity() instanceof AbstractArrow arrow) {
         if (arrow.getPersistentDataContainer().has(this.plugin.arrowKey, PersistentDataType.BYTE)) {
            if (arrow.getShooter() instanceof Player p) {
               this.trackedArrows.remove(p.getUniqueId(), arrow);
               if (e.getHitBlock() != null) {
                  this.hooks.attach(p, arrow.getLocation().toVector());
               }
            }

            arrow.remove();
         }
      }
   }

   @EventHandler
   public void onCraft(PrepareItemCraftEvent e) {
      for (ItemStack item : e.getInventory().getMatrix()) {
         if (this.plugin.isGrappleItem(item)) {
            e.getInventory().setResult(null);
            return;
         }
      }
   }

   @EventHandler
   public void onSneak(PlayerToggleSneakEvent e) {
      if (e.isSneaking()) {
         this.removeArrow(e.getPlayer());
         this.hooks.release(e.getPlayer());
      }
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent e) {
      this.removeArrow(e.getPlayer());
      this.hooks.release(e.getPlayer());
   }

   @EventHandler
   public void onDeath(PlayerDeathEvent e) {
      this.removeArrow(e.getPlayer());
      this.hooks.release(e.getPlayer());
   }

   @EventHandler
   public void onWorldChange(PlayerChangedWorldEvent e) {
      this.removeArrow(e.getPlayer());
      this.hooks.release(e.getPlayer());
   }
}
