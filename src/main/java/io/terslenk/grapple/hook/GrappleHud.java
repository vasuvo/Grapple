package io.terslenk.grapple.hook;

import io.terslenk.grapple.hook.FixedWidth.Slot;
import io.terslenk.grapple.physics.SwingPhysics;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;

/**
 * Action-bar readouts:
 * <ul>
 *   <li>While attached: {@code SWINGING  |  ■■■■■■■■□□ 80%  |  18.4 m/s  |  12.3m}</li>
 *   <li>While holding the hook but not attached: {@code   ENERGY  |  ■■■■■■■■□□ 80%}, laid out so
 *       the bar sits exactly where it is in the attached readout (the right-hand part is blank
 *       space of the same width, because the action bar is centred)</li>
 * </ul>
 * The bar shows energy, fading from green (full) through yellow to red (empty). If energy is
 * disabled in the config, the attached bar shows speed instead (the original behaviour) and the
 * holding readout isn't shown.
 *
 * <p>Every variable element sits in a fixed-width {@link Slot}, so nothing shifts as values change:
 * words are right-aligned against the following separator, numbers are right-aligned.
 */
final class GrappleHud {

    private static final int BARS = 10;
    private static final String BLOCK = "■";
    private static final String SEPARATOR_TEXT = "  |  ";
    private static final Component SEPARATOR = Component.text(SEPARATOR_TEXT, NamedTextColor.DARK_GRAY);
    private static final String SPEED_UNIT = " m/s";
    private static final String DISTANCE_UNIT = "m";
    private static final String HOLDING_LABEL = "ENERGY";

    private static final TextColor FULL = NamedTextColor.GREEN;
    private static final TextColor HALF = NamedTextColor.YELLOW;
    private static final TextColor EMPTY = NamedTextColor.RED;

    /** Left-hand label slot, shared by both readouts so the meter starts at the same x. */
    private static final Slot STATE_SLOT = Slot.fitting(
            List.of("REELING", "LOWERING", "SWINGING", "LOOSE", HOLDING_LABEL));
    private static final Slot PERCENT_SLOT = Slot.forNumber("%.0f", 100);
    /** Extra headroom for the distance readout: a stretched rope can exceed max-range slightly. */
    private static final double DISTANCE_HEADROOM = 10;

    private GrappleHud() {}

    /**
     * Readout while attached.
     *
     * @param step   the physics step just applied
     * @param energy   energy fraction in [0, 1], or {@code NaN} if energy is disabled
     * @param maxSpeed configured speed cap (blocks/tick): scales the speed bar and sizes the speed slot
     * @param maxRange configured max range: sizes the distance slot
     */
    static void showAttached(Player p, SwingPhysics.Step step, double energy, double maxSpeed, double maxRange) {
        p.sendActionBar(attachedLine(step, energy, maxSpeed, maxRange));
    }

    /** Readout while holding the hook without being attached. Takes the same limits so it lines up. */
    static void showHolding(Player p, double energy, double maxSpeed, double maxRange) {
        p.sendActionBar(holdingLine(energy, maxSpeed, maxRange));
    }

    static void clear(Player p) {
        p.sendActionBar(Component.empty());
    }

    static Component attachedLine(SwingPhysics.Step step, double energy, double maxSpeed, double maxRange) {
        double speed = step.velocity().length();

        String state = switch (step.reel()) {
            case IN -> "REELING";
            case OUT -> "LOWERING";
            case NONE -> step.taut() ? "SWINGING" : "LOOSE";
        };
        NamedTextColor stateColor = switch (step.reel()) {
            case IN -> NamedTextColor.GOLD;
            case OUT -> NamedTextColor.YELLOW;
            case NONE -> step.taut() ? NamedTextColor.AQUA : NamedTextColor.GRAY;
        };

        Component meter = Double.isNaN(energy) ? speedBar(speed / maxSpeed) : energyBar(energy);

        // Velocity is blocks/tick; x20 gives blocks (metres) per second.
        String speedText = String.format(Locale.ROOT, "%.1f", speed * 20.0);
        Slot speedSlot = speedSlot(maxSpeed);
        String distText = String.format(Locale.ROOT, "%.1f", step.distance());
        Slot distSlot = distanceSlot(maxRange);

        return Component.textOfChildren(
                STATE_SLOT.right(state, Component.text(state, stateColor)),
                SEPARATOR,
                meter,
                SEPARATOR,
                speedSlot.right(speedText, Component.text(speedText, NamedTextColor.WHITE)),
                Component.text(SPEED_UNIT, NamedTextColor.WHITE),
                SEPARATOR,
                distSlot.right(distText, Component.text(distText, NamedTextColor.GRAY)),
                Component.text(DISTANCE_UNIT, NamedTextColor.GRAY));
    }

    static Component holdingLine(double energy, double maxSpeed, double maxRange) {
        // Invisible stand-in for everything right of the meter in the attached readout.
        int rightOfMeter = FixedWidth.width(SEPARATOR_TEXT) + speedSlot(maxSpeed).width()
                + FixedWidth.width(SPEED_UNIT) + FixedWidth.width(SEPARATOR_TEXT)
                + distanceSlot(maxRange).width() + FixedWidth.width(DISTANCE_UNIT);
        return Component.textOfChildren(
                STATE_SLOT.right(HOLDING_LABEL, Component.text(HOLDING_LABEL, NamedTextColor.GRAY)),
                SEPARATOR,
                energyBar(energy),
                FixedWidth.blank(rightOfMeter));
    }

    private static Slot speedSlot(double maxSpeed) {
        return Slot.forNumber("%.1f", maxSpeed * 20.0); // blocks/tick -> m/s
    }

    private static Slot distanceSlot(double maxRange) {
        return Slot.forNumber("%.1f", maxRange + DISTANCE_HEADROOM);
    }

    /** Energy bar plus percentage, coloured by how full it is. */
    static Component energyBar(double fraction) {
        TextColor color = energyColor(fraction);
        String percent = String.valueOf(Math.round(Math.clamp(fraction, 0.0, 1.0) * 100));
        return Component.textOfChildren(
                bar(fraction, color),
                Component.text(" "),
                PERCENT_SLOT.right(percent, Component.text(percent, color)),
                Component.text("%", color));
    }

    /** Green at full, yellow at half, red at empty, blending smoothly between them. */
    static TextColor energyColor(double fraction) {
        float f = (float) Math.clamp(fraction, 0.0, 1.0);
        return f >= 0.5f
                ? TextColor.lerp((f - 0.5f) * 2f, HALF, FULL)
                : TextColor.lerp(f * 2f, EMPTY, HALF);
    }

    /** The original speed meter: green when slow, red near the speed cap. */
    private static Component speedBar(double fraction) {
        int filled = filled(fraction);
        NamedTextColor color = filled >= 8 ? NamedTextColor.RED
                : filled >= 5 ? NamedTextColor.YELLOW
                : NamedTextColor.GREEN;
        return bar(fraction, color);
    }

    private static Component bar(double fraction, TextColor color) {
        int filled = filled(fraction);
        return Component.text(BLOCK.repeat(filled), color)
                .append(Component.text(BLOCK.repeat(BARS - filled), NamedTextColor.DARK_GRAY));
    }

    /**
     * Number of filled segments. Rounds up, so any energy left shows at least one segment and
     * "empty" really means empty.
     */
    private static int filled(double fraction) {
        return Math.clamp((long) Math.ceil(Math.clamp(fraction, 0.0, 1.0) * BARS), 0, BARS);
    }
}
