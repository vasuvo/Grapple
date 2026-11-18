package io.terslenk.grapple.item;

import io.terslenk.grapple.config.GrappleSettings;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.components.CustomModelDataComponent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Creates and recognises grappling hook items.
 *
 * <p>An item is a grappling hook if and only if it carries the {@code grapple:grapple_item}
 * persistent-data tag. Material, name and model are purely cosmetic, so changing them in the config
 * never breaks hooks players already own.
 *
 * <p><b>Compatibility:</b> don't rename {@link #KEY_NAME} (or the plugin itself, which forms the
 * key's namespace), or every existing grappling hook in the world stops working.
 */
public final class GrappleItem {

    public static final String KEY_NAME = "grapple_item";

    private final NamespacedKey key;

    public GrappleItem(Plugin plugin) {
        this.key = new NamespacedKey(plugin, KEY_NAME);
    }

    /** Builds a fresh grappling hook item from the current item settings. */
    public ItemStack create(GrappleSettings.Item settings) {
        ItemStack item = new ItemStack(settings.material());
        item.editMeta(meta -> {
            meta.displayName(Component.text(settings.name(), NamedTextColor.AQUA)
                    .decoration(TextDecoration.ITALIC, false));
            meta.setMaxStackSize(1);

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

    /** Returns true if {@code item} is a grappling hook. Null-safe. */
    public boolean isGrappleItem(ItemStack item) {
        return item != null
                && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }
}
