package me.Nirox.SFTransferLimit;

import io.github.thebusybiscuit.slimefun4.api.SlimefunAddon;
import me.Nirox.SFTransferLimit.command.SFCommand;
import me.Nirox.SFTransferLimit.config.ConfigManager;
import me.Nirox.SFTransferLimit.database.DatabaseManager;
import me.Nirox.SFTransferLimit.gui.SettingsGUI;
import me.Nirox.SFTransferLimit.listeners.EventListener;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public class SFTransferLimitAddon extends JavaPlugin implements SlimefunAddon {

    private DatabaseManager databaseManager;
    private ConfigManager configManager;
    private EventListener eventListener;
    private SettingsGUI settingsGUI;

    @Override
    public void onEnable() {
        // Initialize configuration
        configManager = new ConfigManager(this);

        // Initialize database
        databaseManager = new DatabaseManager(this);
        if (!databaseManager.init()) {
            getLogger().severe("Failed to initialize database! Plugin disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // Setup settings GUI
        settingsGUI = new SettingsGUI(this, configManager);

        // Register event listeners
        eventListener = new EventListener(this, databaseManager, configManager);
        Bukkit.getPluginManager().registerEvents(eventListener, this);

        // Register command with TabCompleter
        SFCommand sfCommand = new SFCommand(configManager, settingsGUI);
        getCommand("sftlimit").setExecutor(sfCommand);
        getCommand("sftlimit").setTabCompleter(sfCommand);

        getLogger().info("SFTransferLimitAddon v2.0.0 successfully enabled.");
    }

    @Override
    public void onDisable() {
        if (eventListener != null) {
            eventListener.cleanup();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        getLogger().info("SFTransferLimitAddon disabled.");
    }

    @Override
    public JavaPlugin getJavaPlugin() {
        return this;
    }

    @Override
    public String getBugTrackerURL() {
        return "https://github.com/yourname/SFTransferLimit/issues";
    }
}