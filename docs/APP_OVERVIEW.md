# DevSpot — Tổng quan ứng dụng và rà soát giao diện

> Tài liệu được tổng hợp từ mã nguồn Android hiện có và báo cáo LTDD Nhóm 10. Các giao diện được liệt kê ở đây là những layout XML đã có trong repository; sự hiện diện của layout **không đồng nghĩa** màn hình đã được nối điều hướng hoặc có chức năng chạy được.

## 1. Giới thiệu ứng dụng

DevSpot (Location-based Creator Hub) là ứng dụng Android hướng đến việc kết nối sinh viên/nhà phát triển (Creator) với doanh nghiệp/người tuyển dụng (Recruiter) thông qua portfolio và bản đồ tương tác. Thay vì chỉ xem hồ sơ dạng danh sách, người dùng có thể khám phá Creator, dự án công nghệ và cơ hội quanh trường học hoặc khu vực quan tâm.

Creator xây dựng hồ sơ năng lực, chia sẻ liên kết repo/demo và định vị dự án trên Radar; Recruiter tìm kiếm ứng viên theo vị trí, công nghệ và bán kính, xem hồ sơ/dự án rồi chủ động kết nối. Sản phẩm tập trung vào hệ sinh thái sinh viên và doanh nghiệp công nghệ địa phương, với Đà Nẵng là khu vực minh họa trong dữ liệu mẫu.

Phạm vi ý tưởng gồm portfolio, ghim dự án trên bản đồ, khám phá theo không gian và kết nối hai vai trò. Backend hiện phục vụ tài khoản, khôi phục mật khẩu, bản đồ Creator/dự án, dự án cá nhân, bình luận và đánh giá dự án, hộp thư, chat và lời mời phỏng vấn. Like, Follow, Bookmark và tin báo vẫn là chức năng xem trước hoặc lưu cục bộ; Talent Matching/AI chưa được triển khai.

## 2. Các chức năng chính

**Cách đọc trạng thái:** **Kết nối API** nghĩa là thao tác gọi backend; **Lưu trên thiết bị** nghĩa là lưu cục bộ theo tài khoản; **Xem trước** nghĩa là dùng dữ liệu mẫu hoặc chưa lưu/gửi lên máy chủ.

### Dùng chung

- **Tài khoản:** chọn vai trò, đăng ký/đăng nhập và khôi phục mật khẩu bằng mã gửi email (**Kết nối API**). API mất kết nối sẽ báo lỗi thay vì tạo phiên offline giả.
- **Radar và vị trí:** bản đồ OpenStreetMap hiển thị Creator/dự án từ API. Vị trí lấy GPS khi có quyền hoặc có thể điều chỉnh bằng tọa độ/nhấn giữ bản đồ. Chọn Exact/Area/Hidden (**Lưu trên thiết bị**).
- **Điều hướng:** sáu tab Radar, Khám phá/Creator, Tin báo, Đã lưu, Tin nhắn và Hồ sơ/Công ty; nội dung thay đổi theo vai trò.

### Creator

- Xem và chỉnh sửa hồ sơ cá nhân (**Lưu trên thiết bị**); dự án cá nhân được tạo, tải từ API và hiển thị trên Radar nếu có tọa độ và không đặt chế độ ẩn.
- Xem cụm trường/cộng đồng mẫu.
- Lưu dự án (**Lưu trên thiết bị**). Bình luận và đánh giá dự án (**Kết nối API**). Like và Follow hiện là **Xem trước**.
- Hộp thư, tìm kiếm/lọc chưa đọc-phỏng vấn-offer, chat và phản hồi lời mời dùng API. Tin báo vẫn là dữ liệu mẫu.

### Recruiter

- Xem Radar Creator/dự án tải từ API và tìm kiếm theo tên/nội dung trên bản đồ; bộ lọc bán kính/công nghệ vẫn là **Xem trước**.
- Xem hồ sơ Creator và lưu/bỏ lưu hồ sơ (**Lưu trên thiết bị**); thông tin công ty hiển thị là dữ liệu mẫu, chỉnh sửa chỉ lưu cục bộ.
- Gửi lời mời phỏng vấn và theo dõi trạng thái bằng API; hộp thư/chat đọc dữ liệu từ backend. Tin báo vẫn là dữ liệu mẫu.

## 3. Danh mục giao diện hiện có

| Nhóm | Layout | Nội dung thể hiện trong giao diện |
|---|---|---|
| Khởi động/đăng nhập | `activity_splash.xml`, `activity_login.xml` | Splash DevSpot hiển thị ngắn trước khi mở đăng nhập; có liên kết “Quên mật khẩu?” và đăng ký. |
| Đăng ký/khôi phục | `activity_role_selection.xml`, `activity_register_creator.xml`, `activity_register_recruiter.xml`, `activity_password_reset.xml` | Chọn Creator/Recruiter; form đăng ký hai vai trò và giao diện khôi phục mật khẩu. |
| Creator | `fragment_creator_home.xml`, `fragment_creator_profile.xml`, `fragment_edit_profile.xml`, `fragment_drop_project_pin.xml` | Home/Radar, hồ sơ và kỹ năng, chỉnh sửa hồ sơ, form ghim dự án với tọa độ GPS và liên kết repo/demo. |
| Recruiter/khám phá | `fragment_recruiter_home.xml`, `activity_creator_public_profile.xml`, `activity_company_profile.xml`, `bottom_sheet_filter_radar.xml`, `fragment_cluster_nodes.xml` | Radar khu vực, hồ sơ Creator công khai, trang công ty, lọc bán kính/công nghệ và xem cụm node. |
| Dự án/đánh giá | `activity_project_detail.xml`, `activity_project_review.xml`, `item_pinned_project_card.xml` | Chi tiết dự án, liên kết GitHub/demo, thao tác thích/theo dõi/bình luận/lưu, gửi đánh giá repo và thẻ dự án. |
| Tín hiệu/kết nối | `fragment_signal_stream.xml`, `fragment_inbox.xml`, `activity_chat_detail.xml`, `activity_interview_response.xml`, `item_signal_card.xml`, `item_inbox_chat.xml`, `item_chat_message_received.xml` | Dòng tín hiệu/lời mời, phản hồi lời mời, danh sách hộp thư, chat và các thẻ tin nhắn/tín hiệu. |
| Lưu và điều hướng | `fragment_saved_bookmarks.xml`, `layout_bottom_navigation.xml` | Danh sách mục đã lưu; thanh điều hướng dùng chung gồm Radar, Khám phá/Creator, Tin báo, Đã lưu, Tin nhắn và Hồ sơ/Công ty. |
| Phỏng vấn | `activity_interview_dispatch.xml`, `activity_interview_success.xml` | Form lời mời có lịch/địa điểm/đề xuất lương; màn hình xác nhận và trạng thái chờ phản hồi trong luồng xem trước. |
| Hồ sơ vị trí/tài khoản | `fragment_geo_privacy.xml`, `fragment_system_settings.xml`, `activity_logout_confirm.xml` | Chế độ vị trí chính xác/khu vực/ẩn, cài đặt bảo mật-ngôn ngữ-thông báo và xác nhận đăng xuất. |
| Trạng thái dùng chung | `activity_ui_state.xml` | Layout có vùng biểu thị tiến trình/thông báo và hai nút; hiện luồng dùng chung chỉ gán tiêu đề/nội dung, cả hai nút đều quay lại, chưa thực hiện thử lại tải dữ liệu. |
| Placeholder | `activity_main.xml` | Layout mẫu “Hello World”; không phải màn hình chính theo sản phẩm. |

## 4. Cập nhật sau khi hoàn thiện các giao diện

### Luồng đã được nối ở mức giao diện

- Splash → đăng nhập; đăng ký đi qua bước chọn vai trò rồi mở form Creator/Recruiter. Hai form gọi `POST /api/auth/register`; đăng ký thành công mở Home theo vai trò, lỗi được hiển thị ngay trên form.
- Hai Home có bản đồ OSMDroid, ghim tải từ API, trạng thái kết nối rõ ràng và tìm kiếm. Khi GPS chưa có vị trí, bản đồ không đánh dấu tọa độ mặc định là vị trí người dùng; nhấn giữ bản đồ để đặt vị trí thủ công.
- Sáu tab chính dùng cùng một thanh điều hướng cho cả hai vai trò; tab Hồ sơ mở Creator Profile hoặc Company Profile theo vai trò. Tab đang mở được tô màu nhất quán.
- Màn Quyền riêng tư hỗ trợ Exact/Area/Hidden, nút bỏ chọn và mặc định ẩn nếu áp dụng khi không có lựa chọn. Cấu hình lưu trong SharedPreferences theo email, chưa đồng bộ với SQL Server.
- Chỉnh sửa hồ sơ Creator/Company và các mục đã lưu được ghi cục bộ vào SharedPreferences theo email; chúng tồn tại trên thiết bị nhưng không đồng bộ lên API. Tương tác Like/Follow trên chi tiết dự án và nội dung chat/tín hiệu khác chỉ là trạng thái mẫu trong giao diện/phiên chạy.
- Các luồng tạo/xem dự án, bình luận và đánh giá dự án, lọc tìm kiếm trên bản đồ, lời mời/phản hồi phỏng vấn và hộp thư/chat có tải dữ liệu và trạng thái lỗi/rỗng từ API. Like/Follow/Bookmark vẫn là xem trước hoặc lưu cục bộ.
- Khôi phục mật khẩu gọi API gửi mã xác minh qua SMTP; cần cấu hình SMTP ở backend. Các màn có hiệu ứng chuyển cảnh; đăng nhập và tải dữ liệu bất đồng bộ có trạng thái chờ.

### Còn lại

- **Xử lý tile bản đồ:** cần mạng để tải tile; khi mất mạng bản đồ có thể dùng cache OSMDroid nhưng chưa có nút thử tải tile riêng.
- **Backend và lưu trữ:** API ASP.NET Core xử lý tài khoản, reset mật khẩu qua SMTP, Creator/dự án, bình luận và đánh giá dự án, tin nhắn/đọc tin và lời mời/phản hồi. Like, bookmark/follow, hồ sơ chỉnh sửa và quyền riêng tư chưa đồng bộ database.
- **SQL Server:** [`database/DevSpot_CreatorHub.sql`](../database/DevSpot_CreatorHub.sql) tạo schema Creator/Project/Map và dữ liệu mẫu, gồm bảng reset mật khẩu. API và cách chạy được hướng dẫn trong [`backend/DevSpot.Api`](../backend/DevSpot.Api) và README.

## 5. Công nghệ và cấu trúc dự án

- **Nền tảng/UI:** Android, Kotlin, layout XML, ViewBinding được bật trong `app/build.gradle.kts`.
- **Thành phần hiện có:** AndroidX Activity/AppCompat/Core, ConstraintLayout và Material Components.
- **Thư viện khai báo:** Retrofit + Gson, OkHttp logging interceptor, Coroutines, Glide, ViewModel, LiveData và RecyclerView.
- **Bản đồ:** OSMDroid; hai màn Radar hiển thị Creator/dự án có tọa độ từ API. Vị trí GPS hoặc thủ công được dùng làm tâm bản đồ; tọa độ mặc định chỉ là tâm nhìn khi chưa xác định vị trí, không được đánh dấu như vị trí người dùng.
- **Cấu trúc Android:** `app/src/main/java/com/example/devspot/view/MainActivity.kt` là Activity launcher, giữ điều hướng và luồng biểu mẫu/dữ liệu. Các màn được đổi bằng `setContentView`; tên `fragment_*.xml` chỉ là quy ước file. `app/src/main/res/layout/` chứa layout và `app/src/main/AndroidManifest.xml` khai báo quyền mạng/vị trí.
- **API client:** `app/src/main/java/com/example/devspot/data/DevSpotApi.kt` khai báo các endpoint tài khoản, bản đồ, dự án, bình luận/đánh giá dự án, chat và phỏng vấn; `DevSpotApiClient.kt` khởi tạo Retrofit. URL ưu tiên lấy từ Gradle property hoặc `local.properties` (`devspotApiBaseUrl`); nếu để trống, app tự dùng `http://10.0.2.2:5080/` trên emulator và `http://127.0.0.1:5080/` trên thiết bị thật cắm cáp USB (kết hợp `adb reverse` tự chạy khi build trên Windows).
- **Backend:** `backend/DevSpot.Api/Program.cs` là ASP.NET Core minimal API, dùng .NET 10 và `Microsoft.Data.SqlClient`; cấu hình kết nối SQL Server chỉ nằm ở backend. Hướng dẫn chạy và cấu hình môi trường phát triển nằm trong `README.md`.
- **Dữ liệu:** `database/DevSpot_CreatorHub.sql` tạo cơ sở dữ liệu `DevSpotCreatorHub`, schema và dữ liệu demo. Script có các bảng tài khoản/hồ sơ, công ty, dự án/kỹ năng, tương tác xã hội, tin nhắn, lời mời phỏng vấn, đánh giá và thông báo.
- **Yêu cầu build Android hiện tại:** `compileSdk` và `targetSdk` là API 37, `minSdk` là API 26, `JavaVersion.VERSION_17`. `gradle.properties` đã comment các đường dẫn JDK tuyệt đối để Gradle tự dùng JDK cục bộ trên từng máy.
- **Tài liệu sản phẩm tham chiếu:** Báo cáo LTDD Nhóm 10 được cung cấp cùng yêu cầu.

## 6. Phạm vi tích hợp và xác minh

Backend có endpoint cho health check, tài khoản, reset mật khẩu, Creator/dự án, bình luận và đánh giá dự án, tin nhắn và lời mời phỏng vấn. Đăng nhập kiểm tra PBKDF2-SHA256; đăng ký tạo tài khoản và hồ sơ Creator hoặc Recruiter trong cùng SQL transaction. Reset password dùng mã ngẫu nhiên một lần, hash SHA-256 trong SQL, hết hạn sau 30 phút và gửi qua SMTP cấu hình ở backend. Login/register/reset có rate limit. Đăng nhập/đăng ký cấp HMAC Bearer token (`DevSpotSessionToken`) được lưu phiên trong `SharedPreferences` của ứng dụng Android và gửi tự động qua interceptor của `DevSpotApiClient`.

Schema SQL lưu dự án, Creator, bình luận, đánh giá, tin nhắn, lời mời và mã reset. App yêu cầu API và SQL Server đang chạy; URL mặc định hỗ trợ emulator (`10.0.2.2:5080`) và điện thoại cắm USB (`127.0.0.1:5080` qua `adb reverse`), còn chạy qua Wi-Fi LAN cần cấu hình `devspotApiBaseUrl`. Email reset cần cấu hình SMTP. Like, follow, bookmark, thông báo, chỉnh sửa hồ sơ và quyền riêng tư chưa được đồng bộ database.

Build cần Android SDK API 37 (`compileSdk`/`targetSdk` = 37, `minSdk` = 26) và JDK tương thích; backend cần .NET 10 SDK cùng SQL Server và SMTP nếu dùng reset mật khẩu. Manifest cho phép HTTP cleartext để phát triển cục bộ; production cần HTTPS. Tile OpenStreetMap cần mạng hoặc tile cache.

Các test hiện có trong `app/src/test/` và `app/src/androidTest/` vẫn là test mẫu (phép cộng và kiểm tra package name); chúng không kiểm chứng luồng đăng nhập/đăng ký, điều hướng hay tính năng sản phẩm. Build/test từng được ghi nhận chạy thành công sau các thay đổi trước đây, nhưng kết quả đó không chứng minh các luồng xem trước đã hoàn chỉnh hoặc được kiểm thử tự động.

## 7. Giới thiệu thành viên và phân công thuyết trình

Phần giới thiệu dưới đây tập trung vào vai trò của từng thành viên trong buổi thuyết trình và nội dung họ phụ trách:

- **Quốc (Nhóm trưởng) — giới thiệu tổng quan và các phần chung:** mở đầu, giới thiệu mục tiêu DevSpot và vấn đề ứng dụng hướng đến; trình bày các chức năng dùng chung như tài khoản, Radar, vị trí và điều hướng; giới thiệu công nghệ, cấu trúc Android/backend, phạm vi tích hợp hiện tại và kết luận. Quốc cũng kết nối các phần trình bày để nội dung liền mạch.

- **Sỹ — phụ trách trải nghiệm Creator:** giới thiệu nhu cầu của Creator và các chức năng dành cho vai trò này, gồm xây dựng/chỉnh sửa hồ sơ năng lực, chia sẻ dự án và liên kết repo/demo, ghim dự án trên Radar, lưu dự án và các tương tác liên quan. Khi trình bày, cần nêu rõ nội dung nào đang là dữ liệu mẫu hoặc chỉ lưu trên thiết bị.

- **Sơn — phụ trách trải nghiệm Recruiter:** giới thiệu cách Recruiter khám phá Creator trên Radar, tìm kiếm/lọc theo từ khóa, công nghệ và bán kính; xem hồ sơ ứng viên, thông tin công ty và luồng soạn lời mời phỏng vấn. Cần phân biệt các màn hình xem trước với thao tác hiện đã kết nối backend.

## 8. Khởi tạo nhanh backend

```powershell
adb reverse tcp:5080 tcp:5080
dotnet run --project backend/DevSpot.Api --launch-profile http
```