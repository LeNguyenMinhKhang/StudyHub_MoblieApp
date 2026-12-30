# 📁 CÂY THƯ MỤC DỰ ÁN STUDYHUB

Tài liệu này liệt kê các thư mục, tệp chính và vai trò của chúng. Vai trò tổng quan và quy trình thêm chức năng nằm ở [PROJECT_STRUCTURE.md](PROJECT_STRUCTURE.md).

---

## 📑 Mục Lục

1. [Cấp gốc](#1-cấp-gốc)
2. [Module backend](#2-module-backend)
3. [Module app-user](#3-module-app-user)
4. [Module app-admin](#4-module-app-admin)
5. [Thư mục supabase](#5-thư-mục-supabase)
6. [Luồng dữ liệu](#6-luồng-dữ-liệu)

---

## 1. Cấp Gốc

```text
StudyHub/
├── app-user/                     # 📱 Ứng dụng người dùng
├── app-admin/                    # 🛡️ Ứng dụng quản trị
├── backend/                      # 💾 Thư viện dữ liệu dùng chung
├── supabase/                     # 🗄️ SQL, Edge Functions, kiểm thử máy chủ
├── openspec/                     # Đặc tả và lịch sử thay đổi (OpenSpec)
├── gradle/
│   ├── libs.versions.toml        # Phiên bản thư viện và plugin
│   └── wrapper/                  # Gradle Wrapper 9.6.0
├── build.gradle.kts              # Khai báo plugin chung
├── settings.gradle.kts           # Khai báo 3 module và kho thư viện (có JitPack cho LiveKit)
├── gradle.properties             # Tham số Gradle
├── gradlew, gradlew.bat
├── local.properties              # SDK và khóa Supabase, không commit
├── README.md                     # Tổng quan, cơ sở dữ liệu, chức năng, các mốc
├── PROJECT_STRUCTURE.md          # Vai trò module, quy trình thêm chức năng
├── PROJECT_DIRECTORY_TREES.md    # Tài liệu này
├── AI_DEVELOPMENT_WORKFLOW.md    # Quy trình dùng AI và OpenSpec
├── AGENTS.md, GEMINI.md          # Hướng dẫn cho trợ lý AI
└── .agent/, .agents/, .android-studio/, .claude/, .codex/, .gemini/, .github/
                                  # Quy tắc và skill cho từng công cụ AI
```

| Tệp | Ghi chú |
| :--- | :--- |
| `gradle/libs.versions.toml` | Kotlin 2.2.10, AGP 9.3.0, supabase-kt 3.1.4, Ktor 3.1.1, LiveKit 2.30.0 |
| `local.properties` | `SUPABASE_URL`, `SUPABASE_ANON_KEY`; module `backend` đọc và đưa vào `BuildConfig` |

---

## 2. Module `backend`

```text
backend/
├── build.gradle.kts
└── src/
    ├── main/java/com/doan/studyhub/
    │   ├── common/
    │   │   ├── ApiResponse.kt            # Kết quả thao tác: Success, Failure, ApiError
    │   │   ├── SafeApiCall.kt            # Bọc lời gọi Supabase
    │   │   ├── ExceptionMapper.kt        # Đổi ngoại lệ thành loại lỗi
    │   │   ├── ErrorType.kt              # Loại lỗi và thông báo cho người dùng
    │   │   └── DomainException.kt
    │   └── core/data/
    │       ├── SupabaseClient.kt         # Auth, Postgrest, Storage, Realtime
    │       ├── PresenceSync.kt           # Trạng thái hoạt động
    │       ├── model/                    # 30 tệp lớp dữ liệu
    │       ├── remote/                   # 18 data source
    │       ├── repository/               # 18 repository và ProfileValidator
    │       ├── local/
    │       │   ├── AvatarPendingStore.kt     # Lượt đổi ảnh đại diện đang dở
    │       │   ├── LocalAvatarDataSource.kt  # Đọc và xử lý ảnh trên máy
    │       │   └── SearchHistoryStore.kt     # Lịch sử tìm kiếm
    │       └── document/
    │           ├── DocumentSyncController.kt # Đồng bộ ghi chú PDF
    │           ├── DocumentLocalStore.kt     # Hàng đợi và bộ nhớ đệm trên máy
    │           ├── AnnotationState.kt        # Trạng thái ghi chú
    │           └── GuidanceController.kt     # Dẫn trang trong cuộc gọi
    └── test/                             # 99 ca kiểm thử đơn vị
```

Mỗi mảng dữ liệu thường có một cặp `XxxRemoteDataSource.kt` và `XxxRepository.kt`:

| Mảng | Model chính |
| :--- | :--- |
| `Auth`, `Profile`, `Avatar` | `Profile`, `PublicProfile`, `UpdateProfileRequest`, `AuthOutcomes` |
| `Subject`, `AdminSubject` | `Subject`, `SubjectFollow` |
| `Post`, `AdminPost` | `Post`, `PostDetail`, `PostFile`, `PostReaction`, `Hashtag`, `Like`, `AdminPost` |
| `Comment` | `Comment`, `CommentWithAuthor`, `CommentReaction` |
| `Friendship`, `Block` | `Friendship`, `BlockModels` |
| `Search` | `SearchResults` |
| `Chat` | `ChatMessage`, `ConversationSummary`, `DirectChatDetails`, `DirectChatRecipient`, `GroupConversation` |
| `Group`, `GroupDocument`, `GroupCall` | `StudyGroup`, `GroupDocument`, `GroupCall` |
| `Notification` | `AppNotification` |
| `Report`, `AdminUser` | `Report`, `AdminUser` |

---

## 3. Module `app-user`

```text
app-user/
├── build.gradle.kts
└── src/
    ├── main/
    │   ├── AndroidManifest.xml           # Quyền mạng, micro, camera, Bluetooth, thông báo
    │   ├── java/com/doan/studyhub/user/
    │   │   ├── MainActivity.kt           # Activity duy nhất
    │   │   └── ui/
    │   │       ├── auth/                 # SignIn, SignUp, ForgotPassword, AuthViewModel, AuthUiState
    │   │       ├── home/                 # Home: thanh đầu trang, ngăn kéo, containerMain
    │   │       ├── feed/                 # Feed, FeedViewModel
    │   │       ├── post/                 # PostCreateFragment, PostDetailFragment, Post (bài đã lưu),
    │   │       │                         # các ViewModel, PostActions (thao tác dùng chung), PostAdapter,
    │   │       │                         # CommentAdapter, PostShare, adapter tệp đính kèm
    │   │       ├── subject/              # Subject, SubjectDetailFragment, SubjectAdapter và các ViewModel
    │   │       ├── search/               # SearchFragment, SearchViewModel, SearchUiState, SearchAdapters
    │   │       ├── friend/               # Friend, FriendViewModel, FriendshipViewModel, FriendshipAdapter
    │   │       ├── chat/                 # Chat (danh sách), DirectChatFragment, ConversationChatFragment (khung chung),
    │   │       │                         # các ViewModel, MessageAdapter, MessageNotifier, ChatDeepLink
    │   │       ├── group/                # Group, GroupFragments, GroupChatFragment, GroupViewModels
    │   │       │   ├── call/             # CallEngine, CallService, CallSessionManager, GroupCallFragments
    │   │       │   └── document/         # DocumentFragments, DocumentViewModels, PdfPageView, PdfPageRenderer,
    │   │       │                         # AnnotationPainter, PageTransform, DocumentExporter, FlatPdfWriter
    │   │       ├── notification/         # Notification, NotificationViewModel, NotificationAdapter
    │   │       ├── profile/              # ProfileFragment, EditProfileFragment, ProfileLookupDialogFragment,
    │   │       │                         # AvatarImageLoader và các ViewModel
    │   │       ├── settings/             # Settings, ChangePasswordFragment và các ViewModel
    │   │       ├── block/                # BlockedUsersFragment, BlockViewModel, BlockedUsersAdapter
    │   │       └── report/               # ReportDialogFragment, ReportViewModel
    │   └── res/
    │       ├── drawable/                 # Icon, nền và logo (logo1, logo2, logo3)
    │       ├── layout/                   # 49 layout: màn hình, item, dialog, bottom sheet
    │       ├── navigation/nav_graph.xml  # Đăng nhập, đăng ký, quên mật khẩu, trang chủ
    │       └── values/                   # colors, themes, strings và strings_chat/groups/documents/calls
    └── test/                             # 124 ca kiểm thử đơn vị
```

| Tệp | Vai trò |
| :--- | :--- |
| `ui/home/Home.kt` | Mở các màn hình trong `containerMain`: `requestRoot()` cho màn hình chính, `openDetail()` cho màn hình con |
| `ui/chat/ConversationChatFragment.kt` | Khung chat dùng chung; `DirectChatFragment` và `GroupChatFragment` kế thừa |
| `ui/chat/MessageNotifier.kt` | Thông báo hệ thống khi có tin nhắn mới và ứng dụng chạy nền |
| `ui/group/call/CallService.kt` | Foreground service giữ micro khi cuộc gọi chạy nền |
| `ui/group/document/FlatPdfWriter.kt` | Ghi PDF đã gộp ghi chú |

---

## 4. Module `app-admin`

```text
app-admin/
├── build.gradle.kts
└── src/main/
    ├── AndroidManifest.xml               # Màn hình mở đầu: AdminLoginActivity
    ├── java/com/doan/studyhub/admin/
    │   ├── MainActivity.kt               # 5 tab: Tổng quan, Người dùng, Bài viết, Môn học, Báo cáo
    │   └── ui/
    │       ├── auth/                     # AdminLoginActivity, AdminRegisterActivity, AdminAuthViewModel
    │       ├── dashboard/                # DashboardFragment, DashboardViewModel
    │       ├── users/                    # UsersFragment, AdminUserViewModel, AdminUserAdapter
    │       ├── posts/                    # PostsFragment, AdminPostViewModel, AdminPostAdapter
    │       ├── subjects/                 # SubjectsFragment, AdminSubjectViewModel, AdminSubjectAdapter
    │       └── reports/                  # ReportsFragment, AdminReportViewModel, AdminReportAdapter
    └── res/
        ├── layout/                       # 19 layout
        ├── menu/admin_bottom_nav.xml     # Thanh điều hướng dưới
        ├── drawable/, color/, mipmap/
        └── values/                       # colors, themes
```

---

## 5. Thư Mục `supabase`

```text
supabase/
├── schema.sql                            # Bản chụp phần lõi (chưa gồm mọi migration)
├── migrations/                           # 33 tệp thay đổi cơ sở dữ liệu
├── functions/
│   ├── _shared/                          # Mã dùng chung: LiveKit, kiểm tra PDF, truy cập dữ liệu
│   ├── group-call/                       # Bắt đầu, tham gia, rời, kết thúc cuộc gọi
│   ├── group-call-webhook/               # Nhận sự kiện từ LiveKit
│   ├── group-call-worker/                # Thu hồi quyền, dọn phòng gọi
│   ├── group-document-finalize/          # Kiểm tra PDF vừa tải lên
│   └── group-document-cleanup/           # Dọn lượt tải lên quá hạn
├── notifications/                        # preflight, enable_scheduler, disable_scheduler
├── tests/
│   ├── notifications/                    # Kiểm thử SQL cho thông báo
│   ├── study_groups/, study_group_chat/  # Kiểm thử SQL cho nhóm và chat nhóm
│   ├── group_documents/                  # Kiểm thử SQL và Edge Functions cho kho PDF
│   ├── group_calls/                      # Kiểm thử SQL, Edge Functions và LiveKit cho cuộc gọi
│   ├── unified_search_test.sql
│   └── local_supabase_shim.sql           # Giả lập Supabase trên PostgreSQL trống
└── README-notifications.md
```

---

## 6. Luồng Dữ Liệu

Ví dụ với đăng nhập. Các chức năng khác đi theo cùng thứ tự tầng.

```mermaid
sequenceDiagram
    autonumber
    actor User as Người dùng
    participant Fragment as SignIn (Fragment)
    participant VM as AuthViewModel
    participant Repo as AuthRepository
    participant Remote as AuthRemoteDataSource
    participant Supabase as Supabase

    User->>Fragment: Bấm "Đăng nhập"
    Fragment->>VM: signIn(email, password)
    VM->>VM: Đặt trạng thái đang tải
    VM->>Repo: signIn(email, password)
    Repo->>Remote: signIn(email, password)
    Remote->>Supabase: Supabase Auth
    Supabase-->>Remote: Phiên đăng nhập
    Repo->>Remote: Lấy hồ sơ
    Remote->>Supabase: RPC get_my_profile
    Supabase-->>Remote: Profile
    Repo->>Repo: Tài khoản bị khóa thì đăng xuất
    Repo-->>VM: ApiResponse.Success hoặc ApiResponse.Failure
    VM-->>Fragment: StateFlow cập nhật, chuyển sang Home
```
