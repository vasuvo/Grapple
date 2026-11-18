package io.terslenk.grapple;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class GrapplePlugin extends JavaPlugin {
   public NamespacedKey arrowKey;
   public NamespacedKey itemKey;
   private HookManager hooks;

   public void onEnable() {
      this.saveDefaultConfig();
      this.arrowKey = new NamespacedKey(this, "grapple_arrow");
      this.itemKey = new NamespacedKey(this, "grapple_item");
      this.hooks = new HookManager(this);
      this.getServer().getPluginManager().registerEvents(new GrappleListener(this, this.hooks), this);
      this.getServer().getScheduler().runTaskTimer(this, this.hooks::tickAll, 1L, 1L);
      PluginCommand cmd = this.getCommand("grapple");
      if (cmd != null) {
         cmd.setExecutor((sender, var2, var3, args) -> {
            if (!sender.hasPermission("grapple.admin")) {
               sender.sendMessage(Component.text("No permission.", NamedTextColor.RED));
               return true;
            } else if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
               this.reloadConfig();
               this.hooks.loadConfig();
               sender.sendMessage(Component.text("Grapple config reloaded.", NamedTextColor.GREEN));
               return true;
            } else {
               if (sender instanceof Player p) {
                  p.getInventory().addItem(new ItemStack[]{this.createItem()});
                  p.sendMessage(Component.text("Right-click: shoot/reel | Left-click/Sneak: release", NamedTextColor.GRAY));
               } else {
                  sender.sendMessage("Usage: /grapple reload");
               }

               return true;
            }
         });
      }
   }

   public void onDisable() {
      if (this.hooks != null) {
         this.hooks.releaseAll();
      }
   }

   public ItemStack createItem() {
      String matName = this.getConfig().getString("item.material", "TRIPWIRE_HOOK");
      Material mat = Material.matchMaterial(matName);
      if (mat == null || !mat.isItem()) {
         mat = Material.TRIPWIRE_HOOK;
      }

      ItemStack item = new ItemStack(mat);
      item.editMeta(meta -> {
         String name = this.getConfig().getString("item.name", "Grappling Hook");
         meta.displayName(Component.text(name, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
         meta.setMaxStackSize(1);
         String modelKey = this.getConfig().getString("item.model", "");
         if (!modelKey.isBlank()) {
            NamespacedKey key = NamespacedKey.fromString(modelKey);
            if (key != null) {
               meta.setItemModel(key);
            }
         }

         int cmd = this.getConfig().getInt("item.custom-model-data", 0);
         if (cmd > 0) {
            CustomModelDataComponent comp = meta.getCustomModelDataComponent();
            comp.setFloats(List.of((float)cmd));
            meta.setCustomModelDataComponent(comp);
         }

         meta.getPersistentDataContainer().set(this.itemKey, PersistentDataType.BYTE, (byte)1);
      });
      return item;
   }

   public boolean isGrappleItem(ItemStack item) {
      return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(this.itemKey, PersistentDataType.BYTE);
   }
}
