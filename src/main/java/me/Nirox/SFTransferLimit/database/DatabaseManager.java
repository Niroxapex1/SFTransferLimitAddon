package me.Nirox.SFTransferLimit.database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import org.bukkit.plugin.java.JavaPlugin;

public class DatabaseManager {

    private final JavaPlugin plugin;
    private Connection connection;

    public DatabaseManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean init() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        try {
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + plugin.getDataFolder() + "/ownership.db");
            try (Statement stmt = connection.createStatement()) {
                stmt.executeUpdate(
                    "CREATE TABLE IF NOT EXISTS item_ownership (" +
                    "item_uuid TEXT PRIMARY KEY, " +
                    "player_uuid TEXT NOT NULL, " +
                    "player_name TEXT, " +
                    "assigned_date TEXT NOT NULL, " +
                    "item_name TEXT NOT NULL" +
                    ")"
                );
                try {
                    stmt.executeUpdate("ALTER TABLE item_ownership ADD COLUMN player_name TEXT");
                } catch (SQLException ignored) {}
            }
            return true;
        } catch (Exception e) {
            plugin.getLogger().severe("خطا در بارگذاری SQLite: " + e.getMessage());
            return false;
        }
    }

    public void recordOwnership(String itemUuid, UUID playerUuid, String playerName, String itemName) {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT OR REPLACE INTO item_ownership (item_uuid, player_uuid, player_name, assigned_date, item_name) VALUES (?,?,?,?,?)")) {
            ps.setString(1, itemUuid);
            ps.setString(2, playerUuid.toString());
            ps.setString(3, playerName != null ? playerName : "Unknown");
            ps.setString(4, LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
            ps.setString(5, itemName);
            ps.executeUpdate();
        } catch (SQLException e) {
            plugin.getLogger().warning("خطا در ثبت مالکیت: " + e.getMessage());
        }
    }

    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("خطا در بستن پایگاه داده: " + e.getMessage());
        }
    }
}