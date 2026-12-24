package br.cosmo.pro;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.logging.Level;

/**
 * Regra central: cada joia tem UM serial válido e só vale no inventário do dono.
 * Qualquer outra cópia é apagada; se o dono não a tiver, ela é recriada.
 */
public final class GemManager {
    private static final class State {
        UUID owner;
        String ownerName;
        String serial = "";
        boolean announced;
        // Somente em memória: joia caída após PvP
        Item dropped;
        UUID killer;
        long expires;
    }

    private final CosmoPro plugin;
    private final NamespacedKey idKey, serialKey, legacyKey;
    private final Map<Gem, State> states = new EnumMap<>(Gem.class);
    private final Set<String> warned = new HashSet<>();
    private final File file;

    GemManager(CosmoPro plugin) {
        this.plugin = plugin;
        idKey = new NamespacedKey(plugin, "joia");
        serialKey = new NamespacedKey(plugin, "serial");
        legacyKey = new NamespacedKey(plugin, "cosmo_gem"); // itens da versão antiga
        file = new File(plugin.getDataFolder(), "joias.yml");
        for (Gem g : Gem.values()) states.put(g, new State());
    }

    void load() throws IOException, InvalidConfigurationException {
        if (!file.exists()) {
            importOldOwners();
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        for (Gem g : Gem.values()) {
            State s = states.get(g);
            String owner = yaml.getString(g.id + ".dono");
            if (owner != null) s.owner = UUID.fromString(owner);
            s.ownerName = yaml.getString(g.id + ".nome");
            s.serial = yaml.getString(g.id + ".serial", "");
            s.announced = yaml.getBoolean(g.id + ".anunciada");
        }
    }

    /** Primeira execução: aproveita os donos salvos no config.yml antigo. */
    private void importOldOwners() {
        boolean found = false;
        for (Gem g : Gem.values()) {
            String value = plugin.getConfig().getString("gemOwners." + g.name());
            if (value == null) continue;
            try {
                State s = states.get(g);
                s.owner = UUID.fromString(value);
                String name = Bukkit.getOfflinePlayer(s.owner).getName();
                s.ownerName = name != null ? name : value;
                s.announced = true;
                found = true;
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Proprietário antigo inválido: " + g.name());
            }
        }
        if (found) save();
    }

    private boolean isLegacy(ItemStack item) {
        return item != null && !item.getType().isAir() && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(legacyKey, PersistentDataType.STRING);
    }

    private void purgeLegacy(Inventory inventory) {
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isLegacy(contents[i])) inventory.setItem(i, null);
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        states.forEach((g, s) -> {
            if (s.owner != null) yaml.set(g.id + ".dono", s.owner.toString());
            yaml.set(g.id + ".nome", s.ownerName);
            yaml.set(g.id + ".serial", s.serial);
            yaml.set(g.id + ".anunciada", s.announced);
        });
        try {
            Files.createDirectories(plugin.getDataFolder().toPath());
            File tmp = new File(plugin.getDataFolder(), "joias.yml.tmp");
            yaml.save(tmp);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Não foi possível salvar joias.yml", e);
        }
    }

    public Gem gemOf(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        return id == null ? null : Gem.porId(id);
    }

    public boolean isValid(ItemStack item, Player player) {
        Gem gem = gemOf(item);
        if (gem == null || item.getType() != Material.AMETHYST_SHARD) return false;
        State s = states.get(gem);
        String serial = item.getItemMeta().getPersistentDataContainer().get(serialKey, PersistentDataType.STRING);
        return s.dropped == null && player.getUniqueId().equals(s.owner) && s.serial.equals(serial);
    }

    private ItemStack create(Gem gem) {
        State s = states.get(gem);
        s.serial = UUID.randomUUID().toString(); // invalida todas as cópias antigas
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = item.getItemMeta();
        LegacyComponentSerializer legacy = LegacyComponentSerializer.legacySection();
        meta.displayName(legacy.deserialize(gem.colorido()));
        List<Component> lore = List.of(legacy.deserialize("§7" + gem.descricao),
                legacy.deserialize("§8Joia do Cosmo"));
        meta.lore(lore);
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, gem.id);
        meta.getPersistentDataContainer().set(serialKey, PersistentDataType.STRING, s.serial);
        item.setItemMeta(meta);
        return item;
    }

    public UUID owner(Gem gem) { return states.get(gem).owner; }
    public String ownerName(Gem gem) { return states.get(gem).ownerName; }
    public boolean isDropped(Gem gem) { return states.get(gem).dropped != null; }

    /** Define o proprietário; o item é entregue pela verificação periódica. */
    public void setOwner(Gem gem, Player player, boolean stolen) {
        State s = states.get(gem);
        clearDrop(s);
        s.owner = player.getUniqueId();
        s.ownerName = player.getName();
        s.serial = "";
        if (!s.announced) {
            s.announced = true;
            Bukkit.broadcastMessage(plugin.msg("primeira", gem, player.getName(), 0));
        } else if (stolen) {
            Bukkit.broadcastMessage(plugin.msg("roubada", gem, player.getName(), 0));
        }
        save();
        player.playSound(player.getLocation(), gem.som, 1f, 1f);
        refresh(player);
    }

    public void remove(Gem gem) {
        State s = states.get(gem);
        clearDrop(s);
        s.owner = null;
        s.ownerName = null;
        s.serial = "";
        save();
        Bukkit.getOnlinePlayers().forEach(this::refresh);
    }

    private void clearDrop(State s) {
        if (s.dropped != null) s.dropped.remove();
        s.dropped = null;
        s.killer = null;
    }

    /** Joga no chão a joia do morto, reservada ao assassino. */
    void drop(Gem gem, Player victim, Player killer) {
        State s = states.get(gem);
        Item entity = victim.getWorld().dropItemNaturally(victim.getLocation(), create(gem));
        entity.setOwner(killer.getUniqueId());
        entity.setInvulnerable(true);
        entity.setUnlimitedLifetime(true);
        entity.setPersistent(false);
        entity.setCanMobPickup(false);
        entity.setGlowing(true);
        s.dropped = entity;
        s.killer = killer.getUniqueId();
        s.expires = System.currentTimeMillis()
                + plugin.getConfig().getLong("morte.devolver-se-nao-pegar", 60) * 1000L;
        save();
    }

    void pickup(Item entity, Player player) {
        ItemStack stack = entity.getItemStack();
        Gem gem = gemOf(stack);
        State s = states.get(gem);
        String serial = stack.getItemMeta().getPersistentDataContainer().get(serialKey, PersistentDataType.STRING);
        if (s.dropped == null || !s.serial.equals(serial)) {
            entity.remove(); // cópia antiga ou falsa
            return;
        }
        if (player.getUniqueId().equals(s.killer) && player.getInventory().firstEmpty() >= 0) {
            setOwner(gem, player, true);
        }
    }

    void tick() {
        for (State s : states.values()) {
            if (s.dropped != null && (!s.dropped.isValid() || System.currentTimeMillis() > s.expires)) {
                clearDrop(s); // volta ao dono
            }
        }
        Bukkit.getOnlinePlayers().forEach(this::refresh);
    }

    /** Limpa cópias, entrega joias pendentes e aplica os passivos. */
    void refresh(Player player) {
        if (player.isDead() || !player.isOnline()) return;
        Set<Gem> held = EnumSet.noneOf(Gem.class);
        purgeLegacy(player.getInventory());
        purgeLegacy(player.getEnderChest());
        clean(player.getInventory(), player, held);

        ItemStack cursor = player.getItemOnCursor();
        Gem onCursor = gemOf(cursor);
        if (onCursor != null) {
            if (isValid(cursor, player) && held.add(onCursor)) cursor.setAmount(1);
            else player.setItemOnCursor(null);
        }
        // Nenhuma joia pode existir em baú do Ender ou em outra janela
        purge(player.getEnderChest());
        Inventory top = player.getOpenInventory().getTopInventory();
        if (top != player.getInventory()) purge(top);

        for (Gem gem : Gem.values()) {
            State s = states.get(gem);
            if (held.contains(gem) || s.dropped != null || !player.getUniqueId().equals(s.owner)) continue;
            String warn = player.getUniqueId() + gem.id;
            if (player.getInventory().firstEmpty() < 0) {
                if (warned.add(warn)) player.sendMessage(plugin.msg("inventario-cheio", gem, player.getName(), 0));
                continue;
            }
            player.getInventory().addItem(create(gem));
            warned.remove(warn);
            held.add(gem);
            save();
        }
        passives(player, held);
    }

    private void clean(Inventory inventory, Player player, Set<Gem> held) {
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            Gem gem = gemOf(contents[i]);
            if (gem == null) continue;
            if (!isValid(contents[i], player) || !held.add(gem)) {
                inventory.setItem(i, null);
            } else if (contents[i].getAmount() > 1) {
                contents[i].setAmount(1);
                inventory.setItem(i, contents[i]);
            }
        }
    }

    private void purge(Inventory inventory) {
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (gemOf(contents[i]) != null) inventory.setItem(i, null);
        }
    }

    private void passives(Player player, Set<Gem> held) {
        for (Gem gem : Gem.values()) {
            if (gem.efeito() != null) {
                PotionEffect current = player.getPotionEffect(gem.efeito());
                if (held.contains(gem)) {
                    if (current == null || current.getAmplifier() < gem.amplificador()
                            || (current.getAmplifier() == gem.amplificador() && !current.isInfinite())) {
                        // "ambient" marca os efeitos criados pelo plugin
                        player.addPotionEffect(new PotionEffect(gem.efeito(), PotionEffect.INFINITE_DURATION,
                                gem.amplificador(), true, false, true));
                    }
                } else if (current != null && current.isInfinite() && current.isAmbient()) {
                    player.removePotionEffect(gem.efeito());
                }
            }
            if (gem.daCoracoes()) hearts(player, gem, held.contains(gem));
        }
        Gem hand = gemOf(player.getInventory().getItemInMainHand());
        if (hand != null) {
            player.getWorld().spawnParticle(hand.particula, player.getLocation().add(0, 1, 0), 3, 0.3, 0.4, 0.3, 0);
        }
    }

    private void hearts(Player player, Gem gem, boolean active) {
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        if (health == null) return;
        NamespacedKey key = new NamespacedKey(plugin, "coracoes_" + gem.id);
        AttributeModifier existing = null;
        for (AttributeModifier m : health.getModifiers()) if (m.getKey().equals(key)) existing = m;
        if (active && existing == null) {
            health.addModifier(new AttributeModifier(key, 10.0, AttributeModifier.Operation.ADD_NUMBER));
        } else if (!active && existing != null) {
            health.removeModifier(existing);
            if (player.getHealth() > health.getValue()) player.setHealth(health.getValue());
        }
    }

    void shutdown() {
        states.values().forEach(this::clearDrop);
        save();
    }
}
