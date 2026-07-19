package org.ThienDev.gui;

import org.ThienDev.Main;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GUI xác nhận mua hàng, mở ra khi người chơi bấm vào 1 item trong AHGui thay vì mua ngay lập tức.
 * Hiển thị lại item (kèm đầy đủ lore gốc + thông tin rao bán) ở giữa, cùng 1 nút xanh lá "Xác nhận"
 * và 1 nút đỏ "Hủy". Chỉ khi bấm nút xanh lá thì giao dịch mới thực sự được thực hiện
 * (InventoryListener xử lý phần trừ/cộng tiền khi nhận được action "confirm").
 */
public class ConfirmGui {

    /** ID phiên đấu giá đang chờ xác nhận mua, theo từng người chơi. */
    private static final Map<UUID, Integer> pendingAuctionId = new ConcurrentHashMap<>();

    /** Namespaced key dùng để đánh dấu chức năng của nút xác nhận/hủy (để InventoryListener xử lý click). */
    private static final String ACTION_KEY_NAME = "confirm_gui_action";

    public static void open(Player player, int auctionId, ItemStack displayItem) {
        pendingAuctionId.put(player.getUniqueId(), auctionId);

        String title = ChatColor.translateAlternateColorCodes('&',
                Main.getInstance().getConfig().getString("gui-title.confirm-purchase", "&eXác nhận mua hàng"));
        Inventory gui = Bukkit.createInventory(null, 27, title);

        NamespacedKey actionKey = new NamespacedKey(Main.getInstance(), ACTION_KEY_NAME);

        // Vẽ viền bằng kính xám, để nút xanh/đỏ và item preview nổi bật ở giữa
        ItemStack grayGlass = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta grayMeta = grayGlass.getItemMeta();
        grayMeta.setDisplayName(" ");
        grayGlass.setItemMeta(grayMeta);
        for (int i = 0; i < 27; i++) gui.setItem(i, grayGlass);

        // Item cần mua, hiển thị nguyên trạng (đã có đầy đủ lore gốc + thông tin rao bán từ AHGui)
        gui.setItem(13, displayItem);

        // Nút xác nhận (xanh lá) và hủy (đỏ)
        String confirmName = ChatColor.translateAlternateColorCodes('&',
                Main.getInstance().getConfig().getString("buttons.confirm-button.name", "&a&lXÁC NHẬN MUA"));
        String cancelName = ChatColor.translateAlternateColorCodes('&',
                Main.getInstance().getConfig().getString("buttons.cancel-button.name", "&c&lHỦY"));
        int confirmSlot = Main.getInstance().getConfig().getInt("buttons.confirm-button.slot", 15);
        int cancelSlot = Main.getInstance().getConfig().getInt("buttons.cancel-button.slot", 11);

        gui.setItem(confirmSlot, createButton(Material.LIME_STAINED_GLASS_PANE, confirmName, actionKey, "confirm"));
        gui.setItem(cancelSlot, createButton(Material.RED_STAINED_GLASS_PANE, cancelName, actionKey, "cancel"));

        player.openInventory(gui);
    }

    /** ID phiên đấu giá mà người chơi đang chờ xác nhận, hoặc null nếu không có. */
    public static Integer getPendingAuctionId(Player player) {
        return pendingAuctionId.get(player.getUniqueId());
    }

    /** Xóa trạng thái chờ xác nhận (gọi sau khi đã confirm/cancel/đóng GUI để tránh rò rỉ dữ liệu). */
    public static void clearPending(Player player) {
        pendingAuctionId.remove(player.getUniqueId());
    }

    private static ItemStack createButton(Material material, String name, NamespacedKey actionKey, String action) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }
}