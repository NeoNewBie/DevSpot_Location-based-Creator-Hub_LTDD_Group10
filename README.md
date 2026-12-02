# DevSpot_Location-based-Creator-Hub_LTDD_Group10

Mạng xã hội Bản đồ Portfolio (Location-based Creator Hub). Sinh viên thả ghim (pin) các dự án cá nhân, game demo hoặc mã nguồn của mình tại vị trí hiện tại. Các công ty công nghệ tại Đà Nẵng có thể lướt bản đồ khu vực quanh các trường đại học để trực tiếp bấm vào xem và "săn" thực tập sinh.

## Tài liệu

- [Tổng quan ứng dụng và rà soát giao diện](docs/APP_OVERVIEW.md)
- [Luồng giao diện Creator/Recruiter](docs/UI_LOGIC.md)
- [Schema SQL Server và dữ liệu mẫu Creator/Project/Map](database/DevSpot_CreatorHub.sql)

## Chạy API kết nối SQL Server

1. Tạo database mẫu bằng script trên nếu chưa có: `database/DevSpot_CreatorHub.sql`.
2. Cần .NET 10 SDK và SQL Server đang chạy. Cấu hình chuỗi kết nối trong `backend/DevSpot.Api/appsettings.Development.json` hoặc đặt biến môi trường `ConnectionStrings__DevSpot`; giá trị trong file Development là cấu hình riêng cho máy phát triển và có thể cần thay đổi.
3. Chạy API từ thư mục gốc repo: `dotnet run --project backend/DevSpot.Api --launch-profile http`. Kiểm tra kết nối database tại `http://localhost:5080/api/health/db`.
4. Với Android Emulator, app mặc định gọi `http://10.0.2.2:5080/` để truy cập API trên máy tính. Thiết bị thật cần build với URL API trên máy tính, ví dụ `-PdevspotApiBaseUrl=http://192.168.1.10:5080/`, đồng thời chạy API trên interface LAN (`dotnet run --project backend/DevSpot.Api --no-launch-profile -- --urls http://0.0.0.0:5080`) và cho phép cổng 5080 qua firewall.
5. Đăng nhập bằng tài khoản có trong `docs/APP_ACCOUNT.MD`.

Android gọi API cho đăng nhập/đăng ký, khôi phục mật khẩu, bản đồ Creator/dự án, dự án cá nhân, hộp thư, chat và lời mời phỏng vấn. Nếu API không truy cập được, app hiển thị lỗi thay vì giả đăng nhập hoặc báo lưu thành công. Các thao tác xã hội chưa có endpoint vẫn là bản xem trước.

Để chạy trên thiết bị thật, đặt `devspotApiBaseUrl` thành địa chỉ API có thể truy cập từ thiết bị (không dùng `10.0.2.2` hoặc `localhost` ngoài emulator), ví dụ:

```powershell
.\gradlew.bat :app:assembleDebug -PdevspotApiBaseUrl=http://192.168.1.10:5080/
```

Khôi phục mật khẩu cần cấu hình SMTP ở backend bằng biến môi trường `Email__SmtpHost`, `Email__SmtpPort`, `Email__SmtpUser`, `Email__SmtpPassword`, `Email__FromAddress`, `Email__FromName` và `Email__EnableSsl`. Mã khôi phục ngẫu nhiên chỉ được lưu dạng SHA-256 trong bảng `UserPasswordResetTokens`, hết hạn sau 30 phút và chỉ dùng một lần. Chạy lại script SQL để tạo bảng mới.

Android chỉ gọi API; chuỗi kết nối SQL Server và thông tin SMTP chỉ nằm ở backend, không đóng gói vào APK. HTTP và Windows Integrated Security chỉ dùng cho môi trường phát triển cục bộ; triển khai thật cần HTTPS, bảo vệ API bằng xác thực/ủy quyền và cấu hình máy chủ phù hợp.

// Chạy API trên terminal
dotnet run --project backend/DevSpot.Api --launch-profile http
