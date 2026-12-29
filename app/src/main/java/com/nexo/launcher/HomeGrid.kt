package com.nexo.launcher

/**
 * Stable 4x7 home-page coordinates used by the launcher.
 * Cells 0..7 are the clock/weather header. Page 1 cells 20..27 hold the quote card.
 * Each native widget occupies only its measured rectangular cell span.
 */
// A missing preference gets a balanced default; any saved user value is intentionally preserved.
internal const val DEFAULT_HOME_ICON_SCALE = 0.85f

internal data class HomeIconSizing(
    val iconSizeDp: Float,
    val labelFontSizeSp: Float,
    val labelTopGapDp: Float,
    val showLabel: Boolean
)

/** Only dim a home item when a real app or folder drag is active and matches it. */
internal fun isHomeItemDragged(
    appPackage: String?,
    folderName: String?,
    draggedAppPackage: String?,
    draggedFolderName: String?
): Boolean =
    (appPackage != null && draggedAppPackage == appPackage) ||
        (folderName != null && draggedFolderName == folderName)

/** Scale home icons and labels together, while fitting both inside the measured grid cell. */
internal fun homeIconSizing(cellHeightDp: Float, scale: Float = DEFAULT_HOME_ICON_SCALE, labelsVisible: Boolean = true): HomeIconSizing {
    val height = cellHeightDp.coerceAtLeast(0f)
    val normalized = scale.coerceIn(0f, 1f)
    val labelFontSize = 10.5f + 4.5f * normalized
    val labelGap = 7f - 2.5f * normalized
    // Reserve a conservative line-height plus the chosen gap before allocating the icon.
    val textAndGap = labelFontSize * 1.3f + labelGap
    val showLabel = labelsVisible && height >= textAndGap + 28f
    val reservedLabelSpace = if (showLabel) textAndGap else minOf(6f, height)
    val maximumIcon = (height - reservedLabelSpace).coerceAtLeast(0f).coerceAtMost(76f)
    // 0.85 uses about 73% of a normal cell; the setting remains useful from compact to full size.
    val requestedIcon = height * (0.38f + 0.35f * normalized)
    val icon = requestedIcon.coerceAtMost(maximumIcon).coerceAtLeast(minOf(24f, maximumIcon))
    return HomeIconSizing(icon, labelFontSize, labelGap, showLabel)
}

/** Three equal preview columns, with deliberate padding and gaps and no forced overflowing minimum. */
internal fun homeFolderPreviewIconSize(iconSizeDp: Float, innerPaddingDp: Float = 8f, gapDp: Float = 1f): Float =
    ((iconSizeDp - innerPaddingDp - gapDp * 2f) / 3f).coerceAtLeast(0f)

/** Center sparse folders in the 3×3 preview instead of pinning one or two apps to a corner. */
internal fun folderPreviewSlots(appCount: Int): List<Int> = when (appCount.coerceIn(0, 9)) {
    0 -> emptyList()
    1 -> listOf(4)
    2 -> listOf(3, 5)
    3 -> listOf(3, 4, 5)
    4 -> listOf(1, 3, 5, 7)
    5 -> listOf(1, 3, 4, 5, 7)
    6 -> listOf(0, 1, 2, 3, 4, 5)
    else -> (0 until appCount.coerceAtMost(9)).toList()
}

internal const val HOME_GRID_GAP_DP = 8f

/** One optical icon size across all occupied dock slots. */
internal const val DOCK_APP_ICON_SIZE_DP = 48f

/** Derive widget row occupancy from the live measured launcher grid, never an assumed 100dp cell. */
@Suppress("UNUSED_PARAMETER")
internal fun homeGridCellHeightDp(availableHeightDp: Float, firstPage: Boolean, gapDp: Float = HOME_GRID_GAP_DP): Float {
    val safeHeight = if (availableHeightDp.isFinite()) availableHeightDp.coerceIn(0f, 10_000f) else 0f
    val safeGap = if (gapDp.isFinite()) gapDp.coerceIn(0f, 100f) else HOME_GRID_GAP_DP
    // Seven persisted rows share the viewport; the two-row header is one block, leaving five gaps.
    val visibleGaps = (HomeGrid.ROW_COUNT - HomeGrid.HEADER_ROWS).coerceAtLeast(0)
    return ((safeHeight - safeGap * visibleGaps) / HomeGrid.ROW_COUNT).coerceIn(1f, 1_000f)
}

internal fun widgetColumnsForProvider(info: android.appwidget.AppWidgetProviderInfo, cellWidthDp: Float, gapDp: Float = HOME_GRID_GAP_DP): Int =
    widgetColumnsForProviderWidths(
        preferredWidthDp = info.minWidth,
        minimumResizeWidthDp = info.minResizeWidth,
        cellWidthDp = cellWidthDp,
        gapDp = gapDp,
    )

/** A provider's natural/preferred width is not a hard minimum when it advertises resizing. */
internal fun widgetColumnsForProviderWidths(
    preferredWidthDp: Int,
    minimumResizeWidthDp: Int,
    cellWidthDp: Float,
    gapDp: Float = HOME_GRID_GAP_DP,
): Int {
    val cell = if (cellWidthDp.isFinite()) cellWidthDp.coerceIn(1f, 1_000f) else 1f
    val gap = if (gapDp.isFinite()) gapDp.coerceIn(0f, 100f) else HOME_GRID_GAP_DP
    fun columns(widthDp: Int): Int = kotlin.math.ceil((widthDp.coerceAtLeast(1) + gap) / (cell + gap)).toInt().coerceAtLeast(1)
    val minimumColumns = columns(minimumResizeWidthDp.takeIf { it > 0 } ?: preferredWidthDp)
    val preferredColumns = columns(preferredWidthDp)
    // The normal 4x7 grid cannot ever provide five columns; choose the largest permitted
    // preferred span while respecting the provider's true resize minimum.
    return maxOf(minimumColumns, preferredColumns.coerceAtMost(HomeGrid.COLUMN_COUNT))
}

internal fun widgetRowsForHeight(heightDp: Int, cellHeightDp: Float, gapDp: Float = HOME_GRID_GAP_DP): Int {
    val cell = if (cellHeightDp.isFinite()) cellHeightDp.coerceIn(1f, 1_000f) else 1f
    val gap = if (gapDp.isFinite()) gapDp.coerceIn(0f, 100f) else 0f
    val wanted = heightDp.coerceIn(1, 100_000).toFloat()
    return kotlin.math.ceil((wanted + gap) / (cell + gap)).toInt().coerceIn(1, HomeGrid.ROW_COUNT)
}

internal fun widgetSpanHeightDp(rows: Int, cellHeightDp: Float, gapDp: Float = HOME_GRID_GAP_DP): Float {
    val count = rows.coerceIn(1, HomeGrid.ROW_COUNT)
    val cell = if (cellHeightDp.isFinite()) cellHeightDp.coerceIn(1f, 1_000f) else 1f
    val gap = if (gapDp.isFinite()) gapDp.coerceIn(0f, 100f) else 0f
    return cell * count + gap * (count - 1)
}

internal data class HomeWidgetSpec(val id: Int, val columnSpan: Int, val rows: Int, val preferredCell: Int? = null)

internal fun providerWidgetHeightDp(info: android.appwidget.AppWidgetProviderInfo, cellHeightDp: Float, gapDp: Float = HOME_GRID_GAP_DP): Int {
    val targetRows = widgetTargetCellHeight(info)
    val providerMinimumHeight = info.minHeight.takeIf { it > 0 } ?: info.minResizeHeight.coerceAtLeast(1)
    val resizeMinimumHeight = info.minResizeHeight.takeIf { it > 0 } ?: providerMinimumHeight
    val targetHeight = if (targetRows > 0) widgetSpanHeightDp(targetRows, cellHeightDp, gapDp).toInt().coerceAtLeast(1) else providerMinimumHeight
    return maxOf(providerMinimumHeight, resizeMinimumHeight, targetHeight)
}

internal data class HomePageTransfer(val pages: List<List<String>>, val selectedPage: Int, val removedSourcePage: Int?)

internal fun removeEmptyNonFirstPages(pages: List<List<String>>, widgetPages: Set<Int> = emptySet(), currentPage: Int = 0): Pair<List<List<String>>, Int> {
    val kept = pages.mapIndexedNotNull { index, page ->
        if (index > 0 && page.all { it.isBlank() || it == "-" } && index !in widgetPages) null else page
    }.ifEmpty { listOf(List(HomeGrid.CELL_COUNT) { "-" }) }
    var nextPage = 0
    var newIndex = 0
    for (oldIndex in pages.indices) {
        val removed = oldIndex > 0 && pages[oldIndex].all { it.isBlank() || it == "-" } && oldIndex !in widgetPages
        if (oldIndex == currentPage) nextPage = newIndex.coerceAtMost(kept.lastIndex)
        if (!removed) newIndex++
    }
    return kept to nextPage.coerceIn(0, kept.lastIndex)
}

internal data class HomeWidgetPlacement(val id: Int, val firstCell: Int, val columnSpan: Int, val rows: Int) {
    val occupiedCells: Set<Int>
        get() {
            if (firstCell !in 0 until HomeGrid.CELL_COUNT || columnSpan !in 1..HomeGrid.COLUMN_COUNT || rows !in 1..HomeGrid.ROW_COUNT) return emptySet()
            val firstRow = firstCell / HomeGrid.COLUMN_COUNT
            val firstColumn = firstCell % HomeGrid.COLUMN_COUNT
            if (firstColumn + columnSpan > HomeGrid.COLUMN_COUNT || firstRow + rows > HomeGrid.ROW_COUNT) return emptySet()
            return buildSet(rows * columnSpan) {
                for (row in firstRow until firstRow + rows) {
                    for (column in firstColumn until firstColumn + columnSpan) add(row * HomeGrid.COLUMN_COUNT + column)
                }
            }
        }
}

internal object HomeGrid {
    /** Remove only empty non-first pages that carry no widget, remapping the selected page. */
    fun removeEmptyNonFirstPages(pages: List<List<String>>, widgetPages: Set<Int>, currentPage: Int): Pair<List<List<String>>, Int> {
        val kept = pages.mapIndexedNotNull { index, page ->
            if (index > 0 && page.all { it.isBlank() || it == "-" } && index !in widgetPages) null else page
        }.ifEmpty { listOf(List(CELL_COUNT) { "-" }) }
        val next = pages.indices.take(currentPage.coerceAtMost(pages.lastIndex).coerceAtLeast(0))
            .count { index -> !(index > 0 && pages[index].all { it.isBlank() || it == "-" } && index !in widgetPages) }
        return kept to next.coerceIn(0, kept.lastIndex)
    }

    /** Remove only one specific page that an automatic operation just emptied. */
    fun removeEmptyPageAt(
        pages: List<List<String>>,
        pageIndex: Int,
        widgetPages: Set<Int>,
        currentPage: Int,
    ): Pair<List<List<String>>, Int> {
        val safeCurrent = currentPage.coerceIn(0, (pages.lastIndex).coerceAtLeast(0))
        if (pageIndex <= 0 || pageIndex !in pages.indices || pageIndex in widgetPages ||
            pages[pageIndex].any { it.isNotBlank() && it != "-" }) return pages to safeCurrent
        val updated = pages.toMutableList().apply { removeAt(pageIndex) }.ifEmpty { listOf(List(CELL_COUNT) { "-" }) }
        val selected = when {
            currentPage > pageIndex -> currentPage - 1
            currentPage == pageIndex -> pageIndex.coerceAtMost(updated.lastIndex)
            else -> currentPage
        }
        return updated to selected.coerceIn(0, updated.lastIndex)
    }

    private fun nearestAvailableAppCell(
        page: List<String>, widgetCells: Set<Int>, desiredCell: Int, quoteVisible: Boolean,
    ): Int? {
        val available = availableAppCellMask(widgetCells, quoteVisible).cells()
        val free = available.filter { page.getOrNull(it).isNullOrBlank() || page[it] == "-" }
        if (free.isEmpty()) return null
        val endCell = if (quoteVisible) CELL_COUNT - QUOTE_CELLS else CELL_COUNT
        val anchor = desiredCell.coerceIn(HEADER_CELLS, endCell - 1)
        val ar = anchor / COLUMN_COUNT; val ac = anchor % COLUMN_COUNT
        return free.minWithOrNull(compareBy<Int> { cell ->
            val dr = cell / COLUMN_COUNT - ar; val dc = cell % COLUMN_COUNT - ac
            dr * dr + dc * dc
        }.thenBy { it })
    }

    /** Move a shortcut/folder to the cell under the pointer, without displacing apps or widgets. */
    fun moveTokenToCell(
        pages: List<List<String>>,
        token: String,
        targetPage: Int,
        desiredCell: Int,
        widgetCellsByPage: Map<Int, Set<Int>>,
        quoteVisible: Boolean,
    ): HomePageTransfer? {
        if (token.isBlank() || pages.isEmpty() || targetPage !in 0..pages.size ||
            desiredCell !in HEADER_CELLS until CELL_COUNT) return null
        val mutable = pages.map { page -> MutableList(CELL_COUNT) { page.getOrNull(it)?.takeIf(String::isNotBlank) ?: "-" } }.toMutableList()
        if (targetPage == mutable.size) mutable.add(MutableList(CELL_COUNT) { "-" })
        var sourcePage = -1
        var sourceCell = -1
        for (p in mutable.indices) {
            val i = mutable[p].indexOf(token)
            if (i >= 0 && sourcePage < 0) { sourcePage = p; sourceCell = i }
            if (i >= 0) mutable[p][i] = "-" // ensure corrupt duplicate tokens do not survive
        }
        val destination = mutable[targetPage]
        var chosen = nearestAvailableAppCell(destination, widgetCellsByPage[targetPage].orEmpty(), desiredCell,
            quoteVisible && targetPage == 0)
        var selected = targetPage
        if (chosen == null) {
            mutable.add(MutableList(CELL_COUNT) { "-" })
            selected = mutable.lastIndex
            chosen = nearestAvailableAppCell(mutable[selected], emptySet(), desiredCell, false) ?: return null
        }
        mutable[selected][chosen] = token
        var removedSource: Int? = null
        if (sourcePage > 0 && sourcePage != selected && mutable[sourcePage].all { it == "-" } && widgetCellsByPage[sourcePage].isNullOrEmpty()) {
            mutable.removeAt(sourcePage)
            removedSource = sourcePage
            if (sourcePage < selected) selected--
        }
        return HomePageTransfer(mutable.map { it.toList() }, selected, removedSource)
    }

    /** Move one app/folder token to a legal cell, preserving intentional blank pages. */
    fun moveTokenToPage(
        pages: List<List<String>>,
        token: String,
        targetPage: Int,
        widgetCellsByPage: Map<Int, Set<Int>>,
        quoteVisible: Boolean,
    ): HomePageTransfer? {
        if (token.isBlank() || pages.isEmpty() || targetPage !in 0..pages.size) return null
        val mutable = pages.map { page -> MutableList(CELL_COUNT) { page.getOrNull(it)?.takeIf(String::isNotBlank) ?: "-" } }.toMutableList()
        if (targetPage == mutable.size) mutable.add(MutableList(CELL_COUNT) { "-" })
        val sourcePage = mutable.indexOfFirst { token in it }
        var selected = targetPage
        var destination = mutable[selected]
        if (sourcePage == targetPage) return HomePageTransfer(mutable.map { it.toList() }, selected, null)
        var occupied = widgetCellsByPage[selected].orEmpty()
        var free = availableAppCellMask(occupied, quoteVisible && selected == 0).firstFree(BooleanArray(CELL_COUNT) { destination[it] != "-" })
        if (free == null) {
            // Do not silently move the shortcut into an existing page. Create a fresh page instead.
            mutable.add(MutableList(CELL_COUNT) { "-" })
            selected = mutable.lastIndex
            destination = mutable[selected]
            occupied = emptySet()
            free = availableAppCellMask(occupied, quoteVisible = false).firstFree(BooleanArray(CELL_COUNT) { destination[it] != "-" })
        }
        if (free == null) return null
        if (sourcePage >= 0) mutable[sourcePage][mutable[sourcePage].indexOf(token)] = "-"
        destination[free] = token
        var removedSource: Int? = null
        if (sourcePage > 0 && sourcePage != selected && mutable[sourcePage].all { it == "-" } && widgetCellsByPage[sourcePage].isNullOrEmpty()) {
            mutable.removeAt(sourcePage)
            removedSource = sourcePage
            if (sourcePage < selected) selected--
        }
        return HomePageTransfer(mutable.map { it.toList() }, selected, removedSource)
    }

    /** Pack widget rectangles without reserving unrelated cells in their rows. */
    fun placeWidgets(
        widgets: List<HomeWidgetSpec>, quoteVisible: Boolean,
        firstCell: Int = HEADER_CELLS, cellCount: Int = CELL_COUNT,
        reservedCells: Set<Int> = emptySet(),
    ): List<HomeWidgetPlacement> {
        if (cellCount != CELL_COUNT || firstCell !in 0..CELL_COUNT) return emptyList()
        val occupied = BooleanArray(CELL_COUNT)
        for (cell in 0 until firstCell.coerceAtMost(CELL_COUNT)) occupied[cell] = true
        if (quoteVisible) for (cell in (CELL_COUNT - QUOTE_CELLS).coerceAtLeast(firstCell) until CELL_COUNT) occupied[cell] = true
        reservedCells.forEach { cell -> if (cell in firstCell until CELL_COUNT) occupied[cell] = true }
        if (widgets.size > CELL_COUNT) return emptyList()
        val result = ArrayList<HomeWidgetPlacement>(widgets.size)
        for (widget in widgets) {
            val width = widget.columnSpan; val height = widget.rows
            if (width !in 1..COLUMN_COUNT || height !in 1..ROW_COUNT) continue
            val preferred = widget.preferredCell?.takeIf { it in firstCell until CELL_COUNT }
            var chosen = -1
            for (pass in 0..1) {
                val from = if (pass == 0 && preferred != null) preferred else firstCell
                val until = if (pass == 0 && preferred != null) preferred + 1 else CELL_COUNT
                for (candidate in from until until) {
                    val row = candidate / COLUMN_COUNT; val column = candidate % COLUMN_COUNT
                    if (column + width > COLUMN_COUNT || row + height > ROW_COUNT) continue
                    var free = true
                    for (r in row until row + height) for (c in column until column + width) if (occupied[r * COLUMN_COUNT + c]) free = false
                    if (free) { chosen = candidate; break }
                }
                if (chosen >= 0) break
            }
            if (chosen < 0) continue
            val placement = HomeWidgetPlacement(widget.id, chosen, width, height)
            result.add(placement)
            placement.occupiedCells.forEach { occupied[it] = true }
        }
        return result
    }

    /** Small immutable bitset: exactly 28 possible slots, not an input-sized collection. */
    data class AppCellMask internal constructor(private val freeBits: Int, val endCell: Int) {
        operator fun contains(cell: Int): Boolean = cell in HEADER_CELLS until endCell && (freeBits and (1 shl cell)) != 0
        fun firstFree(occupiedSlots: BooleanArray): Int? {
            if (occupiedSlots.size != CELL_COUNT) return null
            for (cell in HEADER_CELLS until endCell) if (contains(cell) && !occupiedSlots[cell]) return cell
            return null
        }
        fun cells(): List<Int> {
            val result = ArrayList<Int>(endCell - HEADER_CELLS)
            for (cell in HEADER_CELLS until endCell) if (contains(cell)) result.add(cell)
            return result
        }
    }

    fun availableAppCellMask(widgetCells: Set<Int>, quoteVisible: Boolean, cellCount: Int = CELL_COUNT): AppCellMask {
        if (cellCount != CELL_COUNT) return AppCellMask(0, HEADER_CELLS)
        val end = (if (quoteVisible) CELL_COUNT - QUOTE_CELLS else CELL_COUNT).coerceIn(HEADER_CELLS, CELL_COUNT)
        var freeBits = 0
        for (cell in HEADER_CELLS until end) if (cell !in widgetCells) freeBits = freeBits or (1 shl cell)
        return AppCellMask(freeBits, end)
    }

    fun availableAppCells(widgetCells: Set<Int>, quoteVisible: Boolean, cellCount: Int = CELL_COUNT): List<Int> =
        availableAppCellMask(widgetCells, quoteVisible, cellCount).cells()

    /** Place actual widget rectangles first, then confirm remaining app cells without area heuristics. */
    fun widgetLayoutFits(widgets: List<HomeWidgetSpec>, appCellsNeeded: Int, quoteVisible: Boolean, reservedAppCells: Set<Int> = emptySet()): Boolean {
        if (appCellsNeeded < 0 || widgets.size > CELL_COUNT || widgets.any { it.columnSpan !in 1..COLUMN_COUNT || it.rows !in 1..ROW_COUNT }) return false
        val placed = placeWidgets(widgets, quoteVisible = quoteVisible, reservedCells = reservedAppCells)
        if (placed.size != widgets.size) return false
        val occupied = reservedAppCells.toMutableSet().apply { addAll(placed.flatMap { it.occupiedCells }) }
        return availableAppCells(occupied, quoteVisible).size >= appCellsNeeded
    }

    /** Snap an out-of-bounds drag to the nearest legal grid cell, including the last screen row. */
    fun clampWidgetCell(firstCell: Int, columnSpan: Int, rows: Int, quoteVisible: Boolean): Int? {
        if (columnSpan !in 1..COLUMN_COUNT || rows !in 1..ROW_COUNT) return null
        val width = columnSpan
        val height = rows
        val lastGridRow = ROW_COUNT - height
        val lastUnreservedRow = if (quoteVisible) ROW_COUNT - QUOTE_ROWS - height else lastGridRow
        val lastRow = minOf(lastGridRow, lastUnreservedRow)
        if (lastRow < HEADER_ROWS) return null
        val requestedRow = Math.floorDiv(firstCell, COLUMN_COUNT).coerceIn(HEADER_ROWS, lastRow)
        val requestedColumn = Math.floorMod(firstCell, COLUMN_COUNT).coerceIn(0, COLUMN_COUNT - width)
        return requestedRow * COLUMN_COUNT + requestedColumn
    }

    /** Keep every saved app position unless a widget now covers it; move only collisions. */
    fun resolveWidgetCollisions(
        pages: List<List<String>>,
        widgetCellsByPage: Map<Int, Set<Int>>,
        quoteVisible: Boolean,
        defaultPackages: List<String> = emptyList(),
    ): List<List<String>> {
        // Only persisted pages are allowed to contribute widget reservations. A corrupt widget
        // page index must never force construction of thousands/millions of empty result pages.
        val sourcePages = pages.ifEmpty { listOf(emptyList()) }
        val result = ArrayList<List<String>>(sourcePages.size)
        val seen = HashSet<String>()
        var carry = ArrayDeque<String>()
        var pageIndex = 0
        while (pageIndex < sourcePages.size || carry.isNotEmpty()) {
            val original = sourcePages.getOrNull(pageIndex).orEmpty()
            val source = if (pageIndex == 0 && original.isEmpty()) defaultPackages else original
            // New overflow pages have no registered widgets; ignore corrupt out-of-range widget page IDs.
            val occupied = if (pageIndex < sourcePages.size) widgetCellsByPage[pageIndex].orEmpty() else emptySet()
            val available = availableAppCellMask(occupied, quoteVisible && pageIndex == 0)
            val slots = MutableList(CELL_COUNT) { "-" }
            val occupiedSlots = BooleanArray(CELL_COUNT)
            occupied.forEach { if (it in 0 until CELL_COUNT) occupiedSlots[it] = true }
            val pending = ArrayDeque<String>()
            if (carry.isNotEmpty()) { pending.addAll(carry); carry.clear() }
            source.forEachIndexed { index, token ->
                if (token.isBlank() || token == "-" || !seen.add(token)) return@forEachIndexed
                if (index in available && slots[index] == "-") { slots[index] = token; occupiedSlots[index] = true } else pending.addLast(token)
            }
            while (pending.isNotEmpty()) {
                val token = pending.removeFirst()
                val free = available.firstFree(occupiedSlots)
                if (free == null) carry.addLast(token) else { slots[free] = token; occupiedSlots[free] = true }
            }
            result.add(slots)
            pageIndex++
        }
        return result
    }

    fun firstFreeAppCell(page: List<String>, widgetCells: Set<Int>, quoteVisible: Boolean): Int? {
        val available = availableAppCells(widgetCells, quoteVisible)
        return available.firstOrNull { page.getOrNull(it).isNullOrBlank() || page.getOrNull(it) == "-" }
    }

    const val COLUMN_COUNT = 4
    const val ROW_COUNT = 7
    const val CELL_COUNT = COLUMN_COUNT * ROW_COUNT
    const val HEADER_ROWS = 2
    const val HEADER_CELLS = HEADER_ROWS * COLUMN_COUNT
    const val QUOTE_ROWS = 2
    const val QUOTE_CELLS = QUOTE_ROWS * COLUMN_COUNT

    /**
     * Normalize legacy pages into the current cell map, preserving order, removing duplicate
     * app/folder entries across pages, and carrying overflow forward without dropping content.
     */
    fun normalize(
        pages: List<List<String>>,
        widgetRowsByPage: Map<Int, Int>,
        defaultPackages: List<String>,
        quoteVisible: Boolean = true,
    ): List<List<String>> {
        val sourcePages = pages.ifEmpty { listOf(emptyList()) }
        val result = ArrayList<List<String>>(sourcePages.size)
        val seen = HashSet<String>()
        var carry = ArrayDeque<String>()
        var pageIndex = 0
        while (pageIndex < sourcePages.size || carry.isNotEmpty()) {
            val source = if (pageIndex == 0 && sourcePages[0].isEmpty()) defaultPackages else sourcePages.getOrNull(pageIndex).orEmpty()
            val quoteCells = if (pageIndex == 0 && quoteVisible) QUOTE_CELLS else 0
            val endCell = CELL_COUNT - quoteCells
            val maxRows = ((endCell - HEADER_CELLS) / COLUMN_COUNT).coerceAtLeast(0)
            val savedRows = if (pageIndex < sourcePages.size) widgetRowsByPage[pageIndex] ?: 0 else 0
            val rows = savedRows.coerceIn(0, maxRows)
            val first = (HEADER_CELLS + rows * COLUMN_COUNT).coerceIn(HEADER_CELLS, endCell)
            val slots = MutableList(CELL_COUNT) { "-" }
            val pending = ArrayDeque<String>()
            if (carry.isNotEmpty()) { pending.addAll(carry); carry.clear() }
            val savedPageStructureValid = source.size == CELL_COUNT && savedRows == rows &&
                source.indices.all { index -> source[index].isNotBlank() && (source[index] == "-" || index >= HEADER_CELLS && index in first until endCell) }
            val reflowPage = !savedPageStructureValid
            source.forEachIndexed { index, token ->
                if (token.isBlank() || token == "-" || !seen.add(token)) return@forEachIndexed
                if (!reflowPage && index in first until endCell && slots[index] == "-") slots[index] = token
                else pending.addLast(token)
            }
            while (pending.isNotEmpty()) {
                val token = pending.removeFirst()
                val free = (first until endCell).firstOrNull { slots[it] == "-" }
                if (free == null) carry.addLast(token) else slots[free] = token
            }
            result.add(slots)
            pageIndex++
        }
        return result
    }

}

/** maxResizeWidth/Height are not available before Android 12 (API 31). */
internal fun widgetResizeMaximum(apiLevel: Int, declaredMaximum: Int): Int =
    if (apiLevel >= 31) declaredMaximum.coerceAtLeast(0) else 0

internal fun widgetTargetCellHeightForApi(apiLevel: Int, declaredRows: Int): Int =
    if (apiLevel >= 31) declaredRows.coerceAtLeast(0) else 0

internal fun widgetTargetCellHeight(info: android.appwidget.AppWidgetProviderInfo): Int =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        widgetTargetCellHeightForApi(android.os.Build.VERSION.SDK_INT, info.targetCellHeight)
    } else 0
