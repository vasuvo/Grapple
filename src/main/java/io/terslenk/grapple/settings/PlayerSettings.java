package io.terslenk.grapple.settings;

import io.terslenk.grapple.config.GrappleSettings;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Reads and writes per-player preferences.
 *
 * <p>Choices are stored in the player's persistent data ({@code grapple:setting.<id>}), so they
 * are saved with the player and survive relogs and restarts with no extra files. Only explicit
 * choices are stored. Players who never chose follow the server default, so changing
 * {@code player-defaults} in config.yml affects them.
 */
public final class PlayerSettings {

    private final Supplier<GrappleSettings> settings;
    private final Map<Toggle, NamespacedKey> keys = new EnumMap<>(Toggle.class);

    public PlayerSettings(Plugin plugin, Supplier<GrappleSettings> settings) {
        this.settings = settings;
        for (Toggle t : Toggle.values()) {
            keys.put(t, new NamespacedKey(plugin, "setting." + t.id()));
        }
    }

    public boolean get(Player p, Toggle toggle) {
        Byte stored = p.getPersistentDataContainer().get(keys.get(toggle), PersistentDataType.BYTE);
        return stored != null ? stored != 0 : toggle.serverDefault(settings.get());
    }

    public void set(Player p, Toggle toggle, boolean value) {
        p.getPersistentDataContainer().set(keys.get(toggle), PersistentDataType.BYTE, (byte) (value ? 1 : 0));
    }
}
