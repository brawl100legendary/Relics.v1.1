package dev.divinerelics.ability;

import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.model.RelicType;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

public final class CustomTntMinecartHandler implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final PluginConfig config;
    private final ItemFactory items;
    private final NamespacedKey cartKey;

    public CustomTntMinecartHandler(JavaPlugin plugin, PluginConfig config, ItemFactory items) {
        this.config = config;
        this.items = items;
        this.cartKey = new NamespacedKey(plugin, "custom_tnt_cart");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlaceMinecart(EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ExplosiveMinecart cart)) return;
        Player player = event.getPlayer();
        if (player == null) return;

        EquipmentSlot hand = event.getHand();
        ItemStack stack = hand == EquipmentSlot.OFF_HAND
                ? player.getInventory().getItemInOffHand()
                : player.getInventory().getItemInMainHand();

        Optional<RelicType> typeOpt = items.identify(stack);
        if (typeOpt.isEmpty()) return;

        RelicType type = typeOpt.get();
        if (type == RelicType.MAGNETIC_TNT_MINECART || type == RelicType.CHAOS_TNT_MINECART) {
            cart.getPersistentDataContainer().set(cartKey, PersistentDataType.STRING, type.getId());
            cart.customName(LEGACY.deserialize(type.getDisplayName()));
            cart.setCustomNameVisible(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMinecartExplode(EntityExplodeEvent event) {
        if (!(event.getEntity() instanceof ExplosiveMinecart cart)) return;
        String id = cart.getPersistentDataContainer().get(cartKey, PersistentDataType.STRING);
        if (id == null) return;

        Location center = cart.getLocation();
        if (RelicType.MAGNETIC_TNT_MINECART.getId().equals(id)) {
            // Не ломает блоки, наносит урон и притягивает всех вокруг к эпицентру
            event.blockList().clear();
            double radius = config.getDouble("tnt-minecarts.magnetic.radius", 7.5);
            double maxDmg = config.getDouble("tnt-minecarts.magnetic.damage", 16.0);
            double pullStrength = config.getDouble("tnt-minecarts.magnetic.pull-strength", 1.35);

            Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(235, 40, 48), 1.6f);
            Particle.DustOptions blue = new Particle.DustOptions(Color.fromRGB(45, 110, 240), 1.6f);
            center.getWorld().spawnParticle(Particle.DUST, center.clone().add(0, 1, 0), 45, 1.5, 1.0, 1.5, red);
            center.getWorld().spawnParticle(Particle.DUST, center.clone().add(0, 1, 0), 45, 1.5, 1.0, 1.5, blue);
            center.getWorld().playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.9f, 1.4f);

            for (Entity e : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                if (!(e instanceof LivingEntity le)) continue;
                double dist = le.getLocation().distance(center);
                if (dist > radius) continue;

                Vector pull = center.toVector().subtract(le.getLocation().toVector());
                if (pull.lengthSquared() > 0.05) {
                    le.setVelocity(pull.normalize().multiply(pullStrength).setY(0.35));
                }
                double falloff = Math.max(0.25, 1.0 - (dist / radius) * 0.7);
                le.damage(maxDmg * falloff);
            }
        } else if (RelicType.CHAOS_TNT_MINECART.getId().equals(id)) {
            // 50/50: Слабость III (15с) или Отравление III (15с)
            double radius = config.getDouble("tnt-minecarts.chaos.radius", 7.0);
            int durSec = config.getInt("tnt-minecarts.chaos.effect-duration-seconds", 15);
            int weakAmp = config.getInt("tnt-minecarts.chaos.weakness-amplifier", 2);
            int poisAmp = config.getInt("tnt-minecarts.chaos.poison-amplifier", 2);

            boolean weakness = ThreadLocalRandom.current().nextBoolean();
            PotionEffect effect = weakness
                    ? new PotionEffect(PotionEffectType.WEAKNESS, durSec * 20, weakAmp, false, true)
                    : new PotionEffect(PotionEffectType.POISON, durSec * 20, poisAmp, false, true);

            String label = weakness ? "§8Хаос наложил §7Слабость III (15с)!" : "§8Хаос наложил §2Отравление III (15с)!";

            center.getWorld().spawnParticle(Particle.SQUID_INK, center.clone().add(0, 1, 0), 50, 1.5, 1.0, 1.5, 0.12);
            center.getWorld().spawnParticle(Particle.WITCH, center.clone().add(0, 1, 0), 40, 1.5, 1.0, 1.5, 0.1);
            center.getWorld().playSound(center, Sound.ENTITY_WITCH_CELEBRATE, 1.1f, 0.7f);

            for (Entity e : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                if (!(e instanceof LivingEntity le)) continue;
                le.addPotionEffect(effect);
                if (le instanceof Player p) {
                    p.sendActionBar(LEGACY.deserialize(label));
                }
            }
        }
    }
}
