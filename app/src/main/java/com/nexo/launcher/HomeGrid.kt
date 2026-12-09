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
internal fun homeIconSizing(cellHeightDp: Float, scale: Float = DEFAULT_HOME_ICON_SCALE): HomeIconSizing {
    val height = cellHeightDp.coerceAtLeast(0f)
    val normalized = scale.coerceIn(0f, 1f)
    val labelFontSize = 10.5f + 4.5f * normalized
    val labelGap = 7f - 2.5f * normalized
    // Reserve a conservative line-height plus the chosen gap before allocating the icon.
    val textAndGap = labelFontSize * 1.3f + labelGap
    val showLabel = height >= textAndGap + 28f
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

/** Derive widget row occupancy from the live measured launcher grid, never an assumed 100dp cell. */
internal fun homeGridCellHeightDp(availableHeightDp: Float, firstPage: Boolean, gapDp: Float = HOME_GRID_GAP_DP): Float {
    val lineGaps = if (firstPage) 4 else 5
    return ((availableHeightDp.coerceAtLeast(0f) - gapDp.coerceAtLeast(0f) * lineGaps) / HomeGrid.ROW_COUNT)
        .coerceAtLeast(1f)
}

internal fun widgetRowsForHeight(heightDp: Int, cellHeightDp: Float, gapDp: Float = HOME_GRID_GAP_DP): Int {
    val cell = cellHeightDp.coerceAtLeast(1f)
    val gap = gapDp.coerceAtLeast(0f)
    val wanted = heightDp.coerceAtLeast(1).toFloat()
    return kotlin.math.ceil((wanted + gap) / (cell + gap)).toInt().coerceAtLeast(1)
}

internal fun widgetSpanHeightDp(rows: Int, cellHeightDp: Float, gapDp: Float = HOME_GRID_GAP_DP): Float {
    val count = rows.coerceAtLeast(1)
    return cellHeightDp.coerceAtLeast(1f) * count + gapDp.coerceAtLeast(0f) * (count - 1)
}

internal data class HomeWidgetSpec(val id: Int, val columnSpan: Int, val rows: Int, val preferredCell: Int? = null)

internal data class HomeWidgetPlacement(val id: Int, val firstCell: Int, val columnSpan: Int, val rows: Int) {
    val occupiedCells: Set<Int>
        get() = buildSet {
            val firstRow = firstCell / HomeGrid.COLUMN_COUNT
            val firstColumn = firstCell % HomeGrid.COLUMN_COUNT
            for (row in firstRow until firstRow + rows) {
                for (column in firstColumn until firstColumn + columnSpan) add(row * HomeGrid.COLUMN_COUNT + column)
            }
        }
}

internal object HomeGrid {
    /** Pack widget rectangles without reserving unrelated cells in their rows. */
    fun placeWidgets(
        widgets: List<HomeWidgetSpec>,
        quoteVisible: Boolean,
        firstCell: Int = HEADER_CELLS,
        cellCount: Int = CELL_COUNT,
    ): List<HomeWidgetPlacement> {
        val blocked = mutableSetOf<Int>().apply {
            addAll(0 until firstCell)
            if (quoteVisible) addAll((cellCount - QUOTE_CELLS).coerceAtLeast(firstCell) until cellCount)
        }
        val result = mutableListOf<HomeWidgetPlacement>()
        widgets.forEach { widget ->
            val width = widget.columnSpan.coerceIn(1, COLUMN_COUNT)
            val height = widget.rows.coerceAtLeast(1)
            val candidates = listOfNotNull(widget.preferredCell?.takeIf { it in firstCell until cellCount }) + (firstCell until cellCount).toList()
            val start = candidates.distinct().firstOrNull { candidate ->
                val row = candidate / COLUMN_COUNT
                val column = candidate % COLUMN_COUNT
                column + width <= COLUMN_COUNT && row + height <= ROW_COUNT &&
                    (row until row + height).all { r ->
                        (column until column + width).all { c -> r * COLUMN_COUNT + c !in blocked }
                    }
            } ?: return@forEach
            val placement = HomeWidgetPlacement(widget.id, start, width, height)
            result += placement
            blocked += placement.occupiedCells
        }
        return result
    }

    fun availableAppCells(widgetCells: Set<Int>, quoteVisible: Boolean, cellCount: Int = CELL_COUNT): List<Int> {
        val end = if (quoteVisible) (cellCount - QUOTE_CELLS).coerceAtLeast(HEADER_CELLS) else cellCount
        return (HEADER_CELLS until end).filter { it !in widgetCells }
    }

    /** Snap an out-of-bounds drag to the nearest legal grid cell, including the last screen row. */
    fun clampWidgetCell(firstCell: Int, columnSpan: Int, rows: Int, quoteVisible: Boolean): Int? {
        val width = columnSpan.coerceIn(1, COLUMN_COUNT)
        val height = rows.coerceAtLeast(1)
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
        val sourcePages = pages.ifEmpty { listOf(emptyList()) }
        val result = mutableListOf<List<String>>()
        val seen = mutableSetOf<String>()
        var carry = emptyList<String>()
        var pageIndex = 0
        while (pageIndex < sourcePages.size || carry.isNotEmpty()) {
            val original = sourcePages.getOrNull(pageIndex).orEmpty()
            val source = if (pageIndex == 0 && original.isEmpty()) defaultPackages else original
            val slots = MutableList(CELL_COUNT) { "-" }
            val available = availableAppCells(widgetCellsByPage[pageIndex].orEmpty(), quoteVisible && pageIndex == 0)
            val pending = mutableListOf<String>()
            pending.addAll(carry)
            // Consume the previous page's overflow before collecting this page's remainder.
            // Keeping the old list here duplicates carried apps on every blocked page and can
            // grow without bound until the launcher runs out of memory.
            carry = emptyList()
            source.forEachIndexed { index, token ->
                if (token.isBlank() || token == "-" || !seen.add(token)) return@forEachIndexed
                if (index in available && slots[index] == "-") slots[index] = token else pending += token
            }
            pending.forEach { token ->
                val free = available.firstOrNull { slots[it] == "-" }
                if (free == null) carry += token else slots[free] = token
            }
            result += slots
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
        val normalizedPages = mutableListOf<List<String>>()
        val seenTokens = mutableSetOf<String>()
        var carry = emptyList<String>()
        var pageIndex = 0

        while (pageIndex < sourcePages.size || carry.isNotEmpty()) {
            val savedPage = sourcePages.getOrNull(pageIndex).orEmpty()
            val source = if (pageIndex == 0 && savedPage.isEmpty()) defaultPackages else savedPage
            val widgetRows = (widgetRowsByPage[pageIndex] ?: 0).coerceAtLeast(0)
            val firstAvailable = (HEADER_CELLS + widgetRows * COLUMN_COUNT).coerceIn(0, CELL_COUNT)
            val reservedQuoteCells = if (pageIndex == 0 && quoteVisible) QUOTE_CELLS else 0
            val endAvailable = (CELL_COUNT - reservedQuoteCells).coerceAtLeast(firstAvailable)
            val slots = MutableList(CELL_COUNT) { "-" }

            val uniqueSource = source.mapIndexed { slot, token ->
                if (token.isNotBlank() && token != "-" && !seenTokens.add(token)) slot to "-"
                else slot to token
            }
            val tokens = uniqueSource.map { it.second }.filter { it.isNotBlank() && it != "-" }
            val hasReservedCellConflict = uniqueSource.any { (slot, token) ->
                token.isNotBlank() && token != "-" && slot !in firstAvailable until endAvailable
            }
            val remaining = mutableListOf<String>()

            if (carry.isNotEmpty() || hasReservedCellConflict) {
                (carry + tokens).forEach { token ->
                    val free = (firstAvailable until endAvailable).firstOrNull { slots[it] == "-" }
                    if (free == null) remaining += token else slots[free] = token
                }
            } else {
                uniqueSource.forEach { (slot, token) ->
                    if (slot in 0 until CELL_COUNT && token.isNotBlank() && token != "-") slots[slot] = token
                }
            }

            carry = remaining
            normalizedPages += slots
            pageIndex++
        }
        return normalizedPages
    }
}
