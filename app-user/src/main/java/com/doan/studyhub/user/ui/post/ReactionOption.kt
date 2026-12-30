package com.doan.studyhub.user.ui.post

/** Một loại cảm xúc cùng biểu tượng và tên hiện trên màn hình. */
data class ReactionOption(val type: String, val emoji: String, val label: String)

val reactionOptions = listOf(
    ReactionOption("like", "👍", "Thích"),
    ReactionOption("love", "❤️", "Yêu thích"),
    ReactionOption("haha", "😂", "Haha"),
    ReactionOption("sad", "😢", "Buồn"),
    ReactionOption("angry", "😡", "Phẫn nộ")
)

fun reactionOption(type: String?): ReactionOption? = reactionOptions.firstOrNull { it.type == type }
