package org.ThienDev.manager;

import org.ThienDev.Main;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Quản lý hệ thống đa ngôn ngữ (language) cho plugin.
 * Ngôn ngữ được chọn thông qua khóa "language" trong config.yml (ví dụ: vi, en).
 * File ngôn ngữ tương ứng: lang/lang_<language>.yml (đặt trong resources và
 * được copy ra thư mục plugins/MyAuction/lang/ khi cần).
 */
public class LangManager {

    private static FileConfiguration langConfig;

    /**
     * Tải file ngôn ngữ dựa trên cấu hình "language" trong config.yml.
     * Gọi lại hàm này để reload ngôn ngữ (ví dụ khi dùng /ah reload).
     */
    public static void load() {
        String lang = Main.getInstance().getConfig().getString("language", "vi");
        String fileName = "lang_" + lang + ".yml";

        File langFolder = new File(Main.getInstance().getDataFolder(), "lang");
        if (!langFolder.exists()) langFolder.mkdirs();

        File langFile = new File(langFolder, fileName);

        // Nếu file ngôn ngữ chưa tồn tại trên đĩa, thử copy từ resources ra
        if (!langFile.exists()) {
            InputStream resource = Main.getInstance().getResource("lang/" + fileName);
            if (resource != null) {
                Main.getInstance().saveResource("lang/" + fileName, false);
            }
        }

        if (langFile.exists()) {
            langConfig = YamlConfiguration.loadConfiguration(langFile);
        } else {
            // Không tìm thấy ngôn ngữ được chọn -> dùng lang_vi.yml mặc định đóng gói sẵn
            Main.getInstance().getLogger().warning("Không tìm thấy file ngôn ngữ 'lang_" + lang
                    + ".yml', đang sử dụng ngôn ngữ mặc định (vi).");
            InputStream defaultResource = Main.getInstance().getResource("lang/lang_vi.yml");
            if (defaultResource != null) {
                langConfig = YamlConfiguration.loadConfiguration(new InputStreamReader(defaultResource, StandardCharsets.UTF_8));
            } else {
                langConfig = new YamlConfiguration();
            }
        }
    }

    /** Tải lại file ngôn ngữ (dùng cho /ah reload). */
    public static void reload() {
        load();
    }

    /** Lấy chuỗi theo key, đã dịch mã màu (&). */
    public static String get(String key) {
        if (langConfig == null) load();
        String msg = langConfig.getString(key);
        if (msg == null) msg = "&cMissing lang key: " + key;
        return ChatColor.translateAlternateColorCodes('&', msg);
    }

    /**
     * Lấy chuỗi theo key và thay thế placeholder.
     * Ví dụ: LangManager.get("sell-success", "%price%", "100.0")
     */
    public static String get(String key, String... replacements) {
        String msg = get(key);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            msg = msg.replace(replacements[i], replacements[i + 1]);
        }
        return msg;
    }
}