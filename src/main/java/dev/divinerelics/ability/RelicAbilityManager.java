package dev.divinerelics.ability;

import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.manager.CooldownManager;
import dev.divinerelics.model.RelicType;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class RelicAbilityManager {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final CooldownManager cooldowns;
    private final ItemFactory items;

    private BukkitTask passiveTask;
    private double ringAngle = 0.0;

    // Abyss empowered next hit expiry
    private final Map<UUID, Long> abyssEmpoweredUntil = new ConcurrentHashMap<>();
    // Thunder attack counter
    private final Map<UUID, Integer> thunderHitCounter = new ConcurrentHashMap<>();
    // Chronos active rewind task
    private final Map<UUID, BukkitTask> activeRewinds = new ConcurrentHashMap<>();

    public RelicAbilityManager(JavaPlugin plugin, PluginConfig config, CooldownManager cooldowns, ItemFactory items) {
        this.plugin = plugin;
        this.config = config;
        this.cooldowns = cooldowns;
        this.items = items;
    }

    public void startPassiveParticleTask() {
        this.passiveTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ringAngle += 0.35;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (config.isWorldDisabled(p.getWorld())) continue;
                Location base = p.getLocation();

                if (items.isHolding(p, RelicType.PHOENIX)) {
                    for (int i = 0; i < 6; i++) {
                        double a = ringAngle + (i * Math.PI / 3.0);
                        double x = Math.cos(a) * 1.15;
                        double z = Math.sin(a) * 1.15;
                        p.getWorld().spawnParticle(Particle.FLAME, base.clone().add(x, 0.9, z), 1, 0, 0, 0, 0.01);
                    }
                } else if (items.isHolding(p, RelicType.ABYSS)) {
                    p.getWorld().spawnParticle(Particle.PORTAL, base.clone().add(0, 1.0, 0), 6, 0.45, 0.5, 0.45, 0.05);
                } else if (items.isHolding(p, RelicType.FROST)) {
                    p.getWorld().spawnParticle(Particle.SNOWFLAKE, base.clone().add(0, 1.1, 0), 4, 0.5, 0.4, 0.5, 0.02);
                } else if (items.isHolding(p, RelicType.CHRONOS)) {
                    Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 215, 64), 1.0f);
                    p.getWorld().spawnParticle(Particle.DUST, base.clone().add(0, 1.1, 0), 4, 0.45, 0.4, 0.45, gold);
                }
            }
        }, 4L, 4L);
    }

    public void shutdown() {
        if (passiveTask != null) {
            passiveTask.cancel();
            passiveTask = null;
        }
        activeRewinds.values().forEach(BukkitTask::cancel);
        activeRewinds.clear();
    }

    public void cancelRewind(UUID playerId) {
        BukkitTask task = activeRewinds.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    public void cleanupPlayer(UUID playerId) {
        cancelRewind(playerId);
        abyssEmpoweredUntil.remove(playerId);
        thunderHitCounter.remove(playerId);
    }

    public boolean consumeAbyssEmpowered(UUID playerId) {
        Long until = abyssEmpoweredUntil.remove(playerId);
        return until != null && System.currentTimeMillis() <= until;
    }

    public int incrementThunderHits(UUID playerId) {
        return thunderHitCounter.merge(playerId, 1, Integer::sum);
    }

    public void triggerAbility(Player player, RelicType type, boolean secondary) {
        if (!type.isBookRelic()) return;
        if (config.isWorldDisabled(player.getWorld())) {
            player.sendActionBar(LEGACY.deserialize("§cРеликвии отключены в этом мире."));
            return;
        }
        if (!cooldowns.tryAcquireAbilityLock(player.getUniqueId(), config.getAntiSimultaneousLockMs())) {
            return;
        }

        switch (type) {
            case PHOENIX -> {
                if (secondary) castPhoenixRebirth(player);
                else castPhoenixMeteor(player);
            }
            case ABYSS -> {
                if (secondary) castAbyssVanish(player);
                else castAbyssRift(player);
            }
            case THUNDER -> {
                if (secondary) castThunderDash(player);
                else castThunderSmite(player);
            }
            case FROST -> {
                if (secondary) castFrostAbsoluteZero(player);
                else castFrostPrison(player);
            }
            case CHRONOS -> {
                if (secondary) castChronosRewind(player);
                else castChronosTimeStop(player);
            }
            default -> { }
        }
    }

    private boolean checkAndStartCd(Player player, String key, double cdSeconds, String label) {
        long rem = cooldowns.getRemainingMillis(player.getUniqueId(), key);
        if (rem > 0) {
            player.sendActionBar(LEGACY.deserialize(String.format(
                    Locale.US, "§c%s на перезарядке: §e%.1fс", label, rem / 1000.0
            )));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            return false;
        }
        cooldowns.setCooldown(player.getUniqueId(), key, cdSeconds);
        return true;
    }

    // ============================================================
    // 1. PHOENIX
    // ============================================================
    private void castPhoenixMeteor(Player player) {
        double cd = config.getDouble("relics.phoenix.meteor-cooldown", 15.0);
        if (!checkAndStartCd(player, "phoenix_main", cd, "Метеорит")) return;

        double range = config.getDouble("relics.phoenix.meteor-range", 35.0);
        double maxDamage = config.getDouble("relics.phoenix.meteor-max-damage", 100.0);
        double radius = config.getDouble("relics.phoenix.meteor-radius", 6.0);
        double shieldLoss = config.getDouble("relics.phoenix.meteor-shield-durability-loss", 0.30);
        int fireTicks = config.getInt("relics.phoenix.meteor-fire-ticks", 100);

        Location target = getTargetLocation(player, range);
        Location spawn = target.clone().add(0, 14, 0);

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.7f);

        new BukkitRunnable() {
            int step = 0;
            final int totalSteps = 12;

            @Override
            public void run() {
                double frac = (double) step / totalSteps;
                Location cur = spawn.clone().add(0, -14.0 * frac, 0);
                cur.getWorld().spawnParticle(Particle.FLAME, cur, 25, 0.6, 0.6, 0.6, 0.06);
                cur.getWorld().spawnParticle(Particle.LAVA, cur, 10, 0.4, 0.4, 0.4, 0.05);

                if (step >= totalSteps) {
                    // Impact
                    target.getWorld().playSound(target, Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.65f);
                    target.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, target, 2, 0.5, 0.5, 0.5, 0);
                    target.getWorld().spawnParticle(Particle.FLAME, target, 80, radius * 0.45, 0.8, radius * 0.45, 0.15);

                    for (Entity e : target.getWorld().getNearbyEntities(target, radius, radius, radius)) {
                        if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
                        double dist = le.getLocation().distance(target);
                        if (dist > radius) continue;

                        double falloff = Math.max(0.2, 1.0 - (dist / radius) * 0.75);
                        double dmg = maxDamage * falloff;

                        if (le instanceof Player targetPlayer) {
                            damagePlayerShield(targetPlayer, shieldLoss);
                        }
                        le.damage(dmg, player);
                        le.setFireTicks(Math.max(le.getFireTicks(), fireTicks));
                    }
                    cancel();
                    return;
                }
                step++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void damagePlayerShield(Player target, double lossFraction) {
        ItemStack[] hands = {target.getInventory().getItemInMainHand(), target.getInventory().getItemInOffHand()};
        boolean changed = false;
        for (int i = 0; i < hands.length; i++) {
            ItemStack item = hands[i];
            if (item == null || item.getType() != Material.SHIELD) continue;
            if (item.getItemMeta() instanceof Damageable dmgMeta) {
                int maxDur = Material.SHIELD.getMaxDurability();
                int addDmg = (int) Math.ceil(maxDur * lossFraction);
                int newDmg = dmgMeta.getDamage() + addDmg;
                if (newDmg >= maxDur) {
                    hands[i] = new ItemStack(Material.AIR);
                    target.getWorld().playSound(target.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 1.0f);
                } else {
                    dmgMeta.setDamage(newDmg);
                    item.setItemMeta(dmgMeta);
                }
                target.setCooldown(Material.SHIELD, 60);
                changed = true;
            }
        }
        if (changed) {
            target.getInventory().setItemInMainHand(hands[0]);
            target.getInventory().setItemInOffHand(hands[1]);
        }
    }

    private void castPhoenixRebirth(Player player) {
        double cd = config.getDouble("relics.phoenix.rebirth-cooldown", 60.0);
        if (!checkAndStartCd(player, "phoenix_secondary", cd, "Возрождение")) return;

        int regenSec = config.getInt("relics.phoenix.rebirth-regen-seconds", 5);
        int regenAmp = config.getInt("relics.phoenix.rebirth-regen-amplifier", 2);
        double radius = config.getDouble("relics.phoenix.rebirth-radius", 5.5);
        double dmg = config.getDouble("relics.phoenix.rebirth-damage", 25.0);
        double kb = config.getDouble("relics.phoenix.rebirth-knockback", 1.4);

        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, regenSec * 20, regenAmp, false, true));
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.25f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BLAZE_AMBIENT, 1.2f, 0.8f);

        Location center = player.getLocation();
        for (Entity e : player.getNearbyEntities(radius, radius, radius)) {
            if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
            Vector push = le.getLocation().toVector().subtract(center.toVector());
            if (push.lengthSquared() < 0.01) push = new Vector(0, 0.5, 0);
            push.normalize().multiply(kb).setY(0.55);
            le.setVelocity(push);
            le.damage(dmg, player);
            le.setFireTicks(Math.max(le.getFireTicks(), 80));
        }

        // Огненный вихрь частиц
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (tick >= 20 || !player.isOnline()) {
                    cancel();
                    return;
                }
                Location loc = player.getLocation();
                for (int i = 0; i < 8; i++) {
                    double angle = (tick * 0.6) + (i * Math.PI / 4.0);
                    double r = 0.8 + (tick * 0.18);
                    double y = (tick * 0.12);
                    loc.getWorld().spawnParticle(Particle.FLAME,
                            loc.clone().add(Math.cos(angle) * r, y, Math.sin(angle) * r),
                            1, 0, 0, 0, 0.02);
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ============================================================
    // 2. ABYSS
    // ============================================================
    private void castAbyssRift(Player player) {
        double cd = config.getDouble("relics.abyss.rift-cooldown", 20.0);
        if (!checkAndStartCd(player, "abyss_main", cd, "Разлом")) return;

        double dist = config.getDouble("relics.abyss.rift-distance", 7.0);
        double radius = config.getDouble("relics.abyss.rift-radius", 5.0);
        int delaySec = config.getInt("relics.abyss.rift-delay-seconds", 2);
        double damage = config.getDouble("relics.abyss.rift-damage", 60.0);

        Location center = player.getEyeLocation().add(player.getLocation().getDirection().normalize().multiply(dist));
        center.getWorld().playSound(center, Sound.BLOCK_END_PORTAL_SPAWN, 0.8f, 1.4f);

        int totalTicks = delaySec * 20;
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                center.getWorld().spawnParticle(Particle.PORTAL, center, 25, 0.8, 0.8, 0.8, 0.5);
                center.getWorld().spawnParticle(Particle.REVERSE_PORTAL, center, 12, 0.4, 0.4, 0.4, 0.1);

                for (Entity e : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                    if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
                    Vector pull = center.toVector().subtract(le.getLocation().toVector());
                    if (pull.lengthSquared() > 0.1) {
                        le.setVelocity(pull.normalize().multiply(0.32));
                    }
                }

                if (tick >= totalTicks) {
                    center.getWorld().playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.0f, 0.8f);
                    center.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
                    center.getWorld().spawnParticle(Particle.DRAGON_BREATH, center, 60, radius * 0.4, 0.8, radius * 0.4, 0.08);
                    for (Entity e : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                        if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
                        le.damage(damage, player);
                    }
                    cancel();
                    return;
                }
                tick += 2;
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void castAbyssVanish(Player player) {
        double cd = config.getDouble("relics.abyss.vanish-cooldown", 45.0);
        if (!checkAndStartCd(player, "abyss_secondary", cd, "Исчезновение")) return;

        int durSec = config.getInt("relics.abyss.vanish-duration-seconds", 4);
        int speedAmp = config.getInt("relics.abyss.vanish-speed-amplifier", 1);

        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, durSec * 20, 0, false, false));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durSec * 20, speedAmp, false, true));
        abyssEmpoweredUntil.put(player.getUniqueId(), System.currentTimeMillis() + (durSec + 4) * 1000L);

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.6f);
        player.getWorld().spawnParticle(Particle.SMOKE, player.getLocation().add(0, 1, 0), 30, 0.5, 0.8, 0.5, 0.05);
        player.sendActionBar(LEGACY.deserialize("§5Исчезновение активно! §dСледующий удар усилен."));
    }

    // ============================================================
    // 3. THUNDER
    // ============================================================
    private void castThunderSmite(Player player) {
        double cd = config.getDouble("relics.thunder.smite-cooldown", 18.0);
        if (!checkAndStartCd(player, "thunder_main", cd, "Кара небес")) return;

        double range = config.getDouble("relics.thunder.smite-range", 30.0);
        double dmg = config.getDouble("relics.thunder.smite-damage", 70.0);
        double stunSec = config.getDouble("relics.thunder.smite-stun-seconds", 1.5);
        double chainDmg = config.getDouble("relics.thunder.smite-chain-damage", 35.0);
        double chainRadius = config.getDouble("relics.thunder.smite-chain-radius", 5.0);
        int maxChain = config.getInt("relics.thunder.smite-chain-max-targets", 3);

        LivingEntity target = getTargetEntity(player, range);
        Location strikeLoc = target != null ? target.getLocation() : getTargetLocation(player, range);

        strikeLoc.getWorld().strikeLightningEffect(strikeLoc);
        strikeLoc.getWorld().playSound(strikeLoc, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.2f, 1.1f);
        strikeLoc.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, strikeLoc.clone().add(0, 1, 0), 40, 0.8, 1.2, 0.8, 0.2);

        Set<UUID> hit = new HashSet<>();
        if (target != null) {
            target.damage(dmg, player);
            applyImmobilize(target, (int) Math.round(stunSec * 20));
            hit.add(target.getUniqueId());
        } else {
            // Если не попали в конкретную сущность — ударить ближайшую к точке
            LivingEntity nearest = findNearestEnemy(strikeLoc, player, 3.0, hit);
            if (nearest != null) {
                nearest.damage(dmg, player);
                applyImmobilize(nearest, (int) Math.round(stunSec * 20));
                hit.add(nearest.getUniqueId());
            }
        }

        // Цепная молния по соседним
        int chained = 0;
        Location chainOrigin = strikeLoc.clone().add(0, 1, 0);
        for (Entity e : strikeLoc.getWorld().getNearbyEntities(strikeLoc, chainRadius, chainRadius, chainRadius)) {
            if (chained >= maxChain) break;
            if (!(e instanceof LivingEntity le) || e.equals(player) || hit.contains(le.getUniqueId())) continue;
            hit.add(le.getUniqueId());
            drawLineParticles(chainOrigin, le.getLocation().add(0, 1, 0), Particle.ELECTRIC_SPARK, 12);
            le.damage(chainDmg, player);
            chained++;
        }
    }

    private void castThunderDash(Player player) {
        double cd = config.getDouble("relics.thunder.dash-cooldown", 25.0);
        if (!checkAndStartCd(player, "thunder_secondary", cd, "Громовой рывок")) return;

        double distance = config.getDouble("relics.thunder.dash-distance", 8.0);
        double damage = config.getDouble("relics.thunder.dash-damage", 35.0);
        double kb = config.getDouble("relics.thunder.dash-knockback", 1.2);

        Location start = player.getLocation().clone();
        Vector dir = start.getDirection().normalize();
        Location end = start.clone();

        Set<UUID> damaged = new HashSet<>();
        int steps = (int) Math.ceil(distance * 2);
        for (int i = 1; i <= steps; i++) {
            Location probe = start.clone().add(dir.clone().multiply(i * 0.5));
            if (probe.getBlock().getType().isSolid() || probe.clone().add(0, 1, 0).getBlock().getType().isSolid()) {
                break;
            }
            end = probe;
            probe.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, probe.clone().add(0, 1, 0), 8, 0.25, 0.35, 0.25, 0.08);

            for (Entity e : probe.getWorld().getNearbyEntities(probe, 1.8, 1.8, 1.8)) {
                if (!(e instanceof LivingEntity le) || e.equals(player) || damaged.contains(le.getUniqueId())) continue;
                damaged.add(le.getUniqueId());
                le.damage(damage, player);
                Vector push = dir.clone().multiply(kb).setY(0.4);
                le.setVelocity(push);
            }
        }

        end.setYaw(start.getYaw());
        end.setPitch(start.getPitch());
        player.teleport(end);
        player.getWorld().playSound(end, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.9f, 1.4f);
    }

    // ============================================================
    // 4. FROST
    // ============================================================
    private void castFrostPrison(Player player) {
        double cd = config.getDouble("relics.frost.prison-cooldown", 22.0);
        if (!checkAndStartCd(player, "frost_main", cd, "Ледяная тюрьма")) return;

        double range = config.getDouble("relics.frost.prison-range", 28.0);
        double dmg = config.getDouble("relics.frost.prison-damage", 65.0);
        int rootSec = config.getInt("relics.frost.prison-root-seconds", 2);

        LivingEntity target = getTargetEntity(player, range);
        Location loc = target != null ? target.getLocation() : getTargetLocation(player, range);

        drawLineParticles(player.getEyeLocation(), loc.clone().add(0, 1, 0), Particle.SNOWFLAKE, 24);
        loc.getWorld().playSound(loc, Sound.BLOCK_GLASS_BREAK, 1.2f, 0.7f);
        loc.getWorld().spawnParticle(Particle.SNOWFLAKE, loc.clone().add(0, 1, 0), 50, 1.0, 1.2, 1.0, 0.08);
        loc.getWorld().spawnParticle(Particle.BLOCK, loc.clone().add(0, 1, 0), 35, 0.8, 1.0, 0.8, Material.PACKED_ICE.createBlockData());

        if (target != null) {
            target.damage(dmg, player);
            target.setFreezeTicks(Math.max(target.getFreezeTicks(), rootSec * 40));
            applyImmobilize(target, rootSec * 20);
        } else {
            for (Entity e : loc.getWorld().getNearbyEntities(loc, 2.5, 2.5, 2.5)) {
                if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
                le.damage(dmg, player);
                le.setFreezeTicks(Math.max(le.getFreezeTicks(), rootSec * 40));
                applyImmobilize(le, rootSec * 20);
            }
        }
    }

    private void castFrostAbsoluteZero(Player player) {
        double cd = config.getDouble("relics.frost.zero-cooldown", 55.0);
        if (!checkAndStartCd(player, "frost_secondary", cd, "Абсолютный ноль")) return;

        double radius = config.getDouble("relics.frost.zero-radius", 6.0);
        int durSec = config.getInt("relics.frost.zero-duration-seconds", 5);
        int slowAmp = config.getInt("relics.frost.zero-slow-amplifier", 4);
        double finalDmg = config.getDouble("relics.frost.zero-final-damage", 45.0);

        Location center = player.getLocation().clone();
        center.getWorld().playSound(center, Sound.BLOCK_POWDER_SNOW_BREAK, 1.4f, 0.5f);

        int totalTicks = durSec * 20;
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                for (int i = 0; i < 16; i++) {
                    double a = (i * Math.PI * 2.0 / 16.0) + (tick * 0.08);
                    center.getWorld().spawnParticle(Particle.SNOWFLAKE,
                            center.clone().add(Math.cos(a) * radius, 0.4, Math.sin(a) * radius),
                            1, 0.1, 0.3, 0.1, 0.01);
                }

                for (Entity e : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                    if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
                    le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 25, slowAmp, false, true));
                    le.setFreezeTicks(Math.max(le.getFreezeTicks(), 60));
                }

                if (tick >= totalTicks) {
                    center.getWorld().playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.1f, 1.5f);
                    center.getWorld().playSound(center, Sound.BLOCK_GLASS_BREAK, 1.4f, 0.6f);
                    center.getWorld().spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 1, 0), 90, radius * 0.5, 1.0, radius * 0.5, 0.2);
                    for (Entity e : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                        if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
                        le.damage(finalDmg, player);
                    }
                    cancel();
                    return;
                }
                tick += 5;
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    // ============================================================
    // 5. CHRONOS
    // ============================================================
    private void castChronosTimeStop(Player player) {
        double cd = config.getDouble("relics.chronos.timestop-cooldown", 40.0);
        if (!checkAndStartCd(player, "chronos_main", cd, "Остановка времени")) return;

        double radius = config.getDouble("relics.chronos.timestop-radius", 5.0);
        int durSec = config.getInt("relics.chronos.timestop-duration-seconds", 2);
        double damage = config.getDouble("relics.chronos.timestop-damage", 30.0);

        Location center = player.getLocation().clone();
        center.getWorld().playSound(center, Sound.BLOCK_BELL_RESONATE, 1.2f, 0.6f);

        List<LivingEntity> frozen = new ArrayList<>();
        Map<UUID, Boolean> prevAi = new HashMap<>();

        for (Entity e : player.getNearbyEntities(radius, radius, radius)) {
            if (!(e instanceof LivingEntity le) || e.equals(player)) continue;
            frozen.add(le);
            if (le instanceof Mob mob) {
                prevAi.put(mob.getUniqueId(), mob.hasAI());
                mob.setAI(false);
            }
            applyImmobilize(le, durSec * 20);
        }

        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 215, 64), 1.3f);
        int totalTicks = durSec * 20;
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.PI * 2.0 / 16.0;
                    center.getWorld().spawnParticle(Particle.DUST,
                            center.clone().add(Math.cos(a) * radius, 1.0, Math.sin(a) * radius),
                            1, 0, 0, 0, gold);
                }

                if (tick >= totalTicks) {
                    center.getWorld().playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 0.7f);
                    for (LivingEntity le : frozen) {
                        if (le instanceof Mob mob && prevAi.containsKey(mob.getUniqueId())) {
                            mob.setAI(prevAi.get(mob.getUniqueId()));
                        }
                        if (le.isValid() && !le.isDead()) {
                            le.damage(damage, player);
                        }
                    }
                    cancel();
                    return;
                }
                tick += 4;
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }

    private void castChronosRewind(Player player) {
        double cd = config.getDouble("relics.chronos.rewind-cooldown", 60.0);
        if (!checkAndStartCd(player, "chronos_secondary", cd, "Возврат времени")) return;

        int delaySec = config.getInt("relics.chronos.rewind-delay-seconds", 5);
        Location savedLoc = player.getLocation().clone();
        double savedHp = player.getHealth();

        cancelRewind(player.getUniqueId());
        player.getWorld().playSound(savedLoc, Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 1.5f);
        player.sendActionBar(LEGACY.deserialize("§eТочка времени сохранена! §7Возврат через §f" + delaySec + "с"));

        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            activeRewinds.remove(player.getUniqueId());
            if (!player.isOnline() || player.isDead()) {
                return; // Не воскрешает после смерти
            }
            AttributeInstance maxAttr = player.getAttribute(Attribute.MAX_HEALTH);
            double maxHp = maxAttr != null ? maxAttr.getValue() : 20.0;

            player.teleport(savedLoc);
            player.setHealth(Math.max(1.0, Math.min(savedHp, maxHp)));
            player.getWorld().playSound(savedLoc, Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.3f);
            Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 220, 80), 1.4f);
            player.getWorld().spawnParticle(Particle.DUST, savedLoc.clone().add(0, 1, 0), 40, 0.6, 0.9, 0.6, gold);
            player.sendActionBar(LEGACY.deserialize("§eВремя обращено вспять!"));
        }, delaySec * 20L);

        activeRewinds.put(player.getUniqueId(), task);
    }

    // ============================================================
    // Helpers
    // ============================================================
    private void applyImmobilize(LivingEntity entity, int ticks) {
        entity.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, ticks, 10, false, true));
        entity.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, ticks, 128, false, false));
        entity.setVelocity(new Vector(0, 0, 0));

        new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                if (elapsed >= ticks || !entity.isValid() || entity.isDead()) {
                    cancel();
                    return;
                }
                entity.setVelocity(new Vector(0, Math.min(0, entity.getVelocity().getY()), 0));
                elapsed += 2;
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    private LivingEntity getTargetEntity(Player player, double range) {
        RayTraceResult res = player.getWorld().rayTraceEntities(
                player.getEyeLocation(),
                player.getEyeLocation().getDirection(),
                range,
                0.6,
                e -> e instanceof LivingEntity && !e.equals(player)
        );
        return (res != null && res.getHitEntity() instanceof LivingEntity le) ? le : null;
    }

    private Location getTargetLocation(Player player, double range) {
        RayTraceResult res = player.rayTraceBlocks(range);
        if (res != null && res.getHitPosition() != null) {
            return res.getHitPosition().toLocation(player.getWorld());
        }
        return player.getEyeLocation().add(player.getLocation().getDirection().normalize().multiply(range));
    }

    public LivingEntity findNearestEnemy(Location center, Player exclude, double radius, Set<UUID> skip) {
        return center.getWorld().getNearbyEntities(center, radius, radius, radius).stream()
                .filter(e -> e instanceof LivingEntity && !e.equals(exclude) && (skip == null || !skip.contains(e.getUniqueId())))
                .map(e -> (LivingEntity) e)
                .min(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(center)))
                .orElse(null);
    }

    public void drawLineParticles(Location from, Location to, Particle particle, int points) {
        Vector diff = to.toVector().subtract(from.toVector());
        for (int i = 0; i <= points; i++) {
            double t = (double) i / points;
            Location p = from.clone().add(diff.clone().multiply(t));
            from.getWorld().spawnParticle(particle, p, 1, 0, 0, 0, 0.01);
        }
    }
}
