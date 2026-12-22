package io.terslenk.grapple.hook;

import io.terslenk.grapple.config.GrappleSettings;
import io.terslenk.grapple.item.SerratedHook;
import io.terslenk.grapple.physics.EntityHookRules;
import io.terslenk.grapple.physics.EntityHookRules.Grappler;
import java.util.function.Supplier;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boss;
import org.bukkit.entity.ComplexEntityPart;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Handles the hook hitting a creature. It deals {@code entity-hook.damage} once and puts the hook
 * on {@code entity-hook.cooldown-ticks} cooldown. Then the creature is tied to a normal rope
 * ({@link HookManager#attachToEntity}), with {@link EntityHookRules#grappler} deciding who hangs on
 * it: the player swings from players and big creatures, and small creatures hang from the player.
 *
 * <p>The rope is only tied if the damage really landed. That is how the hook respects PvP settings,
 * protected regions (WorldGuard and similar cancel the damage), creative players and invulnerable
 * creatures. All methods must be called on the main server thread.
 */
public final class EntityHookHandler {

    private final Supplier<GrappleSettings> settings;
    private final HookManager hooks;
    /** ATDisc (C11): the serrated hook's bleed and extra damage; null without. */
    private final SerratedEffects serrated;
    private final Plugin plugin;
    /** The creature being damaged right now by {@link #hook}, so {@link #onDamage} can see whether it landed. */
    private LivingEntity damaging;
    private boolean damageLanded;

    public EntityHookHandler(Supplier<GrappleSettings> settings, HookManager hooks) {
        this(settings, hooks, null, null);
    }

    /** With a serrated hook's effects (ATDisc C11): {@code plugin} gives the item's data keys their namespace. */
    public EntityHookHandler(Supplier<GrappleSettings> settings, HookManager hooks, SerratedEffects serrated, Plugin plugin) {
        this.settings = settings;
        this.hooks = hooks;
        this.serrated = serrated;
        this.plugin = plugin;
    }

    /**
     * Called when {@code p}'s hook hits {@code hit}. Things that can't be hooked (armour stands,
     * item frames, boats, the player themself) are ignored: the hook just disappears.
     *
     * @param hook the hook projectile, used as the direct source of the damage
     * @param item the grappling hook item that fired it; its cooldown group gets the cooldown
     */
    public void hook(Player p, Entity hit, Projectile hook, ItemStack item) {
        hook(p, hit, hook, item, settings.get().hook().maxRange());
    }

    /** As {@link #hook(Player, Entity, Projectile, ItemStack)}, for a hook with this range (ATDisc C10). */
    public void hook(Player p, Entity hit, Projectile hook, ItemStack item, double maxRange) {
        GrappleSettings cfg = settings.get();
        if (!cfg.entityHook().enabled()) {
            return;
        }
        Entity resolved = hit instanceof ComplexEntityPart part ? part.getParent() : hit; // ender dragon
        if (!(resolved instanceof LivingEntity target) || target instanceof ArmorStand
                || target.equals(p) || !target.getWorld().equals(p.getWorld())) {
            return;
        }

        if (!dealDamage(p, target, hook, cfg.entityHook().damage())) {
            return; // PvP off, protected region, creative player, ...: no rope either
        }
        if (cfg.entityHook().cooldownTicks() > 0) {
            p.setCooldown(item, cfg.entityHook().cooldownTicks());
        }
        if (target.isDead()) {
            return; // the hit killed it
        }
        if (serrated != null && plugin != null) {
            serrated.grabbed(p, target, SerratedHook.of(item, plugin)); // ATDisc (C11): it bleeds and takes more damage
        }

        Grappler grappler = EntityHookRules.grappler(target.getWidth(), target.getHeight(), maxHealth(target),
                target instanceof Boss, target instanceof Player, cfg.entityHook());
        hooks.attachToEntity(p, target, grappler == Grappler.TARGET, maxRange);
    }

    /**
     * Deals the hook's damage as an arrow shot by {@code p}, and reports whether it landed. The
     * creature's damage immunity from a recent hit is cleared first, so the hook isn't silently
     * ignored right after a sword hit (the cooldown already limits how often this can happen).
     */
    private boolean dealDamage(Player p, LivingEntity target, Projectile hook, double amount) {
        DamageSource source = DamageSource.builder(DamageType.ARROW)
                .withCausingEntity(p)
                .withDirectEntity(hook)
                .build();
        damaging = target;
        damageLanded = false;
        try {
            target.setNoDamageTicks(0);
            target.damage(amount, source);
        } finally {
            damaging = null;
        }
        return damageLanded;
    }

    /**
     * Called for every damage event that went through (MONITOR, not cancelled). Notices the
     * hook's own damage landing; ignores everything else.
     */
    public void onDamage(EntityDamageByEntityEvent e) {
        if (damaging != null && e.getEntity().equals(damaging)) {
            damageLanded = true;
        }
    }

    /** The creature's max health, or NaN if it has no such attribute. */
    private static double maxHealth(LivingEntity e) {
        AttributeInstance attr = e.getAttribute(Attribute.MAX_HEALTH);
        return attr != null ? attr.getValue() : Double.NaN;
    }
}
