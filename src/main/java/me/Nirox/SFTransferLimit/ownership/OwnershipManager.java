package me.Nirox.SFTransferLimit.ownership;

import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import me.Nirox.SFTransferLimit.database.DatabaseManager;

public class OwnershipManager {

    public static final NamespacedKey OWNER_KEY = new NamespacedKey("sftransferlimit", "owner");
    public static final NamespacedKey ITEM_UID_KEY = new NamespacedKey("sftransferlimit", "item_uid");

    private final DatabaseManager databaseManager;
    private final JavaPlugin plugin;

    public OwnershipManager(JavaPlugin plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    public UUID getOwner(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String uuidStr = item.getItemMeta().getPersistentDataContainer().get(OWNER_KEY, PersistentDataType.STRING);
        return uuidStr != null ? UUID.fromString(uuidStr) : null;
    }

    public String getItemUuid(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(ITEM_UID_KEY, PersistentDataType.STRING);
    }

    public boolean hasOwner(ItemStack item) {
        return getOwner(item) != null;
    }

    public void setOwner(ItemStack item, UUID owner) {
        setOwner(item, owner, null);
    }

    public void setOwner(ItemStack item, UUID owner, String forceItemUid) {
        if (item == null || owner == null) return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        // 1. تعیین شناسهٔ یکتای آیتم
        String itemUid = forceItemUid;
        if (itemUid == null) {
            // استفاده از ترکیب owner:itemId برای Stack شدن
            SlimefunItem sf = SlimefunItem.getByItem(item);
            String itemId = (sf != null) ? sf.getId() : item.getType().name();
            itemUid = owner.toString() + ":" + itemId;
        }

        // 2. ذخیره در NBT
        meta.getPersistentDataContainer().set(ITEM_UID_KEY, PersistentDataType.STRING, itemUid);
        meta.getPersistentDataContainer().set(OWNER_KEY, PersistentDataType.STRING, owner.toString());
        item.setItemMeta(meta);

        // 3. ثبت در پایگاه داده (deep storage)
        SlimefunItem sfItem = SlimefunItem.getByItem(item);
        String itemName = sfItem != null ? sfItem.getId() : item.getType().name();
        String playerName = Bukkit.getOfflinePlayer(owner).getName();
        if (playerName == null) playerName = "Unknown";

        databaseManager.recordOwnership(itemUid, owner, playerName, itemName);
    }
}