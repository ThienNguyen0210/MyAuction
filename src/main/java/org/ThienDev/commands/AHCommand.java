package org.ThienDev.commands;

import org.ThienDev.Main;
import org.ThienDev.gui.AHGui;
import org.ThienDev.manager.DatabaseManager;
import org.ThienDev.manager.LangManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class AHCommand implements CommandExecutor, TabCompleter {

    /** Tiền tố quyền dùng để giới hạn số lượng item đang bán, ví dụ: myauction.amount.5 */
    private static final String AMOUNT_PERMISSION_PREFIX = "myauction.amount.";

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(LangManager.get("player-only"));
            return true;
        }

        if (args.length == 0) {
            AHGui.open(player);
        } else if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!player.hasPermission("myauction.reload") && !player.isOp()) {
                player.sendMessage(LangManager.get("no-permission"));
                return true;
            }
            Main.getInstance().reloadConfig();
            LangManager.reload();
            player.sendMessage(LangManager.get("reload-success"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("sell")) {
            try {
                String priceArg = args[1];
                boolean sellWithPoints = priceArg.toLowerCase().endsWith("p");
                String type = sellWithPoints ? "points" : "money";

                if (sellWithPoints) {
                    if (!Main.isPlayerPointsEnabled()) {
                        player.sendMessage(LangManager.get("playerpoints-not-available"));
                        return true;
                    }
                    priceArg = priceArg.substring(0, priceArg.length() - 1);
                }

                double price = Double.parseDouble(priceArg);

                // Giới hạn giá tối thiểu / tối đa, riêng theo từng loại tiền tệ
                // (limits.money.min-price/max-price hoặc limits.points.min-price/max-price)
                double minPrice = Main.getInstance().getConfig().getDouble("limits." + type + ".min-price", 0);
                double maxPrice = Main.getInstance().getConfig().getDouble("limits." + type + ".max-price", Double.MAX_VALUE);

                if (price < minPrice) {
                    player.sendMessage(LangManager.get("price-too-low", "%min%", String.valueOf(minPrice)));
                    return true;
                }
                if (price > maxPrice) {
                    player.sendMessage(LangManager.get("price-too-high", "%max%", String.valueOf(maxPrice)));
                    return true;
                }

                // Phải cầm item hợp lệ trên tay trước khi kiểm tra giới hạn, vì giới hạn tính
                // theo SỐ LƯỢNG ITEM (item.getAmount()), cần biết stack đang cầm lớn bao nhiêu.
                ItemStack item = player.getInventory().getItemInMainHand();
                if (item == null || item.getType().isAir()) {
                    player.sendMessage(LangManager.get("no-item-in-hand"));
                    return true;
                }

                // Giới hạn TỔNG SỐ LƯỢNG ITEM đang bán cùng lúc, dựa trên quyền myauction.amount.<số>
                // (số lớn nhất trong các quyền được cấp cho người chơi). Nếu người chơi không có
                // quyền nào dạng này, dùng giá trị mặc định limits.max-listings-per-player.
                // Giá trị 0 = không giới hạn.
                //
                // SỬA LỖI: trước đây so sánh SỐ LƯỢNG LISTING (getActiveCount - đếm số dòng trong
                // DB) với giới hạn, KHÔNG cộng dồn amount của từng ItemStack. Vì mỗi listing lưu
                // nguyên cả stack (vd: rao bán 1 stack 3 item chỉ tính là "1 listing"), người chơi
                // có quyền myauction.amount.2 vẫn có thể rao bán stack 3, 64... item chỉ trong 1
                // lượt /ah sell mà không bị chặn, và cứ thế lặp lại không giới hạn thực tế số item
                // đang lưu hành. Giờ cộng dồn TỔNG SỐ LƯỢNG ITEM (không phải số listing) của các
                // phiên đang active, cộng thêm số lượng của stack sắp bán, rồi mới so với giới hạn.
                int maxAmount = getMaxListings(player);
                if (maxAmount > 0) {
                    int currentQuantity = DatabaseManager.getActiveItemQuantity(player.getUniqueId().toString());
                    if (currentQuantity + item.getAmount() > maxAmount) {
                        player.sendMessage(LangManager.get("sell-limit-reached", "%limit%", String.valueOf(maxAmount)));
                        return true;
                    }
                }

                String duration = Main.getInstance().getConfig().getString("auction-duration", "7d");
                // Lưu vào SQLite
                DatabaseManager.saveItem(player.getUniqueId().toString(), price, type, item, duration);
                // Xóa item trên tay người chơi
                player.getInventory().setItemInMainHand(null);

                player.sendMessage(LangManager.get("sell-success", "%price%", String.valueOf(price)));
            } catch (NumberFormatException e) {
                player.sendMessage(LangManager.get("invalid-price"));
            } catch (Exception e) {
                player.sendMessage(LangManager.get("sell-error"));
                e.printStackTrace();
            }
        } else {
            player.sendMessage(LangManager.get("sell-usage"));
        }
        return true;
    }

    /**
     * Xác định số lượng item tối đa một người chơi được phép rao bán cùng lúc.
     * Ưu tiên số lớn nhất tìm được trong các quyền "myauction.amount.<n>" mà người chơi có.
     * OP luôn được xem là không giới hạn (trả về 0). Nếu người chơi không có quyền
     * amount nào, dùng giá trị mặc định "limits.max-listings-per-player" trong config.
     * Trả về 0 nghĩa là không giới hạn.
     */
    private int getMaxListings(Player player) {
        if (player.isOp()) return 0;

        int highest = -1;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission().toLowerCase();
            if (!perm.startsWith(AMOUNT_PERMISSION_PREFIX)) continue;

            String suffix = perm.substring(AMOUNT_PERMISSION_PREFIX.length());
            try {
                int amount = Integer.parseInt(suffix);
                if (amount > highest) highest = amount;
            } catch (NumberFormatException ignored) {
                // Bỏ qua các quyền không hợp lệ dạng myauction.amount.<không phải số>
            }
        }

        if (highest >= 0) return highest;
        return Main.getInstance().getConfig().getInt("limits.max-listings-per-player", 5);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            List<String> subCommands = new ArrayList<>(Arrays.asList("sell", "reload"));
            StringUtil.copyPartialMatches(args[0], subCommands, completions);
            Collections.sort(completions);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("sell")) {
            // Gợi ý mức giá mẫu cho người dùng dễ hình dung, không bắt buộc phải chọn
            List<String> priceHints = new ArrayList<>(Arrays.asList("100", "500", "1000", "1000p"));
            StringUtil.copyPartialMatches(args[1], priceHints, completions);
        }

        return completions;
    }
}