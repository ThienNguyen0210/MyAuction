package org.ThienDev.manager;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.yaml.snakeyaml.external.biz.base64Coder.Base64Coder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class DatabaseManager {
    private static Connection connection;

    public static void connect() throws SQLException {
        File folder = new File("plugins/MyAuction");
        if (!folder.exists()) folder.mkdirs();

        connection = DriverManager.getConnection("jdbc:sqlite:plugins/MyAuction/data.db");

        try (Statement stmt = connection.createStatement()) {
            // Cập nhật cấu trúc bảng để bao gồm expiry_timestamp
            stmt.execute("CREATE TABLE IF NOT EXISTS auctions(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "owner TEXT, " +
                    "price DOUBLE, " +
                    "type TEXT DEFAULT 'money', " +
                    "status TEXT DEFAULT 'active', " +
                    "item TEXT, " +
                    "expiry_timestamp BIGINT DEFAULT 0)"); // Thêm cột này

            // Bảng lưu lịch sử giao dịch đã hoàn tất, phục vụ HistoryGui.
            // item lưu dạng base64 y hệt bảng auctions, để giữ nguyên lore/model-id gốc.
            stmt.execute("CREATE TABLE IF NOT EXISTS history(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "buyer_uuid TEXT, " +
                    "buyer_name TEXT, " +
                    "seller_uuid TEXT, " +
                    "item TEXT, " +
                    "price DOUBLE, " +
                    "type TEXT DEFAULT 'money', " +
                    "purchase_timestamp BIGINT DEFAULT 0)");
        }
    }

    // Kiểm tra kết nối trước khi thực hiện truy vấn
    private static void checkConnection() throws SQLException {
        if (connection == null || connection.isClosed()) {
            connect();
        }
    }

    public static void saveItem(String owner, double price, ItemStack item, String durationStr) throws Exception {
        saveItem(owner, price, "money", item, durationStr);
    }

    public static void saveItem(String owner, double price, String type, ItemStack item, String durationStr) throws Exception {
        checkConnection();
        String base64 = itemToBase64(item);

        // Tính toán thời gian hết hạn dựa trên durationStr (ví dụ: "7d", "5s")
        long expiryTime = System.currentTimeMillis() + parseTime(durationStr);

        String sql = "INSERT INTO auctions(owner, price, type, status, item, expiry_timestamp) VALUES(?,?,?,?,?,?)";

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, owner);
            ps.setDouble(2, price);
            ps.setString(3, type);
            ps.setString(4, "active");
            ps.setString(5, base64);
            ps.setLong(6, expiryTime); // Lưu thời gian hết hạn
            ps.executeUpdate();
        }
    }

    public static void updateStatus(int id, String status) throws SQLException {
        checkConnection();
        String sql = "UPDATE auctions SET status = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /**
     * Lấy lại ItemStack GỐC (nguyên bản, không có lore hiển thị như "HẾT HẠN")
     * được lưu trong DB theo id. Dùng khi trả item thực tế cho người chơi
     * (mua, thu hồi, nhận lại đồ hết hạn...) để tránh việc item bị dính lore
     * chỉ dùng cho mục đích hiển thị trong GUI.
     */
    public static ItemStack getItem(int id) {
        try {
            checkConnection();
            String sql = "SELECT item FROM auctions WHERE id = ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return base64ToItem(rs.getString("item"));
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    public static String itemToBase64(ItemStack item) throws Exception {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             BukkitObjectOutputStream dataOut = new BukkitObjectOutputStream(out)) {
            dataOut.writeObject(item);
            return Base64Coder.encodeLines(out.toByteArray());
        }
    }

    public static ItemStack base64ToItem(String data) throws Exception {
        try (ByteArrayInputStream in = new ByteArrayInputStream(Base64Coder.decodeLines(data));
             BukkitObjectInputStream dataIn = new BukkitObjectInputStream(in)) {
            return (ItemStack) dataIn.readObject();
        }
    }

    public static void disconnect() {
        try {
            if (connection != null && !connection.isClosed()) connection.close();
        } catch (SQLException e) { e.printStackTrace(); }
    }
    public static double getPrice(int id) {
        try {
            checkConnection();
            String sql = "SELECT price FROM auctions WHERE id = ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, id);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return rs.getDouble("price");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 0.0;
    }

    /** Số lượng vật phẩm đang được rao bán (status = 'active') của một người chơi. */
    public static int getActiveCount(String owner) {
        try {
            checkConnection();
            String sql = "SELECT COUNT(*) AS cnt FROM auctions WHERE owner = ? AND status = 'active'";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, owner);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return rs.getInt("cnt");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    /**
     * TỔNG SỐ LƯỢNG ITEM (cộng dồn item.getAmount() của từng ItemStack, không phải số dòng/listing)
     * đang được rao bán "active" của một người chơi. Dùng để kiểm tra giới hạn myauction.amount.<n>
     * đúng theo nghĩa "số lượng item", tránh trường hợp rao bán 1 stack nhiều item chỉ tính là
     * 1 listing rồi lách qua giới hạn (xem AHCommand để biết chi tiết bug đã sửa).
     */
    public static int getActiveItemQuantity(String owner) {
        int total = 0;
        try {
            checkConnection();
            String sql = "SELECT item FROM auctions WHERE owner = ? AND status = 'active'";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, owner);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        try {
                            ItemStack item = base64ToItem(rs.getString("item"));
                            if (item != null) total += item.getAmount();
                        } catch (Exception ignored) {
                            // Bỏ qua 1 bản ghi lỗi định dạng (nếu có), không để nó làm hỏng cả phép đếm
                        }
                    }
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return total;
    }

    /** Xóa hẳn 1 dòng đấu giá khỏi DB, dùng sau khi người chơi đã nhận lại item hết hạn. */
    public static void deleteAuction(int id) {
        try {
            checkConnection();
            String sql = "DELETE FROM auctions WHERE id = ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    /** Số vật phẩm đang chờ trong Kho thu hồi (status = 'cancelled') của 1 người chơi. */
    public static int getCancelledCount(String owner) {
        try {
            checkConnection();
            String sql = "SELECT COUNT(*) AS cnt FROM auctions WHERE owner = ? AND status = 'cancelled'";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, owner);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return rs.getInt("cnt");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    /** Số vật phẩm đang chờ trong Kho vật phẩm hết hạn (status = 'expired') của 1 người chơi. */
    public static int getExpiredCount(String owner) {
        try {
            checkConnection();
            String sql = "SELECT COUNT(*) AS cnt FROM auctions WHERE owner = ? AND status = 'expired'";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, owner);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return rs.getInt("cnt");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    public static String getType(int id) {
        try {
            checkConnection();
            String sql = "SELECT type FROM auctions WHERE id = ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, id);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return rs.getString("type");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return "money";
    }

    public static String getOwner(int id) {
        try {
            checkConnection();
            String sql = "SELECT owner FROM auctions WHERE id = ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, id);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return rs.getString("owner");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    /**
     * Trạng thái hiện tại của 1 phiên đấu giá ('active', 'sold', 'cancelled', 'expired'...),
     * hoặc null nếu không tìm thấy id. Dùng để xác thực lại một item vẫn còn đang bán (active)
     * ngay TRƯỚC khi hoàn tất giao dịch - cần thiết vì ConfirmGui tạo ra một khoảng trễ giữa
     * lúc người chơi bấm vào item và lúc họ bấm "Xác nhận mua", trong lúc đó item có thể đã
     * bị người khác mua, người bán hủy bán, hoặc đã hết hạn.
     */
    public static String getStatus(int id) {
        try {
            checkConnection();
            String sql = "SELECT status FROM auctions WHERE id = ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setInt(1, id);
                ResultSet rs = ps.executeQuery();
                if (rs.next()) return rs.getString("status");
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }
    public static long parseTime(String time) {
        long multiplier = 1000; // base in milliseconds
        if (time.endsWith("s")) multiplier *= 1;
        else if (time.endsWith("m")) multiplier *= 60;
        else if (time.endsWith("h")) multiplier *= 3600;
        else if (time.endsWith("d")) multiplier *= 86400;
        else if (time.endsWith("w")) multiplier *= 604800;

        return Long.parseLong(time.replaceAll("[^0-9]", "")) * multiplier;
    }

    /** Một bản ghi trong lịch sử giao dịch, dùng để hiển thị trong HistoryGui. */
    public static class HistoryEntry {
        public final String buyerName;
        public final ItemStack item;
        public final double price;
        public final String type;
        public final long purchaseTimestamp;

        public HistoryEntry(String buyerName, ItemStack item, double price, String type, long purchaseTimestamp) {
            this.buyerName = buyerName;
            this.item = item;
            this.price = price;
            this.type = type;
            this.purchaseTimestamp = purchaseTimestamp;
        }
    }

    /**
     /**
     * Ghi lại 1 giao dịch đã hoàn tất vào bảng history, và dọn bớt các bản ghi cũ hơn của
     * CÙNG NGƯỜI BÁN để bảng không phình to vô hạn - mỗi người bán chỉ giữ lại đúng
     * retentionLimit bản ghi mới nhất của riêng họ, khớp với số slot cấu hình cho HistoryGui
     * (history.size trong config.yml). Lịch sử của người bán khác không bị ảnh hưởng.
     */
    public static void recordHistory(String buyerUUID, String buyerName, String sellerUUID,
                                     ItemStack item, double price, String type, int retentionLimit) {
        try {
            checkConnection();
            String base64 = itemToBase64(item);

            String sql = "INSERT INTO history(buyer_uuid, buyer_name, seller_uuid, item, price, type, purchase_timestamp) " +
                    "VALUES(?,?,?,?,?,?,?)";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, buyerUUID);
                ps.setString(2, buyerName);
                ps.setString(3, sellerUUID);
                ps.setString(4, base64);
                ps.setDouble(5, price);
                ps.setString(6, type);
                ps.setLong(7, System.currentTimeMillis());
                ps.executeUpdate();
            }

            if (retentionLimit > 0) {
                String trimSql = "DELETE FROM history WHERE seller_uuid = ? AND id NOT IN " +
                        "(SELECT id FROM history WHERE seller_uuid = ? ORDER BY id DESC LIMIT ?)";
                try (PreparedStatement ps = connection.prepareStatement(trimSql)) {
                    ps.setString(1, sellerUUID);
                    ps.setString(2, sellerUUID);
                    ps.setInt(3, retentionLimit);
                    ps.executeUpdate();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Lấy tối đa `limit` giao dịch gần đây nhất MÀ sellerUUID là người bán, mới nhất trước -
     * dùng để đổ vào HistoryGui. Đây là lịch sử "ai đã mua item của tôi", không phải lịch sử
     * mua hàng của người xem.
     */
    public static List<HistoryEntry> getRecentHistory(String sellerUUID, int limit) {
        List<HistoryEntry> list = new ArrayList<>();
        try {
            checkConnection();
            String sql = "SELECT buyer_name, item, price, type, purchase_timestamp FROM history " +
                    "WHERE seller_uuid = ? ORDER BY id DESC LIMIT ?";
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, sellerUUID);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String buyerName = rs.getString("buyer_name");
                        ItemStack item = base64ToItem(rs.getString("item"));
                        double price = rs.getDouble("price");
                        String type = rs.getString("type");
                        long ts = rs.getLong("purchase_timestamp");
                        list.add(new HistoryEntry(buyerName, item, price, type, ts));
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return list;
    }
}