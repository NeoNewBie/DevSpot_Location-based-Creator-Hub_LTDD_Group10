# Luồng giao diện DevSpot

Tài liệu này mô tả điều hướng hiện tại của ứng dụng Android và phân biệt chức năng đã nối API với hành vi chỉ chạy trên thiết bị.

## 1. Khởi động và xác thực

1. Ứng dụng hiển thị Splash trong thời gian ngắn, sau đó mở màn Đăng nhập.
2. Đăng nhập gửi email và mật khẩu tới `POST /api/auth/login`. Nếu thành công, `userId` và vai trò trả về từ API quyết định mở Radar đúng vai trò; lỗi mạng không tạo đăng nhập offline.
3. Nếu thông tin sai hoặc API không sẵn sàng, thông báo lỗi xuất hiện ngay trên màn đăng nhập; người dùng vẫn ở màn này để thử lại.
4. Chọn “Đăng ký ngay” sẽ mở màn chọn vai trò. Không vai trò nào được chọn sẵn; thẻ được chọn có viền, nền, chữ và dấu tích màu xanh. Nút tiếp tục chỉ bật sau khi chọn Creator hoặc Recruiter.
5. Màn tiếp theo là biểu mẫu Creator hoặc Recruiter. Nút “Đổi vai trò” quay lại bước chọn vai trò; liên kết “Đăng nhập ngay” mở đăng nhập.
6. Gửi biểu mẫu hợp lệ gọi `POST /api/auth/register`. API kiểm tra dữ liệu, băm mật khẩu PBKDF2-SHA256 và tạo tài khoản cùng hồ sơ vai trò trong một SQL transaction. Recruiter liên kết với công ty hiện có hoặc tạo công ty mới. Đăng ký thành công mở Home theo vai trò vừa tạo; email trùng hoặc lỗi kết nối được hiển thị trên form.
7. Quên mật khẩu gọi API gửi mã xác minh qua email; nhập mã và mật khẩu mới để hoàn tất. Cần cấu hình SMTP ở backend. Gửi lời mời và nhắn tin gọi API, lỗi được thông báo thay vì báo thành công giả.

## 2. Điều hướng theo vai trò

### Creator

- **Radar**: bản đồ tải dự án và Creator công khai từ API; chạm ghim dự án mở chi tiết. Ô tìm kiếm lọc tên/mô tả ghim. Chạm trạng thái vị trí để lấy GPS hoặc nhập tọa độ; nhấn giữ bản đồ để đặt vị trí tùy chỉnh.
- Trên Radar, hai nút Tin nhắn và Thông báo ở thanh trên mở trực tiếp Hộp thư và Dòng thông báo.
- **Khám phá**: xem cụm trường học/cộng đồng mẫu.
- **Hồ sơ**: xem và chỉnh sửa hồ sơ Creator (lưu cục bộ trên thiết bị qua `SharedPreferences`, chưa đồng bộ backend).
- **Đã lưu**: hiển thị các dự án đã đánh dấu. Trong chi tiết dự án, chạm biểu tượng lưu để thêm/bỏ dự án.
- Hộp thư tải tin nhắn/lời mời từ API, lọc tất cả/chưa đọc/phỏng vấn/offer và tìm theo tên/nội dung. Tin nhắn gửi lên backend; các thao tác theo dõi/kết bạn vẫn lưu cục bộ hoặc xem trước.
- Dòng thông báo minh họa lời mời phỏng vấn, lượt xem dự án và kết nối mới.

### Recruiter

- **Radar**: xem dự án và Creator từ API; tìm kiếm tên/nội dung ghim. Chạm ghim Creator để mở thông tin và gửi lời mời; lời mời được lưu backend. Có lối tắt Tin nhắn/Thông báo và có thể lấy GPS hoặc chỉnh tọa độ.
- **Đã lưu**: chỉ hiển thị hồ sơ Creator đã lưu, không trộn với dự án của Creator. Từ hồ sơ công khai, dùng “Lưu hồ sơ Creator” để thêm hoặc bỏ hồ sơ; chọn một dòng trong danh sách để mở lại hồ sơ.
- **Công ty**: xem hồ sơ công ty mẫu và chỉnh sửa cục bộ trên thiết bị (`SharedPreferences`, chưa đồng bộ backend).
- Trang Công ty có nút Cài đặt hệ thống và quay lại Radar. Hộp thư, chat, lọc và trạng thái lời mời lấy dữ liệu từ backend.
- Trang hồ sơ Creator của Recruiter cung cấp lưu hồ sơ cục bộ, nhắn tin và mời phỏng vấn. Creator không nhìn thấy nút lưu ứng viên hay nút mời phỏng vấn.

### Thanh điều hướng chính

- Radar, Khám phá/Creator, Tin báo, Đã lưu, Tin nhắn và Hồ sơ/Công ty dùng chung một layout trên cả hai vai trò.
- Tab đang mở được tô màu xanh; tab Hồ sơ chuyển đến hồ sơ Creator hoặc hồ sơ công ty theo vai trò đăng nhập.
- Các màn hình chi tiết và biểu mẫu là màn con; nút quay lại trở về màn trước.

## 3. Vị trí và quyền riêng tư

- Màn Quyền riêng tư vị trí có thao tác “Xác minh vị trí hiện tại”; app xin quyền Android khi cần và lấy một vị trí mới từ LocationManager. Có thể tùy chỉnh vị trí bằng cách nhập tọa độ hoặc nhấn giữ bản đồ. Vị trí tùy chỉnh được lưu theo ID tài khoản trên thiết bị.
- Trạng thái GPS tắt, không có quyền hoặc không nhận được vị trí mới được thông báo riêng; người dùng có thể mở cài đặt vị trí và thử lại.
- Ba lựa chọn Exact/Area/Hidden là loại trừ lẫn nhau. Chạm lại lựa chọn đang chọn hoặc nhấn “Bỏ chọn / Ẩn vị trí” sẽ bỏ dấu chọn; khi áp dụng trạng thái không chọn được lưu an toàn thành Hidden.
- Chế độ vị trí được lưu cục bộ theo email trong SharedPreferences; hiện chưa đồng bộ sang `CreatorProfiles.LocationPrivacy` trên SQL Server. Việc xác minh GPS không tự chia sẻ tọa độ lên API.

## 4. Lưu dữ liệu và giới hạn đồng bộ

- Danh sách Creator đã lưu, dự án đã lưu và kết nối bạn bè được ghi vào `SharedPreferences`, tách theo email của tài khoản đang đăng nhập; dữ liệu tồn tại sau khi đóng/mở lại ứng dụng trên cùng thiết bị.
- Các danh sách này chưa được đồng bộ lên SQL Server/API và không tự chia sẻ giữa các thiết bị.
- Bản đồ lấy Creator/dự án có tọa độ từ API. Khi vị trí người dùng chưa xác định, bản đồ không đánh dấu tọa độ mặc định là vị trí hiện tại; các dự án không có tọa độ không được đặt ghim giả.
- Like, follow, lọc bán kính/công nghệ và các thay đổi hồ sơ vẫn là dữ liệu mẫu hoặc chỉ lưu cục bộ; không nên hiểu là đã được lưu trên máy chủ.
- Đăng ký, reset mật khẩu, dự án, bình luận và đánh giá dự án, tin nhắn/đọc tin và lời mời/phản hồi được lưu qua API/SQL Server. Chế độ quyền riêng tư, hồ sơ chỉnh sửa và dữ liệu tương tác khác vẫn lưu cục bộ hoặc chỉ là xem trước.
- Đăng xuất đưa người dùng về màn đăng nhập. Danh sách cục bộ theo email không bị xóa khi đăng xuất.

## 5. Quy tắc quay lại

- Nút quay lại dùng lịch sử điều hướng trong ứng dụng.
- Từ màn đăng nhập gốc, nút Back của thiết bị đóng Activity; từ Home đã đăng nhập, Back cũng không đưa người dùng trở lại màn chọn vai trò.
- Đăng xuất là thao tác riêng, thực hiện từ Cài đặt và xác nhận trước khi quay về đăng nhập.
