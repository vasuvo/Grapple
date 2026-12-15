package io.terslenk.grapple.config;

import java.util.List;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Immutable snapshot of {@code config.yml}.
 *
 * <p>All config reading happens here, once, at startup and on {@code /grapple reload}. The rest of
 * the plugin only ever sees validated, typed values via {@link io.terslenk.grapple.GrapplePlugin#settings()},
 * so a reload simply swaps in a new instance.
 *
 * <h2>Adding a new option</h2>
 * <ol>
 *   <li>Add the key with a comment to {@code src/main/resources/config.yml}.</li>
 *   <li>Add a component to the matching record below.</li>
 *   <li>Read it in {@link #load}, always with a default equal to the value in config.yml
 *       (existing servers keep their old config file, which won't contain the new key).</li>
 * </ol>
 */
public record GrappleSettings(Item item, Hook hook, Physics physics, Energy energy, Visuals visuals,
                              PlayerDefaults playerDefaults, EntityHook entityHook) {

    /**
     * Settings for the item given by {@code /grapple}. Only affects newly created items; items
     * players already hold keep the look they were created with (they still work, though).
     *
     * @param unbreakable whether the item ignores durability (relevant for tools such as hoes)
     * @param lore        tooltip lines in MiniMessage format
     */
    public record Item(Material material, String name, String model, int customModelData, boolean unbreakable,
                       List<String> lore) {
        public Item {
            lore = List.copyOf(lore);
        }
    }

    /** Default tooltip, mirrored in config.yml. Used when the {@code item.lore} key is missing. */
    public static final List<String> DEFAULT_LORE = List.of(
            "<gray>Right-click: <white>shoot / reel in",
            "<gray>Sneak: <white>lower yourself",
            "<gray>Left-click: <white>release",
            "<gray>Hook a creature: <white>rope it");

    /**
     * Launch and rope-length limits.
     *
     * @param arrowSpeed    initial speed of the hook projectile (blocks/tick)
     * @param maxRange      projectile is discarded beyond this distance; also the max attach distance
     * @param minRope       the rope never gets shorter than this
     * @param maxSpeed      hard cap on the attached player's speed (blocks/tick)
     * @param cooldownTicks item cooldown after firing; 0 disables it
     * @param snapDistance  the rope breaks if the player ends up farther than this from the anchor,
     *                      e.g. after a teleport; never less than {@code maxRange}
     */
    public record Hook(double arrowSpeed, double maxRange, double minRope, double maxSpeed, int cooldownTicks,
                       double snapDistance) {}

    /**
     * Swing physics tuning. All values are per tick. See {@link io.terslenk.grapple.physics.SwingPhysics}
     * for exactly how each one is applied.
     *
     * @param reelOutSpeed rope paid out per tick while sneaking (blocks/tick)
     */
    public record Physics(double attachBoost, double pullSpeed, double reelOutSpeed, double gravity,
                          double steerForce, double spring, double drag) {}

    /**
     * Energy: a per-player resource spent on reeling in (and optionally firing) that regenerates
     * over time. Swinging and lowering are always free. See {@link io.terslenk.grapple.energy.EnergyPool}.
     *
     * @param enabled            false disables the whole system (reeling is free, no energy bar)
     * @param max                energy capacity; players start full
     * @param reelInCost         energy per tick of reeling in
     * @param fireCost           energy per hook fired (0 = free); firing is refused if it can't be paid
     * @param regenPerTick       energy regained per tick
     * @param regenDelayTicks    regeneration pauses for this long after energy is spent
     * @param regenWhileAttached whether energy regenerates while hanging on a rope
     */
    public record Energy(boolean enabled, double max, double reelInCost, double fireCost, double regenPerTick,
                         int regenDelayTicks, boolean regenWhileAttached) {}

    /**
     * Server-wide defaults for per-player preferences (see {@link io.terslenk.grapple.settings.Toggle}).
     * Players can override them with {@code /grapple settings}.
     *
     * @param autoRelease whether the hook lets go on its own when the player reaches the anchor
     */
    public record PlayerDefaults(boolean autoRelease) {}

    /**
     * Hooking a creature instead of a block. The hook deals damage once, then it is a normal rope
     * with a moving end: a big creature (or another player) is the anchor the player swings from,
     * while a small one hangs on the rope with the player as its anchor (see
     * {@link io.terslenk.grapple.physics.EntityHookRules#grappler}).
     *
     * @param enabled        false = the hook passes harmlessly through creatures
     * @param damage         damage dealt when the hook hits (2 = one heart), before armour
     * @param cooldownTicks  item cooldown after a hit lands, replacing the normal firing cooldown
     * @param pullSpeed      like {@code physics.pull-speed}, but on a creature's rope
     * @param heavyVolume    hitbox volume (width x width x height, in blocks) from which the creature
     *                       is the anchor; a player is 0.65
     * @param heavyMaxHealth max health from which the creature is the anchor (0 = ignore health)
     */
    public record EntityHook(boolean enabled, double damage, int cooldownTicks, double pullSpeed,
                             double heavyVolume, double heavyMaxHealth) {}

    /** Rope rendering and HUD. */
    public record Visuals(Material ropeMaterial, int segments, float thickness, boolean showHud) {}

    public static final int MIN_SEGMENTS = 2;
    public static final int MAX_SEGMENTS = 40;

    /**
     * Reads and validates settings. Invalid values fall back to defaults with a warning rather
     * than failing, so a typo in config.yml never disables the plugin.
     */
    public static GrappleSettings load(ConfigurationSection cfg, Logger log) {
        Item item = new Item(
                material(cfg, "item.material", Material.IRON_HOE, true, log),
                cfg.getString("item.name", "Grappling Hook"),
                cfg.getString("item.model", ""),
                cfg.getInt("item.custom-model-data", 0),
                cfg.getBoolean("item.unbreakable", true),
                cfg.isList("item.lore") ? cfg.getStringList("item.lore") : DEFAULT_LORE);

        double maxRange = cfg.getDouble("max-range", 56.0);
        double snapDistance = cfg.getDouble("snap-distance", 80.0);
        // A snap distance inside max-range would break ropes during normal swinging.
        if (!(snapDistance >= maxRange)) {
            log.warning("snap-distance must be at least max-range (" + maxRange + "; was " + snapDistance
                    + "); using " + maxRange + ".");
            snapDistance = maxRange;
        }
        Hook hook = new Hook(
                cfg.getDouble("arrow-speed", 4.0),
                maxRange,
                cfg.getDouble("min-rope", 2.5),
                cfg.getDouble("max-speed", 1.35),
                cfg.getInt("cooldown-ticks", 10),
                snapDistance);

        Physics physics = new Physics(
                cfg.getDouble("physics.attach-boost", 0.45),
                cfg.getDouble("physics.pull-speed", 0.065),
                cfg.getDouble("physics.reel-out-speed", 0.8),
                cfg.getDouble("physics.gravity", 0.055),
                cfg.getDouble("physics.steer-force", 0.025),
                cfg.getDouble("physics.spring", 0.18),
                cfg.getDouble("physics.drag", 0.975));

        double energyMax = cfg.getDouble("energy.max", 100.0);
        if (!(energyMax > 0)) {
            log.warning("energy.max must be positive (was " + energyMax + "); using 100.");
            energyMax = 100.0;
        }
        Energy energy = new Energy(
                cfg.getBoolean("energy.enabled", true),
                energyMax,
                Math.max(0, cfg.getDouble("energy.reel-in-cost", 2.5)),
                Math.max(0, cfg.getDouble("energy.fire-cost", 0.0)),
                Math.max(0, cfg.getDouble("energy.regen", 0.4)),
                Math.max(0, cfg.getInt("energy.regen-delay-ticks", 20)),
                cfg.getBoolean("energy.regen-while-attached", true));

        PlayerDefaults playerDefaults = new PlayerDefaults(
                cfg.getBoolean("player-defaults.auto-release", true));

        int segments = cfg.getInt("visuals.segments", 14);
        if (segments < MIN_SEGMENTS || segments > MAX_SEGMENTS) {
            log.warning("visuals.segments must be between " + MIN_SEGMENTS + " and " + MAX_SEGMENTS
                    + " (was " + segments + "); clamping.");
            segments = Math.clamp(segments, MIN_SEGMENTS, MAX_SEGMENTS);
        }
        Visuals visuals = new Visuals(
                material(cfg, "visuals.rope-material", Material.STRIPPED_ACACIA_WOOD, false, log),
                segments,
                (float) cfg.getDouble("visuals.thickness", 0.07),
                cfg.getBoolean("visuals.show-hud", true));

        EntityHook entityHook = new EntityHook(
                cfg.getBoolean("entity-hook.enabled", true),
                Math.max(0, cfg.getDouble("entity-hook.damage", 4.0)),
                Math.max(0, cfg.getInt("entity-hook.cooldown-ticks", 60)),
                Math.max(0, cfg.getDouble("entity-hook.pull-speed", 0.085)),
                Math.max(0, cfg.getDouble("entity-hook.heavy-volume", 2.0)),
                Math.max(0, cfg.getDouble("entity-hook.heavy-max-health", 100.0)));

        return new GrappleSettings(item, hook, physics, energy, visuals, playerDefaults, entityHook);
    }

    /**
     * Resolves a material name, falling back if it is unknown or of the wrong kind.
     *
     * @param mustBeItem true if the material must be holdable, false if it must be a placeable block
     */
    private static Material material(ConfigurationSection cfg, String path, Material fallback,
                                     boolean mustBeItem, Logger log) {
        String name = cfg.getString(path, fallback.name());
        Material mat = Material.matchMaterial(name);
        if (mat == null || (mustBeItem ? !mat.isItem() : !mat.isBlock())) {
            log.warning(path + ": '" + name + "' is not a valid " + (mustBeItem ? "item" : "block")
                    + " material; using " + fallback.name() + ".");
            return fallback;
        }
        return mat;
    }
}
