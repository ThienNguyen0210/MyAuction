package org.ThienDev;

import net.milkbowl.vault.economy.Economy;
import org.ThienDev.commands.AHCommand;
import org.ThienDev.listener.InventoryListener;
import org.ThienDev.manager.DatabaseManager;
import org.ThienDev.manager.LangManager;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

public class Main extends JavaPlugin {

    private static Main instance;
    private static Economy econ = null;
    private static PlayerPointsAPI playerPointsAPI = null;

    public static Main getInstance() {
        return instance;
    }

    public static Economy getEconomy() {
        return econ;
    }

    /** API của PlayerPoints, hoặc null nếu plugin PlayerPoints không được cài. */
    public static PlayerPointsAPI getPlayerPointsAPI() {
        return playerPointsAPI;
    }

    /** True nếu tính năng bán bằng Points (hậu tố "p" trong /ah sell) khả dụng. */
    public static boolean isPlayerPointsEnabled() {
        return playerPointsAPI != null;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();

        // 1. Khởi tạo Vault Economy
        if (!setupEconomy()) {
            getLogger().severe(String.format("[%s] - Vault không tìm thấy!", getDescription().getName()));
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 1b. Khởi tạo PlayerPoints (tuỳ chọn - không bắt buộc). Nếu có, người chơi có thể
        // rao bán bằng Points bằng cách thêm hậu tố "p" vào giá, ví dụ: /ah sell 1000p
        if (setupPlayerPoints()) {
            getLogger().info("Đã tìm thấy PlayerPoints - hỗ trợ rao bán bằng Points (/ah sell <giá>p)!");
        } else {
            getLogger().info("Không tìm thấy PlayerPoints - tính năng rao bán bằng Points sẽ bị vô hiệu hoá.");
        }

        // 2. Khởi tạo kết nối Database
        try {
            DatabaseManager.connect();
            getLogger().info("Database MyAuction đã được kết nối!");
        } catch (Exception e) {
            getLogger().severe("Lỗi kết nối Database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // 2b. Khởi tạo hệ thống ngôn ngữ (đọc key "language" trong config.yml, mặc định "vi")
        LangManager.load();

        // 3. TÁC VỤ TỰ ĐỘNG: Quét item hết hạn mỗi giây để chuyển trạng thái
        // 'active' -> 'expired' gần như ngay lập tức. Vì AHGui tự làm mới mỗi giây
        // (chỉ lấy các item có status = 'active'), item hết hạn sẽ biến mất khỏi
        // chợ và xuất hiện trong Kho vật phẩm hết hạn (ExpiredGui) chỉ trong vòng ~1 giây.
        Bukkit.getScheduler().runTaskTimerAsynchronously(this, () -> {
            try (Connection conn = DriverManager.getConnection("jdbc:sqlite:plugins/MyAuction/data.db");
                 Statement stmt = conn.createStatement()) {

                long now = System.currentTimeMillis();
                // Tự động chuyển status từ 'active' sang 'expired' nếu đã hết thời gian
                stmt.executeUpdate("UPDATE auctions SET status = 'expired' WHERE status = 'active' AND expiry_timestamp < " + now);

            } catch (Exception e) {
                getLogger().warning("Lỗi khi chạy trình quét item hết hạn: " + e.getMessage());
            }
        }, 0L, 20L); // 20 ticks = 1 giây (trước đây là 600 ticks = 30 giây)

        // 4. Đăng ký sự kiện và lệnh
        getServer().getPluginManager().registerEvents(new InventoryListener(), this);
        if (getCommand("ah") != null) {
            AHCommand ahCommand = new AHCommand();
            getCommand("ah").setExecutor(ahCommand);
            getCommand("ah").setTabCompleter(ahCommand);
        }

        getLogger().info("Plugin MyAuction đã khởi động thành công!");
    }

    private boolean setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) return false;
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) return false;
        econ = rsp.getProvider();
        return econ != null;
    }

    private boolean setupPlayerPoints() {
        Plugin pp = getServer().getPluginManager().getPlugin("PlayerPoints");
        if (!(pp instanceof PlayerPoints)) return false;
        playerPointsAPI = ((PlayerPoints) pp).getAPI();
        return playerPointsAPI != null;
    }

    @Override
    public void onDisable() {
        DatabaseManager.disconnect();
        getLogger().info("Plugin MyAuction đã tắt!");
    }
}