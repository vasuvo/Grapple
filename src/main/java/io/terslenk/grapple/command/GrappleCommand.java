package io.terslenk.grapple.command;

import io.terslenk.grapple.GrapplePlugin;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/**
 * {@code /grapple} gives the sender a grappling hook; {@code /grapple reload} reloads config.yml.
 * Both require {@code grapple.admin}.
 *
 * <p>To add a subcommand, add a case to the switch and its name to {@link #SUBCOMMANDS}.
 */
public final class GrappleCommand implements TabExecutor {

    public static final String PERMISSION = "grapple.admin";
    private static final List<String> SUBCOMMANDS = List.of("reload");

    private final GrapplePlugin plugin;

    public GrappleCommand(GrapplePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            sender.sendMessage(Component.text("No permission.", NamedTextColor.RED));
            return true;
        }

        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "reload" -> {
                plugin.reloadSettings();
                sender.sendMessage(Component.text("Grapple config reloaded.", NamedTextColor.GREEN));
            }
            default -> {
                if (sender instanceof Player p) {
                    p.getInventory().addItem(plugin.grappleItem().create(plugin.settings()));
                    p.sendMessage(Component.text("Right-click: shoot / reel in | Sneak: reel out | Left-click: release", NamedTextColor.GRAY));
                } else {
                    sender.sendMessage(Component.text("Usage: /" + label + " reload", NamedTextColor.GRAY));
                }
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length != 1 || !sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return SUBCOMMANDS.stream().filter(s -> s.startsWith(prefix)).toList();
    }
}
