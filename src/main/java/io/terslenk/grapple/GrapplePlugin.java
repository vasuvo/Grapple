package io.terslenk.grapple;

import io.terslenk.grapple.command.GrappleCommand;
import io.terslenk.grapple.config.GrappleSettings;
import io.terslenk.grapple.hook.HookLauncher;
import io.terslenk.grapple.hook.HookManager;
import io.terslenk.grapple.item.GrappleItem;
import io.terslenk.grapple.listener.GrappleListener;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Plugin entry point. Wires the components together and owns the current settings.
 *
 * <pre>
 *  GrappleListener ──(input events)──▶ HookLauncher ──(block hit)──▶ HookManager
 *        │                              fires & tracks               attached sessions,
 *        └──────(reel / release)──────────────────────────────────▶ ticked every tick
 *                                                                      │
 *                                          SwingPhysics (math) ◀──────┤
 *                                          RopeRenderer (entities) ◀──┤
 *                                          GrappleHud / GrappleEffects ◀┘
 * </pre>
 */
public final class GrapplePlugin extends JavaPlugin {

    private volatile GrappleSettings settings;
    private GrappleItem grappleItem;
    private HookManager hooks;
    private HookLauncher launcher;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = GrappleSettings.load(getConfig(), getLogger());

        grappleItem = new GrappleItem(this);
        hooks = new HookManager(this::settings);
        launcher = new HookLauncher(this, this::settings, hooks);

        getServer().getPluginManager().registerEvents(new GrappleListener(grappleItem, launcher, hooks), this);
        getServer().getScheduler().runTaskTimer(this, hooks::tickAll, 1L, 1L);

        PluginCommand cmd = getCommand("grapple");
        if (cmd != null) {
            GrappleCommand executor = new GrappleCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        // Remove all plugin-spawned entities so a /reload or shutdown leaves nothing behind.
        if (launcher != null) {
            launcher.cancelAll();
        }
        if (hooks != null) {
            hooks.releaseAll();
        }
    }

    /** Re-reads config.yml. Active ropes pick up the new values on their next tick. */
    public void reloadSettings() {
        reloadConfig();
        settings = GrappleSettings.load(getConfig(), getLogger());
    }

    /** The current, validated settings. Never cache this; it is replaced on reload. */
    public GrappleSettings settings() {
        return settings;
    }

    public GrappleItem grappleItem() {
        return grappleItem;
    }
}
