package com.music.bitchord.data.settings

enum class SongSwipeAction { QUEUE, PLAY_NEXT, ADD_TO_PLAYLIST, MORE, OFF }

/** Directions describe finger movement, including on right-to-left layouts. */
data class SongSwipes(
    val left: SongSwipeAction = SongSwipeAction.QUEUE,
    val right: SongSwipeAction = SongSwipeAction.QUEUE,
) {
    fun startToEnd(rtl: Boolean) = if (rtl) left else right
    fun endToStart(rtl: Boolean) = if (rtl) right else left

    companion object {
        fun restore(left: String?, right: String?, legacyPlayNext: Boolean): SongSwipes {
            val fallback = if (legacyPlayNext) SongSwipeAction.PLAY_NEXT else SongSwipeAction.QUEUE
            fun read(value: String?) = SongSwipeAction.entries.firstOrNull { it.name == value } ?: fallback
            return SongSwipes(read(left), read(right))
        }
    }
}
