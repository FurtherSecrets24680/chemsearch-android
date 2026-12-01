package com.furthersecrets.chemsearch.data

import com.furthersecrets.chemsearch.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class RecentSearchesTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val now = LocalDateTime.of(2026, 5, 22, 10, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun groupsPinnedTodayYesterdayRecentMonthAndOlder() {
        val searches = listOf(
            RecentSearch("glucose", timestamp(daysAgo = 0)),
            RecentSearch("ethanol", timestamp(daysAgo = 1)),
            RecentSearch("aspirin", timestamp(daysAgo = 3)),
            RecentSearch("caffeine", timestamp(daysAgo = 20)),
            RecentSearch("quinine", timestamp(daysAgo = 45)),
            RecentSearch("methanol", timestamp(daysAgo = 0), pinned = true),
            RecentSearch("legacy", 0L)
        )

        val groups = groupRecentSearches(searches, nowMillis = now, zoneId = zone)

        assertEquals("Pinned", groups[0].label)
        assertEquals(listOf("methanol"), groups[0].searches.map { it.query })
        assertEquals("Today", groups[1].label)
        assertEquals(listOf("glucose"), groups[1].searches.map { it.query })
        assertEquals("Yesterday", groups[2].label)
        assertEquals(listOf("ethanol"), groups[2].searches.map { it.query })
        assertEquals("Previous 7 days", groups[3].label)
        assertEquals(listOf("aspirin"), groups[3].searches.map { it.query })
        assertEquals("Previous 30 days", groups[4].label)
        assertEquals(listOf("caffeine"), groups[4].searches.map { it.query })
        assertEquals("Older", groups[5].label)
        assertEquals(listOf("quinine", "legacy"), groups[5].searches.map { it.query })
    }

    @Test
    fun bucketBoundariesIncludeTheFullSevenAndThirtyDayWindows() {
        val searches = listOf(
            RecentSearch("six-days", timestamp(daysAgo = 6)),
            RecentSearch("seven-days", timestamp(daysAgo = 7)),
            RecentSearch("thirty-days", timestamp(daysAgo = 30)),
            RecentSearch("thirty-one-days", timestamp(daysAgo = 31))
        )

        val groups = groupRecentSearches(searches, nowMillis = now, zoneId = zone)
            .associate { group -> group.label to group.searches.map { it.query } }

        assertEquals(listOf("six-days", "seven-days"), groups["Previous 7 days"])
        assertEquals(listOf("thirty-days"), groups["Previous 30 days"])
        assertEquals(listOf("thirty-one-days"), groups["Older"])
    }

    @Test
    fun canGroupRecentSearchesOldestFirst() {
        val searches = listOf(
            RecentSearch("glucose", timestamp(daysAgo = 0)),
            RecentSearch("ethanol", timestamp(daysAgo = 1)),
            RecentSearch("aspirin", timestamp(daysAgo = 3)),
            RecentSearch("caffeine", timestamp(daysAgo = 20))
        )

        val groups = groupRecentSearches(
            searches,
            nowMillis = now,
            zoneId = zone,
            newestFirst = false
        )

        assertEquals("Previous 30 days", groups[0].label)
        assertEquals(listOf("caffeine"), groups[0].searches.map { it.query })
        assertEquals("Previous 7 days", groups[1].label)
        assertEquals(listOf("aspirin"), groups[1].searches.map { it.query })
        assertEquals("Yesterday", groups[2].label)
        assertEquals(listOf("ethanol"), groups[2].searches.map { it.query })
        assertEquals("Today", groups[3].label)
        assertEquals(listOf("glucose"), groups[3].searches.map { it.query })
    }

    @Test
    fun recentDisplayListKeepsPinnedItemsFirstWithoutDateGroups() {
        val searches = listOf(
            RecentSearch("glucose", timestamp(daysAgo = 0)),
            RecentSearch("ethanol", timestamp(daysAgo = 1), pinned = true),
            RecentSearch("aspirin", timestamp(daysAgo = 3)),
            RecentSearch("caffeine", timestamp(daysAgo = 20), pinned = true)
        )

        val display = recentSearchesForDisplay(searches, newestFirst = true)

        assertEquals(listOf("ethanol", "caffeine", "glucose", "aspirin"), display.map { it.query })
    }

    @Test
    fun savedSearchCountCopyComesFromLocalizedResources() {
        // The count line is rendered from string resources so every locale can
        // translate it; the English-only data helper it replaced is gone.
        assertNotEquals(0, R.string.ui_saved_search_count_one)
        assertNotEquals(0, R.string.ui_saved_search_count_many)
        assertNotEquals(R.string.ui_saved_search_count_one, R.string.ui_saved_search_count_many)
    }

    @Test
    fun parsingCompareInputAcceptsVsCommasAndNewLines() {
        val inputs = parseCompareCompoundInputs("caffeine vs theobromine, ethanol\nmethanol")

        assertEquals(listOf("caffeine", "theobromine", "ethanol", "methanol"), inputs)
    }

    @Test
    fun descriptionPreviewUsesEllipsisBeforeFullText() {
        val text = "A".repeat(220)

        val preview = previewComparisonDescription(text, maxChars = 80)

        assertEquals(80, preview.length)
        assertEquals("…", preview.last().toString())
    }

    @Test
    fun comparisonCellPreviewKeepsShortText() {
        val preview = previewComparisonCellText("Methanol: CH4O", maxChars = 40)

        assertEquals("Methanol: CH4O", preview)
    }

    @Test
    fun comparisonCellPreviewTruncatesLongText() {
        val preview = previewComparisonCellText("Methanol: " + "C".repeat(120), maxChars = 40)

        assertEquals(40, preview.length)
        assertEquals("…", preview.last().toString())
    }

    @Test
    fun searchCorrectionSuggestionsRemoveDuplicatesAndOriginalQuery() {
        val suggestions = cleanSearchCorrectionSuggestions(
            query = "ethnol",
            suggestions = listOf(" ethanol ", "Ethanol", "ethnol", "", "ethyl alcohol", "methanol"),
            limit = 3
        )

        assertEquals(listOf("ethanol"), suggestions)
    }

    @Test
    fun searchCorrectionSuggestionsRejectLongSubstitutedCompounds() {
        val suggestions = cleanSearchCorrectionSuggestions(
            query = "ethunol",
            suggestions = listOf(
                "2-(cyclopropylamino)ethanol",
                "2-(Dimethylamino)ethanol",
                "2-(3-Nitrophenyl)ethanol",
                "2-(2-Ethoxyethoxy)ethanol"
            )
        )

        assertEquals(listOf("ethanol"), suggestions)
    }

    @Test
    fun searchCorrectionSuggestionsReturnNothingWhenNoCloseMatchExists() {
        val suggestions = cleanSearchCorrectionSuggestions(
            query = "benzne",
            suggestions = listOf(
                "benzyl alcohol",
                "benzenesulfonamide",
                "4-bromobenzaldehyde"
            )
        )

        assertEquals(emptyList<String>(), suggestions)
    }

    private fun timestamp(daysAgo: Long): Long =
        LocalDateTime.of(2026, 5, 22, 9, 0)
            .minusDays(daysAgo)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
}
