package de.weaponsenderblock;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.NamespacedKey;
import org.bukkit.block.ShulkerBox;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class WeaponsEnderBlock extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private NamespacedKey weaponKey;
    private boolean checkContainers;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("weaponsenderblock") != null) {
            getCommand("weaponsenderblock").setExecutor(this);
            getCommand("weaponsenderblock").setTabCompleter(this);
        }
    }

    private void load() {
        NamespacedKey key = NamespacedKey.fromString(getConfig().getString("weapon-id-key", "weaponsultimate:weapon-id"));
        weaponKey = key != null ? key : new NamespacedKey("weaponsultimate", "weapon-id");
        checkContainers = getConfig().getBoolean("block-containers-with-weapons", true);
    }

    // ------------------------------------------------------------------ Erkennung

    private boolean isWeapon(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().getKeys().contains(weaponKey);
    }

    /** Waffe selbst oder (optional) Shulkerkiste/Buendel mit einer Waffe darin. */
    private boolean isBlocked(ItemStack item) {
        return isBlocked(item, 0);
    }

    private boolean isBlocked(ItemStack item, int depth) {
        if (isWeapon(item)) return true;
        if (!checkContainers || depth >= 3 || item == null || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof BlockStateMeta bsm && bsm.hasBlockState() && bsm.getBlockState() instanceof ShulkerBox box) {
            for (ItemStack inner : box.getInventory().getContents()) {
                if (isBlocked(inner, depth + 1)) return true;
            }
        }
        if (meta instanceof BundleMeta bm && bm.hasItems()) {
            for (ItemStack inner : bm.getItems()) {
                if (isBlocked(inner, depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isEnderChest(Inventory top) {
        return top.getType() == InventoryType.ENDER_CHEST;
    }

    private void deny(Player p) {
        String type = getConfig().getString("message-type", "ACTIONBAR");
        if (type.equalsIgnoreCase("NONE")) return;
        Component msg = MM.deserialize(getConfig().getString("messages.blocked", ""));
        if (type.equalsIgnoreCase("CHAT")) p.sendMessage(msg);
        else p.sendActionBar(msg);
    }

    private boolean bypass(Player p) {
        return p.hasPermission("weaponsenderblock.bypass");
    }

    // ------------------------------------------------------------------ Klicks

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (!isEnderChest(top) || bypass(p)) return;

        Inventory clicked = e.getClickedInventory();
        if (clicked == null) return;
        boolean block = false;

        if (clicked.equals(top)) {
            // Klick IN die Endertruhe: Cursor, Hotbar-Taste oder Offhand-Tausch
            if (isBlocked(e.getCursor())) block = true;
            if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0
                    && isBlocked(p.getInventory().getItem(e.getHotbarButton()))) block = true;
            if (e.getClick() == ClickType.SWAP_OFFHAND && isBlocked(p.getInventory().getItemInOffHand())) block = true;
        } else if (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY && isBlocked(e.getCurrentItem())) {
            // Shift-Klick im eigenen Inventar -> wuerde in die Endertruhe wandern
            block = true;
        }

        if (block) {
            e.setCancelled(true);
            deny(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top = e.getView().getTopInventory();
        if (!isEnderChest(top) || bypass(p)) return;
        if (!isBlocked(e.getOldCursor())) return;

        int topSize = top.getSize();
        for (int raw : e.getRawSlots()) {
            if (raw < topSize) {
                e.setCancelled(true);
                deny(p);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ Befehl

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!sender.hasPermission("weaponsenderblock.admin")) {
            sender.sendMessage(MM.deserialize(getConfig().getString("messages.no-permission", "")));
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            load();
            sender.sendMessage(MM.deserialize(getConfig().getString("messages.reloaded", "")));
        } else {
            sender.sendMessage(Component.text("/weaponsenderblock reload"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        return args.length == 1 ? List.of("reload") : List.of();
    }
}
