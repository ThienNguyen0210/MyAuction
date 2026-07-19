package org.ThienDev.gui;

import org.ThienDev.Main;
import org.ThienDev.manager.DatabaseManager;
import org.ThienDev.manager.LangManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

public class ExpiredGui {
    public static void open(Player player) {
        String title = ChatColor.translateAlternateColorCodes('&',
                Main.getInstance().getConfig().getString("gui-title.expired", "&cKho vật phẩm hết hạn"));
        Inventory gui = Bukkit.createInventory(null, 54, title);

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:plugins/MyAuction/data.db");
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT id, item FROM auctions WHERE status = 'expired' AND owner = '" + player.getUniqueId().toString() + "'")) {

            int slot = 0;
            NamespacedKey key = new NamespacedKey(Main.getInstance(), "auction_id");

            while (rs.next() && slot < 54) {
                try {
                    // Hiển thị item ĐÚNG NGUYÊN BẢN, không gắn thêm lore "HẾT HẠN" nào cả.
                    // Chỉ gắn id vào PersistentDataContainer để biết cần thu hồi/cập nhật item nào.
                    ItemStack item = DatabaseManager.base64ToItem(rs.getString("item"));
                    ItemMeta meta = item.getItemMeta();

                    if (meta != null) {
                        meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, rs.getInt("id"));
                        item.setItemMeta(meta);
                    }

                    gui.setItem(slot, item);
                    slot++;
                } catch (Exception e) {
                    // Bỏ qua item lỗi nếu không thể chuyển đổi Base64
                    continue;
                }
            }
        } catch (Exception e) {
            player.sendMessage(LangManager.get("expired-load-error"));
            e.printStackTrace(); // In lỗi ra console để debug
        }
        player.openInventory(gui);
    }
}