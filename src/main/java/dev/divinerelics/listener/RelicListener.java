package dev.divinerelics.listener;

import dev.divinerelics.ability.DivineJusticeHandler;
import dev.divinerelics.ability.RelicAbilityManager;
import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.manager.CooldownManager;
import dev.divinerelics.model.RelicType;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public final class RelicListener implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final PluginConfig config;
    private final ItemFactory items;
    private final CooldownManager cooldowns;
    private final DivineJusticeHandler divineJustice;
    private final RelicAbilityManager relicAbilities;

    public RelicListener(
            JavaPlugin plugin,
            PluginConfig config,
            ItemFactory items,
            CooldownManager cooldowns,
            DivineJusticeHandler divineJustice,
            RelicAbilityManager relicAbilities
    ) {
        this.config = config;
        this.items = items;
        this.cooldowns = cooldowns;
        this.divineJustice = divineJustice;
        this.relicAbilities = relicAbilities;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Player player = event.getPlayer();
        Action action = event.getAction();

        Optional<RelicType> held = items.identify(player.getInventory().getItemInMainHand());
        if (held.isEmpty()) return;

        RelicType type = held.get();
        if (type == RelicType.DIVINE_JUSTICE) {
            if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
                divineJustice.triggerDash(player);
            }
            return;
        }

        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            event.setCancelled(true);
            relicAbilities.triggerAbility(player, type, player.isSneaking());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        // --- Атакующий держит реликвию ---
        if (event.getDamager() instanceof Player attacker && !config.isWorldDisabled(attacker.getWorld())) {
            // 1. Phoenix passive: +20% урона по горящим целям
            if (items.isHolding(attacker, RelicType.PHOENIX) && event.getEntity().getFireTicks() > 0) {
                double bonus = config.getDouble("relics.phoenix.passive-burning-bonus", 0.20);
                event.setDamage(event.getDamage() * (1.0 + bonus));
            }

            // 2. Abyss empowered hit from Vanish
            if (relicAbilities.consumeAbyssEmpowered(attacker.getUniqueId())) {
                double mult = config.getDouble("relics.abyss.vanish-empowered-multiplier", 1.75);
                event.setDamage(event.getDamage() * mult);
                attacker.removePotionEffect(PotionEffectType.INVISIBILITY);
                attacker.getWorld().playSound(event.getEntity().getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
                attacker.getWorld().spawnParticle(Particle.CRIT, event.getEntity().getLocation().add(0, 1, 0), 20, 0.4, 0.4, 0.4, 0.1);
            }

            // 3. Abyss passive: 10% вампиризм
            if (items.isHolding(attacker, RelicType.ABYSS)) {
                double steal = config.getDouble("relics.abyss.passive-lifesteal", 0.10);
                double heal = event.getFinalDamage() * steal;
                if (heal > 0) {
                    AttributeInstance maxAttr = attacker.getAttribute(Attribute.MAX_HEALTH);
                    double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
                    attacker.setHealth(Math.min(maxHp, attacker.getHealth() + heal));
                }
            }

            // 4. Thunder passive: каждая 3-я атака — разряд 15 урона ближайшему врагу
            if (items.isHolding(attacker, RelicType.THUNDER) && event.getEntity() instanceof LivingEntity victim) {
                int interval = Math.max(1, config.getInt("relics.thunder.passive-hit-interval", 3));
                int count = relicAbilities.incrementThunderHits(attacker.getUniqueId());
                if (count % interval == 0) {
                    double arcDmg = config.getDouble("relics.thunder.passive-arc-damage", 15.0);
                    double arcRad = config.getDouble("relics.thunder.passive-arc-radius", 6.0);
                    LivingEntity near = relicAbilities.findNearestEnemy(
                            victim.getLocation(), attacker, arcRad, Set.of(victim.getUniqueId())
                    );
                    LivingEntity arcTarget = near != null ? near : victim;
                    relicAbilities.drawLineParticles(
                            victim.getLocation().add(0, 1, 0),
                            arcTarget.getLocation().add(0, 1, 0),
                            Particle.ELECTRIC_SPARK, 10
                    );
                    arcTarget.damage(arcDmg);
                    arcTarget.getWorld().playSound(arcTarget.getLocation(), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 1.6f);
                }
            }
        }

        // --- Защищающийся держит реликвию Ледяного Короля ---
        if (event.getEntity() instanceof Player defender
                && event.getDamager() instanceof LivingEntity meleeAttacker
                && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK
                && !config.isWorldDisabled(defender.getWorld())
                && items.isHolding(defender, RelicType.FROST)) {
            int sec = config.getInt("relics.frost.passive-slow-seconds", 2);
            int amp = config.getInt("relics.frost.passive-slow-amplifier", 0);
            meleeAttacker.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, sec * 20, amp, false, true));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLethalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (config.isWorldDisabled(player.getWorld())) return;
        if (!items.isHolding(player, RelicType.CHRONOS)) return;

        if (player.getHealth() - event.getFinalDamage() > 0.0) return;
        if (cooldowns.isOnCooldown(player.getUniqueId(), "chronos_passive")) return;

        double chance = config.getDouble("relics.chronos.passive-save-chance", 0.10);
        if (ThreadLocalRandom.current().nextDouble() >= chance) return;

        event.setCancelled(true);
        double restoreHp = config.getDouble("relics.chronos.passive-restore-hp", 8.0);
        double passiveCd = config.getDouble("relics.chronos.passive-cooldown", 120.0);

        AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
        double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;
        player.setHealth(Math.min(maxHp, restoreHp));
        cooldowns.setCooldown(player.getUniqueId(), "chronos_passive", passiveCd);

        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 0.9f, 1.3f);
        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 215, 64), 1.5f);
        player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 50, 0.7, 1.0, 0.7, gold);
        player.sendActionBar(LEGACY.deserialize("§eРеликвия Хроноса спасла вас от смерти!"));
    }

    @EventHandler(ignoreCancelled = true)
    public void onFoodChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!config.isDivineNoHungerCost()) return;
        if (event.getFoodLevel() < player.getFoodLevel() && items.isHolding(player, RelicType.DIVINE_JUSTICE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        // Не воскрешает после смерти — отменяем активный возврат времени
        relicAbilities.cancelRewind(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        relicAbilities.cleanupPlayer(event.getPlayer().getUniqueId());
    }
}
