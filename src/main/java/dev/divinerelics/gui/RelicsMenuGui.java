package dev.divinerelics.gui;

import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.model.RelicType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class RelicsMenuGui implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final ItemFactory items;
    private final PluginConfig config;

    public RelicsMenuGui(ItemFactory items, PluginConfig config) {
        this.items = items;
        this.config = config;
    }

    public void open(Player player) {
        MenuHolder holder = new MenuHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, LEGACY.deserialize("§6§lDivineRelics — Каталог"));
        holder.setInventory(inv);

        ItemStack glass = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta gm = glass.getItemMeta();
        if (gm != null) {
            gm.displayName(Component.text(" "));
            glass.setItemMeta(gm);
        }
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, glass);
        }

        int[] slots = {10, 11, 12, 13, 14, 15, 16, 20, 22, 24};
        RelicType[] all = RelicType.values();
        boolean isAdmin = player.hasPermission("relics.admin");

        for (int i = 0; i < all.length && i < slots.length; i++) {
            RelicType type = all[i];
            ItemStack preview = items.createItem(type, 1);
            ItemMeta meta = preview.getItemMeta();
            if (meta != null) {
                List<Component> lore = new ArrayList<>(meta.lore() != null ? meta.lore() : List.of());
                lore.add(Component.empty());
                lore.add(LEGACY.deserialize("§8ID: §7" + type.getId() + " §8| CMD: §7" + config.getCustomModelData(type)));
                if (isAdmin) {
                    lore.add(LEGACY.deserialize("§a▶ ЛКМ: взять 1 шт. §7| §eПКМ: взять 16 шт."));
                } else {
                    lore.add(LEGACY.deserialize("§7Режим просмотра описания"));
                }
                meta.lore(lore);
                preview.setItemMeta(meta);
            }
            inv.setItem(slots[i], preview);
        }

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.2f);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof MenuHolder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack clicked = event.getCurrentItem();
        Optional<RelicType> typeOpt = items.identify(clicked);
        if (typeOpt.isEmpty()) return;

        if (!player.hasPermission("relics.admin")) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.0f);
            return;
        }

        RelicType type = typeOpt.get();
        int amount = event.isRightClick() && isStackableConsumable(type) ? 16 : 1;
        player.getInventory().addItem(items.createItem(type, amount));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.2f);
        player.sendMessage("§a[Relics] Выдано: §f" + type.getDisplayName() + (amount > 1 ? " §7x" + amount : ""));
    }

    private boolean isStackableConsumable(RelicType type) {
        return type == RelicType.POISON_COBWEB
                || type == RelicType.MAGNETIC_TNT_MINECART
                || type == RelicType.CHAOS_TNT_MINECART;
    }

    private static final class MenuHolder implements InventoryHolder {
        private Inventory inventory;

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
