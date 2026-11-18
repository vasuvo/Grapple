package io.terslenk.grapple.settings;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;

/**
 * The clickable settings "GUI" shown in chat by {@code /grapple settings}:
 * <pre>
 *  ───── Grapple settings ─────
 *  Auto-release  [ON] [OFF]
 *    Let go automatically when you reach the hook. ...
 *  Click an option, or type /grapple settings &lt;setting&gt; &lt;on|off&gt;
 * </pre>
 * The active choice is highlighted; the other is a button that runs
 * {@code /grapple settings <id> <on|off>}, which saves the choice and shows the menu again.
 *
 * <p>Bedrock players (via Geyser) can't click chat, so the footer shows the typed form.
 */
public final class SettingsMenu {

    private SettingsMenu() {}

    /**
     * @param label the command label the player used (so buttons work with aliases)
     */
    public static void show(Player p, PlayerSettings settings, String label) {
        p.sendMessage(Component.text("───── Grapple settings ─────", NamedTextColor.AQUA));
        for (Toggle t : Toggle.values()) {
            boolean on = settings.get(p, t);
            p.sendMessage(Component.text(t.displayName() + "  ", NamedTextColor.WHITE)
                    .append(button(t, true, on, label))
                    .append(Component.space())
                    .append(button(t, false, on, label)));
            p.sendMessage(Component.text("  " + t.description(), NamedTextColor.GRAY));
        }
        p.sendMessage(Component.text("Click an option, or type /" + label + " settings <setting> <on|off>",
                NamedTextColor.DARK_GRAY));
    }

    private static Component button(Toggle t, boolean value, boolean current, String label) {
        String text = value ? "[ON]" : "[OFF]";
        if (value == current) {
            // Selected: coloured and bold, not clickable.
            return Component.text(text, value ? NamedTextColor.GREEN : NamedTextColor.RED, TextDecoration.BOLD);
        }
        String command = "/" + label + " settings " + t.id() + " " + (value ? "on" : "off");
        TextComponent hover = Component.text("Click to turn " + t.displayName() + (value ? " on" : " off"));
        return Component.text(text, NamedTextColor.GRAY)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(hover));
    }
}
