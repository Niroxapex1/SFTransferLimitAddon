package me.Nirox.SFTransferLimit.listeners;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import com.xzavier0722.mc.plugin.slimefuncomplib.event.cargo.CargoInsertEvent;
import com.xzavier0722.mc.plugin.slimefuncomplib.event.cargo.CargoWithdrawEvent;

import io.github.thebusybiscuit.slimefun4.api.events.AncientAltarCraftEvent;
import io.github.thebusybiscuit.slimefun4.api.events.AsyncMachineOperationFinishEvent;
import io.github.thebusybiscuit.slimefun4.api.events.MultiBlockCraftEvent;
import io.github.thebusybiscuit.slimefun4.api.events.SlimefunBlockBreakEvent;
import io.github.thebusybiscuit.slimefun4.api.events.SlimefunItemSpawnEvent;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.core.attributes.HologramOwner;
import io.github.thebusybiscuit.slimefun4.implementation.Slimefun;
import io.github.thebusybiscuit.slimefun4.implementation.operations.CraftingOperation;
import me.Nirox.SFTransferLimit.config.ConfigManager;
import me.Nirox.SFTransferLimit.database.DatabaseManager;
import me.Nirox.SFTransferLimit.ownership.OwnershipManager;
import me.mrCookieSlime.Slimefun.api.BlockStorage;
import me.mrCookieSlime.Slimefun.api.inventory.BlockMenu;

public class EventListener implements Listener {

    private final JavaPlugin plugin;
    private final OwnershipManager ownership;
    private final ConfigManager config;
    private final Map<Location, UUID> machineOwners = new HashMap<>();

    private static final String BLOCK_ITEM_UUID_KEY = "sftransferlimit_item_uuid";
    private static final long[] SCAN_DELAYS = {1L, 3L, 7L, 15L, 30L};

    public EventListener(JavaPlugin plugin, DatabaseManager database, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
        this.ownership = new OwnershipManager(plugin, database);
    }

    public void cleanup() {
        machineOwners.clear();
    }

    // ---------- جاگذاری بلاک ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (!config.isAutoAssignOwnership() && !config.isPreventBreakingMachines()) return;

        Player player = event.getPlayer();
        ItemStack hand = event.getItemInHand();
        Block placed = event.getBlockPlaced();

        if (ownership.hasOwner(hand)) {
            UUID itemOwner = ownership.getOwner(hand);
            if (itemOwner != null && !itemOwner.equals(player.getUniqueId())) {
                event.setCancelled(true);
                player.sendMessage("§cاین بلاک متعلق به شما نیست.");
                return;
            }
        }

        SlimefunItem sfItem = BlockStorage.check(placed);
        if (sfItem != null) {
            machineOwners.put(placed.getLocation(), player.getUniqueId());
            if (config.isAutoAssignOwnership()) {
                String itemUuid = ownership.getItemUuid(hand);
                if (itemUuid != null) {
                    BlockStorage.addBlockInfo(placed.getLocation(), BLOCK_ITEM_UUID_KEY, itemUuid);
                }
            }
        }
    }

    // ---------- شکستن بلاک Slimefun ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSlimefunBlockBreak(SlimefunBlockBreakEvent event) {
        if (!config.isPreventBreakingMachines()) return;

        Block block = event.getBlockBroken();
        Location loc = block.getLocation();
        Player player = event.getPlayer();
        SlimefunItem sf = event.getSlimefunItem();

        UUID owner = machineOwners.get(loc);
        if (owner == null) {
            machineOwners.remove(loc);
            return;
        }

        if (!owner.equals(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§cشما مالک این بلاک نیستید.");
            return;
        }

        event.setCancelled(true);
        machineOwners.remove(loc);
        String storedUuid = config.isAutoAssignOwnership() ? BlockStorage.getLocationInfo(loc, BLOCK_ITEM_UUID_KEY) : null;
        Collection<ItemStack> drops = sf.getDrops();
        Location dropLoc = loc.clone().add(0.5, 0.5, 0.5);
        World world = loc.getWorld();

        new BukkitRunnable() {
            @Override
            public void run() {
                Slimefun.getHologramsService().removeHologram(loc);
                if (sf instanceof HologramOwner) {
                    ((HologramOwner) sf).removeHologram(block);
                }
                BlockStorage.clearBlockInfo(loc);
                block.setType(Material.AIR, false);
                for (ItemStack drop : drops) {
                    if (drop != null && SlimefunItem.getByItem(drop) != null) {
                        if (config.isAutoAssignOwnership()) {
                            ownership.setOwner(drop, owner, storedUuid);
                        }
                        world.dropItemNaturally(dropLoc, drop);
                    }
                }
            }
        }.runTask(plugin);
    }

    // ---------- رویدادهای تخصیص مالکیت ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMachineOperationFinish(AsyncMachineOperationFinishEvent event) {
        if (!config.isAutoAssignOwnership()) return;
        Location loc = event.getPosition().toLocation();
        if (!(event.getOperation() instanceof CraftingOperation op)) return;
        UUID owner = machineOwners.get(loc);
        if (owner == null) return;

        ItemStack[] results = op.getResults();
        new BukkitRunnable() {
            @Override
            public void run() {
                for (ItemStack result : results) {
                    if (result != null && SlimefunItem.getByItem(result) != null && !ownership.hasOwner(result)) {
                        ownership.setOwner(result, owner);
                    }
                }
            }
        }.runTask(plugin);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerCraft(CraftItemEvent event) {
        if (!config.isAutoAssignOwnership()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack result = event.getInventory().getResult();
        if (result != null && SlimefunItem.getByItem(result) != null) {
            ownership.setOwner(result, player.getUniqueId());
            event.getInventory().setResult(result);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMultiBlockCraft(MultiBlockCraftEvent event) {
        if (!config.isAutoAssignOwnership()) return;

        // حفاظت در برابر دزدی مواد اولیه
        if (config.isPreventIngredientTheft()) {
            Player player = event.getPlayer();
            ItemStack[] input = event.getInput();
            for (ItemStack ingredient : input) {
                if (ingredient != null && ownership.hasOwner(ingredient)) {
                    UUID ingredientOwner = ownership.getOwner(ingredient);
                    if (ingredientOwner != null && !ingredientOwner.equals(player.getUniqueId())) {
                        event.setCancelled(true);
                        player.sendMessage("§cشما نمی‌توانید از آیتم‌های متعلق به دیگران استفاده کنید.");
                        return;
                    }
                }
            }
        }

        Player player = event.getPlayer();
        ItemStack output = event.getOutput();
        if (output != null && SlimefunItem.getByItem(output) != null) {
            ownership.setOwner(output, player.getUniqueId());
            event.setOutput(output);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAncientAltarCraft(AncientAltarCraftEvent event) {
        if (!config.isAutoAssignOwnership()) return;

        // حفاظت در برابر دزدی مواد اولیه
        if (config.isPreventIngredientTheft()) {
            Player player = event.getPlayer();
            ItemStack item = event.getItem();
            if (item != null && ownership.hasOwner(item)) {
                UUID itemOwner = ownership.getOwner(item);
                if (itemOwner != null && !itemOwner.equals(player.getUniqueId())) {
                    event.setCancelled(true);
                    player.sendMessage("§cشما نمی‌توانید از آیتم‌های متعلق به دیگران استفاده کنید.");
                    return;
                }
            }
        }

        ItemStack item = event.getItem();
        if (item != null && SlimefunItem.getByItem(item) != null) {
            ownership.setOwner(item, event.getPlayer().getUniqueId());
            event.setItem(item);
        }
    }

    // ---------- اسکن مالکیت برای مولتی‌بلاک‌های بدون رویداد (Ore Washer و ...) ----------
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (!config.isAutoAssignOwnership()) return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;

        Player player = event.getPlayer();
        UUID owner;
        SlimefunItem sfItem = BlockStorage.check(clicked);
        if (sfItem != null) {
            UUID machineOwner = machineOwners.get(clicked.getLocation());
            owner = machineOwner != null ? machineOwner : player.getUniqueId();
        } else {
            owner = player.getUniqueId();
        }

        final UUID finalOwner = owner;
        final Location loc = clicked.getLocation();

        for (long delay : SCAN_DELAYS) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    scanAndAssign(player, finalOwner, loc);
                }
            }.runTaskLater(plugin, delay);
        }
    }

    private void scanAndAssign(Player player, UUID owner, Location loc) {
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && SlimefunItem.getByItem(stack) != null && !ownership.hasOwner(stack)) {
                ownership.setOwner(stack, owner);
            }
        }
        ItemStack offhand = player.getInventory().getItemInOffHand();
        if (offhand != null && SlimefunItem.getByItem(offhand) != null && !ownership.hasOwner(offhand)) {
            ownership.setOwner(offhand, owner);
        }
        World world = player.getWorld();
        for (Entity entity : world.getNearbyEntities(loc, 2, 2, 2)) {
            if (entity instanceof Item itemEntity) {
                ItemStack stack = itemEntity.getItemStack();
                if (SlimefunItem.getByItem(stack) != null && !ownership.hasOwner(stack)) {
                    ownership.setOwner(stack, owner);
                    itemEntity.setItemStack(stack);
                }
            }
        }
    }

    // ---------- SlimefunItemSpawnEvent (پشتیبان) ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSlimefunItemSpawn(SlimefunItemSpawnEvent event) {
        if (!config.isAutoAssignOwnership()) return;
        ItemStack item = event.getItemStack();
        if (item == null || SlimefunItem.getByItem(item) == null || ownership.hasOwner(item)) return;

        UUID owner = event.getPlayer().map(Player::getUniqueId).orElse(null);
        if (owner == null) {
            Location loc = event.getLocation();
            owner = machineOwners.get(loc);
            if (owner == null) {
                Block block = loc.getBlock();
                if (BlockStorage.check(block) != null) {
                    owner = machineOwners.get(block.getLocation());
                }
            }
        }
        if (owner != null) {
            ownership.setOwner(item, owner);
            event.setItemStack(item);
        }
    }

    // ---------- مسدودسازی کلیک و درگ ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!config.isPreventItemTransfer()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        Inventory clicked = event.getClickedInventory();
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();

        if (cursor != null && ownership.hasOwner(cursor)) {
            UUID owner = ownership.getOwner(cursor);
            if (owner != null && !owner.equals(player.getUniqueId())) {
                event.setCancelled(true);
                player.sendMessage("§cاین آیتم متعلق به شما نیست.");
                return;
            }
        }

        if (event.isShiftClick() || event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            if (current != null && ownership.hasOwner(current)) {
                UUID owner = ownership.getOwner(current);
                Inventory dest = event.getView().getTopInventory();
                if (!(dest instanceof PlayerInventory) || !owner.equals(player.getUniqueId())) {
                    event.setCancelled(true);
                    player.sendMessage("§cشما نمی‌توانید این آیتم را اینجا جابجا کنید.");
                    return;
                }
            }
        }

        // حفاظت در برابر جاگذاری آیتم‌های مالک‌دار در ماشین‌های دیگران
        if (config.isPreventIngredientTheft()) {
            if (clicked != null && !(clicked instanceof PlayerInventory) && current != null && ownership.hasOwner(current)) {
                Location blockLoc = null;
                if (clicked.getHolder() instanceof BlockMenu menu) {
                    blockLoc = menu.getLocation();
                } else if (clicked.getHolder() instanceof org.bukkit.block.Container container) {
                    blockLoc = container.getBlock().getLocation();
                }
                if (blockLoc != null) {
                    UUID blockOwner = machineOwners.get(blockLoc);
                    if (blockOwner != null) {
                        UUID itemOwner = ownership.getOwner(current);
                        if (itemOwner != null && !itemOwner.equals(blockOwner)) {
                            event.setCancelled(true);
                            player.sendMessage("§cشما نمی‌توانید آیتم متعلق به دیگری را در این ماشین قرار دهید.");
                            return;
                        }
                    }
                }
            }
        }

        if (clicked != null && !(clicked instanceof PlayerInventory) && current != null && ownership.hasOwner(current)) {
            UUID owner = ownership.getOwner(current);
            if (owner != null && !owner.equals(player.getUniqueId())) {
                event.setCancelled(true);
                player.sendMessage("§cاین آیتم مال شما نیست.");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!config.isPreventItemTransfer()) return;

        Player player = (Player) event.getWhoClicked();
        for (var entry : event.getNewItems().entrySet()) {
            ItemStack item = entry.getValue();
            if (ownership.hasOwner(item)) {
                Inventory destInv = event.getView().getInventory(entry.getKey());
                if (destInv != null && !(destInv instanceof PlayerInventory)) {
                    event.setCancelled(true);
                    player.sendMessage("§cنمی‌توانید آیتم Slimefun را در اینجا قرار دهید.");
                    return;
                }
            }
        }
    }

    // ---------- هاپر، دراپر، دیسپنسر ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHopperMove(InventoryMoveItemEvent event) {
        if (!config.isPreventHopperTransfer()) return;
        if (ownership.hasOwner(event.getItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (!config.isPreventDispenserTransfer()) return;
        if (ownership.hasOwner(event.getItem())) {
            event.setCancelled(true);
        }
    }

    // ---------- برداشتن از زمین ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!config.isPreventItemPickup()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack item = event.getItem().getItemStack();
        if (ownership.hasOwner(item)) {
            UUID owner = ownership.getOwner(item);
            if (owner != null && !owner.equals(player.getUniqueId())) {
                event.setCancelled(true);
            }
        }
    }

    // ---------- قاب آیتم و استند آرمور ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityInteract(PlayerInteractEntityEvent event) {
        if (!config.isPreventFrameStand()) return;
        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItem(event.getHand());
        if (event.getRightClicked() instanceof ItemFrame) {
            if (hand != null && ownership.hasOwner(hand)) {
                event.setCancelled(true);
                player.sendMessage("§cنمی‌توانید آیتم اختصاصی را در قاب آیتم بگذارید.");
            }
        } else if (event.getRightClicked() instanceof ArmorStand) {
            if (hand != null && ownership.hasOwner(hand)) {
                event.setCancelled(true);
                player.sendMessage("§cنمی‌توانید آیتم اختصاصی را روی استند آرمور قرار دهید.");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!config.isPreventFrameStand()) return;
        if (event.getDamager() instanceof Player player) {
            if (event.getEntity() instanceof ItemFrame frame) {
                ItemStack item = frame.getItem();
                if (ownership.hasOwner(item)) {
                    UUID owner = ownership.getOwner(item);
                    if (owner != null && !owner.equals(player.getUniqueId())) {
                        event.setCancelled(true);
                        player.sendMessage("§cاین آیتم متعلق به شما نیست.");
                    }
                }
            } else if (event.getEntity() instanceof ArmorStand stand) {
                for (ItemStack equipment : stand.getEquipment().getArmorContents()) {
                    if (equipment != null && ownership.hasOwner(equipment)) {
                        UUID owner = ownership.getOwner(equipment);
                        if (owner != null && !owner.equals(player.getUniqueId())) {
                            event.setCancelled(true);
                            player.sendMessage("§cنمی‌توانید استند آرمور حاوی آیتم دیگران را بشکنید.");
                            return;
                        }
                    }
                }
            }
        }
    }

    // ---------- کارگو ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCargoWithdraw(CargoWithdrawEvent event) {
        if (!config.isPreventCargoWithdraw()) return;

        Block node = event.getNode();
        UUID nodeOwner = machineOwners.get(node.getLocation());
        if (nodeOwner == null) return;

        Inventory source = event.getInv();
        for (ItemStack item : source.getContents()) {
            if (item != null && ownership.hasOwner(item)) {
                UUID itemOwner = ownership.getOwner(item);
                if (itemOwner != null && !itemOwner.equals(nodeOwner)) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCargoInsert(CargoInsertEvent event) {
        if (!config.isPreventCargoInsert()) return;

        Block node = event.getNode();
        UUID nodeOwner = machineOwners.get(node.getLocation());
        if (nodeOwner == null) return;

        Block target = event.getTarget();
        UUID targetOwner = machineOwners.get(target.getLocation());
        if (targetOwner != null && !nodeOwner.equals(targetOwner)) {
            event.setCancelled(true);
            return;
        }

        UUID claimOwner = getGriefPreventionOwner(target.getLocation());
        if (claimOwner != null && !nodeOwner.equals(claimOwner)) {
            event.setCancelled(true);
        }
    }

    private UUID getGriefPreventionOwner(Location loc) {
        Plugin gp = Bukkit.getPluginManager().getPlugin("GriefPrevention");
        if (gp == null) return null;
        try {
            Object dataStore = gp.getClass().getMethod("getDataStore").invoke(gp);
            Object claim = dataStore.getClass().getMethod("getClaimAt", Location.class, boolean.class, Object.class)
                    .invoke(dataStore, loc, false, null);
            if (claim != null) {
                Object ownerId = claim.getClass().getMethod("getOwnerID").invoke(claim);
                if (ownerId instanceof UUID) return (UUID) ownerId;
            }
        } catch (Exception ignored) {}
        return null;
    }
}