package dev.divinerelics.ability;

import dev.divinerelics.config.PluginConfig;
import dev.divinerelics.item.ItemFactory;
import dev.divinerelics.model.RelicType;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class PoisonCobwebManager implements Listener {

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final ItemFactory items;
    private final NamespacedKey chunkWebsKey;
    private final NamespacedKey recipeKey;
    private final Set<UUID> poisonedByWeb = ConcurrentHashMap.newKeySet();
    private BukkitTask checkTask;

    public PoisonCobwebManager(JavaPlugin plugin, PluginConfig config, ItemFactory items) {
        this.plugin = plugin;
        this.config = config;
        this.items = items;
        this.chunkWebsKey = new NamespacedKey(plugin, "poison_webs_coords");
        this.recipeKey = new NamespacedKey(plugin, "poison_cobweb_recipe");
    }

    public void start() {
        registerRecipe();
        this.checkTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickPlayers, 5L, 5L);
    }

    public void shutdown() {
        if (checkTask != null) {
            checkTask.cancel();
            checkTask = null;
        }
        poisonedByWeb.clear();
    }

    private void registerRecipe() {
        Bukkit.removeRecipe(recipeKey);
        int amount = Math.max(1, config.getInt("poison-cobweb.craft-result-amount", 2));
        ShapelessRecipe recipe = new ShapelessRecipe(recipeKey, items.createItem(RelicType.POISON_COBWEB, amount));
        recipe.addIngredient(1, Material.SPIDER_EYE);
        recipe.addIngredient(2, Material.COBWEB);
        Bukkit.addRecipe(recipe);
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        CraftingInventory inv = event.getInventory();
        ItemStack result = inv.getResult();
        if (items.identify(result).map(t -> t != RelicType.POISON_COBWEB).orElse(true)) {
            return;
        }
        // Не позволяем использовать уже ядовитые паутины вместо обычных
        for (ItemStack matrixItem : inv.getMatrix()) {
            if (items.identify(matrixItem).map(t -> t == RelicType.POISON_COBWEB).orElse(false)) {
                inv.setResult(null);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (items.identify(event.getItemInHand()).map(t -> t == RelicType.POISON_COBWEB).orElse(false)) {
            markPoisonWeb(event.getBlockPlaced());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (!isPoisonWeb(block)) return;

        unmarkPoisonWeb(block);
        event.setDropItems(false);
        if (event.getPlayer().getGameMode() != org.bukkit.GameMode.CREATIVE) {
            block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                    items.createItem(RelicType.POISON_COBWEB, 1));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWaterWash(BlockFromToEvent event) {
        Block to = event.getToBlock();
        if (!isPoisonWeb(to)) return;
        unmarkPoisonWeb(to);
        event.setCancelled(true);
        to.setType(Material.AIR);
        to.getWorld().dropItemNaturally(to.getLocation().add(0.5, 0.5, 0.5),
                items.createItem(RelicType.POISON_COBWEB, 1));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        Iterator<Block> it = event.blockList().iterator();
        while (it.hasNext()) {
            Block b = it.next();
            if (isPoisonWeb(b)) {
                unmarkPoisonWeb(b);
                it.remove();
                b.setType(Material.AIR);
                b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5),
                        items.createItem(RelicType.POISON_COBWEB, 1));
            }
        }
    }

    private void tickPlayers() {
        int poisonAmp = config.getInt("poison-cobweb.poison-amplifier", 2);
        for (Player p : Bukkit.getOnlinePlayers()) {
            Location loc = p.getLocation();
            boolean inside = isPoisonWeb(loc.getBlock()) || isPoisonWeb(loc.clone().add(0, 1, 0).getBlock());
            if (inside) {
                poisonedByWeb.add(p.getUniqueId());
                p.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 40, poisonAmp, true, true));
                p.getWorld().spawnParticle(Particle.ITEM_SLIME, loc.clone().add(0, 0.8, 0), 3, 0.3, 0.3, 0.3, 0.02);
            } else if (poisonedByWeb.remove(p.getUniqueId())) {
                p.removePotionEffect(PotionEffectType.POISON);
            }
        }
    }

    // --- Chunk PDC Storage ---
    private String keyOf(Block block) {
        return block.getX() + "," + block.getY() + "," + block.getZ();
    }

    private Set<String> readChunkSet(Chunk chunk) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        String raw = pdc.get(chunkWebsKey, PersistentDataType.STRING);
        if (raw == null || raw.isEmpty()) return new HashSet<>();
        return Arrays.stream(raw.split(";"))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(HashSet::new));
    }

    private void writeChunkSet(Chunk chunk, Set<String> set) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        if (set.isEmpty()) {
            pdc.remove(chunkWebsKey);
        } else {
            pdc.set(chunkWebsKey, PersistentDataType.STRING, String.join(";", set));
        }
    }

    public void markPoisonWeb(Block block) {
        Set<String> set = readChunkSet(block.getChunk());
        set.add(keyOf(block));
        writeChunkSet(block.getChunk(), set);
    }

    public void unmarkPoisonWeb(Block block) {
        Set<String> set = readChunkSet(block.getChunk());
        if (set.remove(keyOf(block))) {
            writeChunkSet(block.getChunk(), set);
        }
    }

    public boolean isPoisonWeb(Block block) {
        if (block.getType() != Material.COBWEB) return false;
        return readChunkSet(block.getChunk()).contains(keyOf(block));
    }
}
