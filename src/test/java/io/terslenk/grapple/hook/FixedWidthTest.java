package io.terslenk.grapple.hook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.terslenk.grapple.hook.FixedWidth.Slot;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextDecoration;
import org.junit.jupiter.api.Test;

class FixedWidthTest {

    /** Rendered width of a component tree, using the same glyph table (+1px per bold glyph). */
    static int rendered(Component c, boolean parentBold) {
        boolean bold = c.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE
                || (parentBold && c.decoration(TextDecoration.BOLD) != TextDecoration.State.FALSE);
        int px = 0;
        if (c instanceof TextComponent t) {
            px += FixedWidth.width(t.content()) + (bold ? t.content().length() : 0);
        }
        for (Component child : c.children()) {
            px += rendered(child, bold);
        }
        return px;
    }

    @Test
    void measuresKnownGlyphs() {
        assertEquals(6 * 4, FixedWidth.width("1234"));
        assertEquals(6 + 2 + 6, FixedWidth.width("7.3"));
        assertEquals(6 * 6 + 4, FixedWidth.width("REELING")); // I is narrow
        assertEquals(4, FixedWidth.width(" "));
    }

    @Test
    void representableWidths() {
        for (int px : new int[] {0, 4, 5, 8, 9, 10, 12, 13, 14, 15, 16, 17, 100}) {
            assertTrue(FixedWidth.representable(px), px + "px");
        }
        for (int px : new int[] {1, 2, 3, 6, 7, 11}) {
            assertFalse(FixedWidth.representable(px), px + "px");
        }
    }

    @Test
    void blankIsExactlyTheRequestedWidth() {
        for (int px = 0; px <= 60; px++) {
            if (FixedWidth.representable(px)) {
                assertEquals(px, rendered(FixedWidth.blank(px), false), px + "px");
            }
        }
    }

    @Test
    void stateWordsAllRenderAtTheSameWidth() {
        List<String> words = List.of("REELING", "LOWERING", "SWINGING", "LOOSE");
        Slot slot = Slot.fitting(words);
        for (String w : words) {
            assertEquals(slot.width(), rendered(slot.right(w, Component.text(w)), false), w);
        }
    }

    @Test
    void numbersRenderAtTheSameWidthWhateverTheirValue() {
        Slot slot = Slot.forNumber("%.1f", 27.0); // max speed 1.35 b/t = 27 m/s
        for (double v = 0; v <= 27.0; v += 0.7) {
            String text = String.format(Locale.ROOT, "%.1f", v);
            assertEquals(slot.width(), rendered(slot.right(text, Component.text(text)), false), text);
        }
        Slot percent = Slot.forNumber("%.0f", 100);
        for (int v = 0; v <= 100; v++) {
            String text = String.valueOf(v);
            assertEquals(percent.width(), rendered(percent.right(text, Component.text(text)), false), text);
        }
    }

    @Test
    void boldContentDoesNotLeakIntoPadding() {
        Slot slot = Slot.fitting(List.of("AB", "ABCD"));
        Component bold = Component.text("AB").decoration(TextDecoration.BOLD, true);
        int padding = rendered(slot.left("AB", bold), false) - rendered(bold, false);
        assertEquals(slot.width() - FixedWidth.width("AB"), padding);
    }
}
