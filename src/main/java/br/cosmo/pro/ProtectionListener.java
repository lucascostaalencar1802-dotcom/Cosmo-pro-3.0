package br.cosmo.pro;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;

import java.util.EnumSet;
import java.util.Set;

public final class ProtectionListener implements Listener {
    private final CosmoPro plugin;
    private final GemManager gems;

    ProtectionListener(CosmoPro plugin, GemManager gems) {
        this.plugin = plugin;
        this.gems = gems;
    }

    private boolean gem(ItemStack item) { return gems.gemOf(item) != null; }

    private boolean bundle(ItemStack item) {
        return item != null && item.getType().name().endsWith("BUNDLE");
    }

    private void later(Player p) {
        plugin.getServer().getScheduler().runTask(plugin, () -> gems.refresh(p));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack current = e.getCurrentItem();
        ItemStack cursor = e.getCursor();
        ItemStack other = null;
        if (e.getHotbarButton() >= 0) other = p.getInventory().getItem(e.getHotbarButton());
        if (e.getClick() == ClickType.SWAP_OFFHAND) other = p.getInventory().getItemInOffHand();
        if (!gem(current) && !gem(cursor) && !gem(other)) return;

        boolean own = e.getView().getTopInventory().getType() == InventoryType.CRAFTING;
        if (!own || e.getRawSlot() < 5 || bundle(current) || bundle(cursor)) {
            e.setCancelled(true);
            p.sendMessage(plugin.msg("bloqueado", null, p.getName(), 0));
        }
        later(p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!gem(e.getOldCursor())) return;
        boolean own = e.getView().getTopInventory().getType() == InventoryType.CRAFTING;
        int limit = own ? 5 : e.getView().getTopInventory().getSize();
        if (e.getRawSlots().stream().anyMatch(slot -> slot < limit)) e.setCancelled(true);
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack item : e.getInventory().getMatrix()) {
            if (gem(item)) e.getInventory().setResult(null);
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (!gem(e.getItemDrop().getItemStack())) return;
        e.setCancelled(true);
        e.getPlayer().sendMessage(plugin.msg("bloqueado", null, e.getPlayer().getName(), 0));
        later(e.getPlayer());
    }

    // Molduras, allays, suportes de armadura etc.
    private boolean holding(PlayerInteractEntityEvent e) {
        return gem(e.getPlayer().getInventory().getItem(e.getHand()));
    }

    @EventHandler
    public void onEntity(PlayerInteractEntityEvent e) {
        if (holding(e)) e.setCancelled(true);
    }

    @EventHandler
    public void onEntityAt(PlayerInteractAtEntityEvent e) {
        if (holding(e)) e.setCancelled(true);
    }

    @EventHandler
    public void onStand(PlayerArmorStandManipulateEvent e) {
        if (gem(e.getPlayerItem())) e.setCancelled(true);
    }

    @EventHandler
    public void onHopper(InventoryPickupItemEvent e) {
        if (gem(e.getItem().getItemStack())) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPickup(EntityPickupItemEvent e) {
        if (!gem(e.getItem().getItemStack())) return;
        e.setCancelled(true);
        if (e.getEntity() instanceof Player p) gems.pickup(e.getItem(), p);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getPlayer();
        Player killer = victim.getKiller();
        Set<Gem> carried = EnumSet.noneOf(Gem.class);
        ItemStack[] contents = victim.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (!gem(contents[i])) continue;
            if (gems.isValid(contents[i], victim)) carried.add(gems.gemOf(contents[i]));
            victim.getInventory().setItem(i, null);
        }
        if (gems.isValid(victim.getItemOnCursor(), victim)) carried.add(gems.gemOf(victim.getItemOnCursor()));
        if (gem(victim.getItemOnCursor())) victim.setItemOnCursor(null);
        e.getDrops().removeIf(this::gem);
        e.getItemsToKeep().removeIf(this::gem);

        // Sem assassino, o dono recebe de volta ao renascer
        if (killer == null || killer.equals(victim)) return;
        carried.forEach(g -> gems.drop(g, victim, killer));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        // A versão antiga deixava o tamanho 2x gravado no jogador
        var scale = e.getPlayer().getAttribute(org.bukkit.attribute.Attribute.SCALE);
        if (scale != null && scale.getBaseValue() == 2.0) scale.setBaseValue(1.0);
        later(e.getPlayer());
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) { later(e.getPlayer()); }
}
