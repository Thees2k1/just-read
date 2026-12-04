package com.justread.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.justread.app.ui.main.MainScreenContent
import com.justread.app.ui.main.MainScreenUiState
import com.justread.app.ui.theme.JustReadTheme
import com.justread.core.model.Book
import com.justread.core.model.LibraryFilter
import com.justread.core.model.LibraryFilterCategory
import com.justread.core.model.LibrarySort
import com.justread.core.model.SearchMatchSnippet
import com.justread.core.model.SearchMatchSource
import com.justread.core.model.SearchResultGroup
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Instrumented Compose UI tests for filtering, sorting, grouped FTS search, and direct page jump. */
class LibrarySearchAndFilterTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun filterChipsAndSortMenu_triggerExpectedCallbacks() {
    var selectedCategory: LibraryFilterCategory? = null
    var selectedSort: LibrarySort? = null

    composeTestRule.setContent {
      JustReadTheme {
        MainScreenContent(
          uiState =
            MainScreenUiState.Success(
              books =
                listOf(
                  Book(id = "1", title = "Offline Reader", totalPages = 10, currentPage = 3, fileUri = "a.pdf", isFavorite = true),
                ),
              filter = LibraryFilter(category = LibraryFilterCategory.ALL),
              sort = LibrarySort.LAST_OPENED_DESC,
            ),
          onBookClick = { _, _ -> },
          onAddBookClick = {},
          onSelectFilterCategory = { selectedCategory = it },
          onSelectSort = { selectedSort = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("filter_FAVORITES").performClick()
    assertEquals(LibraryFilterCategory.FAVORITES, selectedCategory)

    composeTestRule.onNodeWithTag("library_sort_button").performClick()
    composeTestRule.onNodeWithText("Title (A–Z)").performClick()
    assertEquals(LibrarySort.TITLE_ASC, selectedSort)
  }

  @Test
  fun groupedSearchResults_expandMatchesAndJumpDirectlyToPage() {
    val book = Book(id = "book-42", title = "Systems Design", totalPages = 120, fileUri = "s.pdf")
    val topMatches =
      listOf(
        SearchMatchSnippet(1L, "book-42", SearchMatchSource.PAGE_BODY, 15, "Consistent hashing overview", 110.0),
        SearchMatchSnippet(2L, "book-42", SearchMatchSource.PAGE_BODY, 42, "Replication quorum details", 105.0),
      )
    val allMatches =
      topMatches +
        SearchMatchSnippet(3L, "book-42", SearchMatchSource.PAGE_BODY, 88, "Partition recovery notes", 101.0)

    var jumpedTarget: Pair<String, Int?>? = null
    var expandedMap by mutableStateOf<Map<String, List<SearchMatchSnippet>>>(emptyMap())

    composeTestRule.setContent {
      JustReadTheme {
        MainScreenContent(
          uiState =
            MainScreenUiState.Success(
              books = listOf(book),
              searchQuery = "quorum",
              searchResults =
                listOf(
                  SearchResultGroup(
                    book = book,
                    topMatches = topMatches,
                    totalMatchCount = 3,
                    bestRankScore = 110.0,
                  ),
                ),
              expandedSearchMatches = expandedMap,
            ),
          onBookClick = { bookId, page -> jumpedTarget = bookId to page },
          onAddBookClick = {},
          onExpandSearchMatches = { bookId -> expandedMap = mapOf(bookId to allMatches) },
        )
      }
    }

    composeTestRule.onNodeWithText("Show more matches (+1)").performClick()
    composeTestRule.onNodeWithText("Partition recovery notes").assertExists()

    composeTestRule.onNodeWithText("Replication quorum details").performClick()
    assertEquals("book-42" to 42, jumpedTarget)
  }
}
