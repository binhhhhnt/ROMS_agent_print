# Hướng dẫn cài đặt & sử dụng ROMS Print Agent tại quán

**ROMS Print Agent** là ứng dụng chạy nền ở khay hệ thống Windows (giống Unikey — không chiếm taskbar, không mở cửa sổ đen), là **nơi cấu hình máy in duy nhất** của hệ thống ROMS. Khi bật Agent, **PC thu ngân, KDS Android/PC và điện thoại phục vụ có thể in âm thầm** ra máy in nhiệt USB/LAN/Wi-Fi mà không bật hộp thoại Print của trình duyệt.

---

## Phần A. Chuẩn bị 1 lần (Developer / Kỹ thuật)

1. **Đặt Key bí mật trên VPS / Server (`roms-backend`)**  
   Thiết lập biến môi trường `PRINT_AGENT_KEY` cho Backend (chọn một chuỗi bí mật bất kỳ, ví dụ `roms-nhahang-2026`):
   ```bash
   export PRINT_AGENT_KEY="roms-nhahang-2026"
   ```
   *(Nếu chạy bằng `java -jar` hoặc Docker Compose, thêm `PRINT_AGENT_KEY=roms-nhahang-2026` vào env rồi khởi động lại Backend).*

2. **Đóng gói bộ cài Windows (`ROMS-Print-Agent-Setup.exe`)**  
   Trên máy dev có JDK 21+ (đã tối ưu RAM JVM `-Xms8m -Xmx48m -XX:+UseSerialGC -XX:TieredStopAtLevel=1`), chạy:
   ```bat
   cd roms-print-agent
   build-exe.bat
   ```
   File cài đặt duy nhất nằm tại: `roms-print-agent\dist\ROMS-Print-Agent-Setup.exe`.

---

## Phần B. Cài đặt tại máy tính Windows (POS / KDS)

> **Lưu ý:** Yêu cầu Windows 10/11 (có sẵn .NET Framework 4.x và `tar`, không cần cài Java). Máy tính cần cắm sẵn máy in nhiệt (USB hoặc mạng LAN/Wi-Fi) và đã cài driver Windows.

### Bước 1: Cài đặt bằng 1 file `.exe` duy nhất
- Copy/tải **1 file `ROMS-Print-Agent-Setup.exe`** sang máy tính Windows và **double-click** để chạy.
- App sẽ tự cài đặt, tạo biểu tượng ngoài **Desktop / Start Menu**, đăng ký vào **Control Panel**, và tự mở cửa sổ cài đặt.

### Bước 2: Nhập Key & Thêm máy in (chỉ làm 1 lần đầu)
1. Trên cửa sổ **ROMS Print Agent — Cài đặt** vừa mở:
   - **Agent ID**: mã định danh tự động của máy tính này (dùng để phân biệt nếu quán có nhiều máy Windows).
   - **Server URL**: nhập địa chỉ Backend (ví dụ `https://api.nhahangcuaban.com` hoặc `http://localhost:8080`, không có dấu `/` ở cuối).
   - **Print Agent Key**: nhập đúng chuỗi `PRINT_AGENT_KEY` đã đặt trên Backend (tick **Hiện Key** nếu muốn kiểm tra).
   - **Heartbeat (giây)**: giữ nguyên `30`.
   - **Khởi động cùng Windows**: tick chọn ô này để máy tính bật lên là app tự chạy ngầm.
2. Trong khung **Quản lý máy in trên máy này**, bấm **`+ Thêm máy in`**:
   - **Máy in Windows**: chọn máy in đã cài trên Windows.
   - **Khổ giấy**: chọn `K80`, `K58`, hoặc `A5`.
   - **Dùng cho**: chọn `Hóa đơn & Tạm tính (Thu ngân)`, `Order bếp (chung)`, `Ra món (chung)`, hoặc chọn đúng **Trạm bếp** (tải tự động từ Backend qua `/api/print-agent/stations`).
   - Tick **Đang bật** → bấm **OK**.
3. Chọn dòng máy in vừa thêm → bấm **`In thử`** để kiểm tra giấy chạy ra bình thường.
4. Bấm **`Lưu & Kết nối`**. Cấu hình được lưu cố định tại `%APPDATA%\ROMS Print Agent\agent-config.properties` và cửa sổ tự thu gọn xuống khay hệ thống.

### Bước 3: Kiểm tra trạng thái trên Web ROMS
1. Di chuột hoặc bấm `^` ở góc phải dưới màn hình để xem icon **ROMS Print Agent**:
   - **Chấm xanh** = Đã kết nối Backend thành công (**Online**).
   - **Chấm đỏ** = Chưa kết nối được (**Offline** — kiểm tra lại mạng Internet, Server URL hoặc Print Agent Key).
2. Trên trình duyệt Web ROMS, vào **Cài đặt máy in** (`/settings/printers` cho Thu ngân/Phục vụ/Owner, hoặc `/kitchen/printer-settings` cho Bếp):
   - Kiểm tra hiển thị badge **`Print Agent: Online`** và danh sách máy in đã cấu hình trên Agent.
   - Nếu quán có **từ 2 PC Thu ngân trở lên**, chọn **Agent ưu tiên** tương ứng cho trình duyệt của từng quầy.
   - Tài khoản **Owner** có thể bật/tắt 2 công tắc *Tự động in phiếu ra món* và *Tự in order gửi bếp* tại `/owner/settings`.

---

## Phần C. Thao tác hàng ngày & Xử lý nhanh

- **Mở lại cửa sổ Cài đặt (đổi URL / Key / thêm-sửa máy in)**: **Double-click** vào icon Print Agent dưới khay hệ thống (hoặc **Chuột phải -> Cài đặt...**).
- **Mới cắm thêm máy in mới**: **Chuột phải vào icon -> Quét lại máy in & đồng bộ** (hoặc bấm **Quét lại máy in** trong cửa sổ Cài đặt).
- **Thu gọn cửa sổ Cài đặt**: Bấm nút **X** hoặc **Ẩn xuống khay** (app vẫn tiếp tục chạy ngầm để nhận lệnh in).
- **Tắt hẳn / Gỡ bỏ**: **Chuột phải vào icon -> Thoát**. Có thể gỡ trong Control Panel hoặc xóa thư mục cài đặt `ROMS Print Agent`.
- **Khi tất cả Print Agent bị tắt hoặc mất mạng quá 75 giây (Agent Offline)**: Web ROMS tự động chuyển sang chế độ dự phòng (in qua hộp thoại trình duyệt theo khổ giấy dự phòng đã chọn ở trang *Cài đặt máy in*).
