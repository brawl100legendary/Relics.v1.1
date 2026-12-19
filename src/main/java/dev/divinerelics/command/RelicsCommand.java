package dev.divinerelics.command;

import dev.divinerelics.DivineRelicsPlugin;
import dev.divinerelics.gui.RelicsMenuGui;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.manager.CooldownManager;
import dev.divinerelics.model.RelicType;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public final class RelicsCommand implements CommandExecutor, TabCompleter {

    private final DivineRelicsPlugin plugin;
    private final ItemFactory items;
    private final CooldownManager cooldowns;
    private final RelicsMenuGui menuGui;

    public RelicsCommand(DivineRelicsPlugin plugin, ItemFactory items, CooldownManager cooldowns, RelicsMenuGui menuGui) {
        this.plugin = plugin;
        this.items = items;
        this.cooldowns = cooldowns;
        this.menuGui = menuGui;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("menu") || args[0].equalsIgnoreCase("gui")) {
            if (sender instanceof Player player) {
                menuGui.open(player);
            } else {
                sendHelp(sender);
            }
            return true;
        }

        if (!sender.hasPermission("relics.admin")) {
            sender.sendMessage("§cНет прав. Используйте /relics menu для просмотра каталога.");
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "give" -> handleGive(sender, args);
            case "reload" -> {
                plugin.reloadPluginConfig();
                sender.sendMessage("§a[Relics] Конфигурация перезагружена.");
            }
            case "list" -> handleList(sender);
            case "cooldown" -> handleCooldown(sender, args);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§cИспользование: /relics give <ник> <предмет> [кол-во]");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§cИгрок не найден: " + args[1]);
            return;
        }
        Optional<RelicType> type = RelicType.fromId(args[2]);
        if (type.isEmpty()) {
            sender.sendMessage("§cНеизвестный предмет: " + args[2] + ". Используйте /relics list");
            return;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ignored) { }
        }
        target.getInventory().addItem(items.createItem(type.get(), amount));
        sender.sendMessage("§aВыдано §f" + type.get().getDisplayName() + (amount > 1 ? " x" + amount : "") + " §aигроку §f" + target.getName());
    }

    private void handleList(CommandSender sender) {
        sender.sendMessage("§6=== Список предметов DivineRelics ===");
        for (RelicType t : RelicType.values()) {
            int cmd = plugin.getPluginConfig().getCustomModelData(t);
            sender.sendMessage("§e• " + t.getId() + " §8— " + t.getDisplayName() + " §7(CMD: " + cmd + ")");
        }
    }

    private void handleCooldown(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("§cИспользование: /relics cooldown <ник> <reset|clear>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§cИгрок не найден: " + args[1]);
            return;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        if (action.equals("reset") || action.equals("clear")) {
            cooldowns.clearAll(target.getUniqueId());
            sender.sendMessage("§aВсе кулдауны и заряды игрока §f" + target.getName() + " §aсброшены.");
            target.sendMessage("§eВаши кулдауны сброшены.");
        } else {
            sender.sendMessage("§cИспользование: /relics cooldown <ник> <reset|clear>");
        }
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§6/relics menu §7— открыть каталог (описания + выдача для админов)");
        sender.sendMessage("§6/relics give <ник> <предмет> [кол-во]");
        sender.sendMessage("§6/relics reload | list | cooldown <ник> <reset|clear>");
        sender.sendMessage("§6/relics:main §7| §6/relics:secondary");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> subs = sender.hasPermission("relics.admin")
                    ? List.of("menu", "give", "reload", "list", "cooldown")
                    : List.of("menu");
            for (String s : subs) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("cooldown"))) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            Arrays.stream(RelicType.values())
                    .map(RelicType::getId)
                    .filter(id -> id.startsWith(args[2].toLowerCase(Locale.ROOT)))
                    .forEach(out::add);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("cooldown")) {
            for (String s : List.of("reset", "clear")) {
                if (s.startsWith(args[2].toLowerCase(Locale.ROOT))) out.add(s);
            }
        }
        return out;
    }
}
