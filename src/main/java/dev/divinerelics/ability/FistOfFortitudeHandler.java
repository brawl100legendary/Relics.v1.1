package dev.divinerelics.ability;

import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.manager.CooldownManager;
import dev.divinerelics.model.RelicType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.EntityEffect;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.Set;

public final class FistOfFortitudeHandler implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final Set<Integer> TOTEM_SLOTS = Set.of(2, 3, 4, 5);

    private final PluginConfig config;
    private final CooldownManager cooldowns;
    private final ItemFactory items;

    public FistOfFortitudeHandler(JavaPlugin plugin, PluginConfig config, CooldownManager cooldowns, ItemFactory items) {
        this.config = config;
        this.cooldowns = cooldowns;
        this.items = items;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        EquipmentSlot hand = event.getHand();
        if (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND) return;

        ItemStack used = hand == EquipmentSlot.HAND
                ? player.getInventory().getItemInMainHand()
                : player.getInventory().getItemInOffHand();

        if (items.identify(used).map(t -> t != RelicType.FIST_OF_FORTITUDE).orElse(true)) {
            return;
        }

        Action action = event.getAction();

        // ЛКМ при ведущей руке: отброс всех игроков + Регенерация II на 4с (КД 20с)
        if (hand == EquipmentSlot.HAND && (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK)) {
            triggerShockwave(player);
            return;
        }

        // Shift + ПКМ в любой руке: меню 4 тотемов
        if (player.isSneaking() && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
            event.setCancelled(true);
            openTotemMenu(player, hand, used);
        }
    }

    public void triggerShockwave(Player player) {
        if (config.isWorldDisabled(player.getWorld())) {
            player.sendActionBar(LEGACY.deserialize("§cСпособности отключены в этом мире."));
            return;
        }
        if (!cooldowns.tryAcquireAbilityLock(player.getUniqueId(), config.getAntiSimultaneousLockMs())) {
            return;
        }

        long rem = cooldowns.getRemainingMillis(player.getUniqueId(), "fist_shockwave");
        if (rem > 0) {
            player.sendActionBar(LEGACY.deserialize(String.format(
                    Locale.US, "§cУдар стойкости на КД: §e%.1fс", rem / 1000.0
            )));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
            return;
        }

        double cd = config.getDouble("fist-of-fortitude.lmb-cooldown", 20.0);
        double radius = config.getDouble("fist-of-fortitude.lmb-radius", 6.0);
        double kb = config.getDouble("fist-of-fortitude.lmb-knockback", 1.65);
        int regenSec = config.getInt("fist-of-fortitude.lmb-regen-seconds", 4);
        int regenAmp = config.getInt("fist-of-fortitude.lmb-regen-amplifier", 1);

        cooldowns.setCooldown(player.getUniqueId(), "fist_shockwave", cd);
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, regenSec * 20, regenAmp, false, true));

        for (Entity e : player.getNearbyEntities(radius, radius, radius)) {
            if (!(e instanceof Player other) || other.equals(player)) continue;
            Vector push = other.getLocation().toVector().subtract(player.getLocation().toVector());
            if (push.lengthSquared() < 0.01) push = new Vector(0, 0.5, 0);
            other.setVelocity(push.normalize().multiply(kb).setY(0.55));
        }

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 1.2f, 0.7f);
        player.getWorld().spawnParticle(Particle.EXPLOSION, player.getLocation().add(0, 1, 0), 8, 1.5, 0.5, 1.5, 0.05);
        player.sendActionBar(LEGACY.deserialize("§aКулак стойкости: §fотброс + Регенерация II!"));
    }

    public void openTotemMenu(Player player, EquipmentSlot hand, ItemStack fistItem) {
        int currentTotems = items.getFistTotemCount(fistItem);
        TotemMenuHolder holder = new TotemMenuHolder(hand);
        Inventory inv = Bukkit.createInventory(holder, 9, LEGACY.deserialize("§2Кулак стойкости — Тотемы (0-4)"));
        holder.setInventory(inv);

        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fm = filler.getItemMeta();
        if (fm != null) {
            fm.displayName(Component.text(" "));
            filler.setItemMeta(fm);
        }

        for (int i = 0; i < 9; i++) {
            if (!TOTEM_SLOTS.contains(i)) {
                inv.setItem(i, filler);
            }
        }

        int slotIdx = 2;
        for (int t = 0; t < currentTotems && slotIdx <= 5; t++) {
            inv.setItem(slotIdx++, new ItemStack(Material.TOTEM_OF_UNDYING, 1));
        }

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.2f);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof TotemMenuHolder)) return;
        int raw = event.getRawSlot();
        if (raw < 9) {
            if (!TOTEM_SLOTS.contains(raw)) {
                event.setCancelled(true);
                return;
            }
            ItemStack cursor = event.getCursor();
            if (cursor != null && !cursor.getType().isAir() && cursor.getType() != Material.TOTEM_OF_UNDYING) {
                event.setCancelled(true);
            }
        } else if (event.isShiftClick()) {
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && !clicked.getType().isAir() && clicked.getType() != Material.TOTEM_OF_UNDYING) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) {
        if (!(event.getInventory().getHolder() instanceof TotemMenuHolder)) return;
        for (int slot : event.getRawSlots()) {
            if (slot < 9 && !TOTEM_SLOTS.contains(slot)) {
                event.setCancelled(true);
                return;
            }
        }
        ItemStack oldCursor = event.getOldCursor();
        if (!oldCursor.getType().isAir() && oldCursor.getType() != Material.TOTEM_OF_UNDYING) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMenuClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof TotemMenuHolder holder)) return;
        if (!(event.getPlayer() instanceof Player player)) return;

        int totemCount = 0;
        for (int slot : TOTEM_SLOTS) {
            ItemStack stack = event.getInventory().getItem(slot);
            if (stack == null || stack.getType().isAir()) continue;
            if (stack.getType() == Material.TOTEM_OF_UNDYING) {
                totemCount += stack.getAmount();
            } else {
                player.getInventory().addItem(stack);
            }
        }

        // Если каким-то образом положили больше 4 — вернуть лишние
        int max = config.getInt("fist-of-fortitude.max-totems", 4);
        if (totemCount > max) {
            int extra = totemCount - max;
            totemCount = max;
            player.getInventory().addItem(new ItemStack(Material.TOTEM_OF_UNDYING, extra));
        }

        ItemStack fist = holder.hand == EquipmentSlot.HAND
                ? player.getInventory().getItemInMainHand()
                : player.getInventory().getItemInOffHand();

        if (items.identify(fist).map(t -> t == RelicType.FIST_OF_FORTITUDE).orElse(false)) {
            items.setFistTotemCount(fist, totemCount);
            if (holder.hand == EquipmentSlot.HAND) {
                player.getInventory().setItemInMainHand(fist);
            } else {
                player.getInventory().setItemInOffHand(fist);
            }
            player.sendActionBar(LEGACY.deserialize("§aКулак стойкости заряжен: §f" + totemCount + "/" + max + " тотемов"));
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.3f);
        } else if (totemCount > 0) {
            // Игрок убрал щит из руки во время меню — вернуть тотемы
            player.getInventory().addItem(new ItemStack(Material.TOTEM_OF_UNDYING, totemCount));
        }
    }

    /**
     * Срабатывание встроенного тотема при летальном уроне, оставляя щит в руке.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLethalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (config.isWorldDisabled(player.getWorld())) return;
        if (player.getHealth() - event.getFinalDamage() > 0.0) return;

        EquipmentSlot slot = findChargedFistSlot(player);
        if (slot == null) return;

        ItemStack fist = slot == EquipmentSlot.HAND
                ? player.getInventory().getItemInMainHand()
                : player.getInventory().getItemInOffHand();

        int current = items.getFistTotemCount(fist);
        if (current <= 0) return;

        event.setCancelled(true);
        items.setFistTotemCount(fist, current - 1);
        if (slot == EquipmentSlot.HAND) {
            player.getInventory().setItemInMainHand(fist);
        } else {
            player.getInventory().setItemInOffHand(fist);
        }

        player.setHealth(1.0);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 900, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 100, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0));

        player.playEffect(EntityEffect.TOTEM_RESURRECT);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 1.0f, 1.0f);
        player.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 45, 0.5, 0.8, 0.5, 0.35);
        player.sendActionBar(LEGACY.deserialize("§aКулак стойкости активировал тотем! §7Осталось: §f" + (current - 1) + "/4"));
    }

    private EquipmentSlot findChargedFistSlot(Player player) {
        ItemStack off = player.getInventory().getItemInOffHand();
        if (items.identify(off).map(t -> t == RelicType.FIST_OF_FORTITUDE).orElse(false)
                && items.getFistTotemCount(off) > 0) {
            return EquipmentSlot.OFF_HAND;
        }
        ItemStack main = player.getInventory().getItemInMainHand();
        if (items.identify(main).map(t -> t == RelicType.FIST_OF_FORTITUDE).orElse(false)
                && items.getFistTotemCount(main) > 0) {
            return EquipmentSlot.HAND;
        }
        return null;
    }

    private static final class TotemMenuHolder implements InventoryHolder {
        private final EquipmentSlot hand;
        private Inventory inventory;

        private TotemMenuHolder(EquipmentSlot hand) {
            this.hand = hand;
        }

        public void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
