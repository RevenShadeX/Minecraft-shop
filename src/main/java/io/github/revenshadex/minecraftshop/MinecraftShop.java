package io.github.revenshadex.minecraftshop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class MinecraftShop extends JavaPlugin implements Listener {

    private static final String MENU_TITLE = "§8Player Auction House";
    private static final LegacyComponentSerializer LEGACY =
            LegacyComponentSerializer.legacySection();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("MinecraftShop enabled. GUI-first auction house is starting.");
    }

    @Override
    public void onDisable() {
        getLogger().info("MinecraftShop disabled.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command can only be used in-game.");
            return true;
        }

        openMainMenu(player);
        return true;
    }

    private void openMainMenu(Player player) {
        Inventory inventory = Bukkit.createInventory(null, 54, LEGACY.deserialize(MENU_TITLE));

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }

        inventory.setItem(20, button(
                Material.BARREL,
                "§a§lBrowse Listings",
                List.of("§7View items listed by other players.", "§eClick to browse.")
        ));

        inventory.setItem(22, button(
                Material.GOLD_INGOT,
                "§6§lSell an Item",
                List.of("§7Create a listing from your held item.", "§eClick to start.")
        ));

        inventory.setItem(24, button(
                Material.CHEST,
                "§b§lMy Listings",
                List.of("§7Manage your active listings.", "§eClick to view.")
        ));

        inventory.setItem(49, button(
                Material.BOOK,
                "§f§lHow It Works",
                List.of("§7Browse, select, and buy using menu buttons.", "§7No command-based shopping.")
        ));

        player.openInventory(inventory);
    }

    private ItemStack button(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(LEGACY.deserialize(name));
            meta.lore(lore.stream().map(LEGACY::deserialize).toList());
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        if (!event.getView().title().equals(LEGACY.deserialize(MENU_TITLE))) {
            return;
        }

        event.setCancelled(true);

        if (event.getClickedInventory() == null
                || event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }

        switch (event.getRawSlot()) {
            case 20 -> player.sendMessage(Component.text(
                    "The listing browser is being implemented next.", NamedTextColor.YELLOW));
            case 22 -> player.sendMessage(Component.text(
                    "The sell-item flow is being implemented next.", NamedTextColor.YELLOW));
            case 24 -> player.sendMessage(Component.text(
                    "Your listings menu is being implemented next.", NamedTextColor.YELLOW));
            case 49 -> player.sendMessage(Component.text(
                    "Use the clickable menu buttons to browse and manage player listings.",
                    NamedTextColor.GRAY));
            default -> {
                // Decorative menu slot.
            }
        }
    }
}
