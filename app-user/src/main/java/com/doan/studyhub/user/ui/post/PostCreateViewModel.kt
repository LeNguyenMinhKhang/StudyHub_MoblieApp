package com.doan.studyhub.user.ui.post

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.doan.studyhub.common.ApiResponse
import com.doan.studyhub.core.data.model.HashtagUtils
import com.doan.studyhub.core.data.model.PostDetail
import com.doan.studyhub.core.data.model.PostTypeUtils
import com.doan.studyhub.core.data.model.Subject
import com.doan.studyhub.core.data.repository.PostRepository
import com.doan.studyhub.core.data.repository.SubjectRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Những gì người dùng đã chọn trên form. Tiêu đề và nội dung nằm trong ô nhập của màn hình. */
data class PostCreateUiState(
    val subjects: List<Subject> = emptyList(),
    val subject: Subject? = null,
    val category: String = PostTypeUtils.CATEGORY_NONE,
    val visibility: String = PostTypeUtils.VISIBILITY_PUBLIC,
    val files: List<SelectedFile> = emptyList(),
    val hashtags: List<String> = emptyList(),
    val saving: Boolean = false,
    /** Ví dụ "Đang tải tệp 1/3...", null khi chưa tới bước tải tệp. */
    val uploadText: String? = null
)

sealed interface PostCreateEvent {
    data class Message(val text: String) : PostCreateEvent
    /** Đổ tiêu đề và nội dung bài cũ vào ô nhập khi mở màn sửa bài. */
    data class FillText(val title: String, val content: String?) : PostCreateEvent
    data object Done : PostCreateEvent
}

class PostCreateViewModel @JvmOverloads constructor(
    application: Application,
    private val posts: PostRepository = PostRepository(),
    private val subjects: SubjectRepository = SubjectRepository(),
    externalScope: CoroutineScope? = null,
    readFile: (suspend (Uri) -> ByteArray?)? = null
) : AndroidViewModel(application) {
    private val scope = externalScope ?: viewModelScope
    private val readFile = readFile ?: ::readBytes
    private val mutable = MutableStateFlow(PostCreateUiState())
    val uiState: StateFlow<PostCreateUiState> = mutable.asStateFlow()

    private val eventChannel = Channel<PostCreateEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    private var opened = false
    private var editPostId: String? = null

    /** [postId] khác null là đang sửa bài đó. Xoay màn hình không tải lại nên giữ được những gì đang chọn. */
    fun open(postId: String?) {
        if (opened) return
        opened = true
        editPostId = postId

        scope.launch {
            when (val result = subjects.getActiveSubjects()) {
                is ApiResponse.Success -> mutable.update { it.copy(subjects = result.data) }
                is ApiResponse.Failure -> {
                    showMessage("Không thể tải môn học: ${result.error.message}")
                    return@launch
                }
            }
            if (postId != null) loadOldPost(postId)
        }
    }

    private suspend fun loadOldPost(postId: String) {
        when (val result = posts.getPostDetail(postId)) {
            is ApiResponse.Success -> result.data?.let { fillForm(it) }
            is ApiResponse.Failure -> showMessage("Không thể tải bài viết: ${result.error.message}")
        }
    }

    private suspend fun fillForm(detail: PostDetail) {
        val (category, visibility) = PostTypeUtils.parse(detail.post.type)

        mutable.update { state ->
            state.copy(
                subject = state.subjects.find {
                    it.id == detail.post.subjectId && !it.name.contains("Chung", ignoreCase = true)
                },
                category = category,
                visibility = visibility,
                files = detail.files.map { file ->
                    SelectedFile(
                        name = file.fileName,
                        size = file.fileSize ?: 0,
                        type = file.fileType,
                        remoteUrl = file.fileUrl,
                        remoteFileId = file.id
                    )
                },
                hashtags = detail.hashtags
            )
        }
        eventChannel.send(PostCreateEvent.FillText(detail.post.title, detail.post.content))
    }

    fun selectSubject(subject: Subject?) = mutable.update { it.copy(subject = subject) }

    fun selectCategory(category: String) = mutable.update { it.copy(category = category) }

    fun selectVisibility(visibility: String) = mutable.update { it.copy(visibility = visibility) }

    fun addFiles(uris: List<Uri>) = mutable.update { it.copy(files = it.files + uris.map(::describe)) }

    /** Bỏ một tệp; nếu là tệp đã có sẵn của bài cũ thì xóa luôn trên máy chủ. */
    fun removeFile(file: SelectedFile) {
        mutable.update { it.copy(files = it.files - file) }
        val fileId = file.remoteFileId ?: return
        scope.launch { posts.deletePostFile(fileId) }
    }

    fun removePreviewImage() = mutable.update { state ->
        val image = state.files.firstOrNull { it.isImage }
        if (image == null) state else state.copy(files = state.files - image)
    }

    /** Trả về true nếu đã thêm, để màn hình xóa chữ trong ô nhập. */
    fun addHashtag(rawTag: String): Boolean {
        val tag = HashtagUtils.normalize(rawTag)
        val current = mutable.value.hashtags

        when {
            tag.isBlank() -> return false
            tag in current -> showMessage("Hashtag đã được thêm")
            current.size >= 10 -> showMessage("Tối đa 10 hashtag")
            else -> {
                mutable.update { it.copy(hashtags = it.hashtags + tag) }
                return true
            }
        }
        return false
    }

    fun removeHashtag(tag: String) = mutable.update { it.copy(hashtags = it.hashtags - tag) }

    /** Lưu bài trước, có ID bài rồi mới tải từng tệp lên. */
    fun submit(rawTitle: String, rawContent: String) {
        val form = mutable.value
        if (form.saving) return

        val title = rawTitle.trim()
        if (title.isBlank()) return showMessage("Vui lòng nhập tiêu đề bài viết")
        val userId = posts.currentUserId()
        if (userId.isNullOrBlank()) return showMessage("Bạn cần đăng nhập để đăng bài")

        mutable.update { it.copy(saving = true, uploadText = null) }
        scope.launch {
            val postId = savePost(userId, title, rawContent.trim(), form)
            if (postId != null) {
                val failedFiles = uploadFiles(postId, form.files)
                showMessage(
                    when {
                        editPostId != null -> "Đã cập nhật bài viết!"
                        failedFiles > 0 -> "Đã đăng bài viết (có $failedFiles tệp tải lên thất bại)"
                        else -> "Đăng bài viết thành công!"
                    }
                )
                eventChannel.send(PostCreateEvent.Done)
            }
            mutable.update { it.copy(saving = false) }
        }
    }

    /** Tạo bài mới hoặc cập nhật bài cũ. Trả về ID của bài, null nếu không lưu được. */
    private suspend fun savePost(
        userId: String,
        title: String,
        content: String,
        form: PostCreateUiState
    ): String? {
        // Loại bài và quyền xem được ghép chung vào cột type, ví dụ "question:friends".
        val type = PostTypeUtils.format(form.category, form.visibility)
        val subjectId = form.subject?.id
        val oldPostId = editPostId

        if (oldPostId != null) {
            val result = posts.updatePost(oldPostId, title, content, type, subjectId, form.hashtags)
            return if (result is ApiResponse.Failure) saveFailed(result) else oldPostId
        }

        return when (val result = posts.createPost(userId, subjectId, type, title, content, form.hashtags)) {
            is ApiResponse.Success -> result.data.id
            is ApiResponse.Failure -> saveFailed(result)
        }
    }

    private fun saveFailed(result: ApiResponse.Failure): String? {
        showMessage("Thao tác thất bại: ${result.error.message}")
        return null
    }

    /** Trả về số tệp tải lên thất bại. */
    private suspend fun uploadFiles(postId: String, files: List<SelectedFile>): Int {
        val newFiles = files.filter { it.uri != null }
        var failed = 0

        newFiles.forEachIndexed { index, file ->
            mutable.update { it.copy(uploadText = "Đang tải tệp ${index + 1}/${newFiles.size}...") }
            val bytes = readFile(file.uri!!)
            val uploaded = bytes != null &&
                posts.uploadPostFile(postId, file.name, bytes, file.type) is ApiResponse.Success
            if (!uploaded) failed++
        }
        return failed
    }

    private suspend fun readBytes(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    /** Đọc tên, dung lượng và loại của tệp vừa chọn trên máy. */
    private fun describe(uri: Uri): SelectedFile {
        val resolver = getApplication<Application>().contentResolver
        var name = "file_${System.currentTimeMillis()}"
        var size = 0L

        try {
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIndex != -1) name = cursor.getString(nameIndex)
                    if (sizeIndex != -1) size = cursor.getLong(sizeIndex)
                }
            }
        } catch (_: Exception) {
            // Không đọc được thông tin thì dùng tên tạm ở trên.
        }

        val extension = name.substringAfterLast('.', "").lowercase()
        val type = resolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"

        return SelectedFile(uri = uri, name = name, size = size, type = type)
    }

    private fun showMessage(text: String) {
        eventChannel.trySend(PostCreateEvent.Message(text))
    }
}
