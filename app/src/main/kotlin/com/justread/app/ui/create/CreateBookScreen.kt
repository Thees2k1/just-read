package com.justread.app.ui.create

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun CreateBookScreen(
  viewModel: CreateBookViewModel,
  onBack: () -> Unit,
  onOpenExisting: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  var showNewCollectionDialog by remember { mutableStateOf(false) }

  val pdfPicker =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }
        val displayName = resolveDisplayName(context, uri)
        viewModel.onPdfSelected(uri.toString(), displayName)
      }
    }

  uiState.duplicateBook?.let { existing ->
    AlertDialog(
      onDismissRequest = viewModel::dismissDuplicateAndClearSelection,
      title = { Text("Book Already in Library") },
      text = {
        Text(
          "\"${existing.title}\" already uses this PDF file. Would you like to open the existing book or import a separate copy?",
        )
      },
      confirmButton = {
        Button(onClick = { onOpenExisting(existing.id) }) {
          Text("Open existing")
        }
      },
      dismissButton = {
        TextButton(onClick = viewModel::confirmImportSeparateCopy) {
          Text("Import as separate copy")
        }
      },
    )
  }

  if (showNewCollectionDialog) {
    var collectionName by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showNewCollectionDialog = false },
      title = { Text("New Collection") },
      text = {
        OutlinedTextField(
          value = collectionName,
          onValueChange = { collectionName = it },
          label = { Text("Collection name") },
          singleLine = true,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.createAndSelectCollection(collectionName)
            showNewCollectionDialog = false
          },
          enabled = collectionName.isNotBlank(),
        ) {
          Text("Create")
        }
      },
      dismissButton = {
        TextButton(onClick = { showNewCollectionDialog = false }) {
          Text("Cancel")
        }
      },
    )
  }

  Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text("Add New Book", fontWeight = FontWeight.SemiBold) },
          navigationIcon = {
            IconButton(onClick = onBack) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back to Library",
              )
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
          ),
        )
      },
    ) { innerPadding ->
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.TopCenter,
      ) {
        Column(
          modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Linked PDF File",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = uiState.selectedFileName ?: "Links directly without copying",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              OutlinedButton(
                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
              ) {
                Text("Select PDF")
              }
            }
          }

          OutlinedTextField(
            value = uiState.title,
            onValueChange = viewModel::onTitleChange,
            label = { Text("Title *") },
            placeholder = { Text("Enter book title (Required)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = uiState.authorName,
            onValueChange = viewModel::onAuthorChange,
            label = { Text("Author") },
            placeholder = { Text("Enter author name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Collection (Optional)",
                style = MaterialTheme.typography.labelLarge,
              )
              TextButton(onClick = { showNewCollectionDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text("New")
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = uiState.selectedCollectionId == null,
                onClick = { viewModel.onCollectionSelected(null) },
                label = { Text("None") },
              )
              uiState.availableCollections.forEach { collection ->
                FilterChip(
                  selected = uiState.selectedCollectionId == collection.id,
                  onClick = { viewModel.onCollectionSelected(collection.id) },
                  label = { Text(collection.name) },
                )
              }
            }
          }

          OutlinedTextField(
            value = uiState.tagsInput,
            onValueChange = viewModel::onTagsChange,
            label = { Text("Tags") },
            placeholder = { Text("Guide, Kotlin, Notes (comma separated)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = uiState.description,
            onValueChange = viewModel::onDescriptionChange,
            label = { Text("Description") },
            placeholder = { Text("Enter a brief summary") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedTextField(
            value = uiState.notes,
            onValueChange = viewModel::onNotesChange,
            label = { Text("Personal Notes") },
            placeholder = { Text("Searchable local notes (never shared)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )

          uiState.errorMessage?.let { err ->
            Text(
              text = err,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodyMedium,
            )
          }

          Spacer(modifier = Modifier.height(4.dp))

          Button(
            onClick = { viewModel.saveBook(onSuccess = onBack) },
            enabled = !uiState.isSaving,
            colors = ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            modifier =
              Modifier
                .fillMaxWidth()
                .height(52.dp)
                .semantics { contentDescription = "Save Book" },
          ) {
            Text(
              text = "Save Book",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    }

    if (uiState.isSaving) {
      Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center,
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          CircularProgressIndicator(color = MaterialTheme.colorScheme.primaryContainer)
          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "Linking Book...",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
  context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
    if (cursor.moveToFirst()) {
      val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (idx >= 0) {
        return cursor.getString(idx) ?: "document.pdf"
      }
    }
  }
  return uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
}
