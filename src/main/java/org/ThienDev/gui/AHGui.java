package org.ThienDev.gui;

import org.ThienDev.Main;
import org.ThienDev.manager.DatabaseManager;
import org.ThienDev.manager.LangManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AHGui {

    /** Số item hiển thị mỗi trang (slot 0-44, hàng cuối 45-53 dành cho nút chức năng). */
    private static final int ITEMS_PER_PAGE = 45;

    /** Trang hiện tại mà mỗi người chơi đang xem, dùng lại khi task tự làm mới mỗi giây. */
    private static final Map<UUID, Integer> playerPage = new ConcurrentHashMap<>();

    /**
     * Thứ tự sắp xếp hiện tại của mỗi người chơi: true = mới nhất trước (mặc định),
     * false = cũ nhất trước. Đổi qua nút "sort-button" (mặc định slot 50).
     */
    private static final Map<UUID, Boolean> newestFirst = new ConcurrentHashMap<>();

    /** Namespaced key dùng để đánh dấu chức năng của một nút trong GUI (để InventoryListener xử lý click). */
    private static final String ACTION_KEY_NAME = "gui_action";

    public static void open(Player player) {
        open(player, playerPage.getOrDefault(player.getUniqueId(), 0));
    }

    public static void open(Player player, int page) {
        if (page < 0) page = 0;
        playerPage.put(player.getUniqueId(), page);

        String title = Main.getInstance().getConfig().getString("gui-title.auction-house", "§lAuction House");
        Inventory gui = Bukkit.createInventory(null, 54, ChatColor.translateAlternateColorCodes('&', title));

        NamespacedKey actionKey = new NamespacedKey(Main.getInstance(), ACTION_KEY_NAME);

        // Vẽ viền
        ItemStack blackGlass = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta glassMeta = blackGlass.getItemMeta();
        glassMeta.setDisplayName(" ");
        blackGlass.setItemMeta(glassMeta);
        for (int i = 45; i <= 53; i++) gui.setItem(i, blackGlass);

        player.openInventory(gui);
        refreshGui(player, gui, page, actionKey);

        // Bắt đầu task cập nhật mỗi giây
        new BukkitRunnable() {
            @Override
            public void run() {
                if (player.getOpenInventory().getTopInventory().equals(gui)) {
                    refreshGui(player, gui, playerPage.getOrDefault(player.getUniqueId(), 0), actionKey);
                } else {
                    this.cancel(); // Hủy task khi người chơi đóng GUI
                }
            }
        }.runTaskTimerAsynchronously(Main.getInstance(), 20L, 20L);
    }

    /**
     * Vẽ lại các nút chức năng (kèm số lượng %count% cập nhật theo thời gian thực)
     * và danh sách vật phẩm của trang hiện tại. Được gọi cả khi mở GUI lần đầu lẫn
     * mỗi lần task làm mới mỗi giây, để nút "Kho thu hồi" / "Kho vật phẩm hết hạn"
     * luôn phản ánh đúng số lượng hiện có của người chơi.
     */
    private static void refreshGui(Player player, Inventory gui, int page, NamespacedKey actionKey) {
        String owner = player.getUniqueId().toString();
        int collectionCount = DatabaseManager.getCancelledCount(owner);
        int expiredCount = DatabaseManager.getExpiredCount(owner);

        // Tất cả nút chức năng đều lấy slot/material/tên/lore từ config, có thể tuỳ biến hoàn toàn.
        // %count% trong lore sẽ được thay bằng số lượng vật phẩm tương ứng của người chơi.
        placeConfiguredButton(gui, "buttons.collection-button", 49, Material.CHEST, "&6Kho thu hồi", actionKey, "collection", collectionCount);
        placeConfiguredButton(gui, "buttons.expired-button", 48, Material.POISONOUS_POTATO, "&dKho vật phẩm hết hạn", actionKey, "expired", expiredCount);
        placeConfiguredButton(gui, "buttons.history-button", 46, Material.BOOK, "&eLịch sử giao dịch", actionKey, "history",
                Main.getInstance().getConfig().getInt("history.size", 54));
        placeConfiguredButton(gui, "buttons.prev-page-button", 45, Material.ARROW, "&eTrang trước", actionKey, "prev-page", 0);
        placeConfiguredButton(gui, "buttons.next-page-button", 53, Material.ARROW, "&eTrang sau", actionKey, "next-page", 0);
        placeSortButton(gui, actionKey, isNewestFirst(player.getUniqueId()));

        loadAuctions(gui, page, isNewestFirst(player.getUniqueId()));
    }

    /** True nếu người chơi đang xem theo thứ tự mới nhất trước (mặc định). */
    private static boolean isNewestFirst(UUID uuid) {
        return newestFirst.getOrDefault(uuid, true);
    }

    /**
     * Đảo ngược thứ tự sắp xếp hiện tại của người chơi (mới nhất trước <-> cũ nhất trước)
     * và mở lại GUI từ trang đầu tiên, vì thứ tự đổi khiến vị trí các trang cũ không còn
     * ý nghĩa. Gọi từ InventoryListener khi người chơi bấm nút sắp xếp.
     */
    public static void toggleSort(Player player) {
        UUID uuid = player.getUniqueId();
        newestFirst.put(uuid, !isNewestFirst(uuid));
        open(player, 0);
    }

    /**
     * Nút "slot 50" để đảo thứ tự hiển thị giữa mới nhất trước / cũ nhất trước. Tên và lore
     * hỗ trợ biến %order%, được thay bằng trạng thái sắp xếp hiện tại để người chơi biết
     * đang xem theo chiều nào.
     */
    private static void placeSortButton(Inventory gui, NamespacedKey actionKey, boolean newestFirstNow) {
        int slot = Main.getInstance().getConfig().getInt("buttons.sort-button.slot", 50);
        Material material = Material.getMaterial(Main.getInstance().getConfig().getString("buttons.sort-button.material", "HOPPER"));
        if (material == null) material = Material.HOPPER;

        // Đọc từ lang.yml (khóa "sort-order-newest" / "sort-order-oldest") thay vì hard-code,
        // để admin có thể tuỳ chỉnh/dịch nhãn này mà không cần sửa code.
        String orderLabel = newestFirstNow ? LangManager.get("sort-order-newest") : LangManager.get("sort-order-oldest");

        String name = ChatColor.translateAlternateColorCodes('&',
                Main.getInstance().getConfig().getString("buttons.sort-button.name", "&bSắp xếp: &f%order%")
                        .replace("%order%", orderLabel));

        List<String> loreLines = Main.getInstance().getConfig().getStringList("buttons.sort-button.lore");
        List<String> lore = new ArrayList<>();
        for (String line : loreLines) {
            lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%order%", orderLabel)));
        }

        gui.setItem(slot, createButton(name, material, actionKey, "sort-toggle", lore));
    }

    /** Chuyển người chơi sang trang kế tiếp (gọi từ InventoryListener khi bấm nút "Trang sau"). */
    public static void nextPage(Player player) {
        int page = playerPage.getOrDefault(player.getUniqueId(), 0);
        open(player, page + 1);
    }

    /** Quay lại trang trước (gọi từ InventoryListener khi bấm nút "Trang trước"). Không lùi dưới trang 0. */
    public static void previousPage(Player player) {
        int page = playerPage.getOrDefault(player.getUniqueId(), 0);
        open(player, Math.max(0, page - 1));
    }

    /**
     * Đặt một nút chức năng vào GUI, đọc slot/material/tên/lore từ config theo đường dẫn configPath,
     * và gắn kèm PersistentDataContainer "gui_action" = action để InventoryListener nhận diện được
     * loại nút khi người chơi click (thay vì phải đoán qua slot cố định).
     *
     * Lore của nút được đọc từ configPath + ".lore" (danh sách chuỗi trong config.yml) và có thể
     * tuỳ biến hoàn toàn, bao gồm biến %count% - sẽ được thay bằng giá trị count truyền vào
     * (ví dụ: số vật phẩm đang chờ trong Kho thu hồi / Kho vật phẩm hết hạn của người chơi).
     */
    private static void placeConfiguredButton(Inventory gui, String configPath, int defaultSlot,
                                              Material defaultMaterial, String defaultName,
                                              NamespacedKey actionKey, String action, int count) {
        int slot = Main.getInstance().getConfig().getInt(configPath + ".slot", defaultSlot);
        Material material = Material.getMaterial(Main.getInstance().getConfig().getString(configPath + ".material", defaultMaterial.name()));
        if (material == null) material = defaultMaterial;
        String name = ChatColor.translateAlternateColorCodes('&',
                Main.getInstance().getConfig().getString(configPath + ".name", defaultName));

        List<String> loreLines = Main.getInstance().getConfig().getStringList(configPath + ".lore");
        List<String> lore = new ArrayList<>();
        for (String line : loreLines) {
            lore.add(ChatColor.translateAlternateColorCodes('&', line.replace("%count%", String.valueOf(count))));
        }

        gui.setItem(slot, createButton(name, material, actionKey, action, lore));
    }

    private static void loadAuctions(Inventory gui, int page, boolean newestFirstOrder) {
        NamespacedKey key = new NamespacedKey(Main.getInstance(), "auction_id");

        // SỬA LỖI FLICKER: trước đây code xoá toàn bộ 45 slot (setItem(i, null)) RỒI MỚI
        // chạy truy vấn DB. Vì truy vấn DB có độ trễ I/O thực sự (đặc biệt khi chạy async
        // mỗi giây), người chơi sẽ thấy cả trang trống rỗng trong khoảng thời gian đó rồi
        // item mới "hiện lại" - tạo cảm giác nhấp nháy/biến mất-xuất hiện mỗi lần GUI làm mới,
        // đặc biệt dễ thấy ngay sau khi vừa bán một item.
        // Cách khắc phục: build toàn bộ danh sách item MỚI trong bộ nhớ trước, chỉ ghi vào
        // inventory SAU KHI đã có đầy đủ dữ liệu - không còn khoảng trống "rỗng" nào cả.
        List<ItemStack> newItems = new ArrayList<>();

        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:plugins/MyAuction/data.db");
             Statement stmt = conn.createStatement()) {

            // ĐỒNG BỘ: Cập nhật trạng thái các item đã hết hạn NGAY TRƯỚC khi tải danh sách,
            // trong cùng một lượt làm mới GUI. Nhờ vậy item hết hạn sẽ biến mất khỏi AHGui
            // và có mặt trong Kho vật phẩm hết hạn (ExpiredGui) ngay tại đúng thời điểm này,
            // thay vì phụ thuộc vào một tác vụ quét nền chạy lệch nhịp với GUI.
            long now = System.currentTimeMillis();
            stmt.executeUpdate("UPDATE auctions SET status = 'expired' WHERE status = 'active' AND expiry_timestamp < " + now);

            // ORDER BY id DESC/ASC: id tự tăng nên id lớn hơn = mới đăng bán gần đây hơn.
            // Chiều sắp xếp lấy theo lựa chọn hiện tại của người chơi (nút "sort-button"),
            // mặc định mới nhất trước - item vừa rao bán sẽ luôn xuất hiện ở slot đầu tiên.
            String orderDirection = newestFirstOrder ? "DESC" : "ASC";
            String sql = "SELECT id, owner, price, type, item, expiry_timestamp FROM auctions " +
                    "WHERE status = 'active' ORDER BY id " + orderDirection + " LIMIT ? OFFSET ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, ITEMS_PER_PAGE);
                ps.setInt(2, page * ITEMS_PER_PAGE);

                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int id = rs.getInt("id");
                        String ownerUUID = rs.getString("owner");
                        double price = rs.getDouble("price");
                        String type = rs.getString("type");
                        String base64 = rs.getString("item");
                        long expiry = rs.getLong("expiry_timestamp");

                        ItemStack item = DatabaseManager.base64ToItem(base64);
                        ItemMeta meta = item.getItemMeta();
                        if (meta != null) {
                            meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, id);

                            // "points" hoặc "money" -> tra cứu định dạng riêng trong config,
                            // mặc định về "money" nếu type không xác định (dữ liệu cũ).
                            String configType = "points".equalsIgnoreCase(type) ? "points" : "money";
                            ConfigurationSection display = Main.getInstance().getConfig()
                                    .getConfigurationSection("item-display." + configType);

                            OfflinePlayer seller = Bukkit.getOfflinePlayer(UUID.fromString(ownerUUID));
                            String sellerName = seller.getName() != null ? seller.getName() : "Unknown";
                            String timeLeft = getTimeLeft(expiry);
                            // Nhãn tiền tệ mặc định (khi item-display.<type>.currency-label chưa được cấu hình)
                            // lấy từ lang.yml ("currency-points" / "currency-money") thay vì hard-code "Points"/"Xu".
                            String defaultCurrencyLabel = configType.equals("points")
                                    ? LangManager.get("currency-points")
                                    : LangManager.get("currency-money");
                            String currencyLabel = display != null
                                    ? display.getString("currency-label", defaultCurrencyLabel)
                                    : defaultCurrencyLabel;

                            // Đặt lại tên hiển thị: [biểu tượng riêng của loại tiền] + tên gốc của item,
                            // để người chơi phân biệt ngay item nào đang bán bằng Points/Money mà
                            // không cần đổi Material gốc của item (vẫn giữ đúng item thật).
                            String symbol = display != null ? display.getString("symbol", "") : "";
                            String nameColor = display != null ? display.getString("name-color", "&f") : "&f";
                            String baseName = meta.hasDisplayName() ? meta.getDisplayName() : formatMaterialName(item.getType());
                            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', nameColor + symbol + baseName));

                            List<String> configLoreLines = (display != null && display.isList("lore"))
                                    ? display.getStringList("lore")
                                    : Main.getInstance().getConfig().getStringList("item-lore"); // dự phòng cho config cũ

                            // Giữ lại lore GỐC của item (vd: mô tả riêng, hiệu ứng...) thay vì ghi đè
                            // hoàn toàn, rồi nối thêm lore thông tin rao bán (giá/thời gian/người bán)
                            // ở phía dưới, để người chơi vẫn thấy đầy đủ mô tả gốc của item khi xem
                            // trong chợ đấu giá.
                            List<String> lore = new ArrayList<>();
                            if (meta.hasLore() && meta.getLore() != null) {
                                lore.addAll(meta.getLore());
                                if (!configLoreLines.isEmpty()) lore.add(""); // dòng trống ngăn cách
                            }
                            for (String line : configLoreLines) {
                                lore.add(ChatColor.translateAlternateColorCodes('&', line
                                        .replace("%price%", String.valueOf(price))
                                        .replace("%currency%", currencyLabel)
                                        .replace("%type%", type)
                                        .replace("%owner%", sellerName)
                                        .replace("%time_left%", timeLeft)));
                            }
                            meta.setLore(lore);

                            // Hiệu ứng phát sáng (glow) riêng cho từng loại tiền tệ, ví dụ để làm nổi
                            // bật item bán bằng Points. Không hiển thị dòng enchant trong tooltip.
                            boolean glow = display != null && display.getBoolean("glow", false);
                            if (glow) {
                                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                            } else {
                                meta.removeEnchant(Enchantment.UNBREAKING);
                            }

                            item.setItemMeta(meta);
                        }
                        newItems.add(item);
                    }
                }
            }
        } catch (Exception e) {
            // Không cần gửi msg ở đây vì task chạy async; giữ nguyên item đang hiển thị
            // thay vì xoá trắng GUI, để tránh flicker do một lỗi DB tạm thời.
            return;
        }

        // Ghi toàn bộ trang mới vào inventory trong một lượt duy nhất, sau khi đã có sẵn
        // đầy đủ dữ liệu trong bộ nhớ. Với các slot vượt quá số item mới (trang ngắn hơn
        // trang trước), set về null để dọn sạch item cũ còn sót lại.
        for (int slot = 0; slot < ITEMS_PER_PAGE; slot++) {
            gui.setItem(slot, slot < newItems.size() ? newItems.get(slot) : null);
        }
    }

    private static String getTimeLeft(long expiry) {
        long remaining = expiry - System.currentTimeMillis();
        if (remaining <= 0) return "§cĐã hết hạn";

        long days = remaining / 86400000;
        long hours = (remaining % 86400000) / 3600000;
        long minutes = (remaining % 3600000) / 60000;
        long seconds = (remaining % 60000) / 1000;

        return "§aCòn lại: " + days + "d " + hours + "h " + minutes + "m " + seconds + "s";
    }

    /** Chuyển tên Material (vd: DIAMOND_SWORD) thành dạng dễ đọc ("Diamond Sword"). */
    private static String formatMaterialName(Material material) {
        String[] parts = material.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1)).append(' ');
        }
        return sb.toString().trim();
    }

    private static ItemStack createButton(String name, Material mat, NamespacedKey actionKey, String action, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        if (lore != null && !lore.isEmpty()) meta.setLore(lore);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        item.setItemMeta(meta);
        return item;
    }
}