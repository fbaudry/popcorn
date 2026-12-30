package com.popcorn.live.ui.home

internal enum class HomeTarget(val column: Int = 1) {
    Search, Settings, Profile,
    Discover(0), Guide, Cinema(2),
    Ticket(0), Mood(0), Shuffle(0),
    Broadcast, First, Second, Third, Fourth,
    Film(2), Film2(2), Film3(2), Film4(2),
    Discovery1(0), Discovery2(0), Discovery3(0), Discovery4(0),
}

internal val stations = listOf(HomeTarget.First, HomeTarget.Second, HomeTarget.Third, HomeTarget.Fourth)
internal val posters = listOf(HomeTarget.Film, HomeTarget.Film2, HomeTarget.Film3, HomeTarget.Film4)
internal val discoveryTargets = listOf(HomeTarget.Discovery1, HomeTarget.Discovery2, HomeTarget.Discovery3, HomeTarget.Discovery4)
internal val headings = listOf(HomeTarget.Discover, HomeTarget.Guide, HomeTarget.Cinema)

// An empty selection keeps one focusable shortcut to its shelves.
private fun posterRows(targets: List<HomeTarget>, count: Int) = when (count) {
    4 -> targets.chunked(2)
    3 -> listOf(targets.take(1), targets.drop(1).take(2))
    else -> targets.take(count.coerceAtLeast(1)).chunked(1)
}

internal class HomeNavigation(stationCount: Int, posterCount: Int, profile: Boolean, discoveryCount: Int? = null) {
    val tools = listOfNotNull(HomeTarget.Search, HomeTarget.Settings, HomeTarget.Profile.takeIf { profile })
    val columns = listOf(
        if (discoveryCount == null) listOf(listOf(HomeTarget.Ticket), listOf(HomeTarget.Mood, HomeTarget.Shuffle))
        else posterRows(discoveryTargets, discoveryCount),
        listOfNotNull(listOf(HomeTarget.Broadcast), stations.take(stationCount).takeIf { it.isNotEmpty() }),
        posterRows(posters, posterCount),
    )

    fun resolve(target: HomeTarget): HomeTarget {
        if (target in tools || target in headings) return target
        return columns[target.column].firstOrNull { target in it }?.let { target } ?: columns[target.column].first().first()
    }

    // Down beyond a column opens the corresponding shelves or TV guide.
    fun move(target: HomeTarget, dx: Int, dy: Int, rememberedColumn: Int): HomeTarget? {
        val from = resolve(target)
        val column = from.column
        if (from in tools) {
            if (dy > 0) return headings[rememberedColumn]
            return tools.getOrNull(tools.indexOf(from) + dx) ?: from
        }
        val rows = columns[column]
        if (from in headings) {
            if (dy < 0) return HomeTarget.Search
            if (dy > 0) return rows.first().first()
            return headings.getOrNull(column + dx) ?: from
        }
        val row = rows.indexOfFirst { from in it }
        val line = rows[row]
        val x = line.indexOf(from)
        if (dy != 0) {
            if (row + dy < 0) return headings[column]
            val next = rows.getOrNull(row + dy) ?: return null
            return next[x.coerceAtMost(next.lastIndex)]
        }
        line.getOrNull(x + dx)?.let { return it }
        val neighbor = columns.getOrNull(column + dx) ?: return from
        val next = neighbor[row.coerceAtMost(neighbor.lastIndex)]
        return if (dx > 0) next.first() else next.last()
    }
}
