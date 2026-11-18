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
public record GrappleSettings(Item item, Hook hook, Physics physics, Visuals visuals) {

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
            "<gray>Left-click: <white>release");

    /**
     * Launch and rope-length limits.
     *
     * @param arrowSpeed    initial speed of the hook projectile (blocks/tick)
     * @param maxRange      projectile is discarded beyond this distance; also the max attach distance
     * @param minRope       the rope never gets shorter than this
     * @param maxSpeed      hard cap on the attached player's speed (blocks/tick)
     * @param cooldownTicks item cooldown after firing; 0 disables it
     */
    public record Hook(double arrowSpeed, double maxRange, double minRope, double maxSpeed, int cooldownTicks) {}

    /**
     * Swing physics tuning. All values are per tick. See {@link io.terslenk.grapple.physics.SwingPhysics}
     * for exactly how each one is applied.
     *
     * @param reelOutSpeed rope paid out per tick while sneaking (blocks/tick)
     */
    public record Physics(double attachBoost, double pullSpeed, double reelOutSpeed, double gravity,
                          double steerForce, double spring, double drag) {}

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

        Hook hook = new Hook(
                cfg.getDouble("arrow-speed", 4.0),
                cfg.getDouble("max-range", 56.0),
                cfg.getDouble("min-rope", 2.5),
                cfg.getDouble("max-speed", 1.35),
                cfg.getInt("cooldown-ticks", 10));

        Physics physics = new Physics(
                cfg.getDouble("physics.attach-boost", 0.45),
                cfg.getDouble("physics.pull-speed", 0.065),
                cfg.getDouble("physics.reel-out-speed", 0.8),
                cfg.getDouble("physics.gravity", 0.055),
                cfg.getDouble("physics.steer-force", 0.025),
                cfg.getDouble("physics.spring", 0.18),
                cfg.getDouble("physics.drag", 0.975));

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

        return new GrappleSettings(item, hook, physics, visuals);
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
