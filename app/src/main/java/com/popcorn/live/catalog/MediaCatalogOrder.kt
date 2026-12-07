package com.popcorn.live.catalog

internal val mediaCatalogOrder = compareBy<MediaItem> { it.sortOrder }
    .thenComparator { left, right -> compareSqliteNoCase(left.name, right.name) }
    .thenBy { it.id }

private fun compareSqliteNoCase(left: String, right: String): Int {
    var index = 0
    val commonLength = minOf(left.length, right.length)
    while (index < commonLength) {
        val first = left.codePointAt(index).foldAscii()
        val second = right.codePointAt(index).foldAscii()
        if (first != second) return first.compareTo(second)
        if (first == 0) return left.encodeToByteArray().size.compareTo(right.encodeToByteArray().size)
        index += Character.charCount(first)
    }
    return left.length.compareTo(right.length)
}

private fun Int.foldAscii(): Int = if (this in 'A'.code..'Z'.code) this + ('a'.code - 'A'.code) else this
