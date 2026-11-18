package io.terslenk.grapple.command;

import io.terslenk.grapple.GrapplePlugin;
import io.terslenk.grapple.settings.SettingsMenu;
import io.terslenk.grapple.settings.Toggle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/**
 * The {@code /grapple} command.
 *
 * <table>
 *   <caption>Subcommands</caption>
 *   <tr><td>{@code /grapple}</td><td>give yourself a hook</td><td>{@value #ADMIN}</td></tr>
 *   <tr><td>{@code /grapple reload}</td><td>reload config.yml</td><td>{@value #ADMIN}</td></tr>
 *   <tr><td>{@code /grapple settings}</td><td>show your settings menu</td><td>{@value #SETTINGS}</td></tr>
 *   <tr><td>{@code /grapple settings <id> <on|off>}</td><td>change a setting (the menu's buttons run this)</td><td>{@value #SETTINGS}</td></tr>
 * </table>
 *
 * <p>To add a subcommand, add a case to the switch and to {@link #subcommands}.
 */
public final class GrappleCommand implements TabExecutor {

    public static final String ADMIN = "grapple.admin";
    public static final String SETTINGS = "grapple.settings";

    private final GrapplePlugin plugin;

    public GrappleCommand(GrapplePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "reload" -> {
                if (requirePermission(sender, ADMIN)) {
                    plugin.reloadSettings();
                    sender.sendMessage(Component.text("Grapple config reloaded.", NamedTextColor.GREEN));
                }
            }
            case "settings" -> {
                if (requirePermission(sender, SETTINGS)) {
                    settings(sender, label, Arrays.copyOfRange(args, 1, args.length));
                }
            }
            case "" -> {
                if (!sender.hasPermission(ADMIN)) {
                    usage(sender, label);
                } else if (sender instanceof Player p) {
                    p.getInventory().addItem(plugin.grappleItem().create(plugin.settings()));
                    p.sendMessage(Component.text(
                            "Right-click: shoot / reel in | Sneak: lower | Left-click: release", NamedTextColor.GRAY));
                } else {
                    usage(sender, label);
                }
            }
            default -> usage(sender, label);
        }
        return true;
    }

    /** {@code /grapple settings [<id> <on|off>]}. */
    private void settings(CommandSender sender, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Component.text("Only players have settings.", NamedTextColor.RED));
            return;
        }
        if (args.length >= 2) {
            Optional<Toggle> toggle = Toggle.byId(args[0]);
            Boolean value = parseOnOff(args[1]);
            if (toggle.isEmpty() || value == null) {
                p.sendMessage(Component.text("Usage: /" + label + " settings <setting> <on|off>", NamedTextColor.RED));
                return;
            }
            plugin.playerSettings().set(p, toggle.get(), value);
        } else if (args.length == 1) {
            p.sendMessage(Component.text("Usage: /" + label + " settings <setting> <on|off>", NamedTextColor.RED));
            return;
        }
        SettingsMenu.show(p, plugin.playerSettings(), label);
    }

    private static Boolean parseOnOff(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "on", "true", "yes" -> true;
            case "off", "false", "no" -> false;
            default -> null;
        };
    }

    private static boolean requirePermission(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        sender.sendMessage(Component.text("No permission.", NamedTextColor.RED));
        return false;
    }

    private void usage(CommandSender sender, String label) {
        List<String> subs = subcommands(sender);
        sender.sendMessage(subs.isEmpty()
                ? Component.text("No permission.", NamedTextColor.RED)
                : Component.text("Usage: /" + label + " " + String.join(" | ", subs), NamedTextColor.GRAY));
    }

    /** Subcommands the sender is allowed to use. */
    private static List<String> subcommands(CommandSender sender) {
        List<String> subs = new ArrayList<>();
        if (sender.hasPermission(SETTINGS)) {
            subs.add("settings");
        }
        if (sender.hasPermission(ADMIN)) {
            subs.add("reload");
        }
        return subs;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = switch (args.length) {
            case 1 -> subcommands(sender);
            case 2 -> args[0].equalsIgnoreCase("settings") && sender.hasPermission(SETTINGS)
                    ? Arrays.stream(Toggle.values()).map(Toggle::id).toList()
                    : List.of();
            case 3 -> args[0].equalsIgnoreCase("settings") && sender.hasPermission(SETTINGS)
                    ? List.of("on", "off")
                    : List.of();
            default -> List.of();
        };
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(s -> s.startsWith(prefix)).toList();
    }
}
