package dev.divinerelics.item;

import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.model.RelicType;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ItemFactory {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final NamespacedKey relicKey;
    private final NamespacedKey fistTotemsKey;

    public ItemFactory(JavaPlugin plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
        this.relicKey = new NamespacedKey(plugin, "relic_id");
        this.fistTotemsKey = new NamespacedKey(plugin, "fist_totems");
    }

    public ItemStack createItem(RelicType type) {
        return createItem(type, 1);
    }

    @SuppressWarnings("deprecation")
    public ItemStack createItem(RelicType type, int amount) {
        Material mat = switch (type) {
            case DIVINE_JUSTICE -> config.getDivineJusticeMaterial();
            case FIST_OF_FORTITUDE -> Material.SHIELD;
            case MAGNETIC_TNT_MINECART, CHAOS_TNT_MINECART -> Material.TNT_MINECART;
            case POISON_COBWEB -> Material.COBWEB;
            default -> Material.BOOK;
        };

        ItemStack item = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.displayName(LEGACY.deserialize(type.getDisplayName()));
        List<Component> lore = type.getLore().stream()
        .map(s -> (Component) LEGACY.deserialize(s))
        .toList();
        meta.lore(lore);
        meta.setCustomModelData(config.getCustomModelData(type));
        meta.getPersistentDataContainer().set(relicKey, PersistentDataType.STRING, type.getId());

        switch (type) {
            case DIVINE_JUSTICE -> {
                meta.setUnbreakable(true);
                int sharp = config.getDivineSharpnessLevel();
                if (sharp > 0) meta.addEnchant(Enchantment.SHARPNESS, sharp, true);
                int lungeLvl = config.getDivineLungeLevel();
                if (lungeLvl > 0) {
                    Enchantment lunge = resolveEnchantment("lunge");
                    if (lunge != null) meta.addEnchant(lunge, lungeLvl, true);
                }
                meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
            }
            case FIST_OF_FORTITUDE -> {
                meta.setUnbreakable(true);
                meta.getPersistentDataContainer().set(fistTotemsKey, PersistentDataType.INTEGER, 0);
                double hp = config.getDouble("fist-of-fortitude.bonus-health", 4.0);
                double armor = config.getDouble("fist-of-fortitude.bonus-armor", 3.0);
                double tough = config.getDouble("fist-of-fortitude.bonus-armor-toughness", 2.0);
                meta.addAttributeModifier(Attribute.MAX_HEALTH, new AttributeModifier(
                        new NamespacedKey(plugin, "fist_hp"), hp, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.HAND
                ));
                meta.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                        new NamespacedKey(plugin, "fist_armor"), armor, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.HAND
                ));
                meta.addAttributeModifier(Attribute.ARMOR_TOUGHNESS, new AttributeModifier(
                        new NamespacedKey(plugin, "fist_toughness"), tough, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.HAND
                ));
                meta.addItemFlags(ItemFlag.HIDE_UNBREAKABLE);
            }
            case MAGNETIC_TNT_MINECART, CHAOS_TNT_MINECART, POISON_COBWEB -> {
                meta.setEnchantmentGlintOverride(true);
            }
            default -> {
                // 5 Book Relics
                meta.setUnbreakable(true);
                meta.setEnchantmentGlintOverride(true);
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
            }
        }

        item.setItemMeta(meta);
        return item;
    }

    public int getFistTotemCount(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        Integer v = item.getItemMeta().getPersistentDataContainer().get(fistTotemsKey, PersistentDataType.INTEGER);
        return v == null ? 0 : Math.max(0, Math.min(4, v));
    }

    @SuppressWarnings("deprecation")
    public void setFistTotemCount(ItemStack item, int count) {
        if (item == null || !item.hasItemMeta()) return;
        int clamped = Math.max(0, Math.min(4, count));
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(fistTotemsKey, PersistentDataType.INTEGER, clamped);
        int baseCmd = config.getCustomModelData(RelicType.FIST_OF_FORTITUDE);
        meta.setCustomModelData(baseCmd + clamped);

        List<String> updated = new ArrayList<>();
        for (String line : RelicType.FIST_OF_FORTITUDE.getLore()) {
            if (line.startsWith("§aТотемы:")) {
                updated.add("§aТотемы: §f" + clamped + "/4 §7(активируются автоматически при смерти)");
            } else {
                updated.add(line);
            }
        }
        meta.lore(updated.stream().map(LEGACY::deserialize).toList());
        item.setItemMeta(meta);
    }

    public Optional<RelicType> identify(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return Optional.empty();
        }
        String id = item.getItemMeta().getPersistentDataContainer().get(relicKey, PersistentDataType.STRING);
        return RelicType.fromId(id);
    }

    public Optional<RelicType> getHeldRelic(Player player) {
        Optional<RelicType> main = identify(player.getInventory().getItemInMainHand());
        if (main.isPresent()) return main;
        return identify(player.getInventory().getItemInOffHand());
    }

    public boolean isHolding(Player player, RelicType type) {
        return identify(player.getInventory().getItemInMainHand()).map(t -> t == type).orElse(false)
                || identify(player.getInventory().getItemInOffHand()).map(t -> t == type).orElse(false);
    }

    public NamespacedKey getRelicKey() {
        return relicKey;
    }

    private Enchantment resolveEnchantment(String minecraftKey) {
        try {
            return RegistryAccess.registryAccess()
                    .getRegistry(RegistryKey.ENCHANTMENT)
                    .get(NamespacedKey.minecraft(minecraftKey));
        } catch (Throwable ignored) {
            return null;
        }
    }
}
