package me.Nirox.SFTransferLimit.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public class ConfigManager {

    private final JavaPlugin plugin;
    private FileConfiguration config;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        config = plugin.getConfig();
    }

    // متد عمومی برای گرفتن مقدار boolean از کلید
    public boolean isSettingEnabled(String key) {
        return config.getBoolean("settings." + key, true);
    }

    public boolean isPreventItemTransfer() { return isSettingEnabled("prevent_item_transfer"); }
    public boolean isPreventBreakingMachines() { return isSettingEnabled("prevent_breaking_machines"); }
    public boolean isPreventItemPickup() { return isSettingEnabled("prevent_item_pickup"); }
    public boolean isPreventHopperTransfer() { return isSettingEnabled("prevent_hopper_transfer"); }
    public boolean isPreventDispenserTransfer() { return isSettingEnabled("prevent_dispenser_transfer"); }
    public boolean isPreventFrameStand() { return isSettingEnabled("prevent_frame_stand"); }
    public boolean isPreventCargoWithdraw() { return isSettingEnabled("prevent_cargo_withdraw"); }
    public boolean isPreventCargoInsert() { return isSettingEnabled("prevent_cargo_insert"); }
    public boolean isAutoAssignOwnership() { return isSettingEnabled("auto_assign_ownership"); }

    public void setSetting(String key, boolean value) {
        config.set("settings." + key, value);
        plugin.saveConfig();
    }

    public void toggleSetting(String key) {
        boolean current = isSettingEnabled(key);
        setSetting(key, !current);
    }

    public boolean isPreventIngredientTheft() {
        return isSettingEnabled("prevent_ingredient_theft");
    }
}