package io.terslenk.grapple.hook;

import io.terslenk.grapple.physics.SwingPhysics;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/**
 * Action-bar readout shown while attached, e.g. {@code SWINGING  |  ■■■■■■□□ 18.4 m/s  |  12.3m}.
 */
final class GrappleHud {

    private static final int BARS = 8;
    private static final int RED_AT = 7;
    private static final int YELLOW_AT = 4;
    private static final Component SEPARATOR = Component.text("  |  ", NamedTextColor.DARK_GRAY);

    private GrappleHud() {}

    /**
     * @param step     the physics step just applied
     * @param maxSpeed the configured speed cap, used to scale the speed bar
     */
    static void show(Player p, SwingPhysics.Step step, double maxSpeed) {
        double speed = step.velocity().length();

        Component state = switch (step.reel()) {
            case IN -> Component.text("REELING", NamedTextColor.GOLD);
            case OUT -> Component.text("LOWERING", NamedTextColor.YELLOW);
            case NONE -> step.taut()
                    ? Component.text("SWINGING", NamedTextColor.AQUA)
                    : Component.text("LOOSE", NamedTextColor.GRAY);
        };

        int filled = (int) Math.round(Math.min(1.0, speed / maxSpeed) * BARS);
        NamedTextColor color = filled >= RED_AT ? NamedTextColor.RED
                : filled >= YELLOW_AT ? NamedTextColor.YELLOW
                : NamedTextColor.GREEN;
        Component bar = Component.text("■".repeat(Math.max(0, filled)), color)
                .append(Component.text("■".repeat(Math.max(0, BARS - filled)), NamedTextColor.DARK_GRAY));

        p.sendActionBar(state
                .append(SEPARATOR)
                .append(bar)
                // Velocity is blocks/tick; x20 gives blocks (metres) per second.
                .append(Component.text(String.format(Locale.ROOT, " %.1f m/s", speed * 20.0), NamedTextColor.WHITE))
                .append(SEPARATOR)
                .append(Component.text(String.format(Locale.ROOT, "%.1fm", step.distance()), NamedTextColor.GRAY)));
    }

    static void clear(Player p) {
        p.sendActionBar(Component.empty());
    }
}
