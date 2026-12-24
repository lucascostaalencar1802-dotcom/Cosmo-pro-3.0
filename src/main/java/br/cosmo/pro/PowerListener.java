package br.cosmo.pro;

import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public final class PowerListener implements Listener {
    private final CosmoPro plugin;
    private final GemManager gems;
    private final NamespacedKey iceKey, scaleKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> frozen = new HashMap<>();
    private final Map<UUID, Long> noFall = new HashMap<>();
    private final Map<UUID, BukkitTask> giants = new HashMap<>();

    PowerListener(CosmoPro plugin, GemManager gems) {
        this.plugin = plugin;
        this.gems = gems;
        iceKey = new NamespacedKey(plugin, "gelo");
        scaleKey = new NamespacedKey(plugin, "tamanho");
    }

    private int ticks(String path, int def) {
        return plugin.getConfig().getInt(path, def) * 20;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Gem gem = gems.gemOf(e.getItem());
        if (gem == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.SPECTATOR || !gems.isValid(e.getItem(), p)) {
            gems.refresh(p);
            return;
        }
        if (!plugin.getConfig().contains("recargas." + gem.id)) { // joia só passiva
            effects(p, gem);
            return;
        }
        String key = p.getUniqueId() + gem.id;
        long now = System.currentTimeMillis();
        long ready = cooldowns.getOrDefault(key, 0L);
        if (now < ready) {
            p.sendMessage(plugin.msg("recarga", gem, p.getName(), (ready - now + 999) / 1000));
            return;
        }
        cooldowns.put(key, now + plugin.getConfig().getLong("recargas." + gem.id) * 1000L);
        activate(p, gem);
        effects(p, gem);
    }

    private void effects(Player p, Gem gem) {
        p.getWorld().spawnParticle(gem.particula, p.getLocation().add(0, 1, 0), 30, 0.5, 0.7, 0.5, 0.05);
        p.getWorld().playSound(p.getLocation(), gem.som, 1f, 1f);
    }

    private void activate(Player p, Gem gem) {
        switch (gem) {
            case RESISTENCIA -> p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,
                    ticks("resistencia.duracao", 5), 4));
            case FOGO -> {
                Fireball ball = p.launchProjectile(Fireball.class);
                ball.setYield((float) plugin.getConfig().getDouble("fogo.potencia-explosao", 1.0));
                ball.setIsIncendiary(plugin.getConfig().getBoolean("fogo.incendiar-blocos"));
            }
            case GELO -> p.launchProjectile(Snowball.class).getPersistentDataContainer()
                    .set(iceKey, PersistentDataType.BYTE, (byte) 1);
            case TELEPORTE -> p.launchProjectile(EnderPearl.class);
            case VENTO -> {
                p.setVelocity(p.getEyeLocation().getDirection()
                        .multiply(plugin.getConfig().getDouble("vento.forca", 1.8)));
                noFall.put(p.getUniqueId(), System.currentTimeMillis()
                        + plugin.getConfig().getLong("vento.protecao-queda", 5) * 1000L);
            }
            case TAMANHO -> grow(p);
            default -> { }
        }
    }

    private void grow(Player p) {
        AttributeInstance scale = p.getAttribute(Attribute.SCALE);
        if (scale == null) return;
        shrink(p);
        double factor = plugin.getConfig().getDouble("tamanho.escala", 2.0);
        scale.addTransientModifier(new AttributeModifier(scaleKey, factor - 1,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        giants.put(p.getUniqueId(), plugin.getServer().getScheduler()
                .runTaskLater(plugin, () -> shrink(p), ticks("tamanho.duracao", 30)));
    }

    private void shrink(Player p) {
        BukkitTask task = giants.remove(p.getUniqueId());
        if (task != null) task.cancel();
        AttributeInstance scale = p.getAttribute(Attribute.SCALE);
        if (scale == null) return;
        for (AttributeModifier m : List.copyOf(scale.getModifiers())) {
            if (m.getKey().equals(scaleKey)) scale.removeModifier(m);
        }
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball ball)
                || !ball.getPersistentDataContainer().has(iceKey, PersistentDataType.BYTE)) return;
        if (!(e.getHitEntity() instanceof Player target) || !(ball.getShooter() instanceof Player shooter)
                || target.equals(shooter) || !target.getWorld().getPVP()) return;
        if (target.getGameMode() != GameMode.SURVIVAL && target.getGameMode() != GameMode.ADVENTURE) return;
        int freeze = ticks("gelo.paralisia", 3);
        frozen.put(target.getUniqueId(), System.currentTimeMillis() + freeze * 50L);
        target.setFreezeTicks(target.getMaxFreezeTicks());
        target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, ticks("gelo.fraqueza", 5), 0));
        target.damage(plugin.getConfig().getDouble("gelo.dano", 4.0), shooter);
        target.getWorld().spawnParticle(Gem.GELO.particula, target.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Long until = frozen.get(e.getPlayer().getUniqueId());
        if (until == null) return;
        if (System.currentTimeMillis() > until) {
            frozen.remove(e.getPlayer().getUniqueId());
            return;
        }
        // permite olhar ao redor e cair, mas não andar nem pular
        var from = e.getFrom();
        var to = e.getTo();
        if (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY()) {
            var fixed = from.clone();
            fixed.setYaw(to.getYaw());
            fixed.setPitch(to.getPitch());
            e.setTo(fixed);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL
                && noFall.getOrDefault(e.getEntity().getUniqueId(), 0L) > System.currentTimeMillis()) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        frozen.remove(e.getPlayer().getUniqueId());
        shrink(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        shrink(e.getPlayer()); // a recarga continua valendo ao reconectar
    }

    void shutdown() {
        for (Player p : plugin.getServer().getOnlinePlayers()) shrink(p);
    }
}
