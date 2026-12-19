package dev.divinerelics.ability;

import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.manager.CooldownManager;
import dev.divinerelics.model.RelicType;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Locale;

public final class DivineJusticeHandler {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final CooldownManager cooldowns;
    private final ItemFactory items;
    private BukkitTask hudTask;

    public DivineJusticeHandler(JavaPlugin plugin, PluginConfig config, CooldownManager cooldowns, ItemFactory items) {
        this.plugin = plugin;
        this.config = config;
        this.cooldowns = cooldowns;
        this.items = items;
    }

    public void startHudTask() {
        this.hudTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            int max = config.getDivineMaxCharges();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (items.isHolding(player, RelicType.DIVINE_JUSTICE)) {
                    sendChargeActionBar(player, max);
                }
            }
        }, 5L, 5L);
    }

    public void shutdown() {
        if (hudTask != null) {
            hudTask.cancel();
            hudTask = null;
        }
    }

    public void triggerDash(Player player) {
        if (config.isWorldDisabled(player.getWorld())) {
            player.sendActionBar(LEGACY.deserialize("§cСпособности отключены в этом мире."));
            return;
        }
        if (!cooldowns.tryAcquireAbilityLock(player.getUniqueId(), config.getAntiSimultaneousLockMs())) {
            return;
        }

        int maxCharges = config.getDivineMaxCharges();
        int cdSec = config.getDivineChargeCooldownSec();

        if (!cooldowns.consumeCharge(player.getUniqueId(), maxCharges, cdSec)) {
            long nextMs = cooldowns.getNextChargeReadyMillis(player.getUniqueId());
            player.sendActionBar(LEGACY.deserialize(String.format(
                    Locale.US, "§cНет зарядов Divine Justice! §7Следующий через §e%.1fс", nextMs / 1000.0
            )));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.7f);
            return;
        }

        double base = config.getDivineBaseDashSpeed()
                + (config.getDivineLungeLevel() * config.getDivineLungeSpeedPerLevel());

        double fallBonus = 0.0;
        Vector currentVel = player.getVelocity();
        if (!player.isOnGround() && (currentVel.getY() < -0.08 || player.getFallDistance() > 0.5f)) {
            double fallSpeed = Math.abs(Math.min(0.0, currentVel.getY()));
            double distFactor = Math.min(2.0, player.getFallDistance() * 0.12);
            fallBonus = (fallSpeed + distFactor) * config.getDivineFallBoostMultiplier();
        }

        double totalSpeed = Math.min(config.getDivineMaxDashSpeed(), base + fallBonus);
        Vector direction = player.getLocation().getDirection().normalize();
        player.setVelocity(direction.multiply(totalSpeed));
        player.setFallDistance(0f);

        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, 0.85f, 1.35f);
        player.getWorld().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 18, 0.3, 0.3, 0.3, 0.12);
        player.getWorld().spawnParticle(Particle.CRIT, player.getLocation().add(0, 1, 0), 12, 0.25, 0.25, 0.25, 0.15);

        sendChargeActionBar(player, maxCharges);
    }

    private void sendChargeActionBar(Player player, int maxCharges) {
        int avail = cooldowns.getAvailableCharges(player.getUniqueId(), maxCharges);
        long nextMs = cooldowns.getNextChargeReadyMillis(player.getUniqueId());

        StringBuilder pips = new StringBuilder();
        for (int i = 0; i < maxCharges; i++) {
            pips.append(i < avail ? "§e✦" : "§8✧");
        }
        String cdText = nextMs > 0
                ? String.format(Locale.US, "§7КД: §f%.1fс", nextMs / 1000.0)
                : "§aГотово";
        player.sendActionBar(LEGACY.deserialize("§6Divine Justice §8| " + pips + " §7(" + avail + "/" + maxCharges + ") §8| " + cdText));
    }
}
