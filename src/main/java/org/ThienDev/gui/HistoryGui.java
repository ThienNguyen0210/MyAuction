package org.ThienDev.gui;

import org.ThienDev.Main;
import org.ThienDev.manager.DatabaseManager;
import org.ThienDev.manager.LangManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * GUI lịch sử giao dịch - CHỈ XEM, không thể lấy item ra (InventoryListener sẽ hủy mọi click
 * trong GUI này). Chỉ hiển thị các giao dịch mà người xem là NGƯỜI BÁN (item của họ đã được
 * bán cho ai) - đây không phải lịch sử mua hàng của người xem.
 * Số slot đọc từ config "history.size", cũng chính là số giao dịch gần nhất được lưu lại
 * cho MỖI người bán (DatabaseManager tự dọn bớt các bản ghi cũ hơn giới hạn này, riêng theo
 * từng người bán). Slot đầu tiên = giao dịch mới nhất, các slot sau đó cũ dần.
 */
public class HistoryGui {

    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("dd/MM/yyyy HH:mm");

    /** Mẫu lore mặc định, dùng khi admin chưa cấu hình "history.lore" trong config.yml. */
    private static final List<String> DEFAULT_LORE = java.util.Arrays.asList(
            "&7Người mua: &f%buyer%",
            "&7Ngày mua: &f%date%",
            "&7Giá: &a%price% %currency%"
    );

    public static void open(Player player) {
        int configuredSize = Main.getInstance().getConfig().getInt("history.size", 54);

        // Ép về bội số của 9 và không vượt quá 54 (kích thước chest lớn nhất Bukkit hỗ trợ),
        // để giá trị cấu hình bất thường (vd: 50) không làm lệch layout hoặc lỗi tạo inventory.
        int rows = (int) Math.ceil(configuredSize / 9.0);
        rows = Math.max(1, Math.min(6, rows));
        int invSize = rows * 9;

        String title = ChatColor.translateAlternateColorCodes('&',
                Main.getInstance().getConfig().getString("gui-title.history", "&bLịch sử giao dịch"));
        Inventory gui = Bukkit.createInventory(null, invSize, title);

        // Chỉ lấy các giao dịch mà NGƯỜI CHƠI ĐANG XEM là người bán - đây là lịch sử
        // "item của tôi đã được bán cho ai", không phải lịch sử mua hàng của người xem.
        List<DatabaseManager.HistoryEntry> entries =
                DatabaseManager.getRecentHistory(player.getUniqueId().toString(), invSize);
        for (int i = 0; i < entries.size() && i < invSize; i++) {
            gui.setItem(i, buildDisplayItem(entries.get(i)));
        }

        player.openInventory(gui);
    }

    /**
     * Xây item hiển thị cho 1 bản ghi lịch sử: giữ nguyên item GỐC (material, model-id, lore gốc)
     * y hệt cách AHGui làm với item đang rao bán, rồi nối thêm thông tin giao dịch (người mua,
     * ngày mua, giá, loại tiền tệ) vào cuối lore.
     */
    private static ItemStack buildDisplayItem(DatabaseManager.HistoryEntry entry) {
        ItemStack item = entry.item != null ? entry.item.clone() : new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        String currencyLabel = "points".equalsIgnoreCase(entry.type)
                ? LangManager.get("currency-points")
                : LangManager.get("currency-money");

        String buyerDisplay = entry.buyerName != null ? entry.buyerName : "Unknown";
        String dateDisplay = DATE_FORMAT.format(new Date(entry.purchaseTimestamp));

        List<String> lore = new ArrayList<>();
        if (meta.hasLore() && meta.getLore() != null) {
            lore.addAll(meta.getLore());
            lore.add("");
        }

        // Các dòng lore hiển thị thông tin giao dịch (người mua/ngày mua/giá) đọc từ
        // config "history.lore" thay vì hard-code, để admin có thể tuỳ chỉnh nội dung/thứ tự.
        // Placeholder hỗ trợ: %buyer%, %date%, %price%, %currency%.
        List<String> loreTemplate = Main.getInstance().getConfig().getStringList("history.lore");
        if (loreTemplate.isEmpty()) {
            loreTemplate = DEFAULT_LORE;
        }
        for (String line : loreTemplate) {
            lore.add(ChatColor.translateAlternateColorCodes('&', line
                    .replace("%buyer%", buyerDisplay)
                    .replace("%date%", dateDisplay)
                    .replace("%price%", String.valueOf(entry.price))
                    .replace("%currency%", currencyLabel)));
        }
        meta.setLore(lore);

        item.setItemMeta(meta);
        return item;
    }
}