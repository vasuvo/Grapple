package io.terslenk.grapple.item;

import io.terslenk.grapple.config.GrappleSettings;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.inventory.meta.components.UseCooldownComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Creates and recognises grappling hook items.
 *
 * <p>An item is a grappling hook if and only if it carries the {@code grapple:grapple_item}
 * persistent-data tag. Material, name and model are purely cosmetic, so changing them in the config
 * never breaks hooks players already own.
 *
 * <p><b>Choosing a material:</b> use a non-block item. A block item (like the original tripwire
 * hook) makes the client briefly show a placed block on right-click before the server cancels it.
 * Any material works mechanically; see the README for how specific items behave with Geyser.
 *
 * <p><b>Compatibility:</b> don't rename {@link #KEY_NAME} (or the plugin itself, which forms the
 * key's namespace), or every existing grappling hook in the world stops working.
 */
public final class GrappleItem {

    public static final String KEY_NAME = "grapple_item";

    private final NamespacedKey key;
    private final NamespacedKey cooldownGroup;

    public GrappleItem(Plugin plugin) {
        this.key = new NamespacedKey(plugin, KEY_NAME);
        this.cooldownGroup = new NamespacedKey(plugin, "grappling_hook");
    }

    /** Builds a fresh grappling hook item from the current settings. */
    public ItemStack create(GrappleSettings config) {
        GrappleSettings.Item settings = config.item();
        ItemStack item = new ItemStack(settings.material());
        item.editMeta(meta -> {
            meta.displayName(Component.text(settings.name(), NamedTextColor.AQUA)
                    .decoration(TextDecoration.ITALIC, false));
            meta.setMaxStackSize(1);
            if (settings.unbreakable()) {
                meta.setUnbreakable(true); // tools would otherwise wear out when hitting mobs
            }
            // Keep the tooltip to the name and controls: hide "Unbreakable" and the tool's
            // attack damage/speed lines. (On 1.21.4 the default attribute lines may still show.)
            meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ATTRIBUTES);
            if (!settings.lore().isEmpty()) {
                // Lore is italic by default in vanilla; only apply that if a line asks for it.
                meta.lore(settings.lore().stream()
                        .map(line -> MiniMessage.miniMessage().deserialize(line)
                                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE))
                        .toList());
            }

            // Item cooldowns apply per cooldown group, which defaults to the item type. Giving the
            // hook its own group means firing it doesn't also put the player's ordinary iron hoes
            // (or whatever the material is) on cooldown. The seconds value only matters if vanilla
            // ever "uses" the item, which never happens as the plugin cancels all interactions;
            // the real cooldown is applied by HookLauncher. It must be positive to be valid.
            UseCooldownComponent cooldown = meta.getUseCooldown();
            cooldown.setCooldownGroup(cooldownGroup);
            cooldown.setCooldownSeconds(Math.max(1, config.hook().cooldownTicks()) / 20.0f);
            meta.setUseCooldown(cooldown);

            if (!settings.model().isBlank()) {
                NamespacedKey model = NamespacedKey.fromString(settings.model());
                if (model != null) {
                    meta.setItemModel(model);
                }
            }

            if (settings.customModelData() > 0) {
                CustomModelDataComponent cmd = meta.getCustomModelDataComponent();
                cmd.setFloats(List.of((float) settings.customModelData()));
                meta.setCustomModelDataComponent(cmd);
            }

            meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        });
        return item;
    }

    /**
     * Returns true if {@code item} is a grappling hook. Null-safe. Called for every online player
     * every tick (for the energy HUD), so it reads the item's data directly instead of cloning
     * its ItemMeta.
     */
    public boolean isGrappleItem(ItemStack item) {
        return item != null
                && !item.isEmpty()
                && item.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }
}
