package me.Nirox.SFTransferLimit.command;

import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import io.github.thebusybiscuit.slimefun4.api.items.SlimefunItem;
import me.Nirox.SFTransferLimit.ownership.OwnershipManager;

public class SFCommand implements CommandExecutor {

    // OwnershipManager به صورت ایستا در دسترس نیست، اما می‌توانیم از کلیدهای NBT مستقیم استفاده کنیم
    // برای تمیزی، یک نمونه از OwnershipManager با null database (فقط برای خواندن) می‌سازیم.
    // اما بهتر است از کلیدهای ثابت استفاده کنیم.
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("فقط بازیکنان می‌توانند از این دستور استفاده کنند.");
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("check")) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) {
                player.sendMessage("§cآیتمی در دست نداری.");
                return true;
            }
            SlimefunItem sfItem = SlimefunItem.getByItem(hand);
            if (sfItem == null) {
                player.sendMessage("§eاین یه آیتم Slimefun نیست.");
                return true;
            }

            // خواندن مستقیم از NBT بدون نیاز به OwnershipManager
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
                player.sendMessage("§eاین آیتم Slimefun مالک مشخصی نداره.");
            } else {
                String name = Bukkit.getOfflinePlayer(owner).getName();
                player.sendMessage("§aمالک: " + (name != null ? name : "Unknown") + " (" + owner + ")");
                if (itemUuid != null) {
                    player.sendMessage("§aشناسه یکتا: " + itemUuid);
                }
            }
            return true;
        }
        return false;
    }
}