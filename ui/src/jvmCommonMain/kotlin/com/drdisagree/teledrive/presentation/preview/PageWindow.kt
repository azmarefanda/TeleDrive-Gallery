package com.drdisagree.teledrive.presentation.preview

internal class PageWindow(private val ids: List<String>, position: Int, private val step: Int) {

    private val safePosition = if (ids.isEmpty()) 0 else position.coerceIn(0, ids.lastIndex)
    private var start = if (ids.isEmpty()) 0 else (safePosition - step).coerceAtLeast(0)
    private var end = if (ids.isEmpty()) 0 else (safePosition + step + 1).coerceAtMost(ids.size)

    val initial: List<String> = if (start < end) ids.subList(start, end) else emptyList()

    val hasAfter: Boolean get() = end < ids.size

    val hasBefore: Boolean get() = start > 0

    fun after(): List<String> {
        val next = (end + step).coerceAtMost(ids.size)
        return ids.subList(end, next).also { end = next }
    }

    fun keepAround(id: String, radius: Int): Boolean {
        val position = ids.indexOf(id)
        if (position < 0) return false
        val keptStart = maxOf(start, position - radius)
        val keptEnd = minOf(end, position + radius + 1)
        if (keptStart == start && keptEnd == end) return false
        start = keptStart
        end = keptEnd
        return true
    }

    fun covers(id: String): Boolean = ids.indexOf(id) in start until end

    fun before(): List<String> {
        val previous = (start - step).coerceAtLeast(0)
        return ids.subList(previous, start).also { start = previous }
    }
}
