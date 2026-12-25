# 🎓 StudyHub - Mạng Xã Hội Học Tập Trên Nền Tảng Di Động

**StudyHub** là ứng dụng mạng xã hội học tập dành cho học sinh, sinh viên trên Android. Người dùng theo dõi môn học, chia sẻ bài viết và tài liệu, hỏi đáp, kết bạn, nhắn tin, học nhóm với kho PDF ghi chú chung và gọi video nhóm.

Dự án gồm hai ứng dụng Android dùng chung một cơ sở dữ liệu Supabase: ứng dụng người dùng (`app-user`) và ứng dụng quản trị (`app-admin`).

---

## 🛠️ Công Nghệ Sử Dụng

| Thành phần | Công nghệ | Vai trò |
| :--- | :--- | :--- |
| **Ngôn ngữ, build** | Kotlin 2.2.10, Android Gradle Plugin 9.3.0, Gradle 9.6.0 | Ba module `:app-user`, `:app-admin`, `:backend` |
| **Nền tảng** | minSdk 24, targetSdk 37 | Android 7.0 trở lên |
| **Giao diện** | XML + ViewBinding, Material Components 1.12.0, Glide 5.0.9 | Toàn bộ `app-user` và phần lớn `app-admin` |
| | Jetpack Compose (BOM 2026.02.01) | Màn hình Quản lý môn học của `app-admin` |
| **Kết nối máy chủ** | supabase-kt 3.1.4, Ktor 3.1.1 (OkHttp), kotlinx.serialization 1.8.0 | Auth, PostgREST, Storage, Realtime |
| **Cơ sở dữ liệu** | Supabase PostgreSQL, `pg_trgm`, `unaccent`, `pg_cron` | 37 bảng, Row Level Security, hàm RPC, tìm kiếm không dấu, tác vụ định kỳ |
| **Hàm máy chủ** | Supabase Edge Functions (TypeScript, Deno) | Cấp token cuộc gọi, kiểm tra tệp PDF |
| **Gọi thoại, video** | LiveKit Android 2.30.0, LiveKit Cloud | Cuộc gọi nhóm tối đa 6 người |
| **Bất đồng bộ** | Kotlin Coroutines, Flow, StateFlow | Trạng thái giao diện và luồng dữ liệu |

Phiên bản thư viện được khai báo trong [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

---

## 📌 Kiến Trúc Và Quy Ước

* **Ba module:**
  * `:app-user`: ứng dụng cho học sinh, sinh viên. Một Activity, các màn hình là Fragment.
  * `:app-admin`: ứng dụng quản trị riêng, có đăng nhập riêng và 5 tab.
  * `:backend`: thư viện Android dùng chung, chứa `SupabaseClient`, model, data source và repository. Đây không phải máy chủ.
* **Luồng dữ liệu (MVVM + Repository):** Fragment → ViewModel → Repository → RemoteDataSource → Supabase. Repository trả về `ApiResponse.Success` hoặc `ApiResponse.Failure`; trạng thái đang tải do ViewModel giữ.
* **Phân quyền ở cơ sở dữ liệu:** RLS bật trên cả 37 bảng. Thao tác nhạy cảm đi qua hàm RPC có kiểm tra quyền; ẩn nút trên giao diện không được xem là phân quyền.
* **Ba loại bài viết:** *Kiến thức*, *Hỏi đáp*, *Tài liệu* dùng chung một luồng đăng bài. Cột `posts.type` lưu loại và phạm vi theo dạng `loại:phạm vi`, ví dụ `question:friends`.
* **Ba phạm vi xem bài:** Công khai, Bạn bè, Chỉ mình tôi.
* **Kết bạn hai chiều:** không có cơ chế theo dõi người dùng; "Theo dõi" chỉ dành cho môn học.
* **Nhắn tin 1-1:** nhắn được với người dùng khác nếu hai bên không chặn nhau và tài khoản không bị khóa. Riêng nhóm học tập chỉ mời được bạn bè.
* **Chat dùng chung:** chat 1-1 và chat nhóm dùng chung các bảng `conversations`, `conversation_members`, `messages` và khung màn hình chat.

---

## 🗄️ Cơ Sở Dữ Liệu (37 Bảng)

### Bảng trong schema `public`

| Nhóm | Bảng | Vai trò |
| :--- | :--- | :--- |
| **Người dùng, môn học** | `profiles` | Hồ sơ, vai trò (`user` / `admin`), khóa tài khoản, trạng thái hoạt động |
| | `subjects`, `subject_follows` | Danh mục môn học và người theo dõi |
| **Bài viết** | `posts`, `post_files` | Bài viết và tệp đính kèm; `best_comment_id` là câu trả lời hay nhất |
| | `hashtags`, `post_hashtags`, `saved_posts` | Hashtag và bài đã lưu |
| | `comments`, `likes`, `comment_reactions` | Bình luận hai cấp, cảm xúc trên bài viết và bình luận |
| **Quan hệ** | `friendships`, `blocks` | Lời mời, bạn bè và danh sách chặn |
| | `reports` | Báo cáo bài viết, bình luận, người dùng |
| **Nhắn tin, thông báo** | `conversations`, `conversation_members`, `messages`, `message_deletions` | Cuộc trò chuyện, thành viên, tin nhắn, tin đã xóa phía mình |
| | `notifications` | Hộp thông báo trong ứng dụng |
| **Nhóm học tập** | `study_groups`, `study_group_members`, `study_group_invitations`, `study_group_member_generations` | Nhóm, thành viên, lời mời và lượt tham gia |
| **Kho PDF của nhóm** | `group_documents`, `group_document_versions`, `group_document_uploads` | Tài liệu, phiên bản và lượt tải lên chờ kiểm tra |
| | `group_document_annotations`, `group_document_operations`, `group_document_events`, `group_document_snapshots` | Ghi chú, thao tác chống trùng, lịch sử và ảnh chụp dữ liệu |
| | `group_document_channels`, `group_document_guidance` | Kênh đồng bộ và quyền dẫn trang |
| **Cuộc gọi nhóm** | `study_group_calls`, `study_group_call_admissions`, `study_group_call_requests` | Cuộc gọi, suất tham gia, yêu cầu chống trùng |
| | `study_group_call_jobs`, `study_group_call_webhook_events` | Việc thu hồi quyền, đối soát và webhook LiveKit |

Ngoài ra có 5 bảng nội bộ trong schema `studyhub_private` để phân phối thông báo và lưu tùy chọn nhận thông báo.

### Storage bucket

| Bucket | Nội dung | Truy cập |
| :--- | :--- | :--- |
| `avatars` | Ảnh đại diện (JPEG, tối đa 10 MB) | Công khai |
| `documents`, `posts` | Ảnh và tệp đính kèm bài viết (`posts` là bucket dự phòng) | Công khai |
| `chat` | Ảnh và tài liệu trong chat | Công khai |
| `group-documents` | PDF của nhóm (tối đa 20 MB) | Riêng tư, chỉ thành viên nhóm |

### 📊 Sơ đồ thực thể liên kết (rút gọn)

```mermaid
erDiagram
    auth_users ||--|| profiles : "1-1"
    profiles ||--o{ subject_follows : "theo dõi"
    subjects ||--o{ subject_follows : "được theo dõi"

    profiles ||--o{ posts : "đăng bài"
    subjects |o--o{ posts : "chứa bài"
    posts ||--o{ post_files : "có tệp"
    posts ||--o{ post_hashtags : "gắn thẻ"
    hashtags ||--o{ post_hashtags : "thuộc bài"
    posts ||--o{ likes : "cảm xúc"
    posts ||--o{ comments : "bình luận"
    comments ||--o{ comment_reactions : "cảm xúc"
    posts ||--o{ saved_posts : "được lưu"

    profiles ||--o{ friendships : "kết bạn"
    profiles ||--o{ blocks : "chặn"
    profiles ||--o{ reports : "báo cáo"
    profiles ||--o{ notifications : "nhận"

    conversations ||--o{ conversation_members : "có thành viên"
    profiles ||--o{ conversation_members : "tham gia"
    conversations ||--o{ messages : "chứa"
    messages ||--o{ message_deletions : "xóa phía mình"

    subjects |o--o{ study_groups : "gắn môn"
    study_groups ||--o{ study_group_members : "có thành viên"
    study_groups ||--o{ study_group_invitations : "mời"
    study_groups |o--o| conversations : "chat nhóm"
    study_groups ||--o{ group_documents : "kho PDF"
    group_documents ||--o{ group_document_versions : "phiên bản"
    group_document_versions ||--o{ group_document_annotations : "ghi chú"
    study_groups ||--o{ study_group_calls : "cuộc gọi"
    study_group_calls ||--o{ study_group_call_admissions : "suất tham gia"
```

---

## 🗺️ Chức Năng (60 Nhóm / 12 Phân Hệ)

Mức ưu tiên: **P1** bắt buộc (25 nhóm), **P2** nên có (23 nhóm), **P3** mở rộng (12 nhóm).

### 1. Xác thực & Tài khoản
* **1.1 Đăng ký (`P1`):** Email, mật khẩu từ 8 ký tự, tên hiển thị, username; hồ sơ được tạo tự động.
* **1.2 Đăng nhập (`P1`):** Email và mật khẩu, giữ phiên cho lần mở sau; tài khoản bị khóa không đăng nhập được.
* **1.3 Quên mật khẩu (`P1`):** Gửi email khôi phục mật khẩu.
* **1.4 Đăng xuất (`P1`):** Nút Đăng xuất ở cuối ngăn kéo điều hướng.

### 2. Hồ sơ người dùng
* **2.1 Trang cá nhân (`P1`):** Ảnh đại diện, tên, username, tiểu sử; tab Bài viết của tôi và Đã lưu.
* **2.2 Chỉnh sửa hồ sơ (`P1`):** Đổi hoặc xóa ảnh đại diện; sửa tên hiển thị, username (không trùng), tiểu sử.
* **2.3 Hồ sơ người khác (`P1`):** Xem hồ sơ và bài viết; kết bạn, nhắn tin, chặn, báo cáo.

### 3. Môn học
* **3.1 Danh sách môn học (`P1`):** Lọc nhanh theo tên.
* **3.2 Theo dõi môn học (`P1`):** Theo dõi hoặc bỏ theo dõi; người theo dõi nhận thông báo khi môn có bài mới.
* **3.3 Trang môn học (`P1`):** Mô tả môn, các bài viết và tài liệu thuộc môn.

### 4. Bài viết & Tài liệu
* **4.1 Tạo bài viết (`P1`):** Chọn loại bài, môn học, phạm vi xem; đính kèm nhiều ảnh.
* **4.2 Đăng tài liệu (`P1`):** Đính kèm nhiều tệp từ thiết bị vào bài viết.
* **4.3 Chi tiết bài viết (`P1`):** Nội dung, ảnh, tệp, hashtag, cảm xúc và bình luận.
* **4.4 Xem & tải tài liệu (`P1`):** Mở tệp bằng ứng dụng hoặc trình duyệt trên máy.
* **4.5 Quản lý bài viết cá nhân (`P1`):** Sửa, xóa bài; thêm hoặc gỡ tệp đính kèm khi sửa.
* **4.6 Lưu bài viết (`P2`):** Lưu, bỏ lưu và xem danh sách đã lưu.
* **4.7 Hashtag (`P2`):** Tối đa 10 hashtag mỗi bài; chạm vào hashtag để tìm bài cùng thẻ.

### 5. Bảng tin & Khám phá
* **5.1 Bảng tin (`P1`):** Các bài người dùng được phép xem, mới nhất trước; kéo để làm mới, cuộn để tải thêm (15 bài mỗi trang).
* **5.2 Lọc bảng tin (`P2`):** Tất cả, Kiến thức, Hỏi đáp, Tài liệu.
* **5.3 Khám phá (`P2`):** Xem bài công khai ngoài danh sách bạn bè ngay trên Bảng tin; khám phá môn học để theo dõi.

### 6. Tương tác nội dung
* **6.1 Cảm xúc (`P1`):** Thích, Yêu thích, Haha, Buồn, Phẫn nộ cho bài viết và bình luận.
* **6.2 Bình luận (`P1`):** Viết, sửa, xóa bình luận của mình; chủ bài xóa được bình luận trên bài của mình.
* **6.3 Trả lời bình luận (`P2`):** Một cấp trả lời.
* **6.4 Danh sách người bày tỏ cảm xúc (`P2`):** Xem ai đã thả cảm xúc.
* **6.5 Câu trả lời hay nhất (`P2`):** Chủ bài Hỏi đáp chọn hoặc bỏ chọn một bình luận.
* **6.6 Chia sẻ (`P2`):** Chia sẻ bài công khai hoặc bài của mình sang ứng dụng khác qua bảng chia sẻ của Android.
* **6.7 Báo cáo nội dung (`P3`):** Báo cáo bài viết, bình luận, người dùng kèm lý do.

### 7. Kết bạn & Tìm kiếm
* **7.1 Lời mời kết bạn (`P1`):** Gửi, hủy, chấp nhận, từ chối lời mời; hủy kết bạn.
* **7.2 Danh sách bạn bè (`P1`):** Bạn bè, lời mời đã nhận và đã gửi.
* **7.3 Tìm kiếm (`P1`):** Một ô tìm kiếm, bốn tab Người dùng, Bài viết, Môn học, Tài liệu; tìm được khi gõ không dấu hoặc gõ gần đúng.
* **7.4 Tìm theo hashtag (`P2`):** Gõ `#thẻ` trong ô tìm kiếm hoặc chạm vào hashtag.
* **7.5 Lịch sử tìm kiếm (`P3`):** Lưu 10 từ khóa gần nhất trên máy, xóa được.
* **7.6 Chặn người dùng (`P2`):** Chặn sẽ hủy kết bạn, không nhắn tin được cho nhau; xem và bỏ chặn trong Cài đặt.

### 8. Nhắn tin
* **8.1 Danh sách trò chuyện (`P1`):** Tin nhắn cuối, thời gian, sắp theo tin mới nhất.
* **8.2 Chat 1-1 (`P1`):** Văn bản và hình ảnh, cập nhật tức thời qua Supabase Realtime.
* **8.3 Trạng thái tin nhắn (`P2`):** Đang gửi, Đã gửi, Đã xem, Gửi lỗi (chạm để gửi lại).
* **8.4 Tin chưa đọc (`P2`):** Số tin chưa đọc theo từng cuộc trò chuyện; tự đánh dấu đã đọc khi mở.
* **8.5 Gửi tài liệu (`P2`):** Tệp tối đa 20 MB.
* **8.6 Quản lý tin nhắn (`P3`):** Trong chat 1-1: sao chép, ghim, sửa, thu hồi, xóa phía mình, chọn nhiều tin.
* **8.7 Trạng thái hoạt động (`P3`):** Đang hoạt động hoặc lần hoạt động gần nhất của người đang chat.
* **8.8 Gửi liên kết (`P3`):** Gửi đường dẫn kèm tiêu đề trong chat 1-1.
* **8.9 Xóa / tìm cuộc trò chuyện (`P3`):** Xóa cuộc trò chuyện phía mình, tìm theo tên, tìm tin trong đoạn chat 1-1.

Khi ứng dụng chạy nền, tin nhắn mới hiện thành thông báo hệ thống; chạm vào sẽ mở đúng đoạn chat.

### 9. Nhóm học tập
* **9.1 Tạo nhóm (`P2`):** Tên, mô tả, môn học (không bắt buộc); người tạo là trưởng nhóm.
* **9.2 Thành viên nhóm (`P2`):** Thành viên mời bạn bè của mình; người được mời chấp nhận hoặc từ chối; tự rời nhóm.
* **9.3 Chat nhóm (`P2`):** Văn bản, ảnh, tài liệu, có tên và ảnh đại diện người gửi.
* **9.4 Quản lý nhóm (`P2`):** Trưởng nhóm sửa thông tin, thu hồi lời mời, xóa thành viên, giải tán nhóm.
* **9.5 Họp trực tuyến (`P3`):** Gọi thoại, gọi video tối đa 6 người qua LiveKit; bật tắt micro, camera, đổi camera, chọn thiết bị âm thanh.
* **9.6 Chuyển quyền trưởng nhóm (`P3`):** Chuyển cho một thành viên khác.
* **Kho PDF của nhóm (phần làm thêm):** Tải PDF lên (tối đa 20 MB, 100 trang), nhiều phiên bản; bút vẽ, tô vùng, ghi chú chữ đồng bộ giữa các thành viên; ghi chú được giữ lại khi mất mạng; dẫn trang trong cuộc gọi; xuất PDF kèm ghi chú.

### 10. Thông báo
* **10.1 Trung tâm thông báo (`P1`):** Cập nhật tức thời, lọc, đánh dấu đã đọc, chạm để mở nội dung liên quan.
* **10.2 Thông báo tương tác (`P1`):** Lượt thích, bình luận, trả lời, lời mời kết bạn, chấp nhận kết bạn.
* **10.3 Thông báo học tập (`P2`):** Câu trả lời được chọn là hay nhất; số thông báo chưa đọc trên thanh đầu trang.
* **10.4 Bài mới trong môn học (`P3`):** Khi môn đang theo dõi có bài viết hoặc tài liệu mới.

### 11. Cài đặt
* **11.1 Giao diện (`P2`):** Chế độ Sáng / Tối, *đang hoàn thiện*.
* **11.2 Tài khoản (`P2`):** Đổi mật khẩu; bật tắt thông báo kết bạn, lượt thích, bình luận.
* **11.3 Quyền riêng tư (`P3`):** Xem và quản lý danh sách người dùng đã chặn; phạm vi xem được chọn theo từng bài viết.

### 12. Quản trị (ứng dụng `app-admin`)
* **12.1 Phân quyền (`P2`):** Chỉ tài khoản có `profiles.role = 'admin'` vào được; quyền được kiểm tra lại trong các hàm RPC quản trị.
* **12.2 Quản lý người dùng (`P2`):** Tìm theo tên, email, username; khóa và mở khóa tài khoản người dùng.
* **12.3 Quản lý môn học, bài viết (`P2`):** Thêm, sửa, ẩn hoặc hiện môn học; xem chi tiết và xóa bài viết.
* **12.4 Xử lý báo cáo (`P3`):** Xem danh sách, chi tiết, lý do; đánh dấu đã xử lý.
* **12.5 Tổng quan (`P3`):** Số báo cáo đang chờ xử lý. Các ô người dùng, bài viết, môn học chưa nối dữ liệu.

---

## 🚀 Các Mốc Thực Hiện

Thời gian: 28/09/2026 đến 10/12/2026.

| Mốc | Ngày | Kết quả |
| :---: | :---: | :--- |
| M0 | 04/10 | Chốt đề tài, phân rã chức năng, cách chia việc |
| M1 | 11/10 | Chốt thiết kế giao diện và cơ sở dữ liệu |
| M2 | 17/10 | Xác thực, hồ sơ, môn học |
| M3 | 24/10 | Bài viết, bạn bè |
| M4 | 31/10 | Bảng tin, tương tác, tìm kiếm |
| M5 | 08/11 | MVP: các nhóm chức năng P1 |
| M6 | 29/11 | Các nhóm chức năng P2 |
| M7 | 06/12 | Đóng băng tính năng |
| M8 | 10/12 | Nộp đồ án, bảo vệ |

---

## ⚙️ Cài Đặt Và Chạy

### 1. Cấu hình `local.properties`

Tạo `local.properties` ở thư mục gốc (**không commit lên Git**). Android Studio tự thêm dòng `sdk.dir`; bạn thêm hai dòng sau:

```properties
SUPABASE_URL=https://your-project-id.supabase.co
SUPABASE_ANON_KEY=your-supabase-anon-key
```

### 2. Build và cài lên thiết bị

Mở thư mục gốc bằng Android Studio rồi chọn cấu hình chạy `app-user` hoặc `app-admin`. Có thể chạy bằng dòng lệnh trên Windows:

```powershell
.\gradlew.bat :app-user:installDebug
.\gradlew.bat :app-admin:installDebug
```

Trên macOS hoặc Linux, thay `.\gradlew.bat` bằng `./gradlew`.

### 3. Dựng cơ sở dữ liệu mới

Bỏ qua bước này nếu dùng chung dự án Supabase của nhóm.

[`supabase/schema.sql`](supabase/schema.sql) là bản chụp phần lõi và **chưa đủ** cho phiên bản hiện tại. Sau khi chạy tệp này trong SQL Editor, cần chạy tiếp các migration chưa có trong bản chụp, theo thứ tự:

1. `20261025_avatar_bucket_rpc_permissions.sql`
2. `20261110_saved_posts_and_hashtags.sql`
3. `20261115090000_reactions_qa.sql`
4. `20261115100000_fix_reaction_toggles_and_best_answer.sql`
5. `20261116_chat_status_and_documents.sql`
6. `20261116_register_admin_role.sql`
7. `20261117090000_group_documents.sql`
8. `20261119090000_group_document_guidance.sql`
9. `20261121_admin_user_management.sql`
10. `20261122_admin_post_management.sql`
11. `20261123100000_admin_user_actions_and_author_posts.sql`
12. `20261123_admin_user_role_filter.sql`
13. `20261125100000_study_group_chat.sql`
14. `20261202_direct_chat_advanced.sql`
15. `20261206_report_management.sql`

Để thông báo được đẩy tức thời, bật `pg_cron` rồi chạy [`supabase/notifications/enable_scheduler.sql`](supabase/notifications/enable_scheduler.sql). Xem thêm [hướng dẫn thông báo](supabase/README-notifications.md).

### 4. Edge Functions (kho PDF và cuộc gọi nhóm)

| Hàm | Vai trò | Xác thực |
| :--- | :--- | :--- |
| `group-document-finalize` | Kiểm tra PDF vừa tải lên | JWT người dùng |
| `group-document-cleanup` | Dọn lượt tải lên quá hạn | `--no-verify-jwt`, kiểm tra khóa riêng |
| `group-call` | Bắt đầu, tham gia, rời, kết thúc cuộc gọi | JWT người dùng |
| `group-call-webhook` | Nhận sự kiện từ LiveKit | `--no-verify-jwt`, kiểm tra chữ ký |
| `group-call-worker` | Thu hồi quyền, dọn phòng gọi | `--no-verify-jwt`, kiểm tra khóa riêng |

Khai báo secret trên Supabase: `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`, `GROUP_CALL_WORKER_SECRET`, `GROUP_DOCUMENT_CLEANUP_SECRET`. **Không** đưa các khóa này vào ứng dụng Android hoặc Git. Chi tiết: [hướng dẫn cuộc gọi nhóm](supabase/tests/group_calls/README.md).

---

## 🧪 Kiểm Thử

```powershell
.\gradlew.bat :backend:testDebugUnitTest :app-user:testDebugUnitTest
```

| Bộ kiểm thử | Vị trí | Số ca |
| :--- | :--- | :---: |
| Kiểm thử đơn vị `backend` | `backend/src/test` | 99 |
| Kiểm thử đơn vị `app-user` | `app-user/src/test` | 124 |
| Kiểm thử Edge Functions | `supabase/tests/group_calls/edge`, `supabase/tests/group_documents/edge` | 26 |

Kiểm thử Edge Functions: chạy `npm ci` rồi `npm test` trong từng thư mục `edge`. Kịch bản kiểm thử SQL nằm trong [`supabase/tests`](supabase/tests) và cần Docker.

---

## 🚧 Hạn Chế Hiện Tại

* Chưa có thông báo đẩy khi ứng dụng đã đóng hẳn.
* Lịch sử chat được tải một lần; chưa trả lời trích dẫn và chưa hiện trạng thái đang nhập.
* Bảng tin xếp theo thời gian, chưa gợi ý theo môn học hoặc bạn bè.
* Chưa có màn hình đặt mật khẩu mới trong ứng dụng sau khi bấm liên kết khôi phục.
* Ứng dụng quản trị còn cho tự đăng ký tài khoản quản trị để tiện phát triển; phải thay bằng quy trình cấp quyền trước khi phát hành.
* `app-admin` chưa có kiểm thử tự động.

---

## 📚 Tài Liệu Liên Quan

| Tài liệu | Nội dung |
| :--- | :--- |
| [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md) | Vai trò từng module và quy trình thêm chức năng |
| [PROJECT_DIRECTORY_TREES.md](PROJECT_DIRECTORY_TREES.md) | Cây thư mục chi tiết |
| [AI_DEVELOPMENT_WORKFLOW.md](AI_DEVELOPMENT_WORKFLOW.md) | Quy trình dùng AI và OpenSpec |
| [supabase/README-notifications.md](supabase/README-notifications.md) | Thiết kế và vận hành thông báo |
| [supabase/tests/group_calls/README.md](supabase/tests/group_calls/README.md) | Cuộc gọi nhóm LiveKit |
| [openspec/](openspec/) | Đặc tả và lịch sử thay đổi |
