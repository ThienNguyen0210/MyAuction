# MyAuction

Plugin chợ đấu giá (Auction House) cho máy chủ Minecraft (Spigot/Paper), hỗ trợ bán bằng **tiền
(Vault Economy)** hoặc **Points (PlayerPoints)**, có thuế giao dịch, xác nhận mua hàng, sắp xếp,
lịch sử giao dịch, và toàn bộ giao diện/nội dung đều có thể tuỳ biến qua `config.yml` và `lang/`.

---

## Tính năng

- **Chợ đấu giá (AHGui)** - GUI 54 ô, hiển thị các item đang được rao bán, tự làm mới mỗi giây.
- **Bán bằng tiền hoặc Points** - `/ah sell 100` (tiền) hoặc `/ah sell 100p` (Points, cần cài
  PlayerPoints).
- **Xác nhận mua hàng (ConfirmGui)** - bấm vào item không mua ngay, mà mở GUI xác nhận với nút
  xanh (mua) / đỏ (hủy), tránh mua nhầm.
- **Thuế giao dịch (tax)** - trừ riêng theo % cho từng loại tiền tệ (money/points); người mua
  luôn trả đủ giá niêm yết, người bán nhận phần còn lại sau thuế.
- **Sắp xếp (sort)** - nút đảo chiều hiển thị mới nhất trước / cũ nhất trước.
- **Lịch sử giao dịch (HistoryGui)** - mỗi người chơi xem được các giao dịch mà **họ là người
  bán** (ai đã mua item của mình, mua lúc nào, giá bao nhiêu).
- **Kho thu hồi (CollectionGui)** - item bị chủ tự hủy bán (shift-click) được chuyển vào đây để
  nhận lại.
- **Kho vật phẩm hết hạn (ExpiredGui)** - item hết thời gian rao bán tự động chuyển vào đây,
  quét mỗi giây nên gần như tức thời.
- **Đa ngôn ngữ** - toàn bộ tin nhắn/lore đọc từ `plugins/MyAuction/lang/lang_<language>.yml`.
- **Tuỳ biến toàn diện qua config** - vị trí/tên/material/lore của mọi nút bấm, tiêu đề GUI, lore
  hiển thị item theo từng loại tiền tệ, đều đọc từ `config.yml`, không cần sửa code.
- **Giới hạn rao bán** - giới hạn tổng số lượng item một người chơi được rao bán cùng lúc, theo
  quyền `myauction.amount.<n>` hoặc giá trị mặc định trong config.
- **Lưu trữ SQLite** - dữ liệu đấu giá và lịch sử lưu tại `plugins/MyAuction/data.db`.

---

## Yêu cầu (Dependencies)

| Plugin | Bắt buộc? | Vai trò |
|---|---|---|
| [Vault](https://www.spigotmc.org/resources/vault.34315/) | **Bắt buộc** | Xử lý giao dịch bằng tiền (Economy) |
| Một plugin Economy tương thích Vault (EssentialsX, CMI...) | **Bắt buộc** | Cung cấp Economy cho Vault |
| [PlayerPoints](https://www.spigotmc.org/resources/playerpoints.80745/) | Tuỳ chọn | Bật tính năng bán bằng Points (`/ah sell <giá>p`) |

Nếu không cài Vault (hoặc không có Economy provider), plugin sẽ tự vô hiệu hoá khi khởi động.
Nếu không cài PlayerPoints, tính năng bán/mua bằng Points sẽ bị tắt (người chơi sẽ nhận thông báo
tương ứng khi cố dùng).

---

## Cài đặt

1. Đặt file `.jar` của plugin vào thư mục `plugins/`.
2. Khởi động server 1 lần để plugin tự sinh `config.yml` và
   `plugins/MyAuction/lang/lang_vi.yml`.
3. Chỉnh `config.yml` theo ý muốn (xem phần **Cấu hình** bên dưới).
4. Chạy `/ah reload` hoặc khởi động lại server để áp dụng thay đổi.

---

## Lệnh

| Lệnh | Mô tả | Quyền |
|---|---|---|
| `/ah` | Mở chợ đấu giá | Không yêu cầu |
| `/ah sell <giá>` | Rao bán item đang cầm trên tay bằng **tiền** | Không yêu cầu |
| `/ah sell <giá>p` | Rao bán item đang cầm trên tay bằng **Points** (cần PlayerPoints) | Không yêu cầu |
| `/ah reload` | Tải lại `config.yml` và file ngôn ngữ | `myauction.reload` hoặc OP |

**Ví dụ:** `/ah sell 500` (bán 500 Xu), `/ah sell 500p` (bán 500 Points).

---

## Quyền (Permissions)

| Quyền | Mô tả |
|---|---|
| `myauction.reload` | Cho phép dùng `/ah reload` |
| `myauction.amount.<n>` | Giới hạn tổng số lượng item người chơi được rao bán cùng lúc là `<n>` (vd: `myauction.amount.10`). Nếu có nhiều quyền dạng này, số **lớn nhất** được ưu tiên. OP luôn không giới hạn. |

Nếu người chơi không có quyền `myauction.amount.<n>` nào, giới hạn mặc định lấy từ
`limits.max-listings-per-player` trong `config.yml`.

> **Lưu ý:** giới hạn tính theo **tổng số lượng item** (cộng dồn `amount` của từng stack đang
> rao bán), không phải số lượng "listing"/dòng rao bán. Ví dụ giới hạn = 2 thì không thể rao bán
> 1 stack 3 item, kể cả khi đó là listing đầu tiên.

---

## Cách hoạt động

### Luồng mua hàng
1. Người chơi click vào item trong AHGui → mở **ConfirmGui** (không mua ngay).
2. Bấm nút xanh **"Xác nhận mua"** → hệ thống đọc lại giá/trạng thái mới nhất từ DB (đề phòng
   item đã bị bán/hủy/hết hạn trong lúc chờ xác nhận), trừ tiền/Points người mua, cộng cho người
   bán (sau khi trừ thuế nếu có), trao item gốc cho người mua, ghi lại lịch sử giao dịch.
3. Bấm nút đỏ **"Hủy"** → quay lại AHGui, không có gì xảy ra.

### Luồng hủy bán (thu hồi)
- Shift-click vào item của chính mình trong AHGui → item chuyển sang trạng thái `cancelled` và
  xuất hiện trong **Kho thu hồi**, nơi chủ sở hữu có thể nhận lại nguyên bản.

### Luồng hết hạn
- Mỗi giây, một tác vụ nền quét toàn bộ item `active` đã quá `expiry_timestamp` và chuyển sang
  trạng thái `expired`. Item hết hạn biến mất khỏi AHGui và xuất hiện trong **Kho vật phẩm hết
  hạn** để chủ sở hữu nhận lại.

### Thuế giao dịch
- Người mua luôn trả **đủ giá niêm yết**.
- Người bán chỉ nhận `giá * (1 - thuế/100)`, thuế đọc riêng theo loại tiền tệ
  (`tax.money.rate` / `tax.points.rate`, đơn vị %). Phần thuế bị trừ không cộng cho ai (đóng vai
  trò "phí sàn").

---

## Cấu hình (`config.yml`)

| Khóa | Mô tả |
|---|---|
| `language` | Mã ngôn ngữ (khớp với `lang_<language>.yml`), ví dụ `vi`, `en` |
| `auction-duration` | Thời gian rao bán mặc định nếu không chỉ định, định dạng `<số><đơn vị>` (`s/m/h/d/w`) |
| `gui-title.*` | Tiêu đề của từng GUI (chợ, kho thu hồi, kho hết hạn, xác nhận mua, lịch sử) |
| `buttons.*` | Slot / material / tên / lore của từng nút chức năng (kho thu hồi, kho hết hạn, trang trước/sau, xác nhận, hủy, sắp xếp, lịch sử) |
| `item-display.money` / `item-display.points` | Định dạng hiển thị riêng cho item bán bằng tiền/Points: `currency-label`, `symbol`, `name-color`, `glow`, `lore` (hỗ trợ `%price%`, `%currency%`, `%type%`, `%owner%`, `%time_left%`) |
| `item-display.expired` | Định dạng hiển thị item trong Kho vật phẩm hết hạn |
| `item-lore` | Lore dự phòng, chỉ dùng nếu `item-display.<type>.lore` chưa được cấu hình |
| `limits.max-listings-per-player` | Giới hạn số lượng item mặc định (khi không có quyền `myauction.amount.<n>`) |
| `limits.money.min-price` / `max-price` | Khoảng giá hợp lệ khi bán bằng tiền |
| `limits.points.min-price` / `max-price` | Khoảng giá hợp lệ khi bán bằng Points |
| `tax.money.rate` / `tax.points.rate` | Thuế giao dịch (%) riêng theo từng loại tiền tệ |
| `history.size` | Số slot của HistoryGui = số giao dịch gần nhất được lưu **cho mỗi người bán** (nên là bội số của 9, tối đa 54) |
| `history.lore` | Các dòng lore hiển thị chi tiết giao dịch trong HistoryGui, hỗ trợ `%buyer%`, `%date%`, `%price%`, `%currency%` |

Toàn bộ nút bấm (`buttons.*`) đều hỗ trợ tuỳ chỉnh `slot`, `material`, `name`, `lore`; các nút có
số lượng (kho thu hồi, kho hết hạn, lịch sử) hỗ trợ thêm placeholder `%count%` trong lore.

---

## Ngôn ngữ (`lang/lang_<language>.yml`)

Tất cả tin nhắn gửi cho người chơi đều đọc từ file này, hỗ trợ mã màu `&` và placeholder riêng
cho từng khóa (vd: `%price%`, `%buyer%`, `%error%`...). Một số khóa quan trọng:

- `buy-success`, `item-sold` (thông báo cho người bán, có `%buyer%`, `%price%`, `%currency%`,
  `%tax_rate%`)
- `not-enough-money`, `not-enough-points`, `points-disabled`
- `cancel-success`, `cancel-owner-only`, `cancel-error`
- `collect-success`, `expired-reclaimed`, `item-unavailable`
- `sort-order-newest`, `sort-order-oldest`, `currency-money`, `currency-points`

> **Lưu ý quan trọng:** `language` trong `config.yml` chỉ cần ghi mã ngôn ngữ, ví dụ `vi` - KHÔNG
> ghi `lang_vi` (plugin tự thêm tiền tố `lang_` và hậu tố `.yml`). File thực sự được đọc nằm ở
> `plugins/MyAuction/lang/lang_<language>.yml` trên đĩa; sau khi được tạo lần đầu, sửa file trong
> `resources/` của jar và build lại **không** tự động cập nhật file đã tồn tại trên server - cần
> sửa trực tiếp file trên đĩa hoặc xoá để plugin tạo lại từ jar mới.

---

## Cơ sở dữ liệu

Plugin dùng SQLite, lưu tại `plugins/MyAuction/data.db`, gồm 2 bảng:

- **`auctions`** - các phiên rao bán (`active`, `sold`, `cancelled`, `expired`).
- **`history`** - lịch sử giao dịch đã hoàn tất (tự động giữ lại `history.size` bản ghi gần nhất
  **cho mỗi người bán**, các bản ghi cũ hơn bị dọn tự động).

---

## Ghi chú

- Việc đổi `history.size` xuống thấp hơn sẽ dọn bớt các bản ghi lịch sử cũ ngay ở lần bán tiếp
  theo - nên cân nhắc nếu cần lưu trữ lâu dài.
- Đảm bảo tổng của các dòng lore tuỳ chỉnh không quá dài để tránh tràn khung hiển thị trong
  Minecraft.
