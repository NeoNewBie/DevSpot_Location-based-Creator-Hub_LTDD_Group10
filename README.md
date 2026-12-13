# DevSpot_Location-based-Creator-Hub_LTDD_Group10

Mạng xã hội Bản đồ Portfolio (Location-based Creator Hub). Sinh viên thả ghim (pin) các dự án cá nhân, game demo hoặc mã nguồn của mình tại vị trí hiện tại. Các công ty công nghệ tại Đà Nẵng có thể lướt bản đồ khu vực quanh các trường đại học để trực tiếp bấm vào xem và "săn" thực tập sinh.

## Tài liệu

- [Tổng quan ứng dụng và rà soát giao diện](docs/APP_OVERVIEW.md)
- [Luồng giao diện Creator/Recruiter](docs/UI_LOGIC.md)
- [Danh sách tài khoản demo](docs/APP_ACCOUNT.MD)
- [Schema SQL Server và dữ liệu mẫu Creator/Project/Map](database/DevSpot_CreatorHub.sql)

## Chạy API kết nối SQL Server (khi clone sang máy khác)

1. Yêu cầu trên máy phát triển: **.NET 10 SDK** và **SQL Server** (hoặc SQL Server Express / LocalDB) đang chạy.
2. Khi chạy backend (`dotnet run --project backend/DevSpot.Api --launch-profile http` hoặc tự động khởi chạy khi bấm Run trên Android Studio trên Windows):
   - Backend tự động dò các SQL Server instance cục bộ (`localhost`, `.\SQLEXPRESS`, `.\MSSQLSERVER01`, `(localdb)\MSSQLLocalDB`) nếu chuỗi mặc định chưa kết nối được.
   - Nếu database `DevSpotCreatorHub` chưa tồn tại, backend tự động chạy `database/DevSpot_CreatorHub.sql` để tạo bảng và dữ liệu mẫu.
   - Nếu máy dùng tài khoản SQL riêng, tạo file `backend/DevSpot.Api/appsettings.Local.json` (đã nằm trong `.gitignore`) hoặc đặt biến môi trường `ConnectionStrings__DevSpot`.
3. Kiểm tra kết nối database tại `http://localhost:5080/api/health/db`.
4. Kết nối từ Android:
   - **Android Emulator:** app tự động gọi `http://10.0.2.2:5080/` (không cần `adb reverse`).
   - **Điện thoại thật cắm cáp USB:** app tự gọi `http://127.0.0.1:5080/` (tự chạy `adb reverse tcp:5080 tcp:5080` khi build trên Windows).
   - **Điện thoại thật qua Wi-Fi LAN:** thêm `devspotApiBaseUrl=http://<IP-MAY-TINH>:5080/` vào file `local.properties` (hoặc truyền `-PdevspotApiBaseUrl=...`), chạy API trên `http://0.0.0.0:5080` và cho phép cổng `5080` qua firewall.
5. Đăng nhập bằng tài khoản có trong [docs/APP_ACCOUNT.MD](docs/APP_ACCOUNT.MD).

Android gọi API cho đăng nhập/đăng ký, khôi phục mật khẩu, bản đồ Creator/dự án, dự án cá nhân, bình luận và đánh giá dự án, hộp thư, chat và lời mời phỏng vấn. Nếu API không truy cập được, app hiển thị lỗi thay vì giả đăng nhập hoặc báo lưu thành công. Các thao tác xã hội chưa có endpoint (Like, Follow, Bookmark, tin báo) vẫn là bản xem trước hoặc lưu cục bộ trên thiết bị.

Ví dụ build APK cho điện thoại thật kết nối qua Wi-Fi LAN (thay IP bằng địa chỉ LAN của máy chạy API):

```powershell
.\gradlew.bat :app:assembleDebug -PdevspotApiBaseUrl=http://192.168.1.10:5080/
```

Khôi phục mật khẩu cần cấu hình SMTP ở backend bằng biến môi trường `Email__SmtpHost`, `Email__SmtpPort`, `Email__SmtpUser`, `Email__SmtpPassword`, `Email__FromAddress`, `Email__FromName` và `Email__EnableSsl`. Mã khôi phục ngẫu nhiên chỉ được lưu dạng SHA-256 trong bảng `UserPasswordResetTokens`, hết hạn sau 30 phút và chỉ dùng một lần. Chạy lại script SQL để tạo bảng mới.

Android chỉ gọi API; chuỗi kết nối SQL Server và thông tin SMTP chỉ nằm ở backend, không đóng gói vào APK. HTTP và Windows Integrated Security chỉ dùng cho môi trường phát triển cục bộ; triển khai thật cần HTTPS, bảo vệ API bằng xác thực/ủy quyền và cấu hình máy chủ phù hợp.

## Lệnh chạy nhanh API trên terminal

```powershell
dotnet run --project backend/DevSpot.Api --launch-profile http
```
