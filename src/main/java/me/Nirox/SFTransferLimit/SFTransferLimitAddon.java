package me.Nirox.SFTransferLimit;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import me.Nirox.SFTransferLimit.command.SFCommand;
import me.Nirox.SFTransferLimit.database.DatabaseManager;
import me.Nirox.SFTransferLimit.listeners.EventListener;

public class SFTransferLimitAddon extends JavaPlugin implements SlimefunAddon {

    private DatabaseManager databaseManager;
    private EventListener eventListener;

    @Override
    public void onEnable() {
        // راه‌اندازی پایگاه داده
        databaseManager = new DatabaseManager(this);
        if (!databaseManager.init()) {
            getLogger().severe("خطا در راه‌اندازی پایگاه داده! پلاگین غیرفعال می‌شود.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // ثبت رویدادها
        eventListener = new EventListener(this, databaseManager);
        Bukkit.getPluginManager().registerEvents(eventListener, this);

        // ثبت دستور
        getCommand("sftlimit").setExecutor(new SFCommand());

        getLogger().info("SFTransferLimitAddon v1.0.4 با موفقیت فعال شد.");
    }

    @Override
    public void onDisable() {
        if (eventListener != null) {
            eventListener.cleanup();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        getLogger().info("SFTransferLimitAddon غیرفعال شد.");
    }

    @Override
    public JavaPlugin getJavaPlugin() {
        return this;
    }

    @Override
    public String getBugTrackerURL() {
        return null;
    }
}