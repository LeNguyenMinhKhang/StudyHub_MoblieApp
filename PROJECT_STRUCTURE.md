# HƯỚNG DẪN CẤU TRÚC DỰ ÁN STUDYHUB

Tài liệu này giải thích vai trò của từng module và nơi cần thêm hoặc sửa mã nguồn khi làm việc chung. Danh sách tệp chi tiết nằm ở [PROJECT_DIRECTORY_TREES.md](PROJECT_DIRECTORY_TREES.md).

---

## 🏗️ 1. Cấu Trúc Tổng Quan

```text
StudyHub/
├── app-user/       # 📱 Ứng dụng cho học sinh, sinh viên
├── app-admin/      # 🛡️ Ứng dụng quản trị
├── backend/        # 💾 Thư viện Android dùng chung: truy cập Supabase
├── supabase/       # 🗄️ Cơ sở dữ liệu, Edge Functions và kiểm thử máy chủ
└── openspec/       # 📝 Đặc tả và lịch sử các thay đổi lớn
```

- **`app-user`, `app-admin`**: hai ứng dụng Android riêng, chứa màn hình, ViewModel và tài nguyên giao diện.
- **`backend`**: không phải máy chủ. Đây là thư viện Kotlin mà hai ứng dụng cùng dùng để gọi Supabase.
- **`supabase`**: phần chạy trên máy chủ. Bảng, RLS và hàm RPC viết bằng SQL; Edge Functions viết bằng TypeScript.

Luồng gọi: `Fragment → ViewModel → Repository → RemoteDataSource → Supabase`.

---

## 📂 2. Vai Trò Của Các Module

### 📱 `app-user/`

Giao diện dùng XML và ViewBinding. `MainActivity` là Activity duy nhất.

- `src/main/java/com/doan/studyhub/user/ui/`:

| Package | Chức năng |
| :--- | :--- |
| `auth/` | Đăng nhập, đăng ký, quên mật khẩu |
| `home/` | Khung chính: thanh đầu trang, ngăn kéo điều hướng, mở các màn hình con |
| `feed/` | Bảng tin, lọc theo loại bài |
| `post/` | Tạo, sửa, xem chi tiết bài viết; bình luận, cảm xúc, chia sẻ, bài đã lưu |
| `subject/` | Danh sách và trang môn học |
| `search/` | Tìm kiếm tổng hợp và lịch sử tìm kiếm |
| `friend/` | Bạn bè, lời mời kết bạn |
| `chat/` | Danh sách trò chuyện, chat 1-1, khung chat dùng chung, thông báo tin nhắn |
| `group/` | Nhóm học tập, lời mời, thành viên, chat nhóm |
| `group/document/` | Kho PDF, trình xem, ghi chú chung, xuất PDF |
| `group/call/` | Gọi thoại, gọi video nhóm (LiveKit) |
| `notification/` | Trung tâm thông báo |
| `profile/` | Trang cá nhân, chỉnh sửa hồ sơ |
| `settings/` | Tùy chọn thông báo, đổi mật khẩu |
| `block/` | Danh sách người dùng đã chặn |
| `report/` | Hộp thoại báo cáo vi phạm |

- `src/main/res/`:
  - `layout/`: giao diện XML (`sign_in.xml`, `home.xml`, `fragment_feed.xml`, `item_post.xml`...).
  - `navigation/nav_graph.xml`: chỉ gồm luồng đăng nhập, đăng ký, quên mật khẩu và trang chủ. Các màn hình còn lại do `Home.kt` mở trong `containerMain`.
  - `values/`: màu, theme và chuỗi, tách theo chức năng (`strings_chat.xml`, `strings_groups.xml`, `strings_documents.xml`, `strings_calls.xml`).
- `src/test/`: kiểm thử đơn vị cho ViewModel và logic giao diện.

### 🛡️ `app-admin/`

Mở bằng `AdminLoginActivity`. Sau khi đăng nhập, `MainActivity` hiển thị 5 tab. Giao diện dùng XML và ViewBinding, riêng màn hình môn học dùng Jetpack Compose.

- `src/main/java/com/doan/studyhub/admin/ui/`:

| Package | Chức năng |
| :--- | :--- |
| `auth/` | Đăng nhập, đăng ký tài khoản quản trị |
| `dashboard/` | Tổng quan |
| `users/` | Tìm, khóa và mở khóa người dùng |
| `posts/` | Xem chi tiết và xóa bài viết |
| `subjects/` | Thêm, sửa, ẩn hoặc hiện môn học (Compose) |
| `reports/` | Xem và xử lý báo cáo vi phạm |

### 💾 `backend/`

- `src/main/java/com/doan/studyhub/common/`: kiểu kết quả và xử lý lỗi dùng chung.
  - `ApiResponse.kt`: kết quả của một thao tác, gồm `Success` và `Failure`. Trạng thái đang tải do ViewModel giữ.
  - `SafeApiCall.kt`, `ExceptionMapper.kt`, `ErrorType.kt`, `DomainException.kt`: bọc lời gọi mạng và đổi lỗi thành thông báo tiếng Việt.
- `src/main/java/com/doan/studyhub/core/data/`:
  - `SupabaseClient.kt`: kết nối Supabase dùng chung (Auth, Postgrest, Storage, Realtime).
  - `PresenceSync.kt`: cập nhật trạng thái hoạt động.
  - `model/`: các lớp dữ liệu.
  - `remote/`: gọi bảng, hàm RPC, Storage và Realtime.
  - `repository/`: nghiệp vụ dữ liệu, trả `ApiResponse` cho ViewModel.
  - `local/`: dữ liệu lưu trên máy (lịch sử tìm kiếm, ảnh đại diện chờ tải lên).
  - `document/`: đồng bộ ghi chú PDF và dẫn trang.
- `src/test/`: kiểm thử đơn vị cho repository, đồng bộ tài liệu và xử lý lỗi.

### 🗄️ `supabase/`

- `schema.sql`: bản chụp phần lõi của cơ sở dữ liệu. Một số tính năng mới chỉ có trong `migrations/`, xem [README](README.md).
- `migrations/`: 33 tệp thay đổi cơ sở dữ liệu, đặt tên theo thời gian.
- `functions/`: 5 Edge Functions cho kho PDF và cuộc gọi nhóm; mã dùng chung nằm trong `_shared/`.
- `notifications/`: script kiểm tra, bật và tắt lịch gửi thông báo.
- `tests/`: kiểm thử SQL và Edge Functions.

---

## 🤝 3. Quy Trình Thêm Một Chức Năng

1. **Cơ sở dữ liệu** (nếu cần): thêm một tệp mới trong `supabase/migrations/`, không sửa migration đã chạy. Bật RLS cho bảng mới và kiểm tra quyền trong hàm RPC.
2. **Model**: thêm data class `@Serializable` trong `backend/.../core/data/model/`.
3. **Truy cập dữ liệu**: thêm lời gọi Supabase trong `remote/`, rồi hàm tương ứng trong `repository/` trả về `ApiResponse`.
4. **Giao diện**: thêm layout trong `app-user/src/main/res/layout/` (hoặc `app-admin`), đặt chuỗi hiển thị trong `values/`.
5. **Fragment và ViewModel**: tạo trong `ui/<tên_chức_năng>/`. Mở màn hình qua `Home.kt`; chỉ sửa `nav_graph.xml` khi thay đổi luồng đăng nhập.
6. **Kiểm thử**: thêm test trong `src/test/`, chạy `.\gradlew.bat :backend:testDebugUnitTest :app-user:testDebugUnitTest` trước khi tạo Pull Request.

Thay đổi lớn hoặc ảnh hưởng nhiều module cần có đặc tả OpenSpec trước, theo [AI_DEVELOPMENT_WORKFLOW.md](AI_DEVELOPMENT_WORKFLOW.md).
