package br.cosmo.pro;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class CosmoCommand implements TabExecutor {
    private final CosmoPro plugin;
    private final GemManager gems;

    CosmoCommand(CosmoPro plugin, GemManager gems) {
        this.plugin = plugin;
        this.gems = gems;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("cosmopro.admin")) {
            sender.sendMessage("§cSem permissão.");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        Gem gem = args.length > 1 ? Gem.porId(args[1]) : null;
        switch (sub) {
            case "info", "joias" -> {
                for (Gem g : Gem.values()) {
                    if (gem == null || gem == g) sender.sendMessage(g.colorido() + " §8(" + g.id + ") §7" + g.descricao);
                }
            }
            case "donos" -> {
                for (Gem g : Gem.values()) {
                    String owner = gems.ownerName(g) == null ? "§8sem dono" : "§f" + gems.ownerName(g);
                    sender.sendMessage(g.colorido() + "§7: " + owner + (gems.isDropped(g) ? " §e(caída)" : ""));
                }
            }
            case "dar", "transferir" -> {
                Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : null;
                if (gem == null && args.length > 2) { // aceita também <jogador> <joia>
                    gem = Gem.porId(args[2]);
                    target = Bukkit.getPlayerExact(args[1]);
                }
                if (gem == null || target == null) {
                    sender.sendMessage("§cUso: /cosmo " + sub + " <joia> <jogador online>");
                } else if (sub.equals("dar") && gems.owner(gem) != null) {
                    sender.sendMessage("§cEssa joia já tem dono. Use /cosmo transferir.");
                } else {
                    gems.setOwner(gem, target, false);
                    sender.sendMessage(gem.colorido() + " §aregistrada para " + target.getName() + ".");
                }
            }
            case "remover" -> {
                if (gem == null) {
                    sender.sendMessage("§cUso: /cosmo remover <joia>");
                } else {
                    gems.remove(gem);
                    sender.sendMessage(gem.colorido() + " §aficou sem dono.");
                }
            }
            case "reload" -> {
                plugin.reloadConfig();
                sender.sendMessage("§aConfiguração recarregada.");
            }
            default -> sender.sendMessage("§e/cosmo <info|donos|dar|transferir|remover|reload>");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("cosmopro.admin")) return List.of();
        List<String> options;
        if (args.length == 1) options = List.of("info", "donos", "dar", "transferir", "remover", "reload");
        else if (args.length == 2) options = Arrays.stream(Gem.values()).map(g -> g.id).toList();
        else return null; // nomes de jogadores
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.startsWith(typed)).toList();
    }
}
