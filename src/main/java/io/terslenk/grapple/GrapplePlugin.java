package io.terslenk.grapple;

import io.terslenk.grapple.command.GrappleCommand;
import io.terslenk.grapple.config.GrappleSettings;
import io.terslenk.grapple.energy.EnergyManager;
import io.terslenk.grapple.hook.EntityHookHandler;
import io.terslenk.grapple.hook.HeldItemHud;
import io.terslenk.grapple.hook.HookLauncher;
import io.terslenk.grapple.hook.HookManager;
import io.terslenk.grapple.hook.SerratedEffects;
import io.terslenk.grapple.item.GrappleItem;
import io.terslenk.grapple.listener.GrappleListener;
import io.terslenk.grapple.settings.PlayerSettings;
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
 *                    EnergyManager (reel/fire costs, regen) ◀──────────┤
 *                    PlayerSettings (per-player preferences) ◀─────────┤
 *                    SwingPhysics (math) ◀─────────────────────────────┤
 *                    RopeRenderer (entities) ◀─────────────────────────┤
 *                    GrappleHud / GrappleEffects ◀─────────────────────┘
 *
 *  EntityHookHandler: HookLauncher's creature hits (damage, cooldown, then HookManager.attachToEntity)
 *  SerratedEffects: a serrated hook's bleed and extra damage on the creature it grabbed (ATDisc C11)
 *  HeldItemHud: energy bar while holding the hook unattached
 *  GrappleCommand: /grapple, /grapple reload, /grapple settings (SettingsMenu)
 * </pre>
 */
public final class GrapplePlugin extends JavaPlugin {

    private volatile GrappleSettings settings;
    private GrappleItem grappleItem;
    private PlayerSettings playerSettings;
    private EnergyManager energy;
    private HookManager hooks;
    private EntityHookHandler entityHooks;
    private SerratedEffects serrated;
    private HookLauncher launcher;
    private HeldItemHud heldItemHud;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = GrappleSettings.load(getConfig(), getLogger());

        grappleItem = new GrappleItem(this);
        playerSettings = new PlayerSettings(this, this::settings);
        energy = new EnergyManager(this, this::settings);
        hooks = new HookManager(this::settings, energy, playerSettings);
        serrated = new SerratedEffects(this); // ATDisc (C11)
        entityHooks = new EntityHookHandler(this::settings, hooks, serrated, this);
        launcher = new HookLauncher(this, this::settings, hooks, entityHooks, energy);
        heldItemHud = new HeldItemHud(this::settings, grappleItem, hooks, energy);

        getServer().getPluginManager().registerEvents(
                new GrappleListener(grappleItem, launcher, hooks, entityHooks, energy, heldItemHud), this);
        getServer().getPluginManager().registerEvents(serrated, this);
        getServer().getScheduler().runTaskTimer(this, this::tick, 1L, 1L);

        PluginCommand cmd = getCommand("grapple");
        if (cmd != null) {
            GrappleCommand executor = new GrappleCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }

    /** Runs every server tick. Order matters: physics spends energy before regen and the HUD run. */
    private void tick() {
        hooks.tickAll();
        energy.tick(hooks::isHooked);
        heldItemHud.tick();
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
        if (energy != null) {
            energy.saveAll();
        }
        if (serrated != null) {
            serrated.clear();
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

    public PlayerSettings playerSettings() {
        return playerSettings;
    }
}
