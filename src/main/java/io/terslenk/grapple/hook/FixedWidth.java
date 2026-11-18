package io.terslenk.grapple.hook;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * Pads text to a fixed on-screen width, so HUD elements stay put while their contents change.
 *
 * <p>The action bar is centred, so any change in total width (e.g. {@code 9.8 m/s} becoming
 * {@code 10.2 m/s}) shifts every element. Minecraft's font is proportional, so padding with a
 * character count doesn't work either; this measures text in pixels and pads with a mix of
 * normal spaces (4px) and bold spaces (5px), which together can produce any width of 12px or
 * more (and 0, 4, 5, 8, 9, 10). Each {@link Slot} reserves just enough extra room that every
 * expected content width can be padded exactly.
 *
 * <p>Glyph advances below were measured from the vanilla 26.3 client font (ascii.png): advance =
 * glyph pixel width + 1. They are the same for every 1.21.x version. Custom resource-pack fonts
 * can change them, in which case the layout is merely as wobbly as it used to be.
 */
final class FixedWidth {

    static final int SPACE = 4;
    static final int BOLD_SPACE = 5;
    /** Advance of characters not in the table below (most glyphs, including ■). */
    private static final int DEFAULT_ADVANCE = 6;

    /** Advances for ASCII 33..126 ({@code !} to {@code ~}). */
    private static final int[] ASCII = {
            2, 4, 6, 6, 6, 6, 2, 4, 4, 4, 6, 2, 6, 2, 6,        // ! " # $ % & ' ( ) * + , - . /
            6, 6, 6, 6, 6, 6, 6, 6, 6, 6,                       // 0-9
            2, 2, 5, 6, 5, 6, 7,                                // : ; < = > ? @
            6, 6, 6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6,              // A-M (I = 4)
            6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,              // N-Z
            4, 6, 4, 6, 6, 3,                                   // [ \ ] ^ _ `
            6, 6, 6, 6, 6, 5, 6, 6, 2, 6, 5, 3, 6,              // a-m (f=5, i=2, k=5, l=3)
            6, 6, 6, 6, 6, 6, 4, 6, 6, 6, 6, 6, 6,              // n-z (t=4)
            4, 2, 4, 7                                          // { | } ~
    };

    private FixedWidth() {}

    /** On-screen width of {@code text} in pixels, unformatted (not bold). */
    static int width(String text) {
        int px = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            px += c == ' ' ? SPACE : (c >= 33 && c <= 126) ? ASCII[c - 33] : DEFAULT_ADVANCE;
        }
        return px;
    }

    /** True if exactly {@code px} pixels of blank space can be produced. */
    static boolean representable(int px) {
        for (int bold = 0; bold < 4; bold++) {
            int rest = px - bold * BOLD_SPACE;
            if (rest >= 0 && rest % SPACE == 0) {
                return true;
            }
        }
        return false;
    }

    /** Exactly {@code px} pixels of blank space (or nothing, if {@code px} can't be represented). */
    static Component blank(int px) {
        for (int bold = 0; bold < 4; bold++) {
            int rest = px - bold * BOLD_SPACE;
            if (rest >= 0 && rest % SPACE == 0) {
                Component normal = Component.text(" ".repeat(rest / SPACE));
                return bold == 0 ? normal : Component.textOfChildren(normal,
                        Component.text(" ".repeat(bold)).decoration(TextDecoration.BOLD, true));
            }
        }
        return Component.empty();
    }

    /**
     * A reserved horizontal region wide enough for any of the expected contents.
     *
     * @param width total pixels the slot always occupies
     */
    record Slot(int width) {

        /** Builds the narrowest slot that can hold each sample at exactly the same total width. */
        static Slot fitting(Collection<String> samples) {
            List<Integer> widths = samples.stream().map(FixedWidth::width).toList();
            int max = widths.stream().max(Integer::compare).orElse(0);
            for (int slack = 0; ; slack++) {
                int total = max + slack;
                if (widths.stream().allMatch(w -> representable(total - w))) {
                    return new Slot(total);
                }
            }
        }

        /**
         * Slot for a number formatted with {@code format} (e.g. {@code "%.1f"}) up to
         * {@code maxValue}. Every digit is the same width, so it suffices to fit one sample per
         * possible digit count.
         */
        static Slot forNumber(String format, double maxValue) {
            int maxDigits = Math.max(1, (int) Math.floor(Math.log10(Math.max(1, Math.abs(maxValue)))) + 1);
            List<String> samples = new ArrayList<>();
            for (int digits = 1; digits <= maxDigits; digits++) {
                samples.add(String.format(Locale.ROOT, format, Math.pow(10, digits - 1)));
            }
            return fitting(samples);
        }

        /** Pads on the left, so the content hugs the right edge (for numbers). */
        Component right(String text, Component styled) {
            // textOfChildren keeps the two independent, so no style leaks into the padding.
            return Component.textOfChildren(blank(Math.max(0, width - FixedWidth.width(text))), styled);
        }

        /** Pads on the right, so the content hugs the left edge. */
        Component left(String text, Component styled) {
            return Component.textOfChildren(styled, blank(Math.max(0, width - FixedWidth.width(text))));
        }
    }
}
