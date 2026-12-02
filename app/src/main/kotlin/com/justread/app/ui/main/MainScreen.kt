package com.justread.app.ui.main

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.style.rememberUpdatedStyleState
import androidx.compose.foundation.style.styleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.justread.app.ui.theme.JustReadTheme
import com.justread.app.ui.theme.ReaderStyles
import com.justread.core.data.search.SearchQuerySanitizer
import com.justread.core.data.search.TextNormalizer
import com.justread.core.model.Book
import com.justread.core.model.BookIndexingStatus
import com.justread.core.model.Collection
import com.justread.core.model.FileAvailabilityStatus
import com.justread.core.model.LibraryFilter
import com.justread.core.model.LibraryFilterCategory
import com.justread.core.model.LibrarySort
import com.justread.core.model.SearchMatchSnippet
import com.justread.core.model.SearchMatchSource
import com.justread.core.model.SearchResultGroup
import com.justread.core.model.Tag

@Composable
fun MainScreen(
  viewModel: MainScreenViewModel,
  onBookClick: (bookId: String, initialPage: Int?) -> Unit,
  onAddBookClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var pendingRelinkBookId by remember { mutableStateOf<String?>(null) }

  val relinkPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
      val targetBookId = pendingRelinkBookId
      pendingRelinkBookId = null
      if (uri != null && targetBookId != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        viewModel.relinkBookFile(targetBookId, uri.toString())
      }
    }

  MainScreenContent(
    uiState = uiState,
    onBookClick = onBookClick,
    onAddBookClick = onAddBookClick,
    onSearchQueryChange = viewModel::onSearchQueryChange,
    onSelectFilterCategory = viewModel::selectFilterCategory,
    onSelectCollectionFilter = viewModel::selectCollectionFilter,
    onSelectTagFilter = viewModel::selectTagFilter,
    onSelectSort = viewModel::selectSort,
    onToggleFavorite = viewModel::toggleFavorite,
    onExpandSearchMatches = viewModel::expandSearchMatches,
    onCollapseSearchMatches = viewModel::collapseSearchMatches,
    onRelinkBookClick = { bookId ->
      pendingRelinkBookId = bookId
      relinkPicker.launch(arrayOf("application/pdf"))
    },
    onDeleteBook = viewModel::deleteBook,
    onUpdateBookMetadata = viewModel::updateBookMetadata,
    onCreateCollection = viewModel::createCollection,
    onRenameCollection = viewModel::renameCollection,
    onDeleteCollection = viewModel::deleteCollection,
    onCreateTag = viewModel::createTag,
    onRenameTag = viewModel::renameTag,
    onDeleteTag = viewModel::deleteTag,
    modifier = modifier,
  )
}

@Composable
internal fun MainScreenContent(
  uiState: MainScreenUiState,
  onBookClick: (bookId: String, initialPage: Int?) -> Unit,
  onAddBookClick: () -> Unit,
  onSearchQueryChange: (String) -> Unit = {},
  onSelectFilterCategory: (LibraryFilterCategory) -> Unit = {},
  onSelectCollectionFilter: (String?) -> Unit = {},
  onSelectTagFilter: (String?) -> Unit = {},
  onSelectSort: (LibrarySort) -> Unit = {},
  onToggleFavorite: (String) -> Unit = {},
  onExpandSearchMatches: (String) -> Unit = {},
  onCollapseSearchMatches: (String) -> Unit = {},
  onRelinkBookClick: (String) -> Unit = {},
  onDeleteBook: (String) -> Unit = {},
  onUpdateBookMetadata: (String, String, String, String, String, String?, String) -> Unit = { _, _, _, _, _, _, _ -> },
  onCreateCollection: (String) -> Unit = {},
  onRenameCollection: (String, String) -> Unit = { _, _ -> },
  onDeleteCollection: (String) -> Unit = {},
  onCreateTag: (String) -> Unit = {},
  onRenameTag: (String, String) -> Unit = { _, _ -> },
  onDeleteTag: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  var sortMenuExpanded by remember { mutableStateOf(false) }
  var showOrganizerDialog by remember { mutableStateOf(false) }
  var selectedBookForDetails by remember { mutableStateOf<Book?>(null) }

  Scaffold(
    modifier = modifier,
    topBar = {
      CenterAlignedTopAppBar(
        title = {
          Text(
            text = "My Library",
            fontWeight = FontWeight.SemiBold,
          )
        },
        actions = {
          if (uiState is MainScreenUiState.Success) {
            IconButton(
              onClick = { showOrganizerDialog = true },
              modifier = Modifier.semantics { contentDescription = "Manage Collections and Tags" },
            ) {
              Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = "Manage Collections and Tags",
              )
            }
            Box {
              IconButton(
                onClick = { sortMenuExpanded = true },
                modifier =
                  Modifier
                    .testTag("library_sort_button")
                    .semantics { contentDescription = "Sort Library" },
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Sort,
                  contentDescription = "Sort Library",
                )
              }
              DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false },
              ) {
                LibrarySort.entries.forEach { sortOption ->
                  DropdownMenuItem(
                    text = {
                      Text(
                        text = sortOption.displayLabel(),
                        fontWeight =
                          if (uiState.sort == sortOption) FontWeight.Bold else FontWeight.Normal,
                      )
                    },
                    onClick = {
                      onSelectSort(sortOption)
                      sortMenuExpanded = false
                    },
                  )
                }
              }
            }
          }
          IconButton(onClick = onAddBookClick) {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = "Add New Book",
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainer,
          titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = onAddBookClick,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
        text = { Text("Add PDF", fontWeight = FontWeight.SemiBold) },
      )
    },
  ) { innerPadding ->
    when (uiState) {
      MainScreenUiState.Loading -> {
        Box(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      }

      is MainScreenUiState.Error -> {
        Box(
          modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "Error loading library: ${uiState.throwable.message}",
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center,
          )
        }
      }

      is MainScreenUiState.Success -> {
        if (showOrganizerDialog) {
          ManageShelvesDialog(
            collections = uiState.collections,
            tags = uiState.tags,
            onDismiss = { showOrganizerDialog = false },
            onCreateCollection = onCreateCollection,
            onRenameCollection = onRenameCollection,
            onDeleteCollection = onDeleteCollection,
            onCreateTag = onCreateTag,
            onRenameTag = onRenameTag,
            onDeleteTag = onDeleteTag,
          )
        }

        selectedBookForDetails?.let { detailBook ->
          BookDetailsDialog(
            book = detailBook,
            collections = uiState.collections,
            onDismiss = { selectedBookForDetails = null },
            onSave = { title, author, description, notes, collectionId, tagsCsv ->
              onUpdateBookMetadata(
                detailBook.id,
                title,
                author,
                description,
                notes,
                collectionId,
                tagsCsv,
              )
              selectedBookForDetails = null
            },
            onDelete = {
              onDeleteBook(detailBook.id)
              selectedBookForDetails = null
            },
          )
        }

        Column(
          modifier = Modifier.fillMaxSize().padding(innerPadding),
        ) {
          OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Search titles, authors, notes, or PDF text…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
              if (uiState.searchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchQueryChange("") }) {
                  Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("library_search_input")
                .semantics { contentDescription = "Search library" },
          )

          if (uiState.searchQuery.isNotBlank()) {
            SearchResultsPane(
              query = uiState.searchQuery,
              results = uiState.searchResults,
              expandedMatches = uiState.expandedSearchMatches,
              hasPendingIndexing = uiState.hasPendingIndexing,
              onBookClick = onBookClick,
              onExpandMatches = onExpandSearchMatches,
              onCollapseMatches = onCollapseSearchMatches,
              modifier = Modifier.weight(1f),
            )
          } else {
            FilterChipsRow(
              filter = uiState.filter,
              collections = uiState.collections,
              tags = uiState.tags,
              onSelectCategory = onSelectFilterCategory,
              onSelectCollection = onSelectCollectionFilter,
              onSelectTag = onSelectTagFilter,
            )

            if (uiState.books.isEmpty()) {
              EmptyLibraryState(
                hasActiveFilter =
                  uiState.filter.category != LibraryFilterCategory.ALL ||
                    uiState.filter.collectionId != null ||
                    uiState.filter.tagId != null,
                modifier = Modifier.weight(1f).fillMaxWidth(),
              )
            } else {
              LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                items(items = uiState.books, key = { it.id }) { book ->
                  BookCard(
                    book = book,
                    onClick = { onBookClick(book.id, null) },
                    onToggleFavorite = { onToggleFavorite(book.id) },
                    onOpenDetails = { selectedBookForDetails = book },
                    onRelinkClick = { onRelinkBookClick(book.id) },
                    onDeleteClick = { onDeleteBook(book.id) },
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FilterChipsRow(
  filter: LibraryFilter,
  collections: List<Collection>,
  tags: List<Tag>,
  onSelectCategory: (LibraryFilterCategory) -> Unit,
  onSelectCollection: (String?) -> Unit,
  onSelectTag: (String?) -> Unit,
) {
  var collectionMenuOpen by remember { mutableStateOf(false) }
  var tagMenuOpen by remember { mutableStateOf(false) }
  val selectedCollectionName = collections.find { it.id == filter.collectionId }?.name
  val selectedTagName = tags.find { it.id == filter.tagId }?.name

  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    LibraryFilterCategory.entries.forEach { category ->
      FilterChip(
        selected = filter.category == category,
        onClick = { onSelectCategory(category) },
        label = { Text(category.displayLabel()) },
        modifier =
          Modifier
            .testTag("filter_${category.name}")
            .semantics { contentDescription = "Filter: ${category.displayLabel()}" },
      )
    }

    if (collections.isNotEmpty() || filter.collectionId != null) {
      Box {
        FilterChip(
          selected = filter.collectionId != null,
          onClick = { collectionMenuOpen = true },
          leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(selectedCollectionName ?: "Collection") },
          modifier = Modifier.testTag("filter_collection_chip"),
        )
        DropdownMenu(
          expanded = collectionMenuOpen,
          onDismissRequest = { collectionMenuOpen = false },
        ) {
          DropdownMenuItem(
            text = { Text("All Collections") },
            onClick = {
              onSelectCollection(null)
              collectionMenuOpen = false
            },
          )
          collections.forEach { collection ->
            DropdownMenuItem(
              text = { Text(collection.name) },
              onClick = {
                onSelectCollection(collection.id)
                collectionMenuOpen = false
              },
            )
          }
        }
      }
    }

    if (tags.isNotEmpty() || filter.tagId != null) {
      Box {
        FilterChip(
          selected = filter.tagId != null,
          onClick = { tagMenuOpen = true },
          leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(selectedTagName ?: "Tag") },
          modifier = Modifier.testTag("filter_tag_chip"),
        )
        DropdownMenu(
          expanded = tagMenuOpen,
          onDismissRequest = { tagMenuOpen = false },
        ) {
          DropdownMenuItem(
            text = { Text("All Tags") },
            onClick = {
              onSelectTag(null)
              tagMenuOpen = false
            },
          )
          tags.forEach { tag ->
            DropdownMenuItem(
              text = { Text(tag.name) },
              onClick = {
                onSelectTag(tag.id)
                tagMenuOpen = false
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SearchResultsPane(
  query: String,
  results: List<SearchResultGroup>,
  expandedMatches: Map<String, List<SearchMatchSnippet>>,
  hasPendingIndexing: Boolean,
  onBookClick: (bookId: String, initialPage: Int?) -> Unit,
  onExpandMatches: (String) -> Unit,
  onCollapseMatches: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (results.isEmpty()) {
    Column(
      modifier = modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = Icons.Rounded.Search,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(56.dp),
      )
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = "No matching books or pages",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text =
          if (hasPendingIndexing) {
            "Try different keywords. Newly imported PDFs are still indexing in the background."
          } else {
            "Try different keywords across book titles, authors, tags, notes, or page text."
          },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
    return
  }

  LazyColumn(
    modifier = modifier.fillMaxWidth(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    items(items = results, key = { it.book.id }) { group ->
      val expandedList = expandedMatches[group.book.id]
      val isExpanded = expandedList != null
      val visibleSnippets = expandedList ?: group.topMatches

      Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag("search_group_${group.book.id}"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { onBookClick(group.book.id, null) }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = group.book.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = group.book.author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = "${group.totalMatchCount} match${if (group.totalMatchCount == 1) "" else "es"}",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondary,
              fontWeight = FontWeight.SemiBold,
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          visibleSnippets.forEach { snippet ->
            SearchSnippetRow(
              snippet = snippet,
              query = query,
              onClick = { onBookClick(group.book.id, snippet.pageNumber) },
            )
          }

          if (group.totalMatchCount > group.topMatches.size) {
            val remaining = group.totalMatchCount - group.topMatches.size
            TextButton(
              onClick = {
                if (isExpanded) {
                  onCollapseMatches(group.book.id)
                } else {
                  onExpandMatches(group.book.id)
                }
              },
              modifier = Modifier.align(Alignment.End),
            ) {
              Text(
                text = if (isExpanded) "Show fewer matches" else "Show more matches (+$remaining)",
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SearchSnippetRow(
  snippet: SearchMatchSnippet,
  query: String,
  onClick: () -> Unit,
) {
  val contextLabel =
    when (snippet.source) {
      SearchMatchSource.METADATA -> "Metadata"
      SearchMatchSource.TOC -> "Chapter • Page ${snippet.pageNumber ?: 1}"
      SearchMatchSource.PAGE_BODY -> "Page ${snippet.pageNumber ?: 1}"
    }
  val highlightColor = MaterialTheme.colorScheme.secondary

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(10.dp),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .semantics { contentDescription = "$contextLabel: ${snippet.snippetText}" },
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = contextLabel,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.secondary,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = buildHighlightedText(snippet.snippetText, query, highlightColor),
        style = MaterialTheme.typography.bodySmall,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun EmptyLibraryState(
  hasActiveFilter: Boolean,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = Icons.Rounded.AutoStories,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.secondary,
      modifier = Modifier.size(72.dp),
    )
    Spacer(modifier = Modifier.height(16.dp))
    Text(
      text = if (hasActiveFilter) "No Matching Books" else "Your Library is Empty",
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Medium,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text =
        if (hasActiveFilter) {
          "Try clearing or switching your active filter."
        } else {
          "Tap + Add PDF below to link your first PDF book."
        },
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookCard(
  book: Book,
  onClick: () -> Unit,
  onToggleFavorite: () -> Unit,
  onOpenDetails: () -> Unit,
  onRelinkClick: () -> Unit,
  onDeleteClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val styleState = rememberUpdatedStyleState(interactionSource)
  val cardStyle =
    ReaderStyles.bookCardStyle(
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
      pressedColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      borderColor = MaterialTheme.colorScheme.outlineVariant,
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .styleable(styleState, cardStyle)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        ),
    verticalAlignment = Alignment.Top,
  ) {
    Box(
      modifier =
        Modifier
          .width(58.dp)
          .height(78.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(
            if (book.fileAvailability == FileAvailabilityStatus.UNAVAILABLE) {
              MaterialTheme.colorScheme.errorContainer
            } else {
              MaterialTheme.colorScheme.primaryContainer
            },
          ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector =
          if (book.fileAvailability == FileAvailabilityStatus.UNAVAILABLE) {
            Icons.Rounded.LinkOff
          } else {
            Icons.AutoMirrored.Rounded.MenuBook
          },
        contentDescription = null,
        tint =
          if (book.fileAvailability == FileAvailabilityStatus.UNAVAILABLE) {
            MaterialTheme.colorScheme.onErrorContainer
          } else {
            MaterialTheme.colorScheme.onPrimaryContainer
          },
        modifier = Modifier.size(30.dp),
      )
    }

    Spacer(modifier = Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = book.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = book.author,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(
          onClick = onToggleFavorite,
          modifier =
            Modifier
              .size(36.dp)
              .semantics { contentDescription = "Toggle favorite for ${book.title}" },
        ) {
          Icon(
            imageVector = if (book.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (book.isFavorite) "Favorited" else "Not favorited",
            tint =
              if (book.isFavorite) {
                MaterialTheme.colorScheme.error
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.size(20.dp),
          )
        }
        IconButton(
          onClick = onOpenDetails,
          modifier =
            Modifier
              .size(36.dp)
              .semantics { contentDescription = "Book info and edit for ${book.title}" },
        ) {
          Icon(
            imageVector = Icons.Rounded.Info,
            contentDescription = "Book info and edit",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      if (book.collectionName != null || book.tags.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          book.collectionName?.let { colName ->
            Surface(
              color = MaterialTheme.colorScheme.tertiaryContainer,
              contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = colName,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
          book.tags.take(3).forEach { tag ->
            Surface(
              color = MaterialTheme.colorScheme.secondaryContainer,
              contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
              shape = RoundedCornerShape(8.dp),
            ) {
              Text(
                text = tag.name,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }
      }

      BookStatusRow(
        book = book,
        onRelinkClick = onRelinkClick,
        onDeleteClick = onDeleteClick,
      )

      if (book.description.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = book.description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        LinearProgressIndicator(
          progress = { book.progressFraction },
          modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
          color = MaterialTheme.colorScheme.secondary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        Text(
          text = book.progressText,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.secondary,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun BookStatusRow(
  book: Book,
  onRelinkClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  if (book.fileAvailability == FileAvailabilityStatus.UNAVAILABLE) {
    Spacer(modifier = Modifier.height(6.dp))
    Surface(
      color = MaterialTheme.colorScheme.errorContainer,
      contentColor = MaterialTheme.colorScheme.onErrorContainer,
      shape = RoundedCornerShape(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(
          text = "File unavailable",
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRelinkClick, contentPadding = PaddingValues(horizontal = 6.dp)) {
          Text("Relink PDF", style = MaterialTheme.typography.labelSmall)
        }
        TextButton(onClick = onDeleteClick, contentPadding = PaddingValues(horizontal = 6.dp)) {
          Text("Remove", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
    return
  }

  val statusChip: Pair<String, Boolean>? =
    when (book.indexingStatus) {
      BookIndexingStatus.INDEXING -> "Indexing (${book.indexedPageCount}/${book.totalPages})" to false
      BookIndexingStatus.PROTECTED -> "Password-protected (metadata searchable)" to true
      BookIndexingStatus.FAILED -> "Text unreadable (metadata searchable)" to false
      else -> null
    }
  if (statusChip != null) {
    Spacer(modifier = Modifier.height(6.dp))
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (statusChip.second) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(14.dp),
        )
      }
      Text(
        text = statusChip.first,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun BookDetailsDialog(
  book: Book,
  collections: List<Collection>,
  onDismiss: () -> Unit,
  onSave: (String, String, String, String, String?, String) -> Unit,
  onDelete: () -> Unit,
) {
  var title by remember(book.id) { mutableStateOf(book.title) }
  var author by remember(book.id) { mutableStateOf(book.author) }
  var description by remember(book.id) { mutableStateOf(book.description) }
  var notes by remember(book.id) { mutableStateOf(book.notes) }
  var selectedCollectionId by remember(book.id) { mutableStateOf(book.collectionId) }
  var tagsCsv by remember(book.id) { mutableStateOf(book.tagsText) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Book Details & Metadata") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        book.licenseAttribution?.let { license ->
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                  text = if (license.isVerified) "Verified Content License" else "Content License",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Text("Creator: ${license.creator}", style = MaterialTheme.typography.bodySmall)
              Text("Source: ${license.source}", style = MaterialTheme.typography.bodySmall)
              Text("License: ${license.licenseName}", style = MaterialTheme.typography.bodySmall)
            }
          }
        }

        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = author,
          onValueChange = { author = it },
          label = { Text("Author") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          FilterChip(
            selected = selectedCollectionId == null,
            onClick = { selectedCollectionId = null },
            label = { Text("No Collection") },
          )
          collections.forEach { collection ->
            FilterChip(
              selected = selectedCollectionId == collection.id,
              onClick = { selectedCollectionId = collection.id },
              label = { Text(collection.name) },
            )
          }
        }
        OutlinedTextField(
          value = tagsCsv,
          onValueChange = { tagsCsv = it },
          label = { Text("Tags (comma separated)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = description,
          onValueChange = { description = it },
          label = { Text("Description") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = notes,
          onValueChange = { notes = it },
          label = { Text("Personal Notes") },
          minLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
          onClick = onDelete,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
          Spacer(modifier = Modifier.width(6.dp))
          Text("Remove from Library")
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(title, author, description, notes, selectedCollectionId, tagsCsv)
        },
        enabled = title.isNotBlank(),
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}

@Composable
private fun ManageShelvesDialog(
  collections: List<Collection>,
  tags: List<Tag>,
  onDismiss: () -> Unit,
  onCreateCollection: (String) -> Unit,
  onRenameCollection: (String, String) -> Unit,
  onDeleteCollection: (String) -> Unit,
  onCreateTag: (String) -> Unit,
  onRenameTag: (String, String) -> Unit,
  onDeleteTag: (String) -> Unit,
) {
  var newCollectionName by remember { mutableStateOf("") }
  var newTagName by remember { mutableStateOf("") }
  var renameTarget by remember { mutableStateOf<Triple<Boolean, String, String>?>(null) }

  renameTarget?.let { (isCollection, id, initialName) ->
    var editedName by remember(id) { mutableStateOf(initialName) }
    AlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text(if (isCollection) "Rename Collection" else "Rename Tag") },
      text = {
        OutlinedTextField(
          value = editedName,
          onValueChange = { editedName = it },
          singleLine = true,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (isCollection) onRenameCollection(id, editedName) else onRenameTag(id, editedName)
            renameTarget = null
          },
          enabled = editedName.isNotBlank(),
        ) {
          Text("Rename")
        }
      },
      dismissButton = {
        TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
      },
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Collections & Tags") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text("Collections", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = newCollectionName,
            onValueChange = { newCollectionName = it },
            placeholder = { Text("New collection") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = {
              onCreateCollection(newCollectionName)
              newCollectionName = ""
            },
            enabled = newCollectionName.isNotBlank(),
          ) {
            Text("Add")
          }
        }
        collections.forEach { col ->
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(col.name, modifier = Modifier.weight(1f))
            IconButton(onClick = { renameTarget = Triple(true, col.id, col.name) }) {
              Icon(Icons.Rounded.Edit, contentDescription = "Rename ${col.name}")
            }
            IconButton(onClick = { onDeleteCollection(col.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${col.name}")
            }
          }
        }

        HorizontalDivider()

        Text("Tags", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = newTagName,
            onValueChange = { newTagName = it },
            placeholder = { Text("New tag") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = {
              onCreateTag(newTagName)
              newTagName = ""
            },
            enabled = newTagName.isNotBlank(),
          ) {
            Text("Add")
          }
        }
        tags.forEach { tag ->
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(tag.name, modifier = Modifier.weight(1f))
            IconButton(onClick = { renameTarget = Triple(false, tag.id, tag.name) }) {
              Icon(Icons.Rounded.Edit, contentDescription = "Rename ${tag.name}")
            }
            IconButton(onClick = { onDeleteTag(tag.id) }) {
              Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${tag.name}")
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Done") }
    },
  )
}

private fun buildHighlightedText(
  text: String,
  query: String,
  highlightColor: Color,
): AnnotatedString {
  val tokens = SearchQuerySanitizer.extractTokens(query)
  if (tokens.isEmpty() || text.isEmpty()) return AnnotatedString(text)

  val normalizedChars = StringBuilder(text.length)
  val rawOffsets = IntArray(text.length * 2 + 1)
  var normLen = 0
  for (i in text.indices) {
    val norm = TextNormalizer.normalize(text[i].toString())
    for (nc in norm) {
      if (normLen < rawOffsets.size) rawOffsets[normLen] = i
      normalizedChars.append(nc)
      normLen++
    }
  }
  val normText = normalizedChars.toString()

  return buildAnnotatedString {
    append(text)
    for (token in tokens) {
      var idx = normText.indexOf(token)
      while (idx >= 0) {
        val rawStart = rawOffsets.getOrElse(idx) { 0 }
        val normEndIdx = (idx + token.length - 1).coerceAtMost(normLen - 1)
        val rawEnd = (rawOffsets.getOrElse(normEndIdx) { text.length - 1 } + 1).coerceAtMost(text.length)
        if (rawStart < rawEnd) {
          addStyle(
            style = SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold),
            start = rawStart,
            end = rawEnd,
          )
        }
        idx = normText.indexOf(token, idx + token.length)
      }
    }
  }
}

private fun LibraryFilterCategory.displayLabel(): String =
  when (this) {
    LibraryFilterCategory.ALL -> "All"
    LibraryFilterCategory.FAVORITES -> "Favorites"
    LibraryFilterCategory.RECENTLY_READ -> "Recently Read"
    LibraryFilterCategory.UNREAD -> "Unread"
    LibraryFilterCategory.IN_PROGRESS -> "In Progress"
    LibraryFilterCategory.FINISHED -> "Finished"
  }

private fun LibrarySort.displayLabel(): String =
  when (this) {
    LibrarySort.TITLE_ASC -> "Title (A–Z)"
    LibrarySort.TITLE_DESC -> "Title (Z–A)"
    LibrarySort.AUTHOR_ASC -> "Author"
    LibrarySort.LAST_OPENED_DESC -> "Last Opened"
    LibrarySort.DATE_ADDED_DESC -> "Date Added"
  }

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MainScreenPreview() {
  JustReadTheme {
    MainScreenContent(
      uiState =
        MainScreenUiState.Success(
          listOf(
            Book(
              id = "1",
              title = "Just Read Quick Guide",
              author = "Just Read",
              description = "A clean sample PDF for testing infinite scroll and Dragonite themes.",
              totalPages = 8,
              currentPage = 3,
              tags = listOf(Tag("t1", "Guide"), Tag("t2", "Sample")),
              fileUri = "asset:///sample.pdf",
              isFavorite = true,
            ),
          ),
        ),
      onBookClick = { _, _ -> },
      onAddBookClick = {},
    )
  }
}
