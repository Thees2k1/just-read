package com.justread.app.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.justread.core.data.repository.BookRepository
import com.justread.core.data.repository.CollectionRepository
import com.justread.core.data.repository.TagRepository
import com.justread.core.model.Book
import com.justread.core.model.Collection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** UI state for importing/linking a new PDF book into the local library. */
data class CreateBookUiState(
  val title: String = "",
  val authorName: String = "",
  val tagsInput: String = "",
  val selectedCollectionId: String? = null,
  val availableCollections: List<Collection> = emptyList(),
  val description: String = "",
  val notes: String = "",
  val selectedFileUri: String? = null,
  val selectedFileName: String? = null,
  val duplicateBook: Book? = null,
  val isSaving: Boolean = false,
  val errorMessage: String? = null,
) {
  val hasSelectedFile: Boolean get() = selectedFileUri != null
}

/** ViewModel for [CreateBookScreen], supporting persistent SAF linking and duplicate warnings. */
class CreateBookViewModel(
  private val bookRepository: BookRepository,
  private val collectionRepository: CollectionRepository,
  private val tagRepository: TagRepository,
) : ViewModel() {

  private val formState = MutableStateFlow(CreateBookUiState())

  val uiState: StateFlow<CreateBookUiState> =
    combine(formState, collectionRepository.observeCollections()) { form, collections ->
      form.copy(availableCollections = collections)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5_000),
      initialValue = CreateBookUiState(),
    )

  fun onTitleChange(value: String) {
    formState.update { it.copy(title = value, errorMessage = null) }
  }

  fun onAuthorChange(value: String) {
    formState.update { it.copy(authorName = value) }
  }

  fun onTagsChange(value: String) {
    formState.update { it.copy(tagsInput = value) }
  }

  fun onCollectionSelected(collectionId: String?) {
    formState.update { it.copy(selectedCollectionId = collectionId) }
  }

  fun createAndSelectCollection(name: String) {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return
    viewModelScope.launch {
      collectionRepository.createCollection(trimmed).onSuccess { created ->
        formState.update { it.copy(selectedCollectionId = created.id) }
      }
    }
  }

  fun onDescriptionChange(value: String) {
    formState.update { it.copy(description = value) }
  }

  fun onNotesChange(value: String) {
    formState.update { it.copy(notes = value) }
  }

  fun onPdfSelected(uriString: String?, displayName: String?) {
    formState.update { state ->
      val inferredTitle =
        if (state.title.isBlank() && !displayName.isNullOrBlank()) {
          displayName.substringBeforeLast('.')
        } else {
          state.title
        }
      state.copy(
        title = inferredTitle,
        selectedFileUri = uriString,
        selectedFileName = displayName,
        duplicateBook = null,
        errorMessage = null,
      )
    }

    if (uriString != null) {
      viewModelScope.launch {
        val existing = bookRepository.findByFileUri(uriString)
        if (existing != null) {
          formState.update { it.copy(duplicateBook = existing) }
        }
      }
    }
  }

  fun confirmImportSeparateCopy() {
    formState.update { it.copy(duplicateBook = null) }
  }

  fun dismissDuplicateAndClearSelection() {
    formState.update {
      it.copy(
        duplicateBook = null,
        selectedFileUri = null,
        selectedFileName = null,
      )
    }
  }

  /** Validates inputs, links the selected persistent PDF URI, and invokes [onSuccess]. */
  fun saveBook(onSuccess: () -> Unit) {
    val current = formState.value
    if (current.title.isBlank()) {
      formState.update { it.copy(errorMessage = "Title is required.") }
      return
    }
    val uri = current.selectedFileUri
    if (uri.isNullOrBlank()) {
      formState.update { it.copy(errorMessage = "Please select a PDF file.") }
      return
    }

    viewModelScope.launch {
      formState.update { it.copy(isSaving = true, errorMessage = null) }
      val rawTags =
        current.tagsInput
          .split(',')
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .distinctBy { it.lowercase() }

      val tagIds =
        rawTags.mapNotNull { tagName ->
          tagRepository.createOrGetTag(tagName).getOrNull()?.id
        }

      val result =
        bookRepository.importLinkedPdf(
          fileUri = uri,
          title = current.title,
          author = current.authorName,
          description = current.description,
          collectionId = current.selectedCollectionId,
          tagIds = tagIds,
          notes = current.notes,
        )

      result
        .onSuccess {
          formState.update { it.copy(isSaving = false) }
          onSuccess()
        }
        .onFailure { err ->
          formState.update {
            it.copy(
              isSaving = false,
              errorMessage = "Failed to save book: ${err.message ?: "Unknown error"}",
            )
          }
        }
    }
  }
}
