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
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import com.xzavier0722.mc.plugin.slimefuncomplib.event.cargo.CargoInsertEvent;
import com.xzavier0722.mc.plugin.slimefuncomplib.event.cargo.CargoWithdrawEvent;

import io.github.thebusybiscuit.slimefun4.api.events.AsyncMachineOperationFinishEvent;
import io.github.thebusybiscuit.slimefun4.api.events.MultiBlockCraftEvent;
import io.github.thebusybiscuit.slimefun4.api.events.SlimefunBlockBreakEvent;
import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import io.github.thebusybiscuit.slimefun4.implementation.operations.CraftingOperation;
import me.Nirox.SFTransferLimit.database.DatabaseManager;
import me.Nirox.SFTransferLimit.ownership.OwnershipManager;
import me.mrCookieSlime.Slimefun.api.BlockStorage;

public class EventListener implements Listener {

    private final JavaPlugin plugin;
    private final OwnershipManager ownership;
    private final DatabaseManager database;
    private final Map<Location, UUID> machineOwners = new HashMap<>();

    private static final String BLOCK_ITEM_UUID_KEY = "sftransferlimit_item_uuid";

    public EventListener(JavaPlugin plugin, DatabaseManager database) {
        this.plugin = plugin;
        this.database = database;
        this.ownership = new OwnershipManager(plugin, database);
    }

    public void cleanup() {
        machineOwners.clear();
    }

    // ---------- جاگذاری بلاک ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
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
            String itemUuid = ownership.getItemUuid(hand);
            if (itemUuid != null) {
                BlockStorage.addBlockInfo(placed.getLocation(), BLOCK_ITEM_UUID_KEY, itemUuid);
            }
        }
    }

    // ---------- شکستن بلاک Slimefun (کنترل کامل) ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSlimefunBlockBreak(SlimefunBlockBreakEvent event) {
        Block block = event.getBlockBroken();
        Location loc = block.getLocation();
        Player player = event.getPlayer();
        SlimefunItem sf = event.getSlimefunItem();

        UUID owner = machineOwners.get(loc);
        if (owner == null) {
            // مالکی ثبت نشده (بلاک قدیمی) – اجازه شکستن عادی Slimefun
            machineOwners.remove(loc);
            return;
        }

        if (!owner.equals(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§cشما مالک این بلاک نیستید.");
            return;
        }

        // کنسل کردن رویداد تا Slimefun خودش چیزی دراپ نکند
        event.setCancelled(true);

        // حذف مالک از حافظه
        machineOwners.remove(loc);

        // خواندن UUID اصلی آیتم (در صورت وجود)
        String storedUuid = BlockStorage.getLocationInfo(loc, BLOCK_ITEM_UUID_KEY);

        // گرفتن لیست دراپ‌های Slimefun
        Collection<ItemStack> drops = sf.getDrops();
        Location dropLoc = loc.clone().add(0.5, 0.5, 0.5);
        World world = loc.getWorld();

        // حذف بلاک و اسپاون آیتم‌ها با مالکیت در تیک بعدی
        new BukkitRunnable() {
            @Override
            public void run() {
                // حذف بلاک فیزیکی
                block.setType(Material.AIR, false);

                // پاکسازی کامل BlockStorage برای جلوگیری از دراپ اضافی هنگام جاگذاری مجدد
                BlockStorage.clearBlockInfo(loc);

                // اسپاون آیتم‌ها با مالکیت
                for (ItemStack drop : drops) {
                    if (drop != null && SlimefunItem.getByItem(drop) != null) {
                        ownership.setOwner(drop, owner, storedUuid);
                        world.dropItemNaturally(dropLoc, drop);
                    }
                }
            }
        }.runTask(plugin);
    }

    // ---------- عملیات ماشین (خروجی خودکار) ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMachineOperationFinish(AsyncMachineOperationFinishEvent event) {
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

    // ---------- ساخت دستی ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack result = event.getInventory().getResult();
        if (result != null && SlimefunItem.getByItem(result) != null) {
            ownership.setOwner(result, player.getUniqueId());
            event.getInventory().setResult(result);
        }
    }

    // ---------- ساخت مولتی‌بلاک ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMultiBlockCraft(MultiBlockCraftEvent event) {
        Player player = event.getPlayer();
        ItemStack output = event.getOutput();
        if (output != null && SlimefunItem.getByItem(output) != null) {
            ownership.setOwner(output, player.getUniqueId());
            event.setOutput(output);
        }
    }

    // ---------- کلیک و درگ ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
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
        if (ownership.hasOwner(event.getItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent event) {
        if (ownership.hasOwner(event.getItem())) {
            event.setCancelled(true);
        }
    }

    // ---------- برداشتن از زمین ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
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

    // ---------- انداختن آیتم ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack item = event.getItemDrop().getItemStack();
        if (SlimefunItem.getByItem(item) != null && !ownership.hasOwner(item)) {
            ownership.setOwner(item, event.getPlayer().getUniqueId());
        }
    }
}