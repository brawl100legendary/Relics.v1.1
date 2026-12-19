package dev.divinerelics;

import dev.divinerelics.ability.CustomTntMinecartHandler;
import dev.divinerelics.ability.DivineJusticeHandler;
import dev.divinerelics.ability.FistOfFortitudeHandler;
import dev.divinerelics.ability.PoisonCobwebManager;
import dev.divinerelics.ability.RelicAbilityManager;
import dev.divinerelics.command.AbilityCommand;
import dev.divinerelics.command.RelicsCommand;
import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.gui.RelicsMenuGui;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.listener.RelicListener;
import dev.divinerelics.manager.CooldownManager;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class DivineRelicsPlugin extends JavaPlugin {

    private PluginConfig pluginConfig;
    private CooldownManager cooldownManager;
    private ItemFactory itemFactory;
    private DivineJusticeHandler divineJusticeHandler;
    private RelicAbilityManager relicAbilityManager;
    private FistOfFortitudeHandler fistHandler;
    private CustomTntMinecartHandler tntMinecartHandler;
    private PoisonCobwebManager poisonCobwebManager;
    private RelicsMenuGui relicsMenuGui;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.pluginConfig = new PluginConfig(this);
        this.cooldownManager = new CooldownManager();
        this.itemFactory = new ItemFactory(this, pluginConfig);
        this.divineJusticeHandler = new DivineJusticeHandler(this, pluginConfig, cooldownManager, itemFactory);
        this.relicAbilityManager = new RelicAbilityManager(this, pluginConfig, cooldownManager, itemFactory);
        this.fistHandler = new FistOfFortitudeHandler(this, pluginConfig, cooldownManager, itemFactory);
        this.tntMinecartHandler = new CustomTntMinecartHandler(this, pluginConfig, itemFactory);
        this.poisonCobwebManager = new PoisonCobwebManager(this, pluginConfig, itemFactory);
        this.relicsMenuGui = new RelicsMenuGui(itemFactory, pluginConfig);

        getServer().getPluginManager().registerEvents(
                new RelicListener(this, pluginConfig, itemFactory, cooldownManager, divineJusticeHandler, relicAbilityManager),
                this
        );
        getServer().getPluginManager().registerEvents(fistHandler, this);
        getServer().getPluginManager().registerEvents(tntMinecartHandler, this);
        getServer().getPluginManager().registerEvents(poisonCobwebManager, this);
        getServer().getPluginManager().registerEvents(relicsMenuGui, this);

        PluginCommand relicsCmd = getCommand("relics");
        if (relicsCmd != null) {
            RelicsCommand executor = new RelicsCommand(this, itemFactory, cooldownManager, relicsMenuGui);
            relicsCmd.setExecutor(executor);
            relicsCmd.setTabCompleter(executor);
        }

        PluginCommand mainCmd = getCommand("main");
        if (mainCmd != null) {
            mainCmd.setExecutor(new AbilityCommand(itemFactory, divineJusticeHandler, relicAbilityManager, fistHandler, false));
        }

        PluginCommand secondaryCmd = getCommand("secondary");
        if (secondaryCmd != null) {
            secondaryCmd.setExecutor(new AbilityCommand(itemFactory, divineJusticeHandler, relicAbilityManager, fistHandler, true));
        }

        divineJusticeHandler.startHudTask();
        relicAbilityManager.startPassiveParticleTask();
        poisonCobwebManager.start();

        getLogger().info("DivineRelics v1.1.0 enabled.");
    }

    @Override
    public void onDisable() {
        if (divineJusticeHandler != null) divineJusticeHandler.shutdown();
        if (relicAbilityManager != null) relicAbilityManager.shutdown();
        if (poisonCobwebManager != null) poisonCobwebManager.shutdown();
    }

    public void reloadPluginConfig() {
        reloadConfig();
        pluginConfig.reload();
    }

    public PluginConfig getPluginConfig() {
        return pluginConfig;
    }

    public CooldownManager getCooldownManager() {
        return cooldownManager;
    }

    public ItemFactory getItemFactory() {
        return itemFactory;
    }
}
