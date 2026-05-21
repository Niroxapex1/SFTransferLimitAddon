package me.Nirox.SFTransferLimit.command;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import me.Nirox.SFTransferLimit.config.ConfigManager;
import me.Nirox.SFTransferLimit.gui.SettingsGUI;
import me.Nirox.SFTransferLimit.ownership.OwnershipManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class SFCommand implements CommandExecutor, TabCompleter {

    private final ConfigManager config;
    private final SettingsGUI settingsGUI;

    public SFCommand(ConfigManager config, SettingsGUI settingsGUI) {
        this.config = config;
        this.settingsGUI = settingsGUI;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "check":
                return handleCheck(sender);
            case "menu":
            case "settings":
                return handleMenu(sender);
            case "reload":
                return handleReload(sender);
            default:
                sendHelp(sender);
                break;
        }
        return true;
    }

    // TabComplete: show subcommands when pressing TAB or SPACE
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            if ("check".startsWith(args[0].toLowerCase())) options.add("check");
            if ("menu".startsWith(args[0].toLowerCase())) options.add("menu");
            if ("reload".startsWith(args[0].toLowerCase())) options.add("reload");
            if ("settings".startsWith(args[0].toLowerCase())) options.add("settings");
            return options;
        }
        return new ArrayList<>();
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(ChatColor.YELLOW + "=== SFTransferLimit Commands ===");
        sender.sendMessage(ChatColor.GOLD + "/sftlimit check " + ChatColor.WHITE + "- Check ownership of held item");
        sender.sendMessage(ChatColor.GOLD + "/sftlimit menu  " + ChatColor.WHITE + "- Open settings GUI");
        sender.sendMessage(ChatColor.GOLD + "/sftlimit reload" + ChatColor.WHITE + "- Reload config.yml");
        sender.sendMessage(ChatColor.YELLOW + "=================================");
    }

    private boolean handleCheck(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can use this command.");
            return true;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            player.sendMessage(ChatColor.RED + "You are not holding any item.");
            return true;
        }
        SlimefunItem sfItem = SlimefunItem.getByItem(hand);
        if (sfItem == null) {
            player.sendMessage(ChatColor.YELLOW + "This is not a Slimefun item.");
            return true;
        }

        UUID owner = null;
        String itemUuid = null;
        if (hand.hasItemMeta()) {
            String ownerStr = hand.getItemMeta().getPersistentDataContainer().get(
                    OwnershipManager.OWNER_KEY, org.bukkit.persistence.PersistentDataType.STRING);
            if (ownerStr != null) owner = UUID.fromString(ownerStr);
            itemUuid = hand.getItemMeta().getPersistentDataContainer().get(
                    OwnershipManager.ITEM_UID_KEY, org.bukkit.persistence.PersistentDataType.STRING);
        }

        if (owner == null) {
            player.sendMessage(ChatColor.YELLOW + "This Slimefun item has no owner.");
        } else {
            String name = Bukkit.getOfflinePlayer(owner).getName();
            player.sendMessage(ChatColor.GREEN + "Owner: " + (name != null ? name : "Unknown") + " (" + owner + ")");
            if (itemUuid != null) {
                player.sendMessage(ChatColor.GREEN + "Unique ID: " + itemUuid);
            }
        }
        return true;
    }

    private boolean handleMenu(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Only players can open the settings menu.");
            return true;
        }
        settingsGUI.open(player);
        return true;
    }

    private boolean handleReload(CommandSender sender) {
        config.load();
        sender.sendMessage(ChatColor.GREEN + "SFTransferLimit configuration reloaded.");
        return true;
    }
}