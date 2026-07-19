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

import java.sql.*;

public class CollectionGui {
    public static void open(Player player) {
        String title = org.ThienDev.Main.getInstance().getConfig().getString("gui-title.collection", "§lKho thu hồi");
        Inventory gui = Bukkit.createInventory(null, 54, ChatColor.translateAlternateColorCodes('&', title));

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:plugins/MyAuction/data.db");
             // SỬA: Lấy thêm cột 'id'.
             // "cancelled" = vật phẩm được người bán CHỦ ĐỘNG hủy bán (thu hồi thủ công),
             // KHÁC với "expired" = vật phẩm tự động hết hạn theo thời gian (item-timestamp).
             // Nếu dùng chung 1 status thì item sẽ xuất hiện ở CẢ HAI GUI cùng lúc, đây chính
             // là lỗi trước đây khi item vừa hủy bán đã hiện luôn trong Kho vật phẩm hết hạn.
             PreparedStatement ps = conn.prepareStatement("SELECT id, item FROM auctions WHERE owner = ? AND status = 'cancelled'")) {

            ps.setString(1, player.getUniqueId().toString());
            ResultSet rs = ps.executeQuery();

            NamespacedKey key = new NamespacedKey(Main.getInstance(), "auction_id");
            int slot = 0;

            while (rs.next() && slot < 54) {
                int id = rs.getInt("id");
                ItemStack item = DatabaseManager.base64ToItem(rs.getString("item"));

                // Gắn ID vào item để khi click lấy ra, ta biết ID này cần xóa/update
                ItemMeta meta = item.getItemMeta();
                meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, id);
                item.setItemMeta(meta);

                gui.setItem(slot, item);
                slot++;
            }
        } catch (Exception e) {
            player.sendMessage(LangManager.get("collection-load-error"));
            e.printStackTrace();
        }
        player.openInventory(gui);
    }
}