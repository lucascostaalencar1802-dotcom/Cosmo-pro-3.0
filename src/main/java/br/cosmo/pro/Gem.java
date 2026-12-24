package br.cosmo.pro;

import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.potion.PotionEffectType;

public enum Gem {
    FORCA("forca", "Joia da Força", "§c", "+5 corações e Força II", Particle.CRIT, Sound.ENTITY_IRON_GOLEM_ATTACK),
    RESISTENCIA("resistencia", "Joia da Resistência", "§7", "Resistência II. Clique: Resistência V", Particle.ENCHANT, Sound.ITEM_SHIELD_BLOCK),
    VIDA("vida", "Joia da Vida", "§a", "+5 corações e Regeneração II", Particle.HEART, Sound.ENTITY_PLAYER_LEVELUP),
    FOGO("fogo", "Joia do Fogo", "§6", "Resistência ao Fogo. Clique: bola de fogo", Particle.FLAME, Sound.ENTITY_BLAZE_SHOOT),
    VELOCIDADE("velocidade", "Joia da Velocidade", "§b", "Velocidade II", Particle.CLOUD, Sound.ENTITY_HORSE_GALLOP),
    PULO("pulo", "Joia do Pulo", "§2", "Impulso de Pulo II", Particle.HAPPY_VILLAGER, Sound.ENTITY_SLIME_JUMP),
    GELO("gelo", "Joia do Gelo", "§3", "Clique: bola de neve que paralisa", Particle.SNOWFLAKE, Sound.ENTITY_SNOWBALL_THROW),
    TELEPORTE("teleporte", "Joia do Teleporte", "§5", "Clique: pérola do Ender", Particle.PORTAL, Sound.ENTITY_ENDERMAN_TELEPORT),
    TAMANHO("tamanho", "Joia do Tamanho", "§e", "Clique: tamanho dobrado", Particle.END_ROD, Sound.ENTITY_RAVAGER_ROAR),
    VENTO("vento", "Joia do Vento", "§f", "Clique: impulso de vento", Particle.GUST, Sound.ENTITY_BREEZE_SHOOT);

    public final String id, nome, cor, descricao;
    public final Particle particula;
    public final Sound som;

    Gem(String id, String nome, String cor, String descricao, Particle particula, Sound som) {
        this.id = id; this.nome = nome; this.cor = cor; this.descricao = descricao;
        this.particula = particula; this.som = som;
    }

    public String colorido() { return cor + nome; }

    /** Efeito passivo, ou null. */
    public PotionEffectType efeito() {
        return switch (this) {
            case FORCA -> PotionEffectType.STRENGTH;
            case RESISTENCIA -> PotionEffectType.RESISTANCE;
            case VIDA -> PotionEffectType.REGENERATION;
            case FOGO -> PotionEffectType.FIRE_RESISTANCE;
            case VELOCIDADE -> PotionEffectType.SPEED;
            case PULO -> PotionEffectType.JUMP_BOOST;
            default -> null;
        };
    }

    public int amplificador() { return this == FOGO ? 0 : 1; }

    public boolean daCoracoes() { return this == FORCA || this == VIDA; }

    public static Gem porId(String id) {
        String simple = java.text.Normalizer.normalize(id, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        for (Gem g : values()) if (g.id.equalsIgnoreCase(simple)) return g;
        return null;
    }
}
