package io.terslenk.grapple.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class RopeCurveTest {

    static void assertVec(Vector expected, Vector actual) {
        assertEquals(expected.getX(), actual.getX(), 1e-9);
        assertEquals(expected.getY(), actual.getY(), 1e-9);
        assertEquals(expected.getZ(), actual.getZ(), 1e-9);
    }

    @Test
    void curveStartsAndEndsAtEndpoints() {
        Vector a = new Vector(1, 2, 3), c = new Vector(5, 9, -2), b = new Vector(10, 0, 4);
        assertVec(a, RopeCurve.point(a, c, b, 0));
        assertVec(b, RopeCurve.point(a, c, b, 1));
    }

    @Test
    void straightRopeWhenStillAndAfterWhipSettles() {
        Vector start = new Vector(0, 0, 0), anchor = new Vector(0, 10, 0);
        // ticks = 0 -> sin(0) = 0, so no whip; zero velocity -> no drag bend.
        Vector ctrl = RopeCurve.controlPoint(start, anchor, new Vector(), new Vector(1, 0, 0), 0, false);
        assertVec(new Vector(0, 5, 0), ctrl);
    }

    @Test
    void ropeTrailsOppositeToVelocity() {
        Vector start = new Vector(0, 0, 0), anchor = new Vector(0, 10, 0);
        Vector ctrl = RopeCurve.controlPoint(start, anchor, new Vector(1, 0, 0), new Vector(0, 0, 1), 0, false);
        assertEquals(-RopeCurve.DRAG_BEND, ctrl.getX(), 1e-9);
        Vector reeling = RopeCurve.controlPoint(start, anchor, new Vector(1, 0, 0), new Vector(0, 0, 1), 0, true);
        assertEquals(-RopeCurve.DRAG_BEND * RopeCurve.REELING_BEND_FACTOR, reeling.getX(), 1e-9);
    }

    @Test
    void rightVectorFallsBackWhenLookingStraightUp() {
        assertVec(new Vector(1, 0, 0), RopeCurve.rightOf(new Vector(0, 1, 0)));
        // Looking north (-Z), right is east (+X).
        assertVec(new Vector(1, 0, 0), RopeCurve.rightOf(new Vector(0, 0, -1)));
    }
}
