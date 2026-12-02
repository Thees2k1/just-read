package com.justread.app.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.justread.core.model.SearchMatchSnippet
import com.justread.core.model.SearchResultGroup
import com.justread.core.model.Tag
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** ViewModel for the Library screen ([MainScreen]). */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class MainScreenViewModel(
  private val bookRepository: BookRepository,
  private val collectionRepository: CollectionRepository,
  private val tagRepository: TagRepository,
  private val searchRepository: LibrarySearchRepository,
) : ViewModel() {

  private val loadingState = MutableStateFlow(true)
  private val errorState = MutableStateFlow<Throwable?>(null)
  private val filterState = MutableStateFlow(LibraryFilter())
  private val sortState = MutableStateFlow(LibrarySort.LAST_OPENED_DESC)
  private val searchQueryState = MutableStateFlow("")
  private val expandedMatchesState = MutableStateFlow<Map<String, List<SearchMatchSnippet>>>(emptyMap())

  private val booksFlow =
    combine(filterState, sortState) { filter, sort -> filter to sort }
      .flatMapLatest { (filter, sort) -> bookRepository.observeBooks(filter, sort) }

  private val searchResultsFlow =
    searchQueryState
      .debounce(150L)
      .flatMapLatest { query ->
        if (query.isBlank()) {
          flowOf(emptyList())
        } else {
          searchRepository.searchGrouped(rawQuery = query, previewLimit = DEFAULT_PREVIEW_LIMIT)
        }
      }

  private val libraryMetadataFlow =
    combine(
      booksFlow,
      collectionRepository.observeCollections(),
      tagRepository.observeTags(),
      filterState,
      sortState,
    ) { books, collections, tags, filter, sort ->
      LibrarySnapshot(
        books = books,
        collections = collections,
        tags = tags,
        filter = filter,
        sort = sort,
      )
    }

  private val searchStateFlow =
    combine(
      searchQueryState,
      searchResultsFlow,
      expandedMatchesState,
    ) { query, results, expanded ->
      SearchSnapshot(
        query = query,
        results = results,
        expandedMatches = expanded,
      )
    }

  val uiState: StateFlow<MainScreenUiState> =
    combine(
      libraryMetadataFlow,
      searchStateFlow,
      loadingState,
      errorState,
    ) { library, search, isLoading, error ->
      when {
        error != null -> MainScreenUiState.Error(error)
        isLoading && library.books.isEmpty() -> MainScreenUiState.Loading
        else -> {
          val hasPending =
            library.books.any {
              it.indexingStatus == BookIndexingStatus.PENDING ||
                it.indexingStatus == BookIndexingStatus.INDEXING
            }
          MainScreenUiState.Success(
            books = library.books,
            collections = library.collections,
            tags = library.tags,
            filter = library.filter,
            sort = library.sort,
            searchQuery = search.query,
            searchResults = search.results,
            expandedSearchMatches = search.expandedMatches,
            hasPendingIndexing = hasPending,
          )
        }
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = MainScreenUiState.Loading,
    )

  init {
    refresh()
  }

  /** Ensures Room migration, sample book seeding, and background indexing sweep are initialized. */
  fun refresh() {
    viewModelScope.launch {
      loadingState.value = true
      errorState.value = null
      runCatching { bookRepository.initialize() }
        .onFailure { errorState.value = it }
      loadingState.value = false
    }
  }

  fun selectFilterCategory(category: LibraryFilterCategory) {
    filterState.update { it.copy(category = category) }
  }

  fun selectCollectionFilter(collectionId: String?) {
    filterState.update { it.copy(collectionId = collectionId) }
  }

  fun selectTagFilter(tagId: String?) {
    filterState.update { it.copy(tagId = tagId) }
  }

  fun selectSort(sort: LibrarySort) {
    sortState.value = sort
  }

  fun onSearchQueryChange(query: String) {
    searchQueryState.value = query
    expandedMatchesState.value = emptyMap()
  }

  fun expandSearchMatches(bookId: String) {
    val query = searchQueryState.value
    if (query.isBlank()) return
    viewModelScope.launch {
      val allMatches = searchRepository.getAllMatchesForBook(bookId, query)
      expandedMatchesState.update { current -> current + (bookId to allMatches) }
    }
  }

  fun collapseSearchMatches(bookId: String) {
    expandedMatchesState.update { current -> current - bookId }
  }

  fun toggleFavorite(bookId: String) {
    viewModelScope.launch {
      bookRepository.toggleFavorite(bookId)
    }
  }

  fun relinkBookFile(bookId: String, newFileUri: String) {
    viewModelScope.launch {
      bookRepository.relinkBookFile(bookId, newFileUri)
    }
  }

  fun deleteBook(bookId: String) {
    viewModelScope.launch {
      bookRepository.deleteBook(bookId)
    }
  }

  fun updateBookMetadata(
    bookId: String,
    title: String,
    author: String,
    description: String,
    notes: String,
    collectionId: String?,
    tagsCsv: String,
  ) {
    viewModelScope.launch {
      val tagNames =
        tagsCsv
          .split(',')
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .distinctBy { it.lowercase() }
      val tagIds = tagNames.mapNotNull { tagRepository.createOrGetTag(it).getOrNull()?.id }
      bookRepository.updateBookMetadata(
        bookId = bookId,
        title = title,
        author = author,
        description = description,
        notes = notes,
        collectionId = collectionId,
        tagIds = tagIds,
      )
    }
  }

  fun createCollection(name: String) {
    viewModelScope.launch { collectionRepository.createCollection(name) }
  }

  fun renameCollection(collectionId: String, newName: String) {
    viewModelScope.launch { collectionRepository.renameCollection(collectionId, newName) }
  }

  fun deleteCollection(collectionId: String) {
    viewModelScope.launch {
      if (filterState.value.collectionId == collectionId) {
        filterState.update { it.copy(collectionId = null) }
      }
      collectionRepository.deleteCollection(collectionId)
    }
  }

  fun createTag(name: String) {
    viewModelScope.launch { tagRepository.createOrGetTag(name) }
  }

  fun renameTag(tagId: String, newName: String) {
    viewModelScope.launch { tagRepository.renameTag(tagId, newName) }
  }

  fun deleteTag(tagId: String) {
    viewModelScope.launch {
      if (filterState.value.tagId == tagId) {
        filterState.update { it.copy(tagId = null) }
      }
      tagRepository.deleteTag(tagId)
    }
  }

  private data class LibrarySnapshot(
    val books: List<Book>,
    val collections: List<Collection>,
    val tags: List<Tag>,
    val filter: LibraryFilter,
    val sort: LibrarySort,
  )

  private data class SearchSnapshot(
    val query: String,
    val results: List<SearchResultGroup>,
    val expandedMatches: Map<String, List<SearchMatchSnippet>>,
  )

  companion object {
    const val DEFAULT_PREVIEW_LIMIT = 3
  }
}

sealed interface MainScreenUiState {
  data object Loading : MainScreenUiState

  data class Error(val throwable: Throwable) : MainScreenUiState

  data class Success(
    val books: List<Book>,
    val collections: List<Collection> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val filter: LibraryFilter = LibraryFilter(),
    val sort: LibrarySort = LibrarySort.LAST_OPENED_DESC,
    val searchQuery: String = "",
    val searchResults: List<SearchResultGroup> = emptyList(),
    val expandedSearchMatches: Map<String, List<SearchMatchSnippet>> = emptyMap(),
    val hasPendingIndexing: Boolean = false,
  ) : MainScreenUiState
}
