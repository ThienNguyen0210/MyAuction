package org.ThienDev.listener;

import org.ThienDev.Main;
import org.ThienDev.gui.AHGui;
import org.ThienDev.gui.CollectionGui;
import org.ThienDev.gui.ConfirmGui;
import org.ThienDev.gui.ExpiredGui;
import org.ThienDev.gui.HistoryGui;
import org.ThienDev.manager.DatabaseManager;
import org.ThienDev.manager.LangManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.sql.SQLException;
import java.util.UUID;

public class InventoryListener implements Listener {

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        String ahTitle = ChatColor.translateAlternateColorCodes('&', Main.getInstance().getConfig().getString("gui-title.auction-house", "§lAuction House"));
        String colTitle = ChatColor.translateAlternateColorCodes('&', Main.getInstance().getConfig().getString("gui-title.collection", "§lKho thu hồi"));
        // SỬA: đọc title từ config giống 2 GUI còn lại, thay vì hard-code "§cKho vật phẩm hết hạn".
        // Nếu admin đổi gui-title.expired trong config mà chỗ này không đổi theo thì nhánh xử lý
        // ExpiredGui bên dưới sẽ không bao giờ khớp currentTitle, và click trong GUI đó sẽ vô hiệu.
        String expTitle = ChatColor.translateAlternateColorCodes('&', Main.getInstance().getConfig().getString("gui-title.expired", "&cKho vật phẩm hết hạn"));
        String confirmTitle = ChatColor.translateAlternateColorCodes('&', Main.getInstance().getConfig().getString("gui-title.confirm-purchase", "&eXác nhận mua hàng"));
        String historyTitle = ChatColor.translateAlternateColorCodes('&', Main.getInstance().getConfig().getString("gui-title.history", "&bLịch sử giao dịch"));
        String currentTitle = event.getView().getTitle();

        // Slot của các nút chức năng trong AHGui, đọc từ config để khớp với AHGui (đã hỗ trợ tuỳ biến slot)
        int collectionSlot = Main.getInstance().getConfig().getInt("buttons.collection-button.slot", 49);
        int expiredSlot = Main.getInstance().getConfig().getInt("buttons.expired-button.slot", 48);
        int sortSlot = Main.getInstance().getConfig().getInt("buttons.sort-button.slot", 50);
        int historySlot = Main.getInstance().getConfig().getInt("buttons.history-button.slot", 46);

        // 1. Logic cho GUI Chính (Auction House)
        if (currentTitle.equals(ahTitle)) {
            event.setCancelled(true);
            ItemStack clickedItem = event.getCurrentItem();
            if (clickedItem == null || clickedItem.getType().isAir()) return;

            // Xử lý Shift + Click để thu hồi (chủ động hủy bán)
            if (event.getClick().isShiftClick() && event.getSlot() < 45) {
                processRecovery(player, clickedItem);
                return;
            }

            // Xử lý XEM & MUA HÀNG (Click bình thường) - giờ KHÔNG mua ngay lập tức nữa,
            // mà mở GUI xác nhận (ConfirmGui) với 2 nút xanh/đỏ. Giao dịch chỉ thực sự
            // diễn ra khi người chơi bấm "Xác nhận mua" ở nhánh xử lý ConfirmGui bên dưới.
            if (event.getSlot() < 45 && !event.getClick().isShiftClick()) {
                NamespacedKey key = new NamespacedKey(Main.getInstance(), "auction_id");
                if (clickedItem.getItemMeta() != null && clickedItem.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) {
                    int id = clickedItem.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
                    String ownerUUID = DatabaseManager.getOwner(id);

                    // Kiểm tra người bán có phải là chính mình không (chặn sớm, không cần mở GUI xác nhận)
                    if (ownerUUID != null && ownerUUID.equals(player.getUniqueId().toString())) {
                        player.sendMessage(LangManager.get("cannot-buy-own"));
                        return;
                    }
                    if (ownerUUID == null) return;

                    // Item preview trong ConfirmGui giữ nguyên lore gốc + thông tin rao bán từ AHGui
                    ConfirmGui.open(player, id, clickedItem.clone());
                }
            }

            // Nút "Kho thu hồi"
            if (event.getSlot() == collectionSlot) {
                CollectionGui.open(player);
                return;
            }

            // Nút "Kho vật phẩm hết hạn" - Củ khoai tây
            if (event.getSlot() == expiredSlot) {
                ExpiredGui.open(player);
                return;
            }

            // Nút "Sắp xếp" (mặc định slot 50) - đảo thứ tự mới nhất/cũ nhất trước
            if (event.getSlot() == sortSlot) {
                AHGui.toggleSort(player);
                return;
            }

            // Nút "Lịch sử giao dịch" (mặc định slot 46)
            if (event.getSlot() == historySlot) {
                HistoryGui.open(player);
                return;
            }
        }

        // 2. Logic cho Kho thu hồi đồ chủ động hủy (Collection GUI)
        if (currentTitle.equals(colTitle)) {
            event.setCancelled(true); // Tránh tình trạng lỗi kẹt đồ vào chuột
            ItemStack item = event.getCurrentItem();
            if (item == null || item.getType().isAir()) return;

            NamespacedKey key = new NamespacedKey(Main.getInstance(), "auction_id");
            if (item.getItemMeta() != null && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) {
                int id = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
                try {
                    // Lấy lại item GỐC từ DB để đảm bảo không dính lore hiển thị nào
                    ItemStack cleanItem = DatabaseManager.getItem(id);
                    player.getInventory().addItem(cleanItem != null ? cleanItem : item);
                    DatabaseManager.updateStatus(id, "collected");
                    player.sendMessage(LangManager.get("collect-success"));
                    CollectionGui.open(player); // Load lại GUI
                } catch (SQLException e) {
                    player.sendMessage(LangManager.get("system-error"));
                }
            }
        }

        // 3. Logic cho Kho vật phẩm hết hạn (Expired GUI)
        if (currentTitle.equals(expTitle)) {
            event.setCancelled(true);
            ItemStack item = event.getCurrentItem();
            if (item == null || item.getType().isAir()) return;

            NamespacedKey key = new NamespacedKey(Main.getInstance(), "auction_id");
            if (item.getItemMeta() != null && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) {
                int id = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
                try {
                    // QUAN TRỌNG: Lấy lại item GỐC từ DB thay vì dùng item đang hiển thị trong GUI,
                    // vì ExpiredGui đã gắn thêm lore "HẾT HẠN" chỉ để hiển thị. Nếu dùng trực tiếp
                    // item đang click, lore đó sẽ bị trả về cùng item cho người chơi.
                    ItemStack cleanItem = DatabaseManager.getItem(id);
                    player.getInventory().addItem(cleanItem != null ? cleanItem : item);
                    DatabaseManager.updateStatus(id, "collected");
                    player.sendMessage(LangManager.get("expired-reclaimed"));
                    ExpiredGui.open(player); // Load lại GUI
                } catch (SQLException e) {
                    player.sendMessage(LangManager.get("system-error"));
                }
            }
        }

        // 4. Logic cho GUI Xác nhận mua hàng (ConfirmGui)
        if (currentTitle.equals(confirmTitle)) {
            event.setCancelled(true);
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) return;

            NamespacedKey confirmActionKey = new NamespacedKey(Main.getInstance(), "confirm_gui_action");
            if (clicked.getItemMeta() == null || !clicked.getItemMeta().getPersistentDataContainer().has(confirmActionKey, PersistentDataType.STRING)) {
                return; // Click vào viền/item preview, không phải nút chức năng - bỏ qua
            }
            String action = clicked.getItemMeta().getPersistentDataContainer().get(confirmActionKey, PersistentDataType.STRING);
            Integer pendingId = ConfirmGui.getPendingAuctionId(player);
            ConfirmGui.clearPending(player);

            if ("confirm".equals(action)) {
                if (pendingId != null) {
                    executePurchase(player, pendingId);
                } else {
                    AHGui.open(player);
                }
            } else if ("cancel".equals(action)) {
                AHGui.open(player);
            }
        }

        // 5. Logic cho GUI Lịch sử giao dịch (HistoryGui) - CHỈ XEM, không cho lấy item ra
        if (currentTitle.equals(historyTitle)) {
            event.setCancelled(true);
        }
    }

    /**
     * Thực hiện giao dịch mua thật sự, chỉ được gọi khi người chơi đã bấm "Xác nhận mua"
     * trong ConfirmGui. Đọc lại giá/loại/chủ sở hữu MỚI NHẤT từ DB (không dùng dữ liệu cũ
     * từ lúc mở GUI xác nhận) và xác thực lại trạng thái vẫn còn "active", vì trong lúc
     * người chơi cân nhắc, item có thể đã được người khác mua, chủ bán hủy, hoặc hết hạn.
     */
    private void executePurchase(Player player, int id) {
        String status = DatabaseManager.getStatus(id);
        if (!"active".equalsIgnoreCase(status)) {
            player.sendMessage(LangManager.get("item-unavailable"));
            AHGui.open(player);
            return;
        }

        double price = DatabaseManager.getPrice(id);
        String ownerUUID = DatabaseManager.getOwner(id);
        String type = DatabaseManager.getType(id);
        boolean isPoints = "points".equalsIgnoreCase(type);

        if (ownerUUID == null) {
            player.sendMessage(LangManager.get("item-unavailable"));
            AHGui.open(player);
            return;
        }
        if (ownerUUID.equals(player.getUniqueId().toString())) {
            player.sendMessage(LangManager.get("cannot-buy-own"));
            AHGui.open(player);
            return;
        }

        OfflinePlayer seller = Bukkit.getOfflinePlayer(UUID.fromString(ownerUUID));
        String currencyLabel = getCurrencyLabel(type);
        ItemStack fallbackItem = DatabaseManager.getItem(id);

        // Thuế giao dịch: người mua vẫn trả ĐỦ giá niêm yết, nhưng người bán chỉ nhận được
        // (100% - thuế suất)% của giá đó. Thuế suất đọc từ config "tax.money.rate" hoặc
        // "tax.points.rate" (đơn vị %, ví dụ 5.0 = 5%), riêng cho từng loại tiền tệ.
        String taxConfigType = isPoints ? "points" : "money";
        double taxRate = Main.getInstance().getConfig().getDouble("tax." + taxConfigType + ".rate", 0.0);
        // Chặn giá trị cấu hình bất thường (âm hoặc > 100%) để tránh người bán bị âm tiền hoặc nhận thừa.
        taxRate = Math.max(0.0, Math.min(100.0, taxRate));
        double sellerAmount = price * (1.0 - taxRate / 100.0);

        if (isPoints) {
            // MUA BẰNG POINTS: dùng đúng PlayerPointsAPI để trừ Points người mua và cộng
            // Points cho người bán, thay vì (như trước đây) luôn đi qua Vault Economy.
            if (!Main.isPlayerPointsEnabled()) {
                player.sendMessage(LangManager.get("points-disabled"));
                AHGui.open(player);
                return;
            }
            int pointsPrice = (int) Math.round(price);
            int sellerPoints = (int) Math.round(sellerAmount);
            int balance = Main.getPlayerPointsAPI().look(player.getUniqueId());

            if (balance >= pointsPrice) {
                Main.getPlayerPointsAPI().take(player.getUniqueId(), pointsPrice);
                Main.getPlayerPointsAPI().give(UUID.fromString(ownerUUID), sellerPoints);
                completePurchase(player, id, fallbackItem);
                notifyBothParties(player, seller, sellerAmount, currencyLabel, taxRate);
                recordHistory(player, ownerUUID, fallbackItem, price, type);
            } else {
                player.sendMessage(LangManager.get("not-enough-points"));
            }
        } else {
            // MUA BẰNG TIỀN (Vault Economy).
            if (Main.getEconomy().has(player, price)) {
                Main.getEconomy().withdrawPlayer(player, price);
                Main.getEconomy().depositPlayer(seller, sellerAmount);
                completePurchase(player, id, fallbackItem);
                notifyBothParties(player, seller, sellerAmount, currencyLabel, taxRate);
                recordHistory(player, ownerUUID, fallbackItem, price, type);
            } else {
                player.sendMessage(LangManager.get("not-enough-money"));
            }
        }

        AHGui.open(player);
    }

    /**
     * Ghi lại giao dịch vừa hoàn tất vào lịch sử (bảng history), để hiển thị trong HistoryGui.
     * Lưu giá GỐC người mua đã trả (trước thuế) - đây là "giá mua" theo đúng nghĩa của người
     * xem lịch sử, khác với số tiền thực nhận của người bán (đã bị trừ thuế).
     * Số lượng bản ghi giữ lại (retention) khớp với "history.size" trong config.yml.
     */
    private void recordHistory(Player buyer, String sellerUUID, ItemStack item, double grossPrice, String type) {
        int historySize = Main.getInstance().getConfig().getInt("history.size", 54);
        DatabaseManager.recordHistory(buyer.getUniqueId().toString(), buyer.getName(), sellerUUID,
                item, grossPrice, type, historySize);
    }

    /** Trao item GỐC (không dính lore hiển thị của GUI) cho người mua và đánh dấu đã bán trong DB. */
    private void completePurchase(Player buyer, int id, ItemStack fallbackClickedItem) {
        ItemStack purchasedItem = DatabaseManager.getItem(id);
        if (purchasedItem == null) purchasedItem = fallbackClickedItem;
        buyer.getInventory().addItem(purchasedItem);
        try {
            DatabaseManager.updateStatus(id, "sold");
        } catch (SQLException e) { e.printStackTrace(); }
    }

    /**
     * Gửi thông báo cho CẢ HAI bên sau khi giao dịch thành công: người mua nhận "buy-success",
     * người bán nhận "item-sold" kèm số tiền THỰC NHẬN (đã trừ thuế, nếu có) và thuế suất áp dụng.
     * Trước đây chỉ người mua được thông báo; người bán không hề biết item của mình đã được bán
     * cho tới khi tự mở lại GUI. Người bán chỉ nhận được tin nhắn nếu đang online
     * (OfflinePlayer.getPlayer() trả về null nếu offline).
     */
    private void notifyBothParties(Player buyer, OfflinePlayer seller, double sellerAmount, String currencyLabel, double taxRate) {
        buyer.sendMessage(LangManager.get("buy-success"));

        Player onlineSeller = seller.getPlayer();
        if (onlineSeller != null) {
            onlineSeller.sendMessage(LangManager.get("item-sold",
                    "%buyer%", buyer.getName(),
                    "%price%", String.valueOf(sellerAmount),
                    "%currency%", currencyLabel,
                    "%tax_rate%", String.valueOf(taxRate)));
        }
    }

    /** Nhãn hiển thị của loại tiền tệ (money/points), đọc từ config item-display.<type>.currency-label. */
    private String getCurrencyLabel(String type) {
        String configType = "points".equalsIgnoreCase(type) ? "points" : "money";
        ConfigurationSection display = Main.getInstance().getConfig().getConfigurationSection("item-display." + configType);
        // Nhãn mặc định lấy từ lang.yml ("currency-points" / "currency-money") thay vì hard-code "Points"/"Xu".
        String fallback = configType.equals("points") ? LangManager.get("currency-points") : LangManager.get("currency-money");
        return display != null ? display.getString("currency-label", fallback) : fallback;
    }

    private void processRecovery(Player player, ItemStack item) {
        NamespacedKey key = new NamespacedKey(Main.getInstance(), "auction_id");
        if (item.getItemMeta() != null && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.INTEGER)) {
            int id = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);

            // Bảo mật: Đảm bảo chỉ chủ sở hữu mới có quyền hủy bán vật phẩm của mình
            String ownerUUID = DatabaseManager.getOwner(id);
            if (ownerUUID != null && ownerUUID.equals(player.getUniqueId().toString())) {
                try {
                    // SỬA LỖI: trước đây dùng "expired" ở đây, TRÙNG với status mà bộ quét thời gian
                    // dùng khi item tự nhiên hết hạn. Vì CollectionGui và ExpiredGui đều lọc theo cột
                    // status, dùng chung giá trị "expired" khiến item vừa hủy bán hiện NGAY trong cả
                    // Kho vật phẩm hết hạn lẫn Kho thu hồi cùng lúc. Đổi sang "cancelled" - một trạng
                    // thái RIÊNG chỉ dành cho việc chủ động hủy bán - để 2 kho tách biệt hoàn toàn:
                    //   active -> cancelled (shift-click hủy bán) -> hiện ở CollectionGui
                    //   active -> expired   (hết thời gian)        -> hiện ở ExpiredGui
                    DatabaseManager.updateStatus(id, "cancelled");
                    player.sendMessage(LangManager.get("cancel-success"));
                    AHGui.open(player); // Cập nhật lại chợ
                } catch (Exception e) {
                    player.sendMessage(LangManager.get("cancel-error", "%error%", e.getMessage()));
                }
            } else {
                player.sendMessage(LangManager.get("cancel-owner-only"));
            }
        }
    }
}