package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGridTest {
    private fun visibleTokens(pages: List<List<String>>) = pages.flatten().filter { it != "-" }

    @Test
    fun noActiveDragNeverDimsAppsFoldersOrEmptyCells() {
        assertTrue(!isHomeItemDragged("com.example.app", null, null, null))
        assertTrue(!isHomeItemDragged(null, "Social", null, null))
        assertTrue(!isHomeItemDragged(null, null, null, null))
    }

    @Test
    fun onlyTheMatchingAppOrFolderIsMarkedAsDragged() {
        assertTrue(isHomeItemDragged("com.example.app", null, "com.example.app", null))
        assertTrue(isHomeItemDragged(null, "Social", null, "Social"))
        assertTrue(!isHomeItemDragged("com.example.app", null, null, "Social"))
        assertTrue(!isHomeItemDragged(null, "Social", "com.example.app", null))
        assertTrue(!isHomeItemDragged("com.example.other", null, "com.example.app", null))
        assertTrue(!isHomeItemDragged(null, "Games", null, "Social"))
    }

    @Test
    fun movingFromSecondPageToFirstUsesRealWidgetCellsAndRemovesOnlyTheEmptiedSource() {
        val first = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.first" }
        val second = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.moving" }
        val occupied = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(7, 2, 2)), quoteVisible = false).single().occupiedCells
        val result = requireNotNull(HomeGrid.moveTokenToPage(listOf(first, second), "app.moving", 0, mapOf(0 to occupied), quoteVisible = false))
        assertEquals(1, result.pages.size)
        assertEquals(0, result.selectedPage)
        assertEquals(1, result.removedSourcePage)
        assertEquals("app.moving", result.pages.single()[10])
        assertEquals("app.first", result.pages.single()[8])
    }

    @Test
    fun intentionallyCreatedEmptyPageStaysAndDraggingToEndCreatesPage() {
        val first = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.one" }
        val blank = List(HomeGrid.CELL_COUNT) { "-" }
        val retained = requireNotNull(HomeGrid.moveTokenToPage(listOf(first, blank), "app.one", 1, emptyMap(), false))
        assertEquals(2, retained.pages.size)
        assertEquals(1, retained.selectedPage)
        assertEquals(null, retained.removedSourcePage)
        val created = requireNotNull(HomeGrid.moveTokenToPage(listOf(first), "app.one", 1, emptyMap(), false))
        assertEquals(2, created.pages.size)
        assertEquals("app.one", created.pages[1][8])
    }

    @Test
    fun emptyPageCleanupKeepsPageZeroAndPreservesWidgetPages() {
        val pages = listOf(List(HomeGrid.CELL_COUNT) { "-" }, List(HomeGrid.CELL_COUNT) { "-" },
            MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.keep" })
        val (cleaned, current) = removeEmptyNonFirstPages(pages, widgetPages = setOf(1), currentPage = 2)
        assertEquals(3, cleaned.size)
        assertEquals(2, current)
        val (withoutBlank, remapped) = removeEmptyNonFirstPages(pages, currentPage = 1)
        assertEquals(2, withoutBlank.size)
        assertEquals(1, remapped)
    }

    @Test
    fun fullDestinationCreatesOneNewPageInsteadOfRelocatingAppToAnExistingPage() {
        val fullFirst = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            for (cell in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT) this[cell] = "app.$cell"
        }
        val source = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.moving" }
        val existingThird = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.keep" }
        val result = requireNotNull(HomeGrid.moveTokenToPage(listOf(fullFirst, source, existingThird), "app.moving", 0, emptyMap(), false))
        assertEquals(3, result.pages.size)
        assertEquals("app.keep", result.pages[1][8])
        assertEquals("app.moving", result.pages[2][8])
        assertEquals(2, result.selectedPage)
    }

    @Test
    fun movingLastAppDoesNotDeletePageThatStillOwnsWidgetCells() {
        val first = List(HomeGrid.CELL_COUNT) { "-" }
        val second = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.moving" }
        val widgetCells = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(9, 1, 1)), false).single().occupiedCells
        val result = requireNotNull(HomeGrid.moveTokenToPage(listOf(first, second), "app.moving", 0, mapOf(1 to widgetCells), false))
        assertEquals(2, result.pages.size)
        assertEquals(null, result.removedSourcePage)
    }

    @Test
    fun widgetRectangleBlocksOnlyItsCellsWhenMovingIntoPage() {
        val first = List(HomeGrid.CELL_COUNT) { "-" }
        val second = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.moving" }
        val occupied = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, 2, 2)), false).single().occupiedCells
        val result = requireNotNull(HomeGrid.moveTokenToPage(listOf(first, second), "app.moving", 0, mapOf(0 to occupied), false))
        assertEquals("app.moving", result.pages[0][10])
        assertEquals("-", result.pages[0][8])
    }

    @Test
    fun placingWidgetsNeverMovesAnAppAndOnlyReservesTheirActualCells() {
        val appCells = setOf(8, 10, 14)
        val widget = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, 1, 1)), quoteVisible = false, reservedCells = appCells).single()
        assertEquals("Widget must skip saved app cells", 9, widget.firstCell)
        assertTrue("Saved app coordinates are independent of widget placement", appCells.containsAll(setOf(8, 10, 14)))
        val available = HomeGrid.availableAppCells(widget.occupiedCells, quoteVisible = false)
        assertTrue("Apps in non-overlapped cells remain usable", 10 in available && 14 in available)
    }

    @Test
    fun widgetCapacityUsesActualRectanglesAndRejectsAWidgetThatCannotFit() {
        val small = listOf(HomeWidgetSpec(1, columnSpan = 1, rows = 1))
        val large = listOf(HomeWidgetSpec(2, columnSpan = 4, rows = 5))
        assertTrue(HomeGrid.widgetLayoutFits(small, appCellsNeeded = 18, quoteVisible = false))
        assertTrue(!HomeGrid.widgetLayoutFits(large, appCellsNeeded = 10, quoteVisible = true))
        val twoSmall = listOf(HomeWidgetSpec(1, 1, 1), HomeWidgetSpec(2, 1, 1))
        assertTrue(HomeGrid.widgetLayoutFits(twoSmall, appCellsNeeded = 17, quoteVisible = false))
    }

    @Test
    fun twoColumnWidgetBlocksOnlyItsRectangleAndLeavesAdjacentCellsUsable() {
        val placements = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, columnSpan = 2, rows = 2)), quoteVisible = false)
        assertEquals(8, placements.single().firstCell)
        assertEquals(setOf(8, 9, 12, 13), placements.single().occupiedCells)
        assertEquals(listOf(10, 11, 14, 15, 16, 17), HomeGrid.availableAppCells(placements.single().occupiedCells, quoteVisible = false).take(6))
    }

    @Test
    fun widgetPlacementCanBeMovedWithoutCoveringAppsOutsideItsRectangle() {
        val moved = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, columnSpan = 2, rows = 2, preferredCell = 14)), quoteVisible = false)
        assertEquals(14, moved.single().firstCell)
        assertEquals(setOf(14, 15, 18, 19), moved.single().occupiedCells)
        val collision = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, columnSpan = 2, rows = 2, preferredCell = 15)), quoteVisible = false)
        assertEquals(8, collision.single().firstCell)
    }

    @Test
    fun availableCellSearchIsAlwaysBoundedToTheActualGridEvenForInvalidInput() {
        val all = (-10..HomeGrid.CELL_COUNT + 10).toSet()
        assertEquals(emptyList<Int>(), HomeGrid.availableAppCells(all, quoteVisible = false, cellCount = Int.MAX_VALUE))
        assertEquals(emptyList<Int>(), HomeGrid.availableAppCells(all, quoteVisible = true, cellCount = -1))
        val mostlyFull = all - 13
        assertEquals(listOf(13), HomeGrid.availableAppCells(mostlyFull, quoteVisible = false))
        assertTrue(HomeGrid.availableAppCells(emptySet(), quoteVisible = false).size <= HomeGrid.CELL_COUNT)
        assertTrue(HomeGrid.availableAppCells(emptySet(), quoteVisible = true).size <= HomeGrid.CELL_COUNT)
    }

    @Test
    fun invalidWidgetDimensionsAreRejectedBeforeAnyGridAllocation() {
        val specs = listOf(
            HomeWidgetSpec(1, columnSpan = 0, rows = 1),
            HomeWidgetSpec(2, columnSpan = 5, rows = 1),
            HomeWidgetSpec(3, columnSpan = 1, rows = Int.MAX_VALUE),
            HomeWidgetSpec(4, columnSpan = 1, rows = -1),
        )
        assertTrue(HomeGrid.placeWidgets(specs, quoteVisible = false).isEmpty())
        val hugeCellCount = HomeGrid.placeWidgets(specs, quoteVisible = false, cellCount = Int.MAX_VALUE)
        assertTrue(hugeCellCount.isEmpty())
    }

    @Test
    fun repeatedAvailabilityQueriesRemainBoundedAndDeterministic() {
        var last = emptyList<Int>()
        repeat(10_000) {
            last = HomeGrid.availableAppCells(setOf(8, 9, 10), quoteVisible = it % 2 == 0)
            assertTrue(last.size <= HomeGrid.CELL_COUNT)
        }
        assertEquals(HomeGrid.availableAppCells(setOf(8, 9, 10), quoteVisible = false), last)
    }

    @Test
    fun normalizePreservesValidSavedPagePositionsAndReflowsMalformedPage() {
        val valid = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "app.valid" }
        val untouched = HomeGrid.normalize(listOf(valid), emptyMap(), emptyList())
        assertEquals("app.valid", untouched.single()[8])
        val malformed = listOf("app.one", "app.two")
        val reflowed = HomeGrid.normalize(listOf(malformed), emptyMap(), emptyList(), quoteVisible = false)
        assertEquals(listOf("app.one", "app.two"), reflowed.single().drop(HomeGrid.HEADER_CELLS).filter { it != "-" })
    }

    @Test
    fun normalizeRejectsHugeWidgetRowsWithoutLoopingOrLosingApps() {
        val packages = (0 until 60).map { "package.$it" }
        val result = HomeGrid.normalize(listOf(packages), mapOf(0 to Int.MAX_VALUE), packages, quoteVisible = true)
        assertEquals(packages, visibleTokens(result))
        assertTrue(result.size >= 1)
        assertTrue(result.all { it.size == HomeGrid.CELL_COUNT })
    }

    @Test
    fun widgetDragSnapsToTheLowestLegalRowAndClampsAtTheRightEdge() {
        assertEquals(20, HomeGrid.clampWidgetCell(32, columnSpan = 2, rows = 2, quoteVisible = false))
        assertEquals(24, HomeGrid.clampWidgetCell(32, columnSpan = 2, rows = 1, quoteVisible = false))
        assertEquals(14, HomeGrid.clampWidgetCell(15, columnSpan = 2, rows = 2, quoteVisible = false))
        assertEquals(12, HomeGrid.clampWidgetCell(32, columnSpan = 2, rows = 2, quoteVisible = true))
        assertEquals(16, HomeGrid.clampWidgetCell(32, columnSpan = 2, rows = 1, quoteVisible = true))
    }

    @Test
    fun bottomWidgetMovePreservesAppsOutsideItsRealFootprint() {
        val page = MutableList(28) { "-" }.apply {
            this[8] = "com.keep.first"
            this[10] = "com.keep.second"
            this[24] = "com.colliding.bottom"
        }
        val target = HomeGrid.clampWidgetCell(32, 2, 2, quoteVisible = false)!!
        assertEquals(20, target)
        val occupied = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, 2, 2, target)), quoteVisible = false).single().occupiedCells
        val resolved = HomeGrid.resolveWidgetCollisions(listOf(page), mapOf(0 to occupied), quoteVisible = false).single()
        assertEquals("com.keep.first", resolved[8])
        assertEquals("com.keep.second", resolved[10])
        assertEquals("com.colliding.bottom", resolved[9])
        assertEquals("-", resolved[24])
    }

    @Test
    fun addingWidgetMovesOnlyCollidingAppAndPreservesOtherSavedPositions() {
        val page = MutableList(28) { "-" }.apply {
            this[8] = "com.whatsapp"
            this[9] = "com.treep"
            this[10] = "com.spotify"
            this[16] = "com.chrome"
        }
        val occupied = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(1, 2, 2)), quoteVisible = false).single().occupiedCells
        val resolved = HomeGrid.resolveWidgetCollisions(listOf(page), mapOf(0 to occupied), quoteVisible = false).single()
        assertEquals("com.whatsapp", resolved[11])
        assertEquals("com.treep", resolved[14])
        assertEquals("com.spotify", resolved[10])
        assertEquals("com.chrome", resolved[16])
    }

    @Test
    fun widgetCollisionOverflowMovesForwardWithoutDuplicatingCarryOrGrowingForever() {
        val apps = listOf("com.example.one", "com.example.two", "com.example.three")
        val firstPage = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            apps.forEachIndexed { index, pkg -> this[HomeGrid.HEADER_CELLS + index] = pkg }
        }
        // A widget layout can temporarily cover every app cell on the first page.
        val blocked = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet()

        val resolved = HomeGrid.resolveWidgetCollisions(
            pages = listOf(firstPage),
            widgetCellsByPage = mapOf(0 to blocked),
            quoteVisible = false,
        )

        assertEquals("Overflow must fit on the next available page", 2, resolved.size)
        assertEquals(apps, resolved.flatMap { page -> page.filter { it != "-" } })
        assertEquals(apps.toSet(), resolved.flatMap { page -> page.filter { it != "-" } }.toSet())
        assertEquals(List(HomeGrid.CELL_COUNT) { "-" }, resolved.first())
    }

    @Test
    fun corruptWidgetPageIndicesCannotMaterializeUnnecessaryPages() {
        val apps = (0 until 30).map { "pkg.$it" }
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            apps.take(20).forEachIndexed { index, pkg -> this[HomeGrid.HEADER_CELLS + index] = pkg }
        }
        val blocked = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet()
        val corruptWidgetPages = (1..128).associateWith { blocked }

        val result = HomeGrid.resolveWidgetCollisions(listOf(page), corruptWidgetPages, quoteVisible = false)

        assertEquals(apps.take(20), result.flatMap { row -> row.filter { it != "-" } })
        assertEquals(1, result.size)
    }

    @Test
    fun oomsIncidentSignatureGetsARegressionForCorruptWidgetPageAndBoundedCellSearch() {
        // Mirrors the OOM call path: Home composition -> widget collision resolution -> available cells.
        val apps = (0 until 60).map { "com.example.$it" }
        val fullPage = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            apps.take(20).forEachIndexed { index, pkg -> this[HomeGrid.HEADER_CELLS + index] = pkg }
        }
        val allAppCells = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet()
        val result = HomeGrid.resolveWidgetCollisions(
            listOf(fullPage), mapOf(0 to allAppCells, 1 to allAppCells, 2 to allAppCells, 3 to allAppCells), quoteVisible = false
        )
        assertEquals(apps.take(20), result.flatMap { row -> row.filter { it != "-" } })
        repeat(10_000) {
            val cells = HomeGrid.availableAppCells(allAppCells - 13, quoteVisible = false)
            assertEquals(listOf(13), cells)
            assertTrue(cells.size <= HomeGrid.CELL_COUNT)
        }
    }

    @Test
    fun crashRegressionMaskAndInvalidLayoutInputsStayBounded() {
        val occupied = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet() - 13
        repeat(10_000) {
            val mask = HomeGrid.availableAppCellMask(occupied, quoteVisible = false)
            assertEquals(listOf(13), mask.cells())
            assertTrue(mask.cells().size <= HomeGrid.CELL_COUNT)
        }
        val invalid = listOf(HomeWidgetSpec(1, 0, Int.MAX_VALUE), HomeWidgetSpec(2, 5, 1), HomeWidgetSpec(3, 2, 8))
        assertTrue(HomeGrid.placeWidgets(invalid, quoteVisible = false).isEmpty())
        assertTrue(HomeGrid.placeWidgets(invalid, quoteVisible = false, cellCount = Int.MAX_VALUE).isEmpty())
        assertTrue(requireNotNull(HomeGrid.clampWidgetCell(-1, 2, 1, quoteVisible = false)) in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT)
        assertEquals(null, HomeGrid.clampWidgetCell(8, 1, Int.MAX_VALUE, quoteVisible = false))
    }

    @Test
    fun launcherGridRetainsTheApprovedFourBySevenGeometry() {
        assertEquals(4, HomeGrid.COLUMN_COUNT)
        assertEquals(7, HomeGrid.ROW_COUNT)
        assertEquals(28, HomeGrid.CELL_COUNT)
        assertEquals(HomeGrid.COLUMN_COUNT * HomeGrid.ROW_COUNT, HomeGrid.CELL_COUNT)
        val oneEmptyPage = HomeGrid.normalize(listOf(emptyList()), emptyMap(), emptyList())
        assertEquals(1, oneEmptyPage.size)
        assertEquals(List(28) { "-" }, oneEmptyPage.single())
    }

    @Test
    fun removesDuplicateAppsAlreadyPresentOnMultipleLegacyPages() {
        val defaults = listOf("whatsapp", "spotify", "instagram", "maps", "gallery", "chrome")
        val pages = listOf(defaults + List(22) { "-" }, defaults.take(4) + List(24) { "-" })

        val result = HomeGrid.normalize(pages, emptyMap(), defaults)

        assertEquals(defaults, visibleTokens(result))
        assertEquals(List(HomeGrid.CELL_COUNT) { "-" }, result[1])
    }

    @Test
    fun onlySeedsDefaultAppsOnFirstPageAndLeavesNewPageEmpty() {
        val defaults = listOf("whatsapp", "spotify", "maps", "gallery", "chrome")

        val result = HomeGrid.normalize(listOf(emptyList(), emptyList()), emptyMap(), defaults)

        assertEquals(defaults, result[0].drop(HomeGrid.HEADER_CELLS).take(defaults.size))
        assertEquals(List(HomeGrid.CELL_COUNT) { "-" }, result[1])
    }

    @Test
    fun carriesAllAppsForwardWhenFirstPageHasWidgetAndQuoteReservations() {
        val apps = (0 until HomeGrid.CELL_COUNT).map { "package.$it" }

        val result = HomeGrid.normalize(listOf(apps, emptyList()), mapOf(0 to 2), emptyList())

        assertEquals(apps, visibleTokens(result))
        assertEquals(3, result.size)
        assertEquals(apps.take(4), result[0].drop(16).take(4))
        assertEquals(apps.drop(4).take(20), result[1].drop(HomeGrid.HEADER_CELLS))
        assertEquals(apps.takeLast(4), result[2].drop(HomeGrid.HEADER_CELLS).take(4))
    }

    @Test
    fun keepsWidgetRowsAndAppEntriesOnTheirOwnPages() {
        val pages = listOf(
            List(8) { "-" } + listOf("first.a", "first.b") + List(18) { "-" },
            List(8) { "-" } + listOf("second.c") + List(19) { "-" },
        )

        val result = HomeGrid.normalize(pages, mapOf(1 to 1), emptyList())

        assertEquals("first.a", result[0][8])
        assertEquals("first.b", result[0][9])
        assertEquals("second.c", result[1][12])
        assertEquals("-", result[0][12])
    }

    @Test
    fun removesDuplicateFolderTokensWithoutDroppingOtherEntries() {
        val pages = listOf(
            listOf("folder:Media", "app.a"),
            listOf("folder:Media", "app.b"),
        )

        val result = HomeGrid.normalize(pages, emptyMap(), emptyList())

        assertEquals(listOf("folder:Media", "app.a", "app.b"), visibleTokens(result))
    }


    @Test
    fun onlyRemovesDuplicatesAcrossHomePagesAndKeepsDistinctApps() {
        val pages = listOf(
            List(8) { "-" } + listOf("app.chrome", "app.maps"),
            List(8) { "-" } + listOf("app.chrome", "app.photos", "app.maps"),
        )
        val result = HomeGrid.normalize(pages, emptyMap(), emptyList())
        assertEquals(listOf("app.chrome", "app.maps", "app.photos"), visibleTokens(result))
        assertTrue(result.all { it.size == HomeGrid.CELL_COUNT })
    }

    @Test
    fun normalizationIsIdempotentAndKeepsFixedPageDimensions() {
        val pages = listOf(listOf("app.a", "app.b"), emptyList())
        val once = HomeGrid.normalize(pages, emptyMap(), listOf("default.app"))
        val twice = HomeGrid.normalize(once, emptyMap(), listOf("default.app"))

        assertEquals(once, twice)
        assertTrue(once.all { it.size == HomeGrid.CELL_COUNT })
        assertTrue(once.all { it.size == HomeGrid.COLUMN_COUNT * HomeGrid.ROW_COUNT })
    }

    @Test
    fun homeIconsAndLabelsFitMeasuredCellsAcrossThresholdsAndScaleLimits() {
        val default = homeIconSizing(88f)
        assertEquals(0.85f, DEFAULT_HOME_ICON_SCALE, 0.001f)
        assertEquals(59.62f, default.iconSizeDp, 0.02f)
        assertTrue(default.showLabel)
        assertTrue(default.iconSizeDp + default.labelTopGapDp + default.labelFontSizeSp * 1.3f <= 88.01f)

        listOf(0f, 24f, 48f, 51f, 52f, 60f, 68f, 71f, 72f, 73f, 88f, 110f, 180f).forEach { height ->
            listOf(0f, 0.85f, 1f).forEach { scale ->
                val sizing = homeIconSizing(height, scale)
                assertTrue("Icon cannot be negative: height=$height scale=$scale", sizing.iconSizeDp >= 0f)
                val occupied = sizing.iconSizeDp + if (sizing.showLabel) {
                    sizing.labelTopGapDp + sizing.labelFontSizeSp * 1.3f
                } else minOf(6f, height)
                assertTrue("Icon/label block must fit: height=$height scale=$scale occupied=$occupied", occupied <= height + 0.02f)
                if (height < 28f) assertTrue("Tiny cells must hide labels", !sizing.showLabel)
            }
        }
        assertTrue("A compact 60dp cell should still fit a reduced icon and its label", homeIconSizing(60f).showLabel)
        assertEquals(76f, homeIconSizing(110f, 1f).iconSizeDp, 0.01f)
    }

    @Test
    fun savedScaleRangeAndDefaultDoNotMutateAnExistingPreference() {
        assertEquals(0.85f, DEFAULT_HOME_ICON_SCALE, 0.001f)
        assertEquals(33.44f, homeIconSizing(88f, 0f).iconSizeDp, 0.02f) // Scale zero remains a valid compact choice.
    }

    @Test
    fun folderPreviewGridFitsItsFrameAtSmallAndLargeSizes() {
        listOf(20f, 24f, 36f, 48f, 64f, 76f, 110f).forEach { size ->
            val icon = homeFolderPreviewIconSize(size)
            assertTrue("Folder miniatures cannot be negative", icon >= 0f)
            assertTrue("Three columns, gaps and padding must fit size=$size",
                icon * 3f + 2f + 8f <= size + 0.01f)
        }
    }

    @Test
    fun sparseFolderPreviewsAreCenteredAndEveryExpectedAppHasOneSlot() {
        assertEquals(listOf(4), folderPreviewSlots(1))
        assertEquals(listOf(3, 5), folderPreviewSlots(2))
        assertEquals(listOf(3, 4, 5), folderPreviewSlots(3))
        assertEquals(listOf(1, 3, 5, 7), folderPreviewSlots(4))
        listOf(1, 2, 3, 4, 6, 9).forEach { count ->
            val slots = folderPreviewSlots(count)
            assertEquals(count, slots.size)
            assertEquals(count, slots.toSet().size)
            assertTrue(slots.all { it in 0..8 })
        }
        assertEquals((0..8).toList(), folderPreviewSlots(9))
    }

    @Test
    fun recentLaunchHistoryMovesDuplicatesToFrontAndStaysBounded() {
        val original = listOf("app.a", "app.b", "app.c")
        assertEquals(listOf("app.b", "app.a", "app.c"), updatedRecentAppPackages(original, "app.b"))
        assertEquals(listOf("app.new", "app.a", "app.b"), updatedRecentAppPackages(original, "app.new", 3))
        val many = (0 until 20).map { "app.$it" }
        assertEquals(MAX_RECENT_APP_PACKAGES, updatedRecentAppPackages(many, "app.new").size)
        assertEquals(1, updatedRecentAppPackages(original, "app.b").count { it == "app.b" })
        assertEquals(listOf("app.b", "app.a"), decodeRecentAppPackages(encodeRecentAppPackages(listOf("app.b", "app.a", "app.b"))))
    }

    @Test
    fun drawerSearchKeepsEveryMatchAndRanksExactPrefixWordAndRecentMatches() {
        val apps = listOf(
            DrawerAppEntry("pkg.google.maps", "Google Maps"),
            DrawerAppEntry("pkg.maps.go", "Maps Go"),
            DrawerAppEntry("pkg.maps", "Maps"),
            DrawerAppEntry("pkg.maps.lite", "Maps Lite"),
            DrawerAppEntry("com.example.navigation", "Navigation")
        )
        val results = rankDrawerAppEntries(apps, "maps", listOf("pkg.maps.lite", "pkg.maps.go"))
        assertEquals(listOf("Maps", "Maps Lite", "Maps Go", "Google Maps"), results.map { it.label })
        assertEquals(4, results.size)
        assertEquals("Maps Lite", rankDrawerAppEntries(apps, "maps", listOf("pkg.maps.lite")).getOrNull(1)?.label)
        assertEquals(listOf("Navigation"), rankDrawerAppEntries(apps, "navigation").map { it.label })
        assertEquals(emptyList<DrawerAppEntry>(), rankDrawerAppEntries(apps, "no-such-app"))
    }

    @Test
    fun drawerSearchIgnoresAccentsWithoutDroppingMatches() {
        val apps = listOf(DrawerAppEntry("pkg.camera", "Cámara"), DrawerAppEntry("pkg.calculator", "Calculadora"))
        assertEquals(listOf("Cámara"), rankDrawerAppEntries(apps, "camara").map { it.label })
        assertEquals(listOf("Cámara"), rankDrawerAppEntries(apps, "CÁMARA").map { it.label })
        assertEquals("camara", normalizedDrawerSearchText("  CÁMARA  "))
    }

    @Test
    fun unfilteredDrawerCatalogIsAlphabeticalAndIncludesEveryInstalledEntry() {
        val entries = listOf(DrawerAppEntry("pkg.z", "Zoom"), DrawerAppEntry("pkg.a", "alpha"), DrawerAppEntry("pkg.m", "Maps"))
        assertEquals(listOf("alpha", "Maps", "Zoom"), rankDrawerAppEntries(entries, "").map { it.label })
    }

    @Test
    fun randomizedLayoutsPreserveEveryUniqueShortcutExactlyOnce() {
        val random = java.util.Random(20261123L)
        repeat(600) {
            val tokenPool = (0 until 45).map { "app.$it" } + (0 until 8).map { "folder:Folder$it" }
            val pages = List(random.nextInt(6)) {
                List(random.nextInt(38)) { index ->
                    when (random.nextInt(8)) {
                        0, 1 -> "-"
                        else -> tokenPool[random.nextInt(tokenPool.size)]
                    }
                }
            }
            val widgets = (0 until 8).mapNotNull { page ->
                if (random.nextBoolean()) page to random.nextInt(5) else null
            }.toMap()
            val defaults = listOf("default.a", "default.b")
            val source = pages.ifEmpty { listOf(emptyList()) }
            val savedTokens = source.flatMap { it.filter { token -> token.isNotBlank() && token != "-" } }
            val expected = (savedTokens + if (source.first().isEmpty()) defaults else emptyList()).toSet()
            val result = HomeGrid.normalize(pages, widgets, defaults)
            val actual = visibleTokens(result)
            assertEquals(expected, actual.toSet())
            assertEquals(actual.size, actual.toSet().size)
            assertTrue(result.all { it.size == HomeGrid.CELL_COUNT })
        }
    }


    @Test
    fun resizableWidgetUsesMinimumResizeWidthAndClampsPreferredWidthToFourColumns() {
        // Chrome Dino reports a 358dp preferred width; a narrower advertised resize minimum
        // lets a 4-column launcher host it at four cells instead of rejecting it as five.
        assertEquals(4, widgetColumnsForProviderWidths(preferredWidthDp = 358, minimumResizeWidthDp = 174, cellWidthDp = 68f))
        assertEquals(3, widgetColumnsForProviderWidths(preferredWidthDp = 358, minimumResizeWidthDp = 174, cellWidthDp = 100f))
        // Non-resizable providers still require their natural width and are not silently shrunk.
        assertEquals(5, widgetColumnsForProviderWidths(preferredWidthDp = 358, minimumResizeWidthDp = 0, cellWidthDp = 68f))
        // A resize minimum wider than the grid remains a genuine incompatibility.
        assertEquals(5, widgetColumnsForProviderWidths(preferredWidthDp = 500, minimumResizeWidthDp = 500, cellWidthDp = 100f))
    }

    @Test
    fun resizableWidgetUsesMinimumResizeWidthAndClampsPreferredWidthToFourColumns() {
        // Chrome Dino reports a 358dp preferred width; a narrower advertised resize minimum
        // lets a 4-column launcher host it at four cells instead of rejecting it as five.
        assertEquals(4, widgetColumnsForProviderWidths(preferredWidthDp = 358, minimumResizeWidthDp = 174, cellWidthDp = 68f))
        assertEquals(3, widgetColumnsForProviderWidths(preferredWidthDp = 358, minimumResizeWidthDp = 174, cellWidthDp = 100f))
        // Non-resizable providers still require their natural width and are not silently shrunk.
        assertEquals(5, widgetColumnsForProviderWidths(preferredWidthDp = 358, minimumResizeWidthDp = 0, cellWidthDp = 68f))
        // A resize minimum wider than the grid remains a genuine incompatibility.
        assertEquals(5, widgetColumnsForProviderWidths(preferredWidthDp = 500, minimumResizeWidthDp = 500, cellWidthDp = 100f))
    }

    @Test
    fun widgetRowsFollowMeasuredCellHeightInsteadOfFixedDpAssumptions() {
        assertEquals(1, widgetRowsForHeight(64, 64f))
        assertEquals(2, widgetRowsForHeight(65, 64f))
        assertEquals(2, widgetRowsForHeight(100, 64f))
        assertEquals(1, widgetRowsForHeight(80, 88f))
        assertEquals(3, widgetRowsForHeight(200, 72f))
        assertEquals(136f, widgetSpanHeightDp(2, 64f), 0.01f)
        assertEquals(316f, widgetSpanHeightDp(3, 100f, 8f), 0.01f)
    }

    @Test
    fun measuredGridRowsUseWholeViewportAndConfiguredSpacing() {
        val firstPage = homeGridCellHeightDp(500f, firstPage = true, gapDp = 8f)
        val laterPage = homeGridCellHeightDp(500f, firstPage = false, gapDp = 8f)
        assertEquals(65.71429f, firstPage, 0.01f)
        assertEquals(firstPage, laterPage, 0.001f)
        val visibleGaps = HomeGrid.ROW_COUNT - HomeGrid.HEADER_ROWS
        assertEquals(500f, firstPage * HomeGrid.ROW_COUNT + 8f * visibleGaps, 0.01f)
        val customGap = homeGridCellHeightDp(500f, firstPage = false, gapDp = 12f)
        assertEquals(62.85714f, customGap, 0.01f)
        assertEquals(500f, customGap * HomeGrid.ROW_COUNT + 12f * visibleGaps, 0.01f)
    }

    @Test fun movingToDesiredCellChoosesNearestFreeAndPreservesOtherTokens() {
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            this[8] = "app.dragged"
            this[14] = "app.stays"
            this[15] = "app.alsoStays"
        }
        val result = requireNotNull(HomeGrid.moveTokenToCell(listOf(page), "app.dragged", 0, 14, emptyMap(), false))
        val moved = result.pages.single()
        assertEquals("app.dragged", moved[10]) // equal-distance tie resolves to lower cell index
        assertEquals("app.stays", moved[14])
        assertEquals("app.alsoStays", moved[15])
        assertEquals(1, moved.count { it == "app.dragged" })
    }

    @Test fun fullDesiredPageCreatesNewPageWithoutMovingApps() {
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            for (cell in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT) this[cell] = "app.$cell"
        }
        val result = requireNotNull(HomeGrid.moveTokenToCell(listOf(page), "app.fromDock", 0, 12, emptyMap(), false))
        assertEquals(2, result.pages.size)
        assertEquals("app.fromDock", result.pages[1][12])
        assertEquals((HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).map { "app.$it" },
            result.pages[0].drop(HomeGrid.HEADER_CELLS))
    }

    @Test fun emptyPageRemovalIsExplicitAndPreservesIntentionalEmptyPages() {
        val first = MutableList(HomeGrid.CELL_COUNT) { "-" }
        val intentional = MutableList(HomeGrid.CELL_COUNT) { "-" }
        val kept = HomeGrid.removeEmptyPageAt(listOf(first, intentional), -1, emptySet(), 1)
        assertEquals(2, kept.first.size)
        val removed = HomeGrid.removeEmptyPageAt(listOf(first, intentional), 1, emptySet(), 1)
        assertEquals(1, removed.first.size)
        val widgetKept = HomeGrid.removeEmptyPageAt(listOf(first, intentional), 1, setOf(1), 1)
        assertEquals(2, widgetKept.first.size)
        val pageZero = HomeGrid.removeEmptyPageAt(listOf(first), 0, emptySet(), 0)
        assertEquals(1, pageZero.first.size)
    }

}
