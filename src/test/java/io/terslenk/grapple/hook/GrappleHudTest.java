package io.terslenk.grapple.hook;

import static io.terslenk.grapple.hook.FixedWidthTest.rendered;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.terslenk.grapple.physics.SwingPhysics;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class GrappleHudTest {

    static final double MAX_SPEED = 1.35;
    static final double MAX_RANGE = 56.0;

    /** Width of the first {@code n} top-level parts of a readout line. */
    static int prefixWidth(Component line, int n) {
        List<Component> parts = line.children();
        int px = 0;
        for (int i = 0; i < n; i++) {
            px += rendered(parts.get(i), false);
        }
        return px;
    }

    static Component attached(double speed, double dist, SwingPhysics.ReelMode mode, boolean taut, double energy) {
        SwingPhysics.Step step = new SwingPhysics.Step(new Vector(speed, 0, 0), dist, mode, taut);
        return GrappleHud.attachedLine(step, energy, MAX_SPEED, MAX_RANGE);
    }

    @Test
    void attachedLineHasConstantWidth() {
        int expected = rendered(attached(0, 2.5, SwingPhysics.ReelMode.NONE, false, 1.0), false);
        for (SwingPhysics.ReelMode mode : SwingPhysics.ReelMode.values()) {
            for (double speed : new double[] {0, 0.04, 0.5, 1.35}) {
                for (double dist : new double[] {1.9, 9.95, 56.0}) {
                    for (double energy : new double[] {0, 0.05, 0.5, 1.0}) {
                        Component line = attached(speed, dist, mode, speed > 0.1, energy);
                        assertEquals(expected, rendered(line, false),
                                mode + " " + speed + " " + dist + " " + energy);
                    }
                }
            }
        }
    }

    @Test
    void holdingLineMatchesAttachedLine() {
        Component attached = attached(0.7, 20, SwingPhysics.ReelMode.NONE, true, 0.8);
        for (double energy : new double[] {0, 0.07, 0.5, 1.0}) {
            Component holding = GrappleHud.holdingLine(energy, MAX_SPEED, MAX_RANGE);
            assertEquals(rendered(attached, false), rendered(holding, false), "same total width (centred the same)");
            // Label slot + separator come before the meter in both lines.
            assertEquals(prefixWidth(attached, 2), prefixWidth(holding, 2), "meter starts at the same x");
        }
    }
}
