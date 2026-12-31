package com.music.bitchord.data.settings

/** Percentages relative to Android's display and accessibility settings. */
internal enum class InterfaceScale(val range: IntRange) {
    TEXT(80..135),
    DISPLAY(90..110);

    val steps: Int get() = (range.last - range.first) / STEP - 1

    fun normalize(percent: Int): Int {
        val bounded = percent.coerceIn(range)
        return (bounded + STEP / 2) / STEP * STEP
    }

    fun applyTo(systemValue: Float, percent: Int): Float = systemValue * (normalize(percent) / 100f)

    companion object {
        const val DEFAULT = 100
        private const val STEP = 5
    }
}
