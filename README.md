# Hướng dẫn cài đặt & sử dụng ROMS Print Agent tại quán

**ROMS Print Agent** là ứng dụng chạy nền ở khay hệ thống Windows (giống Unikey — không chiếm taskbar, không mở cửa sổ đen), giúp máy tính thu ngân kết nối máy in nhiệt USB/LAN với hệ thống ROMS trên VPS. Khi bật Agent, **tablet bếp và điện thoại phục vụ có thể ra lệnh in âm thầm** mà không cần cắm dây máy in vào tablet.

---

## Phần A. Chuẩn bị 1 lần (Developer / Kỹ thuật)

1. **Đặt Key bí mật trên VPS (`roms-backend`)**  
   Thiết lập biến môi trường `PRINT_AGENT_KEY` cho Backend (chọn một chuỗi bí mật bất kỳ, ví dụ `roms-nhahang-2026`):
   ```bash
   export PRINT_AGENT_KEY="roms-nhahang-2026"
   ```
   *(Nếu chạy bằng `java -jar` hoặc Docker Compose, thêm `PRINT_AGENT_KEY=roms-nhahang-2026` vào env rồi khởi động lại Backend).*

2. **Đóng gói bộ cài Windows (`ROMS-Print-Agent-Setup.exe`)**  
   Trên máy dev có JDK 21+, chạy:
   ```bat
   cd d:\SEP\roms-print-agent
   build-exe.bat
   ```
   File cài đặt duy nhất nằm tại: `d:\SEP\roms-print-agent\dist\ROMS-Print-Agent-Setup.exe`.

---

## Phần B. Cài đặt tại máy tính thu ngân (POS Windows)

> **Lưu ý:** Máy tính thu ngân cần cắm sẵn máy in nhiệt (USB hoặc mạng LAN) và đã cài driver Windows (in thử *Print Test Page* trong Windows chạy bình thường).

### Bước 1: Cài đặt bằng 1 file `.exe` duy nhất
- Copy/tải **1 file `ROMS-Print-Agent-Setup.exe`** sang máy thu ngân và **double-click** để chạy (không cần cài Java, không cần copy thư mục).
- App sẽ tự cài đặt, tạo biểu tượng ngoài **Desktop / Start Menu**, đăng ký vào **Control Panel**, và tự mở cửa sổ cài đặt.

### Bước 2: Nhập Key & bật Khởi động cùng Windows (chỉ làm 1 lần đầu)
1. Trên cửa sổ **ROMS Print Agent — Cài đặt** vừa mở:
   - **Server URL**: nhập địa chỉ Backend VPS (ví dụ `https://api.nhahangcuaban.com`, không có dấu `/` ở cuối).
   - **Print Agent Key**: nhập đúng chuỗi `PRINT_AGENT_KEY` đã đặt trên VPS (tick **Hiện Key** nếu muốn kiểm tra).
   - **Heartbeat (giây)**: giữ nguyên `30`.
   - **Khởi động cùng Windows**: tick chọn ô này để máy tính bật lên là app tự chạy ngầm (giống Unikey, không cần thao tác gì thêm).
   - **Máy in trên máy**: kiểm tra xem tên máy in nhiệt của quán đã hiện trong danh sách chưa.
2. Bấm **Lưu & Kết nối**. Cửa sổ sẽ tự thu gọn xuống khay hệ thống (góc phải dưới màn hình, cạnh đồng hồ Windows / nút `^`).

### Bước 3: Kiểm tra kết nối & chọn máy in trên Web ROMS
1. Di chuột hoặc bấm `^` ở góc phải dưới màn hình để xem icon **ROMS Print Agent**:
   - **Chấm xanh** = Đã kết nối VPS thành công (**Online**).
   - **Chấm đỏ** = Chưa kết nối được (**Offline** — kiểm tra lại mạng Internet, Server URL hoặc Print Agent Key).
2. Trên trình duyệt, đăng nhập Web ROMS bằng tài khoản **Owner** -> vào **Cài đặt nhà hàng**:
   - Kiểm tra góc phải khung *Cấu hình Máy in & Khổ giấy* hiển thị badge **`Print Agent: Online`** và số máy in tìm thấy.
   - Chọn **Máy in hóa đơn / tạm tính** và **Máy in phiếu ra món (Bếp)** từ danh sách vừa đồng bộ, chọn khổ giấy (`K80` hoặc `K58`), rồi bấm **Lưu cài đặt**.

---

## Phần C. Thao tác hàng ngày & Xử lý nhanh

- **Mở lại cửa sổ Cài đặt (đổi URL / Key)**: **Double-click** vào icon Print Agent dưới khay hệ thống (hoặc **Chuột phải -> Cài đặt...**).
- **Mới cắm thêm máy in mới**: **Chuột phải vào icon -> Quét lại máy in & đồng bộ**, sau đó F5 trang *Cài đặt nhà hàng* trên Web.
- **Thu gọn cửa sổ Cài đặt**: Bấm nút **X** hoặc **Ẩn xuống khay** (app vẫn tiếp tục chạy ngầm để nhận lệnh in).
- **Tắt hẳn / Gỡ bỏ**: **Chuột phải vào icon -> Thoát**. Nếu muốn xóa app, chỉ cần thoát app rồi xóa thẳng thư mục `ROMS Print Agent` (không cần vào Control Panel).
- **Khi máy thu ngân bị tắt hoặc mất mạng (Agent Offline)**: Web ROMS tự động chuyển sang chế độ dự phòng (bật hộp thoại in của trình duyệt `window.print()`). Khi đó tablet/điện thoại không có máy in gắn trực tiếp sẽ không in được cho đến khi Print Agent Online trở lại.
