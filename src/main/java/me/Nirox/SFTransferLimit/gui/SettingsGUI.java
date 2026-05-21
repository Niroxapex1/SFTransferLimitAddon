package me.Nirox.SFTransferLimit.gui;

import me.Nirox.SFTransferLimit.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class SettingsGUI implements Listener {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private static final String TITLE = ChatColor.DARK_AQUA + "SFTransferLimit Settings";
    private static final int SIZE = 27; // 3 rows

    // mapping slot -> config key, display name, description
    private final Map<Integer, SettingInfo> settings = new LinkedHashMap<>();

    public SettingsGUI(JavaPlugin plugin, ConfigManager config) {
        this.plugin = plugin;
        this.config = config;
        Bukkit.getPluginManager().registerEvents(this, plugin);

        settings.put(10, new SettingInfo("prevent_item_transfer", "Item Transfer",
                "Block click/drag of owned items"));
        settings.put(11, new SettingInfo("prevent_breaking_machines", "Machine Breaking",
                "Only owner can break Slimefun blocks"));
        settings.put(12, new SettingInfo("prevent_item_pickup", "Item Pickup",
                "Only owner can pick up dropped items"));
        settings.put(13, new SettingInfo("prevent_hopper_transfer", "Hopper Transfer",
                "Prevent hopper item movement"));
        settings.put(14, new SettingInfo("prevent_dispenser_transfer", "Dispenser Transfer",
                "Prevent dispenser drops"));
        settings.put(15, new SettingInfo("prevent_frame_stand", "Item Frames & Armor Stands",
                "Placing or removing items from frames/stands"));
        settings.put(16, new SettingInfo("prevent_cargo_withdraw", "Cargo Withdraw",
                "Cargo can't withdraw from non-owner containers"));
        settings.put(20, new SettingInfo("prevent_cargo_insert", "Cargo Insert",
                "Cargo can't insert into other's claims"));
        settings.put(21, new SettingInfo("auto_assign_ownership", "Auto Assign Ownership",
                "Automatically assign owner to crafted items"));
    }

    public void open(Player player) {
        Inventory inv = Bukkit.createInventory(null, SIZE, TITLE);
        for (Map.Entry<Integer, SettingInfo> entry : settings.entrySet()) {
            int slot = entry.getKey();
            SettingInfo info = entry.getValue();
            boolean enabled = config.isSettingEnabled(info.configKey);
            ItemStack item = createItem(info, enabled);
            inv.setItem(slot, item);
        }
        player.openInventory(inv);
    }

    private ItemStack createItem(SettingInfo info, boolean enabled) {
        Material mat = enabled ? Material.LIME_DYE : Material.GRAY_DYE;
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName((enabled ? ChatColor.GREEN + "\u2714 " : ChatColor.RED + "\u2718 ") + info.displayName);
        meta.setLore(Arrays.asList(
                ChatColor.GRAY + info.description,
                "",
                ChatColor.YELLOW + (enabled ? "Enabled - Click to disable" : "Disabled - Click to enable")
        ));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTitle().equals(TITLE))) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        int slot = event.getRawSlot();
        SettingInfo info = settings.get(slot);
        if (info == null) return;

        config.toggleSetting(info.configKey);
        player.sendMessage(ChatColor.GREEN + "Setting \"" + info.displayName + "\" has been toggled.");
        open(player); // refresh
    }

    private static class SettingInfo {
        final String configKey;
        final String displayName;
        final String description;

        SettingInfo(String configKey, String displayName, String description) {
            this.configKey = configKey;
            this.displayName = displayName;
            this.description = description;
        }
    }
}