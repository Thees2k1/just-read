package com.justread.app.ui.main

import com.justread.core.data.repository.BookRepository
import com.justread.core.data.repository.CollectionRepository
import com.justread.core.data.repository.LibrarySearchRepository
import com.justread.core.data.repository.TagRepository
import com.justread.core.model.Book
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.Collection
import com.justread.core.model.LibraryFilter
import com.justread.core.model.LibraryFilterCategory
import com.justread.core.model.LibrarySort
import com.justread.core.model.ReadingStatus
import com.justread.core.model.SearchMatchSnippet
import com.justread.core.model.SearchMatchSource
import com.justread.core.model.SearchResultGroup
import com.justread.core.model.Tag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainScreenViewModelTest {

  private val testDispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun uiState_initiallyLoading_thenEmitsBooks() = runTest {
    val repo =
      FakeBookRepository(
        listOf(Book(id = "1", title = "Just Read Quick Guide", totalPages = 8, fileUri = "asset:///sample.pdf")),
      )
    val viewModel =
      MainScreenViewModel(
        bookRepository = repo,
        collectionRepository = FakeCollectionRepository(),
        tagRepository = FakeTagRepository(),
        searchRepository = FakeSearchRepository(),
      )

    assertEquals(MainScreenUiState.Loading, viewModel.uiState.first())
    val success =
      viewModel.uiState.first { it is MainScreenUiState.Success } as MainScreenUiState.Success
    advanceUntilIdle()
    assertEquals(1, success.books.size)
    assertEquals("Just Read Quick Guide", success.books.first().title)
  }

  @Test
  fun uiState_emitsError_whenRepositoryThrows() = runTest {
    val repo = FakeBookRepository(emptyList(), shouldFail = true)
    val viewModel =
      MainScreenViewModel(
        bookRepository = repo,
        collectionRepository = FakeCollectionRepository(),
        tagRepository = FakeTagRepository(),
        searchRepository = FakeSearchRepository(),
      )

    val errorState = viewModel.uiState.first { it is MainScreenUiState.Error }
    assertTrue(errorState is MainScreenUiState.Error)
  }

  @Test
  fun filterSortAndSearchExpansion_updateUiStateCorrectly() = runTest {
    val books =
      listOf(
        Book(
          id = "b1",
          title = "Beta Book",
          author = "Zed",
          fileUri = "b1.pdf",
          totalPages = 20,
          currentPage = 0,
          dateAddedEpochMs = 100L,
          isFavorite = true,
        ),
        Book(
          id = "b2",
          title = "Alpha Book",
          author = "Alice",
          fileUri = "b2.pdf",
          totalPages = 20,
          currentPage = 10,
          dateAddedEpochMs = 200L,
          lastOpenedEpochMs = 500L,
          isFavorite = false,
        ),
      )
    val repo = FakeBookRepository(books)
    val searchRepo = FakeSearchRepository(books.first())
    val viewModel =
      MainScreenViewModel(
        bookRepository = repo,
        collectionRepository = FakeCollectionRepository(),
        tagRepository = FakeTagRepository(),
        searchRepository = searchRepo,
      )

    viewModel.selectFilterCategory(LibraryFilterCategory.FAVORITES)
    advanceUntilIdle()
    val favState =
      viewModel.uiState.first {
        it is MainScreenUiState.Success && it.filter.category == LibraryFilterCategory.FAVORITES
      } as MainScreenUiState.Success
    assertEquals(listOf("b1"), favState.books.map { it.id })

    viewModel.selectFilterCategory(LibraryFilterCategory.ALL)
    viewModel.selectSort(LibrarySort.TITLE_ASC)
    advanceUntilIdle()
    val sortedState =
      viewModel.uiState.first {
        it is MainScreenUiState.Success && it.sort == LibrarySort.TITLE_ASC && it.books.size == 2
      } as MainScreenUiState.Success
    assertEquals(listOf("b2", "b1"), sortedState.books.map { it.id })

    viewModel.onSearchQueryChange("beta")
    advanceTimeBy(200)
    advanceUntilIdle()
    val searchState =
      viewModel.uiState.first {
        it is MainScreenUiState.Success && it.searchResults.isNotEmpty()
      } as MainScreenUiState.Success
    assertEquals("b1", searchState.searchResults.first().book.id)

    viewModel.expandSearchMatches("b1")
    advanceUntilIdle()
    val expandedState =
      viewModel.uiState.first {
        it is MainScreenUiState.Success && it.expandedSearchMatches.containsKey("b1")
      } as MainScreenUiState.Success
    assertEquals(4, expandedState.expandedSearchMatches["b1"]?.size)
  }

  @Test
  fun hasPendingIndexing_reflectsUnfilteredLibraryEvenWhenActiveFilterHidesIndexingBook() = runTest {
    val books =
      listOf(
        Book(
          id = "fav-indexed",
          title = "Favorite Done",
          fileUri = "fav.pdf",
          totalPages = 10,
          isFavorite = true,
          indexingStatus = BookIndexingStatus.INDEXED,
        ),
        Book(
          id = "nonfav-indexing",
          title = "Background Indexing Book",
          fileUri = "bg.pdf",
          totalPages = 200,
          isFavorite = false,
          indexingStatus = BookIndexingStatus.INDEXING,
        ),
      )
    val viewModel =
      MainScreenViewModel(
        bookRepository = FakeBookRepository(books),
        collectionRepository = FakeCollectionRepository(),
        tagRepository = FakeTagRepository(),
        searchRepository = FakeSearchRepository(),
      )

    viewModel.selectFilterCategory(LibraryFilterCategory.FAVORITES)
    advanceUntilIdle()
    val favState =
      viewModel.uiState.first {
        it is MainScreenUiState.Success &&
          it.filter.category == LibraryFilterCategory.FAVORITES &&
          it.books.size == 1
      } as MainScreenUiState.Success

    assertEquals(listOf("fav-indexed"), favState.books.map { it.id })
    assertTrue(favState.hasPendingIndexing)
  }
}

private class FakeBookRepository(
  private val seed: List<Book>,
  private val shouldFail: Boolean = false,
) : BookRepository {

  private val booksFlow = MutableStateFlow<List<Book>>(emptyList())

  override suspend fun initialize() {
    if (shouldFail) error("Disk error")
    booksFlow.value = seed
  }

  override fun observeBooks(filter: LibraryFilter, sort: LibrarySort): Flow<List<Book>> =
    booksFlow.map { list ->
      val filtered =
        list.filter { book ->
          val categoryOk =
            when (filter.category) {
              LibraryFilterCategory.ALL -> true
              LibraryFilterCategory.FAVORITES -> book.isFavorite
              LibraryFilterCategory.RECENTLY_READ -> book.lastOpenedEpochMs != null
              LibraryFilterCategory.UNREAD -> book.readingStatus == ReadingStatus.UNREAD
              LibraryFilterCategory.IN_PROGRESS -> book.readingStatus == ReadingStatus.IN_PROGRESS
              LibraryFilterCategory.FINISHED -> book.readingStatus == ReadingStatus.FINISHED
            }
          val colOk = filter.collectionId == null || book.collectionId == filter.collectionId
          val tagOk = filter.tagId == null || book.tags.any { it.id == filter.tagId }
          categoryOk && colOk && tagOk
        }
      when (sort) {
        LibrarySort.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
        LibrarySort.TITLE_DESC -> filtered.sortedByDescending { it.title.lowercase() }
        LibrarySort.AUTHOR_ASC -> filtered.sortedBy { it.author.lowercase() }
        LibrarySort.LAST_OPENED_DESC ->
          filtered.sortedWith(
            compareBy<Book> { it.lastOpenedEpochMs == null }
              .thenByDescending { it.lastOpenedEpochMs ?: 0L },
          )
        LibrarySort.DATE_ADDED_DESC -> filtered.sortedByDescending { it.dateAddedEpochMs }
      }
    }

  override fun observeHasPendingIndexing(): Flow<Boolean> =
    booksFlow.map { list ->
      list.any {
        it.indexingStatus == BookIndexingStatus.PENDING ||
          it.indexingStatus == BookIndexingStatus.INDEXING
      }
    }

  override fun observeBook(bookId: String): Flow<Book?> =
    booksFlow.map { list -> list.find { it.id == bookId } }

  override suspend fun getBookById(bookId: String): Book? = booksFlow.value.find { it.id == bookId }

  override suspend fun findByFileUri(fileUri: String): Book? =
    booksFlow.value.find { it.fileUri == fileUri }

  override suspend fun importLinkedPdf(
    fileUri: String,
    title: String,
    author: String,
    description: String,
    collectionId: String?,
    tagIds: List<String>,
    notes: String,
  ): Result<Book> = Result.failure(UnsupportedOperationException())

  override suspend fun updateBookMetadata(
    bookId: String,
    title: String,
    author: String,
    description: String,
    notes: String,
    collectionId: String?,
    tagIds: List<String>,
  ): Result<Unit> = Result.success(Unit)

  override suspend fun updateProgress(bookId: String, currentPage: Int, openedAtEpochMs: Long) = Unit

  override suspend fun toggleFavorite(bookId: String): Boolean = false

  override suspend fun toggleBookmark(bookId: String, pageNumber: Int, label: String): Book? = null

  override suspend fun markFileUnavailable(bookId: String) = Unit

  override suspend fun relinkBookFile(bookId: String, newFileUri: String): Result<Book> =
    Result.failure(UnsupportedOperationException())

  override suspend fun deleteBook(bookId: String) = Unit
}

private class FakeCollectionRepository : CollectionRepository {
  override fun observeCollections(): Flow<List<Collection>> = flowOf(emptyList())

  override suspend fun createCollection(name: String): Result<Collection> =
    Result.failure(UnsupportedOperationException())

  override suspend fun renameCollection(collectionId: String, newName: String): Result<Unit> =
    Result.success(Unit)

  override suspend fun deleteCollection(collectionId: String) = Unit
}

private class FakeTagRepository : TagRepository {
  override fun observeTags(): Flow<List<Tag>> = flowOf(emptyList())

  override suspend fun createOrGetTag(name: String): Result<Tag> =
    Result.failure(UnsupportedOperationException())

  override suspend fun renameTag(tagId: String, newName: String): Result<Unit> =
    Result.success(Unit)

  override suspend fun deleteTag(tagId: String) = Unit
}

private class FakeSearchRepository(
  private val targetBook: Book? = null,
) : LibrarySearchRepository {
  private val allMatches =
    listOf(
      SearchMatchSnippet(1L, targetBook?.id ?: "b1", SearchMatchSource.METADATA, null, "Beta Book", 500.0),
      SearchMatchSnippet(2L, targetBook?.id ?: "b1", SearchMatchSource.PAGE_BODY, 4, "Beta snippet 1", 104.0),
      SearchMatchSnippet(3L, targetBook?.id ?: "b1", SearchMatchSource.PAGE_BODY, 9, "Beta snippet 2", 102.0),
      SearchMatchSnippet(4L, targetBook?.id ?: "b1", SearchMatchSource.PAGE_BODY, 14, "Beta snippet 3", 101.0),
    )

  override fun searchGrouped(rawQuery: String, previewLimit: Int): Flow<List<SearchResultGroup>> {
    val book = targetBook ?: return flowOf(emptyList())
    return flowOf(
      listOf(
        SearchResultGroup(
          book = book,
          topMatches = allMatches.take(previewLimit),
          totalMatchCount = allMatches.size,
          bestRankScore = 500.0,
        ),
      ),
    )
  }

  override suspend fun getAllMatchesForBook(bookId: String, rawQuery: String): List<SearchMatchSnippet> =
    allMatches
}
