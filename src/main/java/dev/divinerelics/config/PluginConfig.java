package dev.divinerelics.config;

import dev.divinerelics.model.RelicType;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class PluginConfig {

    private final JavaPlugin plugin;
    private FileConfiguration cfg;
    private Set<String> disabledWorlds = new HashSet<>();

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        this.cfg = plugin.getConfig();
        Set<String> worlds = new HashSet<>();
        for (String w : cfg.getStringList("disabled-worlds")) {
            worlds.add(w.toLowerCase(Locale.ROOT));
        }
        this.disabledWorlds = worlds;
    }

    public boolean isWorldDisabled(World world) {
        return world != null && disabledWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    public long getAntiSimultaneousLockMs() {
        return cfg.getLong("anti-simultaneous-lock-ms", 400L);
    }

    public Material getDivineJusticeMaterial() {
        String name = cfg.getString("divine-justice.material", "NETHERITE_SPEAR");
        Material mat = Material.matchMaterial(name);
        if (mat == null) {
            mat = Material.matchMaterial("NETHERITE_SPEAR");
        }
        return mat != null ? mat : Material.TRIDENT;
    }

    public int getCustomModelData(RelicType type) {
        return switch (type) {
            case DIVINE_JUSTICE -> cfg.getInt("divine-justice.custom-model-data", 1001);
            case PHOENIX -> cfg.getInt("relics.phoenix.custom-model-data", 2001);
            case ABYSS -> cfg.getInt("relics.abyss.custom-model-data", 2002);
            case THUNDER -> cfg.getInt("relics.thunder.custom-model-data", 2003);
            case FROST -> cfg.getInt("relics.frost.custom-model-data", 2004);
            case CHRONOS -> cfg.getInt("relics.chronos.custom-model-data", 2005);
            case FIST_OF_FORTITUDE -> cfg.getInt("fist-of-fortitude.base-custom-model-data", 3000);
            case MAGNETIC_TNT_MINECART -> cfg.getInt("tnt-minecarts.magnetic.custom-model-data", 4001);
            case CHAOS_TNT_MINECART -> cfg.getInt("tnt-minecarts.chaos.custom-model-data", 4002);
            case POISON_COBWEB -> cfg.getInt("poison-cobweb.custom-model-data", 5001);
        };
    }

    public int getDivineSharpnessLevel() {
        return Math.max(0, Math.min(10, cfg.getInt("divine-justice.sharpness-level", 10)));
    }

    public int getDivineLungeLevel() {
        return Math.max(0, cfg.getInt("divine-justice.lunge-level", 5));
    }

    public int getDivineMaxCharges() {
        return Math.max(1, cfg.getInt("divine-justice.max-charges", 5));
    }

    public int getDivineChargeCooldownSec() {
        return Math.max(1, cfg.getInt("divine-justice.charge-cooldown-seconds", 10));
    }

    public double getDivineBaseDashSpeed() {
        return cfg.getDouble("divine-justice.base-dash-speed", 1.35);
    }

    public double getDivineLungeSpeedPerLevel() {
        return cfg.getDouble("divine-justice.lunge-speed-per-level", 0.16);
    }

    public double getDivineFallBoostMultiplier() {
        return cfg.getDouble("divine-justice.fall-boost-multiplier", 0.65);
    }

    public double getDivineMaxDashSpeed() {
        return cfg.getDouble("divine-justice.max-dash-speed", 3.2);
    }

    public boolean isDivineNoHungerCost() {
        return cfg.getBoolean("divine-justice.no-hunger-cost", true);
    }

    public double getDouble(String path, double def) {
        return cfg.getDouble(path, def);
    }

    public int getInt(String path, int def) {
        return cfg.getInt(path, def);
    }
}
