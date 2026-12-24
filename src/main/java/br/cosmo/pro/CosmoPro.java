package br.cosmo.pro;

import org.bukkit.ChatColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public final class CosmoPro extends JavaPlugin {
    private GemManager gems;
    private PowerListener powers;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        gems = new GemManager(this);
        try {
            gems.load();
        } catch (Exception e) {
            // Nunca sobrescrever um arquivo de proprietários corrompido
            getLogger().log(Level.SEVERE, "Falha ao ler joias.yml; plugin desativado.", e);
            gems = null;
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        powers = new PowerListener(this, gems);
        getServer().getPluginManager().registerEvents(powers, this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(this, gems), this);
        PluginCommand command = getCommand("cosmo");
        if (command != null) {
            CosmoCommand executor = new CosmoCommand(this, gems);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        getServer().getScheduler().runTaskTimer(this, gems::tick, 20L, 10L);
    }

    @Override
    public void onDisable() {
        if (powers != null) powers.shutdown();
        if (gems != null) gems.shutdown();
    }

    public String msg(String key, Gem gem, String player, long seconds) {
        String text = getConfig().getString("mensagens." + key, key);
        if (gem != null) text = text.replace("%joia%", gem.colorido());
        text = text.replace("%jogador%", player == null ? "" : player)
                   .replace("%segundos%", String.valueOf(seconds));
        return ChatColor.translateAlternateColorCodes('&', text);
    }
}
